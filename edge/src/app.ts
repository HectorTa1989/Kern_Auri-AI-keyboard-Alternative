import { Hono } from "hono";
import type { AttestationVerifier } from "./attest";
import type { Config } from "./env";
import { parseAsk, renderAsk, routeMode } from "./ask";
import { fallbackBlocks, parseModelOutput, type Block } from "./blocks";
import { ApiError, errorResponse } from "./errors";
import { signJwt, verifyJwt, type Claims } from "./jwt";
import { safeApp, type Logger, type Platform, type Task } from "./log";
import { SurrogateSafe } from "./unicode";
import type { Meter } from "./meter";
import { isLang, isStyle, renderPrompt, type LangId, type StyleId } from "./prompts";
import type { Provider, ProviderEvent } from "./providers/types";

export interface Deps {
  config: Config;
  provider: Provider;
  attestation: AttestationVerifier;
  meter: Meter;
  log: Logger;
  now: () => number;
}

const TASKS: Task[] = ["fix", "rephrase", "translate", "continue"];
const isPlatform = (v: unknown): v is Platform => v === "android" || v === "ios";
const chars = (s: string) => [...s].length;
const obj = (v: unknown): Record<string, unknown> | null => (typeof v === "object" && v !== null && !Array.isArray(v) ? (v as Record<string, unknown>) : null);

interface TransformInput { task: Task; style?: StyleId; targetLang?: LangId; text: string; before?: string; after?: string; platform: Platform; app: string }

function parseTransform(raw: unknown, cfg: Config): TransformInput {
  const b = obj(raw);
  if (!b) throw new ApiError("bad_request");
  const client = obj(b.client);
  if (!client || !isPlatform(client.platform) || typeof client.app !== "string" || typeof client.locale !== "string") throw new ApiError("bad_request");
  if (typeof b.text !== "string" || b.text.trim() === "") throw new ApiError("bad_request");
  if (typeof b.task !== "string" || !TASKS.includes(b.task as Task)) throw new ApiError("unsupported");
  if (chars(b.text) > cfg.maxInputChars) throw new ApiError("too_long");
  const ctx = b.context === undefined ? {} : obj(b.context);
  if (!ctx) throw new ApiError("bad_request");
  for (const k of ["before", "after"] as const) {
    const v = ctx[k];
    if (v !== undefined && typeof v !== "string") throw new ApiError("bad_request");
    if (typeof v === "string" && chars(v) > cfg.maxContextChars) throw new ApiError("too_long");
  }
  const out: TransformInput = {
    task: b.task as Task, text: b.text, platform: client.platform, app: safeApp(client.app),
    ...(typeof ctx.before === "string" ? { before: ctx.before } : {}),
    ...(typeof ctx.after === "string" ? { after: ctx.after } : {}),
  };
  if (out.task === "rephrase") {
    if (!isStyle(b.style)) throw new ApiError("unsupported");
    out.style = b.style;
  }
  if (out.task === "translate") {
    if (!isLang(b.targetLang)) throw new ApiError("unsupported");
    out.targetLang = b.targetLang;
  }
  return out;
}

const sse = (e: unknown) => new TextEncoder().encode(`data: ${JSON.stringify(e)}\n\n`);

