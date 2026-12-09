export interface Limits { dailyTransforms: number; ratePerMinute: number; dailyTokenBudget: number }
export type Reserve = { ok: true } | { ok: false; code: "rate" | "quota" | "provider"; retryAfterSec?: number };

export interface Meter {
  /** Checks all limits and, if allowed, counts one request. Checked in order: rate, quota, global budget. */
  reserve(deviceId: string, nowMs: number, limits: Limits): Promise<Reserve>;
  addTokens(deviceId: string, nowMs: number, tokens: number): Promise<void>;
  usage(deviceId: string, nowMs: number): Promise<{ transforms: number }>;
}

const day = (ms: number) => new Date(ms).toISOString().slice(0, 10);

/**
 * Per-isolate memory. Correct for tests and a single dev process. NOT correct for production, where Workers run in
 * many isolates: that needs a Durable Object (one object per device per day, plus one global object for the budget),
 * which is a decision for when a real provider and real traffic exist.
 */
export class InMemoryMeter implements Meter {
  private hits = new Map<string, number[]>();
  private daily = new Map<string, number>();
  private tokens = new Map<string, number>();

  async reserve(deviceId: string, nowMs: number, limits: Limits): Promise<Reserve> {
    const window = (this.hits.get(deviceId) ?? []).filter((t) => nowMs - t < 60_000);
    if (window.length >= limits.ratePerMinute) {
      return { ok: false, code: "rate", retryAfterSec: Math.max(1, Math.ceil(((window[0] as number) + 60_000 - nowMs) / 1000)) };
    }
    const dk = `${deviceId}|${day(nowMs)}`;
    if ((this.daily.get(dk) ?? 0) >= limits.dailyTransforms) return { ok: false, code: "quota" };
    if ((this.tokens.get(day(nowMs)) ?? 0) >= limits.dailyTokenBudget) return { ok: false, code: "provider" };
    window.push(nowMs);
    this.hits.set(deviceId, window);
    this.daily.set(dk, (this.daily.get(dk) ?? 0) + 1);
    return { ok: true };
  }

  async addTokens(_deviceId: string, nowMs: number, n: number): Promise<void> {
    this.tokens.set(day(nowMs), (this.tokens.get(day(nowMs)) ?? 0) + n);
  }

  async usage(deviceId: string, nowMs: number): Promise<{ transforms: number }> {
    return { transforms: this.daily.get(`${deviceId}|${day(nowMs)}`) ?? 0 };
  }
}
