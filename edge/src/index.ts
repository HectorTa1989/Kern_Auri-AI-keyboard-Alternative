import { createApp } from "./app";
import { DevBypassVerifier, UnimplementedVerifier } from "./attest";
import { loadConfig, type Env } from "./env";
import { consoleLogger } from "./log";
import { InMemoryMeter } from "./meter";
import { MockProvider } from "./providers/mock";
import { WorkersAiProvider } from "./providers/workers-ai";
import { DurableMeter, UsageMeterObject } from "./durable-meter";

export { UsageMeterObject };

const meter = new InMemoryMeter(); // per isolate; see the note in meter.ts before any real deployment
let app: ReturnType<typeof createApp> | undefined;

export default {
  fetch(req: Request, env: Env): Response | Promise<Response> {
    // Throws ConfigError on an unsafe configuration, so a bad deploy fails every request instead of running open.
    app ??= createApp({
      config: loadConfig(env),
      provider: loadConfig(env).provider === "workers-ai" ? new WorkersAiProvider(env.AI!) : new MockProvider(),
      attestation: loadConfig(env).allowDevBypass ? new DevBypassVerifier() : new UnimplementedVerifier(),
      meter: loadConfig(env).environment === "production" ? new DurableMeter(env.METER!) : meter,
      log: consoleLogger,
      now: () => Date.now(),
    });
    return app.fetch(req);
  },
};