export function createApp(deps: Deps) {
  const { config: cfg } = deps;
  const app = new Hono();

  async function authenticate(header: string | undefined): Promise<Claims> {
    const m = /^Bearer (.+)$/.exec(header ?? "");
    const claims = m ? await verifyJwt(m[1] as string, cfg.jwtSecret, Math.floor(deps.now() / 1000)) : null;
    if (!claims) throw new ApiError("auth");
    return claims;
  }

  app.post("/v1/session", async (c) => {
    let platform: Platform = "android";
    try {
      const b = obj(await c.req.json().catch(() => null));
      if (!b || !isPlatform(b.platform) || b.attestation === undefined) throw new ApiError("bad_request");
      platform = b.platform;
      const r = await deps.attestation.verify(b.platform, b.attestation);
      if (!r.ok) throw new ApiError("attestation");
      const iat = Math.floor(deps.now() / 1000);
      const token = await signJwt({ sub: r.deviceId, plat: b.platform, iat, exp: iat + cfg.sessionTtlSec }, cfg.jwtSecret);
      deps.log({ evt: "session", platform, ok: true });
      return c.json({ token, expiresIn: cfg.sessionTtlSec }, 200, { "cache-control": "no-store" });
    } catch (e) {
      const code = e instanceof ApiError ? e.code : "provider";
      deps.log({ evt: "session", platform, ok: false, code });
      return errorResponse(code);
    }
  });

  app.get("/v1/entitlement", async (c) => {
    try {
      const claims = await authenticate(c.req.header("authorization"));
      const used = await deps.meter.usage(claims.sub, deps.now());
      return c.json({ plan: "free", limits: { dailyTransforms: cfg.freeDailyTransforms }, used }, 200, { "cache-control": "no-store" });
    } catch (e) {
      return errorResponse(e instanceof ApiError ? e.code : "provider");
    }
  });

  app.post("/v1/transform", async (c) => {
    const started = deps.now();
    let claims: Claims;
    let input: TransformInput;
    try {
      claims = await authenticate(c.req.header("authorization"));
      input = parseTransform(await c.req.json().catch(() => null), cfg);
    } catch (e) {
      return errorResponse(e instanceof ApiError ? e.code : "bad_request");
    }
    const logBase = { evt: "transform" as const, task: input.task, platform: input.platform, app: input.app, chars: chars(input.text) };
    const fail = (code: ApiError["code"], retry?: number) => {
      deps.log({ ...logBase, ok: false, code, ms: deps.now() - started });
      return errorResponse(code, retry);
    };

    if (cfg.killSwitch) return fail("provider");
    const verdict = await deps.meter.reserve(claims.sub, deps.now(), {
      dailyTransforms: cfg.freeDailyTransforms, ratePerMinute: cfg.ratePerMinute, dailyTokenBudget: cfg.dailyTokenBudget,
    });
    if (!verdict.ok) return fail(verdict.code, verdict.retryAfterSec);

    const prompt = renderPrompt(input);
    const iterator = deps.provider
      .stream({ system: prompt.system, user: prompt.user, maxOutputTokens: prompt.maxOutputTokens, signal: c.req.raw.signal })[Symbol.asyncIterator]();
    let usage = { in: 0, out: 0 };
    let finished = false;
    const safe = new SurrogateSafe();
    const finish = async (ok: boolean, code?: ApiError["code"]) => {
      if (finished) return;
      finished = true;
      await deps.meter.addTokens(claims.sub, deps.now(), usage.in + usage.out);
      deps.log({ ...logBase, ok, ...(code ? { code } : {}), ms: deps.now() - started, tokensIn: usage.in, tokensOut: usage.out });
    };

    const body = new ReadableStream<Uint8Array>({
      async pull(controller) {
        try {
          for (;;) {
            const step: IteratorResult<ProviderEvent> = await iterator.next();
            if (step.done) {
              const rest = safe.flush();
              if (rest) controller.enqueue(sse({ type: "delta", text: rest }));
              controller.enqueue(sse({ type: "done", usage }));
              controller.close();
              await finish(true);
              return;
            }
            if (step.value.type === "usage") { usage = { in: step.value.in, out: step.value.out }; continue; }
            const text = safe.push(step.value.text);
            if (text === "") continue;            // only held back half a character; wait for the rest
            controller.enqueue(sse({ type: "delta", text }));
            return;
          }
        } catch {
          // Never inspect or log the error: provider errors can echo the request text.
          controller.enqueue(sse({ type: "error", code: "provider" }));
          controller.close();
          await finish(false, "provider");
        }
      },
      async cancel() {
        await iterator.return?.();
        await finish(false);
      },
    });
    return new Response(body, { status: 200, headers: { "content-type": "text/event-stream", "cache-control": "no-store", "x-accel-buffering": "no" } });
  });


  app.post("/v1/ask", async (c) => {
    const started = deps.now();
    let claims: Claims;
    let input: ReturnType<typeof parseAsk>;
    try {
      claims = await authenticate(c.req.header("authorization"));
      input = parseAsk(await c.req.json().catch(() => null));
    } catch (e) {
      return errorResponse(e instanceof ApiError ? e.code : "bad_request");
    }
    const tier = routeMode(input.mode, input.messages);
    const base = {
      evt: "ask" as const, tier, platform: input.platform, app: safeApp(input.rawApp),
      chars: input.messages.reduce((n, m) => n + chars(m.text), 0) + (input.memory ? chars(input.memory) : 0),
    };
    if (cfg.killSwitch) { deps.log({ ...base, ok: false, code: "provider", ms: deps.now() - started }); return errorResponse("provider"); }
    const verdict = await deps.meter.reserve(claims.sub, deps.now(), {
      dailyTransforms: cfg.freeDailyTransforms, ratePerMinute: cfg.ratePerMinute, dailyTokenBudget: cfg.dailyTokenBudget,
    });
    if (!verdict.ok) { deps.log({ ...base, ok: false, code: verdict.code, ms: deps.now() - started }); return errorResponse(verdict.code, verdict.retryAfterSec); }

    const usage = { in: 0, out: 0 };
    const collect = async (retry: boolean): Promise<string> => {
      const r = renderAsk(input, tier, retry);
      let out = "";
      for await (const ev of deps.provider.stream({ system: r.system, user: r.user, maxOutputTokens: r.maxOutputTokens, tier, signal: c.req.raw.signal })) {
        if (ev.type === "delta") out += ev.text;
        else { usage.in += ev.in; usage.out += ev.out; }
      }
      return out;
    };
    let raw = "";
    let retried = false;
    let fallback = false;
    let blocks: Block[] = [];
    let invalid = 0;
    try {
      raw = await collect(false);
      let parsed = parseModelOutput(raw, { allowProposals: input.allowTools });
      if (!parsed.ok) {
        retried = true;
        raw = await collect(true);
        parsed = parseModelOutput(raw, { allowProposals: input.allowTools });
      }
      if (parsed.ok) { blocks = parsed.blocks; invalid = parsed.invalid; }
      else {
        const fb = fallbackBlocks(raw);
        if (!fb) throw new ApiError("provider");
        blocks = fb; fallback = true;
      }
    } catch {
      // Never inspect or log the error: provider errors can echo the request text.
      await deps.meter.addTokens(claims.sub, deps.now(), usage.in + usage.out);
      deps.log({ ...base, ok: false, code: "provider", ms: deps.now() - started, retried, tokensIn: usage.in, tokensOut: usage.out });
      return errorResponse("provider");
    }
    await deps.meter.addTokens(claims.sub, deps.now(), usage.in + usage.out);
    deps.log({ ...base, ok: true, ms: deps.now() - started, blocks: blocks.length, invalid, retried, fallback, tokensIn: usage.in, tokensOut: usage.out });
    const body = new ReadableStream<Uint8Array>({
      start(controller) {
        blocks.forEach((block, index) => controller.enqueue(sse({ type: "block", index, block })));
        controller.enqueue(sse({ type: "done", usage, fallback, invalid }));
        controller.close();
      },
    });
    return new Response(body, { status: 200, headers: { "content-type": "text/event-stream", "cache-control": "no-store", "x-accel-buffering": "no" } });
  });

  app.notFound(() => errorResponse("unsupported"));
  return app;
}
