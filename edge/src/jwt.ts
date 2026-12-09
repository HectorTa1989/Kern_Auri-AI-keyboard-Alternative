// Minimal HS256 JWT on Web Crypto. Small enough to read in full; no dependency to track.
const enc = new TextEncoder();
const b64url = (buf: ArrayBuffer | Uint8Array) => {
  const bytes = buf instanceof Uint8Array ? buf : new Uint8Array(buf);
  let s = ""; for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
};
const fromB64url = (s: string) => {
  const pad = s.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - (s.length % 4)) % 4);
  const bin = atob(pad); const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
};
const key = (secret: string, usage: "sign" | "verify") =>
  crypto.subtle.importKey("raw", enc.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, [usage]);

export interface Claims { sub: string; plat: "android" | "ios"; iat: number; exp: number }

export async function signJwt(claims: Claims, secret: string): Promise<string> {
  const head = b64url(enc.encode(JSON.stringify({ alg: "HS256", typ: "JWT" })));
  const body = b64url(enc.encode(JSON.stringify(claims)));
  const sig = await crypto.subtle.sign("HMAC", await key(secret, "sign"), enc.encode(`${head}.${body}`));
  return `${head}.${body}.${b64url(sig)}`;
}

/** Returns the claims, or null for anything wrong: format, algorithm, signature, expiry. */
export async function verifyJwt(token: string, secret: string, nowSec: number): Promise<Claims | null> {
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  const [head, body, sig] = parts as [string, string, string];
  try {
    const header = JSON.parse(new TextDecoder().decode(fromB64url(head)));
    if (header.alg !== "HS256") return null;
    const ok = await crypto.subtle.verify("HMAC", await key(secret, "verify"), fromB64url(sig), enc.encode(`${head}.${body}`));
    if (!ok) return null;
    const c = JSON.parse(new TextDecoder().decode(fromB64url(body))) as Partial<Claims>;
    if (typeof c.sub !== "string" || (c.plat !== "android" && c.plat !== "ios") || typeof c.exp !== "number" || typeof c.iat !== "number") return null;
    if (c.exp <= nowSec) return null;
    return c as Claims;
  } catch { return null; }
}
