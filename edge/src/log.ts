import type { ErrorCode } from "./errors";

export type Platform = "android" | "ios";
export type Task = "fix" | "rephrase" | "translate" | "continue";

/**
 * The only shape that can be logged. Every field is a number, a boolean or a value from a closed set, so request
 * and response text cannot reach a log through this type. `app` is sanitised before it gets here.
 */
export type LogEvent =
  | { evt: "session"; platform: Platform; ok: boolean; code?: ErrorCode }
  | { evt: "ask"; tier: "fast" | "think"; platform: Platform; app: string; ok: boolean; code?: ErrorCode; ms: number; chars: number; blocks?: number; invalid?: number; retried?: boolean; fallback?: boolean; tokensIn?: number; tokensOut?: number }
  | { evt: "transform"; task: Task; platform: Platform; app: string; ok: boolean; code?: ErrorCode; ms: number; chars: number; tokensIn?: number; tokensOut?: number };

export type Logger = (e: LogEvent) => void;

export const consoleLogger: Logger = (e) => console.log(JSON.stringify(e));

/** Client-supplied version strings are free text. Keep only a conservative shape. */
export function safeApp(v: unknown): string {
  return typeof v === "string" && /^[0-9A-Za-z._-]{1,32}$/.test(v) ? v : "unknown";
}
