// Runs the gateway on your computer so the apps can be tried against it. NOT for production: it uses the dev
// attestation bypass and a pretend AI. Start with:  npm run dev:server   (then point Kern's settings at http://<this machine>:8787)
import { serve } from "@hono/node-server";
import { createApp } from "../src/app";
import { DevBypassVerifier } from "../src/attest";
import { loadConfig } from "../src/env";
import { consoleLogger } from "../src/log";
import { InMemoryMeter } from "../src/meter";
import { DevProvider } from "../src/providers/devmock";

const env = { ENVIRONMENT: "development", ALLOW_DEV_BYPASS: "true", JWT_SECRET: "dev-secret-".repeat(4), PROVIDER: "mock", ...process.env } as Record<string, string>;
const app = createApp({ config: loadConfig(env), provider: new DevProvider(), attestation: new DevBypassVerifier(), meter: new InMemoryMeter(), log: consoleLogger, now: () => Date.now() });
const port = Number(env.PORT ?? 8787);
serve({ fetch: app.fetch, port, hostname: "0.0.0.0" }, (i) => console.log(`kern dev gateway on http://0.0.0.0:${i.port}`));
