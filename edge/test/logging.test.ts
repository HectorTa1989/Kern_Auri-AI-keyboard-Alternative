import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createApp } from "../src/app";
import { DevBypassVerifier } from "../src/attest";
import { consoleLogger, safeApp, type LogEvent } from "../src/log";
import { getToken, makeApp, post, transformBody } from "./helpers";

const CANARY = "ZXQ-canary-7731-private-sentence";

describe("no request or response text reaches any log", () => {
  let captured: string[];
  beforeEach(() => {
    captured = [];
    for (const m of ["log", "info", "warn", "error", "debug"] as const) {
      vi.spyOn(console, m).mockImplementation((...args: unknown[]) => { captured.push(args.map((a) => (typeof a === "string" ? a : JSON.stringify(a))).join(" ")); });
    }
  });
  afterEach(() => vi.restoreAllMocks());

  /** The app wired to the real console logger, as production wires it. */
  async function run(opts: Parameters<typeof makeApp>) {
    const ctx = makeApp(...opts);
    const app = createApp({ config: ctx.config, provider: ctx.provider, meter: ctx.meter, log: consoleLogger, now: () => ctx.clock.t, attestation: new DevBypassVerifier() });
    return { ...ctx, app };
  }

  it("success path", async () => {
    const { app } = await run([{}, { respond: () => `Echo ${CANARY}` }]);
    const token = await getToken(app);
    await (await app.request("/v1/transform", post(transformBody({ text: `please fix ${CANARY}`, context: { before: CANARY } }), token))).text();
    expect(captured.length).toBeGreaterThan(0);
    expect(captured.join("\n")).not.toContain(CANARY);
  });

  it("provider error whose message echoes the text", async () => {
    const { app } = await run([{}, { respond: () => "abcdefghij", failAfter: 1, failWith: new Error(`upstream said: ${CANARY}`) }]);
    const token = await getToken(app);
    await (await app.request("/v1/transform", post(transformBody({ text: CANARY }), token))).text();
    expect(captured.join("\n")).not.toContain(CANARY);
  });

  it("validation failures and bad JSON", async () => {
    const { app } = await run([{}, {}]);
    const token = await getToken(app);
    await app.request("/v1/transform", post(transformBody({ task: CANARY }), token));
    await app.request("/v1/transform", post(`{"text":"${CANARY}"`, token));
    await app.request("/v1/session", post({ platform: "ios", attestation: CANARY, extra: CANARY }));
    expect(captured.join("\n")).not.toContain(CANARY);
  });

  it("ask: conversation, memory and model output never reach a log", async () => {
    const { app } = await run([{}, { respond: () => JSON.stringify({ blocks: [{ type: "paragraph", text: `Answer ${CANARY}` }] }) }]);
    const token = await getToken(app);
    await (await app.request("/v1/ask", post({ messages: [{ role: "user", text: CANARY }], memory: CANARY, client: { platform: "ios", app: "1.0", locale: "en" } }, token))).text();
    expect(captured.some((l) => l.includes('"evt":"ask"'))).toBe(true);
    expect(captured.join("\n")).not.toContain(CANARY);
  });

  it("ask: a provider error and a model that rambles without JSON also stay out of the log", async () => {
    const failing = await run([{}, { respond: () => "abcdefghij", failAfter: 1, failWith: new Error(`upstream said: ${CANARY}`) }]);
    await failing.app.request("/v1/ask", post({ messages: [{ role: "user", text: "hi" }], client: { platform: "ios", app: "1.0", locale: "en" } }, await getToken(failing.app)));
    const rambling = await run([{}, { respond: () => `I will not use JSON ${CANARY}` }]);
    await (await rambling.app.request("/v1/ask", post({ messages: [{ role: "user", text: "hi" }], client: { platform: "ios", app: "1.0", locale: "en" } }, await getToken(rambling.app)))).text();
    expect(captured.join("\n")).not.toContain(CANARY);
  });

  it("a hostile app version string is sanitised before it is logged", async () => {
    const { app } = await run([{}, {}]);
    const token = await getToken(app);
    await (await app.request("/v1/transform", post(transformBody({ client: { platform: "ios", app: CANARY + " <script>", locale: "en" } }), token))).text();
    const line = captured.find((l) => l.includes('"evt":"transform"')) ?? "";
    expect(line).toContain('"app":"unknown"');
    expect(captured.join("\n")).not.toContain(CANARY);
  });

  it("every logged object has only counters, flags and closed-set values", async () => {
    const { app } = await run([{}, {}]);
    const token = await getToken(app);
    await (await app.request("/v1/transform", post(transformBody(), token))).text();
    const allowed = new Set(["evt", "task", "tier", "platform", "app", "ok", "code", "ms", "chars", "blocks", "invalid", "retried", "fallback", "tokensIn", "tokensOut"]);
    for (const line of captured) for (const k of Object.keys(JSON.parse(line) as LogEvent)) expect(allowed.has(k)).toBe(true);
  });
});

describe("safeApp", () => {
  it("keeps version-like strings and drops the rest", () => {
    expect(safeApp("1.2.3-beta_4")).toBe("1.2.3-beta_4");
    for (const bad of ["", "a b", "a".repeat(33), "<x>", 5, null, undefined]) expect(safeApp(bad)).toBe("unknown");
  });
});
