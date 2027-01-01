import { DurableObject } from "cloudflare:workers";
import type { Env } from "./env";
import type { Limits, Meter, Reserve } from "./meter";

const day = (ms: number) => new Date(ms).toISOString().slice(0, 10);

/** One SQLite object coordinates per-device quotas and the global model budget. */
export class UsageMeterObject extends DurableObject<Env> {
  private lastCleanupDay = "";
  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    const sql = this.ctx.storage.sql;
    sql.exec("CREATE TABLE IF NOT EXISTS hits (device TEXT NOT NULL, ts INTEGER NOT NULL)");
    sql.exec("CREATE INDEX IF NOT EXISTS hits_device_ts ON hits(device, ts)");
    sql.exec("CREATE TABLE IF NOT EXISTS daily (device TEXT NOT NULL, day TEXT NOT NULL, n INTEGER NOT NULL, PRIMARY KEY(device, day))");
    sql.exec("CREATE TABLE IF NOT EXISTS tokens (day TEXT PRIMARY KEY, n INTEGER NOT NULL)");
  }

  async reserve(deviceId: string, nowMs: number, limits: Limits): Promise<Reserve> {
    return this.ctx.storage.transactionSync(() => {
      const sql = this.ctx.storage.sql;
      sql.exec("DELETE FROM hits WHERE ts <= ?", nowMs - 60_000);
      const today = day(nowMs);
      if (this.lastCleanupDay !== today) {
        const cutoff = day(nowMs - 2 * 86_400_000);
        sql.exec("DELETE FROM daily WHERE day < ?", cutoff);
        sql.exec("DELETE FROM tokens WHERE day < ?", cutoff);
        this.lastCleanupDay = today;
      }
      const rate = sql.exec<{ n: number; oldest: number | null }>(
        "SELECT COUNT(*) AS n, MIN(ts) AS oldest FROM hits WHERE device = ?", deviceId,
      ).one();
      if (rate.n >= limits.ratePerMinute) {
        return { ok: false, code: "rate", retryAfterSec: Math.max(1, Math.ceil(((rate.oldest ?? nowMs) + 60_000 - nowMs) / 1000)) };
      }
      const used = sql.exec<{ n: number }>("SELECT n FROM daily WHERE device = ? AND day = ?", deviceId, today).toArray()[0]?.n ?? 0;
      if (used >= limits.dailyTransforms) return { ok: false, code: "quota" };
      const tokens = sql.exec<{ n: number }>("SELECT n FROM tokens WHERE day = ?", today).toArray()[0]?.n ?? 0;
      if (tokens >= limits.dailyTokenBudget) return { ok: false, code: "provider" };
      sql.exec("INSERT INTO hits(device, ts) VALUES (?, ?)", deviceId, nowMs);
      sql.exec("INSERT INTO daily(device, day, n) VALUES (?, ?, 1) ON CONFLICT(device, day) DO UPDATE SET n = n + 1", deviceId, today);
      return { ok: true };
    });
  }

  async addTokens(_deviceId: string, nowMs: number, amount: number): Promise<void> {
    if (!Number.isFinite(amount) || amount < 0) throw new Error("Invalid token count");
    this.ctx.storage.sql.exec("INSERT INTO tokens(day, n) VALUES (?, ?) ON CONFLICT(day) DO UPDATE SET n = n + excluded.n", day(nowMs), amount);
  }

  async usage(deviceId: string, nowMs: number): Promise<{ transforms: number }> {
    const row = this.ctx.storage.sql.exec<{ n: number }>("SELECT n FROM daily WHERE device = ? AND day = ?", deviceId, day(nowMs)).toArray()[0];
    return { transforms: row?.n ?? 0 };
  }
}

export class DurableMeter implements Meter {
  constructor(private readonly namespace: DurableObjectNamespace<UsageMeterObject>) {}
  private get stub() { return this.namespace.getByName("global-meter"); }
  reserve(deviceId: string, nowMs: number, limits: Limits) { return this.stub.reserve(deviceId, nowMs, limits); }
  addTokens(deviceId: string, nowMs: number, tokens: number) { return this.stub.addTokens(deviceId, nowMs, tokens); }
  usage(deviceId: string, nowMs: number) { return this.stub.usage(deviceId, nowMs); }
}
