import { describe, expect, it } from "vitest";
import { ConfigError } from "../src/env";
import worker from "../src/index";

describe("worker entry", () => {
  it("throws on an unsafe configuration instead of running open", () => {
    const req = new Request("https://x.invalid/v1/session", { method: "POST" });
    expect(() => worker.fetch(req, { ENVIRONMENT: "production", ALLOW_DEV_BYPASS: "true", JWT_SECRET: "k".repeat(40), PROVIDER: "mock" })).toThrow(ConfigError);
    expect(() => worker.fetch(req, {})).toThrow(ConfigError);
  });
  it("serves a session in development", async () => {
    const res = await worker.fetch(
      new Request("https://x.invalid/v1/session", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ platform: "ios", attestation: {} }) }),
      { ENVIRONMENT: "development", ALLOW_DEV_BYPASS: "true", JWT_SECRET: "k".repeat(40), PROVIDER: "mock" },
    );
    expect(res.status).toBe(200);
  });
});
