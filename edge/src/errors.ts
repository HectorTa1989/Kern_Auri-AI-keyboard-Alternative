export type ErrorCode = "quota" | "rate" | "too_long" | "unsupported" | "provider" | "attestation" | "bad_request" | "auth";

export const STATUS: Record<ErrorCode, number> = {
  quota: 429, rate: 429, too_long: 400, unsupported: 400, provider: 503, attestation: 401, bad_request: 400, auth: 401,
};

/** One plain-language message per code. These never include request content. */
export const MESSAGES: Record<ErrorCode, string> = {
  quota: "You've used today's free allowance. It resets at midnight.",
  rate: "Too many requests. Try again in a moment.",
  too_long: "That text is too long. Select a shorter part.",
  unsupported: "That isn't supported yet.",
  provider: "Something went wrong on our side. Try again.",
  attestation: "Couldn't verify this device. Update Kern and try again.",
  bad_request: "Something went wrong. Update Kern and try again.",
  auth: "Please try again.",
};

export class ApiError extends Error {
  constructor(readonly code: ErrorCode, readonly retryAfterSec?: number) {
    super(code);
  }
}

export function errorResponse(code: ErrorCode, retryAfterSec?: number): Response {
  const headers: Record<string, string> = { "content-type": "application/json", "cache-control": "no-store" };
  if (retryAfterSec) headers["retry-after"] = String(retryAfterSec);
  return new Response(
    JSON.stringify({ error: { code, message: MESSAGES[code], ...(retryAfterSec ? { retryAfterSec } : {}) } }),
    { status: STATUS[code], headers },
  );
}
