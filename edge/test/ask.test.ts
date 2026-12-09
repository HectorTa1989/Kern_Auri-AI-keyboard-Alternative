import { describe, expect, it } from "vitest";
import { routeMode, renderAsk } from "../src/ask";
import { getToken, makeApp, post, readSse, transformBody } from "./helpers";

const client = { platform: "android", app: "0.0.1", locale: "en-US" };
const askBody = (over: Record<string, unknown> = {}) => ({ messages: [{ role: "user", text: "What's on Thursday?" }], client, ...over });
const ctx = { tz: "Asia/Ho_Chi_Minh", now: "2026-12-09T20:00:00+07:00", locale: "en-US" };
const reply = (blocks: unknown[]) => JSON.stringify({ blocks });
const para = (t: string) => ({ type: "paragraph", text: t });

async function ask(app: ReturnType<typeof makeApp>["app"], token: string, body: unknown) {
  return app.request("/v1/ask", post(body, token));
}
type Ev = { type: string; index?: number; block?: Record<string, unknown>; fallback?: boolean; invalid?: number; code?: string };
const events = async (res: Response) => (await readSse(res)) as unknown as Ev[];
const errCode = async (res: Response) => ((await res.json()) as { error: { code: string } }).error.code;

describe("POST /v1/ask", () => {
  it("streams one block event per block, then done", async () => {
    const { app } = makeApp({}, { respond: () => reply([para("Two things."), { type: "steps", items: ["Standup 9:30", "Dentist 16:00"] }]) });
    const res = await ask(app, await getToken(app), askBody());
    expect(res.status).toBe(200);
    expect(res.headers.get("content-type")).toBe("text/event-stream");
    const evs = await events(res);
    expect(evs.map((e) => e.type)).toEqual(["block", "block", "done"]);
    expect(evs[0]).toMatchObject({ index: 0, block: para("Two things.") });
    expect(evs[2]).toMatchObject({ fallback: false, invalid: 0 });
  });

  it("requires a token", async () => {
    const { app } = makeApp();
    const res = await app.request("/v1/ask", post(askBody()));
    expect([res.status, await errCode(res)]).toEqual([401, "auth"]);
  });

  it("retries once when the first reply is not valid, then uses the second", async () => {
    let n = 0;
    const { app, provider, logs } = makeApp({}, { respond: () => (n++ === 0 ? "Sure, here you go" : reply([para("Fixed")])) });
    const evs = await events(await ask(app, await getToken(app), askBody()));
    expect(evs.map((e) => e.type)).toEqual(["block", "done"]);
    expect(provider.calls).toHaveLength(2);
    expect(provider.calls[1]?.user).toContain("previous reply was not valid");
    expect(provider.calls[0]?.user).not.toContain("previous reply was not valid");
    expect(logs.at(-1)).toMatchObject({ evt: "ask", ok: true, retried: true, fallback: false });
  });

  it("falls back to the model's plain words after two invalid replies", async () => {
    const { app, provider } = makeApp({}, { respond: () => "Just some plain words" });
    const evs = await events(await ask(app, await getToken(app), askBody()));
    expect(provider.calls).toHaveLength(2);
    expect(evs[0]).toMatchObject({ type: "block", block: para("Just some plain words") });
    expect(evs.at(-1)).toMatchObject({ type: "done", fallback: true });
  });

  it("returns a provider error when the model says nothing at all", async () => {
    const { app } = makeApp({}, { respond: () => "   " });
    const res = await ask(app, await getToken(app), askBody());
    expect([res.status, await errCode(res)]).toEqual([503, "provider"]);
  });

  it("returns a provider error when the provider throws, and still records the request", async () => {
    const { app, logs } = makeApp({}, { respond: () => "abcdefgh", failAfter: 1 });
    const res = await ask(app, await getToken(app), askBody());
    expect([res.status, await errCode(res)]).toEqual([503, "provider"]);
    expect(logs.at(-1)).toMatchObject({ evt: "ask", ok: false, code: "provider" });
  });

  it("honours the kill switch", async () => {
    const { app, provider } = makeApp({ KILL_SWITCH: "1" });
    const res = await ask(app, await getToken(app), askBody());
    expect(res.status).toBe(503);
    expect(provider.calls).toHaveLength(0);
  });

  it("shares the daily quota with transform", async () => {
    const { app } = makeApp({ FREE_DAILY_TRANSFORMS: "1" }, { respond: () => reply([para("x")]) });
    const token = await getToken(app);
    await (await ask(app, token, askBody())).text();
    expect((await app.request("/v1/transform", post(transformBody(), token))).status).toBe(429);
  });
});

