import { describe, expect, it } from "vitest";
import { signJwt, verifyJwt, type Claims } from "../src/jwt";

const secret = "j".repeat(40);
const claims: Claims = { sub: "dev-1", plat: "ios", iat: 1000, exp: 2000 };

describe("jwt", () => {
  it("round trips", async () => {
    expect(await verifyJwt(await signJwt(claims, secret), secret, 1500)).toEqual(claims);
  });
  it("rejects an expired token", async () => {
    expect(await verifyJwt(await signJwt(claims, secret), secret, 2000)).toBeNull();
  });
  it("rejects the wrong secret", async () => {
    expect(await verifyJwt(await signJwt(claims, secret), "x".repeat(40), 1500)).toBeNull();
  });
  it("rejects a tampered payload", async () => {
    const [h, , s] = (await signJwt(claims, secret)).split(".") as [string, string, string];
    const forged = btoa(JSON.stringify({ ...claims, sub: "dev-2" })).replace(/=+$/, "");
    expect(await verifyJwt(`${h}.${forged}.${s}`, secret, 1500)).toBeNull();
  });
  it("rejects alg none", async () => {
    const h = btoa(JSON.stringify({ alg: "none", typ: "JWT" })).replace(/=+$/, "");
    const b = btoa(JSON.stringify(claims)).replace(/=+$/, "");
    expect(await verifyJwt(`${h}.${b}.`, secret, 1500)).toBeNull();
  });
  it("rejects malformed input", async () => {
    for (const t of ["", "a.b", "a.b.c.d", "x.y.z"]) expect(await verifyJwt(t, secret, 1500)).toBeNull();
  });
});
