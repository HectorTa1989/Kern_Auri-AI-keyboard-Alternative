import type { Platform } from "./log";

export type AttestResult = { ok: true; deviceId: string } | { ok: false };
export interface AttestationVerifier { verify(platform: Platform, payload: unknown): Promise<AttestResult> }

const hex = (b: ArrayBuffer) => [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");

/** Accepts any payload. Exists for development and tests. loadConfig refuses to enable it in production. */
export class DevBypassVerifier implements AttestationVerifier {
  async verify(_platform: Platform, payload: unknown): Promise<AttestResult> {
    const hint = typeof payload === "object" && payload !== null && "deviceHint" in payload ? String((payload as { deviceHint: unknown }).deviceHint) : "anonymous";
    const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(hint));
    return { ok: true, deviceId: "dev-" + hex(digest).slice(0, 16) };
  }
}

/**
 * Real verification (Play Integrity on Android, App Attest on iOS) is NOT implemented. It needs Google and Apple
 * account setup and real tokens to test against, none of which exist yet. Until it does, this rejects everything,
 * so a production gateway issues no tokens rather than trusting unverified devices.
 */
export class UnimplementedVerifier implements AttestationVerifier {
  async verify(): Promise<AttestResult> { return { ok: false }; }
}