describe("proposals", () => {
  const proposal = { type: "proposal", tool: "reminder.create", args: { title: "Call landlord", due: "2026-12-11T09:00:00+07:00" }, summary: "Remind you to call your landlord Friday at 9" };

  it("are forced to need approval and get an id", async () => {
    const { app } = makeApp({}, { respond: () => reply([para("Done."), { ...proposal, needsApproval: false, id: "evil" }]) });
    const evs = await events(await ask(app, await getToken(app), askBody({ allowTools: true, context: ctx })));
    expect(evs[1]?.block).toMatchObject({ type: "proposal", id: "p1", needsApproval: true, tool: "reminder.create" });
  });

  it("are dropped when tools are not allowed", async () => {
    const { app } = makeApp({}, { respond: () => reply([para("Sorry, I can't do that here."), proposal]) });
    const evs = await events(await ask(app, await getToken(app), askBody()));
    expect(evs.map((e) => e.block?.type ?? e.type)).toEqual(["paragraph", "done"]);
    expect(evs.at(-1)?.invalid).toBe(1);
  });

  it("tells the model about the tools only when they are allowed, and gives it the time", async () => {
    const { app, provider } = makeApp({}, { respond: () => reply([para("ok")]) });
    const token = await getToken(app);
    await (await ask(app, token, askBody())).text();
    await (await ask(app, token, askBody({ allowTools: true, context: ctx }))).text();
    expect(provider.calls[0]?.system).not.toContain("reminder.create");
    expect(provider.calls[1]?.system).toContain("reminder.create");
    expect(provider.calls[1]?.system).toContain("2026-12-09T20:00:00+07:00");
    expect(provider.calls[1]?.system).toContain("Asia/Ho_Chi_Minh");
  });

  it("with impossible arguments never reach the client", async () => {
    const bad = { ...proposal, args: { title: "x", due: "2026-02-30T09:00:00Z" } };
    const { app } = makeApp({}, { respond: () => reply([para("ok"), bad]) });
    const evs = await events(await ask(app, await getToken(app), askBody({ allowTools: true, context: ctx })));
    expect(evs.filter((e) => e.block?.type === "proposal")).toHaveLength(0);
  });
});

describe("prompt rendering", () => {
  it("passes memory through verbatim, including characters that are special in replacements", () => {
    const memory = "Sara's cat is called $& and $1 and {{tools}} and $$";
    const r = renderAsk({ messages: [{ role: "user", text: "hi" }], memory, allowTools: false }, "fast");
    expect(r.system).toContain(memory);
    expect(r.system.replace(memory, "")).not.toContain("{{");   // no template placeholder was left behind
    expect(r.system.split("{{tools}}")).toHaveLength(2);         // the one in the memory was not expanded or removed
  });
  it("leaves no placeholders and no triple blank lines", () => {
    const r = renderAsk({ messages: [{ role: "user", text: "hi" }], allowTools: false }, "fast");
    expect(r.system).not.toContain("{{");
    expect(r.system).not.toMatch(/\n{3,}/);
  });
  it("formats the conversation and sizes the output by tier", () => {
    const m = [{ role: "user" as const, text: "a" }, { role: "assistant" as const, text: "b" }, { role: "user" as const, text: "c" }];
    expect(renderAsk({ messages: m, allowTools: false }, "fast").user).toBe("<conversation>\nUser: a\nAssistant: b\nUser: c\n</conversation>");
    expect(renderAsk({ messages: m, allowTools: false }, "fast").maxOutputTokens).toBe(1024);
    expect(renderAsk({ messages: m, allowTools: false }, "think").maxOutputTokens).toBe(2048);
  });
});

