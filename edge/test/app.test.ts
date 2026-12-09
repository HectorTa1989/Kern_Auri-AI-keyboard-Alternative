import { describe, expect, it } from "vitest";
import { getToken, makeApp, post, readSse, transformBody } from "./helpers";

describe("POST /v1/session", () => {
  it("issues a token with the dev bypass", async () => {
    const { app, config } = makeApp();
    const res = await app.request("/v1/session", post({ platform: "ios", attestation: { deviceHint: "x" } }));
    expect(res.status).toBe(200);
    const body = (await res.json()) as { token: string; expiresIn: number };
    expect(body.token.split(".")).toHaveLength(3);
    expect(body.expiresIn).toBe(config.sessionTtlSec);
  });
  it("rejects everything when verification is not implemented", async () => {
    const { app } = makeApp({}, {}, { bypass: false });
    const res = await app.request("/v1/session", post({ platform: "android", attestation: "anything" }));
    expect(res.status).toBe(401);
    expect(((await res.json()) as { error: { code: string } }).error.code).toBe("attestation");
  });
  it("rejects malformed bodies", async () => {
    const { app } = makeApp();
    for (const body of ["not json", {}, { platform: "windows", attestation: 1 }, { platform: "ios" }]) {
      const res = await app.request("/v1/session", post(body));
      expect(res.status).toBe(400);
    }
  });
  it("gives different devices different identities", async () => {
    const { app, meter, clock } = makeApp({ FREE_DAILY_TRANSFORMS: "1" });
    const a = await getToken(app, "a"), b = await getToken(app, "b");
    expect((await app.request("/v1/transform", post(transformBody(), a))).status).toBe(200);
    expect((await app.request("/v1/transform", post(transformBody(), a))).status).toBe(429);
    expect((await app.request("/v1/transform", post(transformBody(), b))).status).toBe(200);
    expect(meter).toBeDefined(); expect(clock.t).toBeGreaterThan(0);
  });
});

describe("auth on protected routes", () => {
  it("requires a bearer token", async () => {
    const { app } = makeApp();
    for (const path of ["/v1/transform", "/v1/entitlement"]) {
      const res = await app.request(path, path === "/v1/transform" ? post(transformBody()) : undefined);
      expect(res.status).toBe(401);
      expect(((await res.json()) as { error: { code: string } }).error.code).toBe("auth");
    }
  });
  it("rejects an expired token", async () => {
    const { app, clock } = makeApp();
    const token = await getToken(app);
    clock.t += 16 * 60 * 1000;
    expect((await app.request("/v1/transform", post(transformBody(), token))).status).toBe(401);
  });
  it("rejects a token signed with another secret", async () => {
    const a = makeApp(), b = makeApp({ JWT_SECRET: "z".repeat(40) });
    const foreign = await getToken(b.app);
    expect((await a.app.request("/v1/transform", post(transformBody(), foreign))).status).toBe(401);
  });
});

