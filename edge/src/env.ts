export interface Env {
  ENVIRONMENT?: string;
  ALLOW_DEV_BYPASS?: string;
  JWT_SECRET?: string;
  PROVIDER?: string;
  AI?: WorkersAiBinding;
  METER?: DurableObjectNamespace<import("./durable-meter").UsageMeterObject>;
  KILL_SWITCH?: string;
  FREE_DAILY_TRANSFORMS?: string;
  RATE_PER_MINUTE?: string;
  DAILY_TOKEN_BUDGET?: string;
}

export interface WorkersAiBinding {
  run(model: string, input: { messages: Array<{ role: "system" | "user"; content: string }>; max_completion_tokens: number }): Promise<unknown>;
}

export interface Config {
  environment: "development" | "test" | "production";
  allowDevBypass: boolean;
  jwtSecret: string;
  provider: "mock" | "workers-ai";
  killSwitch: boolean;
  freeDailyTransforms: number;
  ratePerMinute: number;
  dailyTokenBudget: number;
  maxInputChars: number;
  maxContextChars: number;
  sessionTtlSec: number;
}

export class ConfigError extends Error {}

function int(name: string, raw: string | undefined, fallback: number): number {
  if (raw === undefined || raw === "") return fallback;
  const n = Number(raw);
  if (!Number.isInteger(n) || n < 0) throw new ConfigError(`${name} must be a non-negative integer`);
  return n;
}

/**
 * Fails closed. An unset ENVIRONMENT means production, and production refuses to start on a mock provider,
 * with the dev attestation bypass, or without a real secret.
 */
export function loadConfig(env: Env): Config {
  const environment = (env.ENVIRONMENT ?? "production") as Config["environment"];
  if (!["development", "test", "production"].includes(environment)) throw new ConfigError("ENVIRONMENT must be development, test or production");
  const allowDevBypass = env.ALLOW_DEV_BYPASS === "true";
  if (allowDevBypass && environment === "production") throw new ConfigError("ALLOW_DEV_BYPASS must not be enabled in production");
  const jwtSecret = env.JWT_SECRET ?? "";
  if (jwtSecret.length < 32) throw new ConfigError("JWT_SECRET must be at least 32 characters");
  const provider = env.PROVIDER ?? "";
  if (provider !== "mock" && provider !== "workers-ai") throw new ConfigError("PROVIDER must be 'mock' or 'workers-ai'");
  if (provider === "mock" && environment === "production") throw new ConfigError("the mock provider must not run in production (no real provider adapter is implemented yet)");
  if (provider === "workers-ai" && !env.AI) throw new ConfigError("AI binding is required for Workers AI");
  if (environment === "production" && !env.METER) throw new ConfigError("METER binding is required in production");
  return {
    environment, allowDevBypass, jwtSecret, provider,
    killSwitch: env.KILL_SWITCH === "1" || env.KILL_SWITCH === "true",
    freeDailyTransforms: int("FREE_DAILY_TRANSFORMS", env.FREE_DAILY_TRANSFORMS, 30),
    ratePerMinute: int("RATE_PER_MINUTE", env.RATE_PER_MINUTE, 20),
    dailyTokenBudget: int("DAILY_TOKEN_BUDGET", env.DAILY_TOKEN_BUDGET, 2_000_000),
    maxInputChars: 2000,
    maxContextChars: 500,
    sessionTtlSec: 900,
  };
}