describe("routing", () => {
  const u = (text: string) => [{ role: "user" as const, text }];
  it("respects an explicit mode", () => {
    expect(routeMode("fast", u("explain everything"))).toBe("fast");
    expect(routeMode("think", u("hi"))).toBe("think");
  });
  it("sends short plain questions to fast and analytical or long ones to think", () => {
    expect(routeMode("auto", u("What's on Thursday?"))).toBe("fast");
    expect(routeMode("auto", u("Explain how a keyboard works"))).toBe("think");
    expect(routeMode("auto", u("Compare these two plans"))).toBe("think");
    expect(routeMode("auto", u("x".repeat(401)))).toBe("think");
    const long = Array.from({ length: 7 }, (_, i) => ({ role: i % 2 ? ("assistant" as const) : ("user" as const), text: "ok" }));
    expect(routeMode("auto", long)).toBe("think");
  });
  it("passes the routed tier to the provider", async () => {
    const { app, provider } = makeApp({}, { respond: () => reply([para("x")]) });
    const token = await getToken(app);
    await (await ask(app, token, askBody())).text();
    await (await ask(app, token, askBody({ mode: "think" }))).text();
    expect(provider.calls.map((c) => c.tier)).toEqual(["fast", "think"]);
  });
});

describe("validation", () => {
  const long = (n: number) => "a".repeat(n);
  const cases: [string, unknown, number, string][] = [
    ["not json", "nope", 400, "bad_request"],
    ["no messages", askBody({ messages: [] }), 400, "bad_request"],
    ["last message from the assistant", askBody({ messages: [{ role: "user", text: "a" }, { role: "assistant", text: "b" }] }), 400, "bad_request"],
    ["blank message", askBody({ messages: [{ role: "user", text: "  " }] }), 400, "bad_request"],
    ["bad role", askBody({ messages: [{ role: "system", text: "a" }] }), 400, "bad_request"],
    ["21 messages", askBody({ messages: Array.from({ length: 21 }, (_, i) => ({ role: i % 2 ? "assistant" : "user", text: "a" })) }), 400, "too_long"],
    ["message over 4000 characters", askBody({ messages: [{ role: "user", text: long(4001) }] }), 400, "too_long"],
    ["total over 12000 characters", askBody({ messages: Array.from({ length: 5 }, (_, i) => ({ role: i % 2 ? "assistant" : "user", text: long(3900) })).concat([{ role: "user", text: long(3900) }]).slice(0, 5) }), 400, "too_long"],
    ["memory over 2000 characters", askBody({ memory: long(2001) }), 400, "too_long"],
    ["memory of the wrong type", askBody({ memory: 5 }), 400, "bad_request"],
    ["unknown mode", askBody({ mode: "turbo" }), 400, "bad_request"],
    ["unknown persona", askBody({ persona: "pirate" }), 400, "unsupported"],
    ["tools without context", askBody({ allowTools: true }), 400, "bad_request"],
    ["allowTools of the wrong type", askBody({ allowTools: "yes" }), 400, "bad_request"],
    ["context time without an offset", askBody({ allowTools: true, context: { ...ctx, now: "2026-12-09T20:00:00" } }), 400, "bad_request"],
    ["context time that does not exist", askBody({ allowTools: true, context: { ...ctx, now: "2026-02-30T20:00:00Z" } }), 400, "bad_request"],
    ["missing client", { messages: [{ role: "user", text: "hi" }] }, 400, "bad_request"],
  ];
  it("rejects bad requests before calling the provider", async () => {
    const { app, provider } = makeApp();
    const token = await getToken(app);
    for (const [name, body, status, code] of cases) {
      const res = await ask(app, token, body);
      expect([name, res.status, await errCode(res)]).toEqual([name, status, code]);
    }
    expect(provider.calls).toHaveLength(0);
  });
  it("accepts a conversation of exactly the limits", async () => {
    const { app } = makeApp({}, { respond: () => reply([para("x")]) });
    const token = await getToken(app);
    const msgs = Array.from({ length: 19 }, (_, i) => ({ role: i % 2 ? "assistant" : "user", text: "a".repeat(600) })).concat([{ role: "user", text: "b".repeat(600) }]);
    expect((await ask(app, token, askBody({ messages: msgs.slice(0, 20), memory: "m".repeat(2000) }))).status).toBe(200);
  });
});
