import { PROMPTS } from "./generated/prompts";
import { ApiError } from "./errors";
import type { Platform } from "./log";
import { TOOL_DOCS, TOOL_NAMES, parseDateTime } from "./tools";

export type Mode = "auto" | "fast" | "think";
export interface Msg { role: "user" | "assistant"; text: string }
export interface AskContext { tz: string; now: string; locale: string }
export interface AskInput {
  mode: Mode; messages: Msg[]; memory?: string; allowTools: boolean; context?: AskContext; platform: Platform; app: string;
}

const chars = (s: string) => [...s].length;
const obj = (v: unknown): Record<string, unknown> | null => (typeof v === "object" && v !== null && !Array.isArray(v) ? (v as Record<string, unknown>) : null);
export const ASK_LIMITS = { messages: 20, messageChars: 4000, totalChars: 12000, memoryChars: 2000 } as const;

export function parseAsk(raw: unknown): Omit<AskInput, "app"> & { rawApp: unknown } {
  const b = obj(raw);
  if (!b) throw new ApiError("bad_request");
  const client = obj(b.client);
  if (!client || (client.platform !== "android" && client.platform !== "ios") || typeof client.app !== "string" || typeof client.locale !== "string") throw new ApiError("bad_request");
  const mode = b.mode === undefined ? "auto" : b.mode;
  if (mode !== "auto" && mode !== "fast" && mode !== "think") throw new ApiError("bad_request");
  if (b.persona !== undefined && b.persona !== "default") throw new ApiError("unsupported");
  if (!Array.isArray(b.messages) || b.messages.length === 0) throw new ApiError("bad_request");
  if (b.messages.length > ASK_LIMITS.messages) throw new ApiError("too_long");
  const messages: Msg[] = [];
  let total = 0;
  for (const m of b.messages) {
    const o = obj(m);
    if (!o || (o.role !== "user" && o.role !== "assistant") || typeof o.text !== "string" || o.text.trim() === "") throw new ApiError("bad_request");
    const n = chars(o.text);
    if (n > ASK_LIMITS.messageChars) throw new ApiError("too_long");
    total += n;
    messages.push({ role: o.role, text: o.text });
  }
  if (total > ASK_LIMITS.totalChars) throw new ApiError("too_long");
  if (messages[messages.length - 1]?.role !== "user") throw new ApiError("bad_request");
  let memory: string | undefined;
  if (b.memory !== undefined) {
    if (typeof b.memory !== "string") throw new ApiError("bad_request");
    if (chars(b.memory) > ASK_LIMITS.memoryChars) throw new ApiError("too_long");
    if (b.memory.trim() !== "") memory = b.memory;
  }
  const allowTools = b.allowTools === undefined ? false : b.allowTools;
  if (typeof allowTools !== "boolean") throw new ApiError("bad_request");
  let context: AskContext | undefined;
  if (b.context !== undefined) {
    const c = obj(b.context);
    if (!c || typeof c.tz !== "string" || c.tz.length < 1 || c.tz.length > 64 || typeof c.locale !== "string" || c.locale.length < 1 || c.locale.length > 35
      || typeof c.now !== "string" || parseDateTime(c.now) === null) throw new ApiError("bad_request");
    context = { tz: c.tz, now: c.now, locale: c.locale };
  }
  if (allowTools && !context) throw new ApiError("bad_request"); // proposals need the time zone and the current time
  return { mode, messages, ...(memory ? { memory } : {}), allowTools, ...(context ? { context } : {}), platform: client.platform, rawApp: client.app };
}

/** Plain, documented routing for mode "auto". Longer or analytical questions get the bigger tier. */
export function routeMode(mode: Mode, messages: Msg[]): "fast" | "think" {
  if (mode !== "auto") return mode;
  const last = [...messages].reverse().find((m) => m.role === "user")?.text ?? "";
  if (chars(last) > 400 || messages.length > 6) return "think";
  return /\b(why|explain|compare|plan|analy[sz]e|step by step|pros and cons|draft|essay)\b/i.test(last) ? "think" : "fast";
}

export interface RenderedAsk { system: string; user: string; maxOutputTokens: number; promptVersion: number }

export function renderAsk(i: Pick<AskInput, "messages" | "memory" | "allowTools" | "context">, tier: "fast" | "think", retry = false): RenderedAsk {
  const p = PROMPTS.ask;
  const tools = i.allowTools ? p.tools_intro.trimEnd() + "\n" + TOOL_NAMES.map((n) => `  - ${n}: ${TOOL_DOCS[n]}`).join("\n") : "";
  const context = i.context ? `The person's time zone is ${i.context.tz}, their local date and time is ${i.context.now}, and their locale is ${i.context.locale}.` : "";
  const memory = i.memory ? `Facts the person asked you to remember (use only when relevant; never mention them unprompted):\n${i.memory}` : "";
  const values: Record<string, string> = { persona: p.personas.default, tools, context, memory };
  // One pass, so text inside the memory or context can never be mistaken for a placeholder.
  const system = p.system.replace(/\{\{(persona|tools|context|memory)\}\}/g, (_m, k: string) => values[k] ?? "").replace(/\n{3,}/g, "\n\n").trimEnd();
  const transcript = i.messages.map((m) => `${m.role === "user" ? "User" : "Assistant"}: ${m.text}`).join("\n");
  const note = retry ? "\n\nYour previous reply was not valid. Reply again with only the JSON object described above." : "";
  return { system, user: `<conversation>\n${transcript}\n</conversation>${note}`, maxOutputTokens: tier === "think" ? 2048 : 1024, promptVersion: p.version };
}