describe("POST /v1/transform", () => {
  it("streams deltas then done with usage", async () => {
    const { app, provider } = makeApp({}, { respond: () => "Hey Sara, I wanted to follow up", chunkSize: 8 });
    const token = await getToken(app);
    const res = await app.request("/v1/transform", post(transformBody(), token));
    expect(res.status).toBe(200);
    expect(res.headers.get("content-type")).toBe("text/event-stream");
    const events = await readSse(res);
    expect(events.at(-1)?.type).toBe("done");
    expect(events.slice(0, -1).every((e) => e.type === "delta")).toBe(true);
    expect(events.filter((e) => e.type === "delta").map((e) => e.text).join("")).toBe("Hey Sara, I wanted to follow up");
    expect(events.at(-1)?.usage?.out).toBeGreaterThan(0);
    expect(provider.calls).toHaveLength(1);
    expect(provider.calls[0]?.user).toBe("<text>hey sara, i wanted to follow up</text>");
  });

  it("passes the style, language and context into the prompt", async () => {
    const { app, provider } = makeApp();
    const token = await getToken(app);
    await (await app.request("/v1/transform", post(transformBody({ task: "rephrase", style: "shorter", context: { before: "Hi." } }), token))).text();
    await (await app.request("/v1/transform", post(transformBody({ task: "translate", targetLang: "ja" }), token))).text();
    expect(provider.calls[0]?.system).toContain("Make it shorter");
    expect(provider.calls[0]?.user).toContain("<before>Hi.</before>");
    expect(provider.calls[1]?.system).toContain("Japanese");
  });

  it("validates input", async () => {
    const { app, provider } = makeApp();
    const token = await getToken(app);
    const cases: [unknown, number, string][] = [
      ["not json", 400, "bad_request"],
      [transformBody({ text: "   " }), 400, "bad_request"],
      [transformBody({ text: 42 }), 400, "bad_request"],
      [transformBody({ client: { platform: "web", app: "1", locale: "en" } }), 400, "bad_request"],
      [transformBody({ context: "nope" }), 400, "bad_request"],
      [transformBody({ context: { before: 7 } }), 400, "bad_request"],
      [transformBody({ task: "summarise" }), 400, "unsupported"],
      [transformBody({ task: "rephrase" }), 400, "unsupported"],
      [transformBody({ task: "rephrase", style: "constructor" }), 400, "unsupported"],
      [transformBody({ task: "translate", targetLang: "xx" }), 400, "unsupported"],
      [transformBody({ text: "a".repeat(2001) }), 400, "too_long"],
      [transformBody({ context: { after: "a".repeat(501) } }), 400, "too_long"],
    ];
    for (const [body, status, code] of cases) {
      const res = await app.request("/v1/transform", post(body, token));
      expect([res.status, ((await res.json()) as { error: { code: string } }).error.code]).toEqual([status, code]);
    }
    expect(provider.calls).toHaveLength(0);
  });

  it("counts characters, so 2000 emoji are allowed and 2001 are not", async () => {
    const { app } = makeApp();
    const token = await getToken(app);
    expect((await app.request("/v1/transform", post(transformBody({ text: "\u{1F600}".repeat(2000) }), token))).status).toBe(200);
    expect((await app.request("/v1/transform", post(transformBody({ text: "\u{1F600}".repeat(2001) }), token))).status).toBe(400);
  });

  it("enforces the daily quota and reports it in the entitlement", async () => {
    const { app } = makeApp({ FREE_DAILY_TRANSFORMS: "2" });
    const token = await getToken(app);
    for (let i = 0; i < 2; i++) await (await app.request("/v1/transform", post(transformBody(), token))).text();
    const res = await app.request("/v1/transform", post(transformBody(), token));
    expect(res.status).toBe(429);
    expect(((await res.json()) as { error: { code: string } }).error.code).toBe("quota");
    const ent = await (await app.request("/v1/entitlement", { headers: { authorization: `Bearer ${token}` } })).json();
    expect(ent).toEqual({ plan: "free", limits: { dailyTransforms: 2 }, used: { transforms: 2 } });
  });

  it("resets the quota on the next UTC day", async () => {
    const { app, clock } = makeApp({ FREE_DAILY_TRANSFORMS: "1" });
    const token = await getToken(app);
    await (await app.request("/v1/transform", post(transformBody(), token))).text();
    expect((await app.request("/v1/transform", post(transformBody(), token))).status).toBe(429);
    clock.t += 13 * 3600 * 1000;
    const fresh = await getToken(app);
    expect((await app.request("/v1/transform", post(transformBody(), fresh))).status).toBe(200);
  });

  it("rate limits per minute and tells the client when to retry", async () => {
    const { app, clock } = makeApp({ RATE_PER_MINUTE: "2", FREE_DAILY_TRANSFORMS: "100" });
    const token = await getToken(app);
    for (let i = 0; i < 2; i++) await (await app.request("/v1/transform", post(transformBody(), token))).text();
    clock.t += 10_000;
    const res = await app.request("/v1/transform", post(transformBody(), token));
    expect(res.status).toBe(429);
    expect(res.headers.get("retry-after")).toBe("50");
    expect(((await res.json()) as { error: { code: string; retryAfterSec: number } }).error).toMatchObject({ code: "rate", retryAfterSec: 50 });
    clock.t += 51_000;
    const again = await getToken(app);
    expect((await app.request("/v1/transform", post(transformBody(), again))).status).toBe(200);
  });

  it("trips the global cost breaker", async () => {
    const { app } = makeApp({ DAILY_TOKEN_BUDGET: "1", FREE_DAILY_TRANSFORMS: "100" });
    const token = await getToken(app);
    await (await app.request("/v1/transform", post(transformBody(), token))).text();
    const res = await app.request("/v1/transform", post(transformBody(), token));
    expect(res.status).toBe(503);
    expect(((await res.json()) as { error: { code: string } }).error.code).toBe("provider");
  });

  it("honours the kill switch without calling the provider", async () => {
    const { app, provider } = makeApp({ KILL_SWITCH: "1" });
    const token = await getToken(app);
    const res = await app.request("/v1/transform", post(transformBody(), token));
    expect(res.status).toBe(503);
    expect(provider.calls).toHaveLength(0);
  });

  it("reports a provider failure mid-stream as an error event", async () => {
    const { app, logs } = makeApp({}, { respond: () => "abcdefghijklmnop", chunkSize: 4, failAfter: 2 });
    const token = await getToken(app);
    const res = await app.request("/v1/transform", post(transformBody(), token));
    expect(res.status).toBe(200);
    const events = await readSse(res);
    expect(events.map((e) => e.type)).toEqual(["delta", "delta", "error"]);
    expect(events.at(-1)?.code).toBe("provider");
    expect(logs.at(-1)).toMatchObject({ evt: "transform", ok: false, code: "provider" });
  });

  it("stops the provider and still records usage when the client disconnects", async () => {
    const { app, logs } = makeApp({}, { respond: () => "x".repeat(500), chunkSize: 5 });
    const token = await getToken(app);
    const res = await app.request("/v1/transform", post(transformBody(), token));
    const reader = res.body!.getReader();
    await reader.read();
    await reader.cancel();
    await new Promise((r) => setTimeout(r, 10));
    expect(logs.filter((l) => l.evt === "transform")).toHaveLength(1);
  });

  it("returns a JSON error for unknown routes", async () => {
    const { app } = makeApp();
    const res = await app.request("/v1/nope");
    expect(res.status).toBe(400);
    expect(((await res.json()) as { error: { code: string } }).error.code).toBe("unsupported");
  });
});
