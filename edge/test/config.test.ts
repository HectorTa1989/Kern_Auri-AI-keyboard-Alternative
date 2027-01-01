import { describe, expect, it } from "vitest";
import { ConfigError, loadConfig, type Env } from "../src/env";

const good = { ENVIRONMENT: "test", JWT_SECRET: "k".repeat(32), PROVIDER: "mock" };

describe("loadConfig fails closed", () => {
  it("treats an unset ENVIRONMENT as production, which refuses the mock provider", () => {
    expect(() => loadConfig({ JWT_SECRET: "k".repeat(32), PROVIDER: "mock" })).toThrow(ConfigError);
  });
  it("refuses the dev attestation bypass in production", () => {
    expect(() => loadConfig({ ...good, ENVIRONMENT: "production", ALLOW_DEV_BYPASS: "true" })).toThrow(/ALLOW_DEV_BYPASS/);
  });
  it("refuses the mock provider in production", () => {
    expect(() => loadConfig({ ...good, ENVIRONMENT: "production" })).toThrow(/mock provider/);
  });
  it("refuses a short or missing secret", () => {
    expect(() => loadConfig({ ...good, JWT_SECRET: "short" })).toThrow(/JWT_SECRET/);
    expect(() => loadConfig({ ENVIRONMENT: "test", PROVIDER: "mock" })).toThrow(/JWT_SECRET/);
  });
  it("refuses an unset or unknown provider", () => {
    expect(() => loadConfig({ ENVIRONMENT: "test", JWT_SECRET: "k".repeat(32) })).toThrow(/PROVIDER/);
    expect(() => loadConfig({ ...good, PROVIDER: "acme" })).toThrow(/PROVIDER/);
  });
  it("requires an AI binding for Workers AI", () => {
    expect(() => loadConfig({ ...good, PROVIDER: "workers-ai", ENVIRONMENT: "production" })).toThrow(/AI binding/);
    expect(() => loadConfig({ ...good, PROVIDER: "workers-ai", ENVIRONMENT: "production", AI: { run: async () => ({}) } })).toThrow(/METER binding/);
    const c = loadConfig({ ...good, PROVIDER: "workers-ai", ENVIRONMENT: "production", AI: { run: async () => ({}) },
      METER: {} as NonNullable<Env["METER"]> });
    expect(c.provider).toBe("workers-ai");
  });
  it("refuses an unknown ENVIRONMENT", () => {
    expect(() => loadConfig({ ...good, ENVIRONMENT: "staging" })).toThrow(/ENVIRONMENT/);
  });
  it("accepts development and test, and applies defaults", () => {
    const c = loadConfig({ ...good, ALLOW_DEV_BYPASS: "true" });
    expect(c.allowDevBypass).toBe(true);
    expect(c.freeDailyTransforms).toBe(30);
    expect(c.maxInputChars).toBe(2000);
    expect(loadConfig({ ...good, ENVIRONMENT: "development" }).environment).toBe("development");
  });
  it("rejects malformed numbers", () => {
    expect(() => loadConfig({ ...good, RATE_PER_MINUTE: "lots" })).toThrow(/RATE_PER_MINUTE/);
    expect(() => loadConfig({ ...good, FREE_DAILY_TRANSFORMS: "-1" })).toThrow(/FREE_DAILY_TRANSFORMS/);
  });
});
