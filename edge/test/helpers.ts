import { createApp } from "../src/app";
import { DevBypassVerifier, UnimplementedVerifier } from "../src/attest";
import { loadConfig, type Env } from "../src/env";
import type { LogEvent } from "../src/log";
import { InMemoryMeter } from "../src/meter";
import { MockProvider, type MockOptions } from "../src/providers/mock";

export const SECRET = "s".repeat(40);

export function makeApp(envOverrides: Env = {}, mock: MockOptions = {}, opts: { bypass?: boolean } = {}) {
  const config = loadConfig({ ENVIRONMENT: "test", ALLOW_DEV_BYPASS: "true", JWT_SECRET: SECRET, PROVIDER: "mock", ...envOverrides });
  const provider = new MockProvider(mock);
  const meter = new InMemoryMeter();
  const logs: LogEvent[] = [];
  const clock = { t: Date.UTC(2026, 11, 9, 12, 0, 0) };
  const app = createApp({
    config, provider, meter, log: (e) => logs.push(e), now: () => clock.t,
    attestation: opts.bypass === false ? new UnimplementedVerifier() : new DevBypassVerifier(),
  });
  return { app, provider, meter, logs, clock, config };
}

export async function getToken(app: ReturnType<typeof makeApp>["app"], hint = "device-a"): Promise<string> {
  const res = await app.request("/v1/session", post({ platform: "android", attestation: { deviceHint: hint } }));
  return ((await res.json()) as { token: string }).token;
}

export const post = (body: unknown, token?: string): RequestInit => ({
  method: "POST",
  headers: { "content-type": "application/json", ...(token ? { authorization: `Bearer ${token}` } : {}) },
  body: typeof body === "string" ? body : JSON.stringify(body),
});

export const transformBody = (over: Record<string, unknown> = {}) => ({
  task: "fix", text: "hey sara, i wanted to follow up", client: { platform: "android", app: "0.0.1", locale: "en-US" }, ...over,
});

export type SseEvent = { type: string; text?: string; code?: string; usage?: { in: number; out: number } };
export async function readSse(res: Response): Promise<SseEvent[]> {
  const text = await res.text();
  return text.split("\n\n").filter((b) => b.startsWith("data: ")).map((b) => JSON.parse(b.slice(6)) as SseEvent);
}
