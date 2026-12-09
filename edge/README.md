# edge: the Kern gateway

A stateless Cloudflare Worker (Hono, TypeScript). No accounts, no stored text. Phase 2 covers `POST /v1/session`,
`POST /v1/transform` and `POST /v1/ask` (both server-sent events) and `GET /v1/entitlement` (a stub). The contract is `spec/api/openapi.yaml`;
the prompts are `spec/prompts/*.yaml`, bundled into `src/generated/prompts.ts` by `npm run generate`.

```
npm ci
npm run generate:check   # bundled prompts match spec/prompts
npm run typecheck
npm test                 # 166 tests, run under Node; they use only Web-standard APIs
```

## What is real and what is not

| Part | State |
|------|-------|
| Config that fails closed (unset environment means production; production refuses the mock provider and the dev bypass) | Implemented and tested |
| Session tokens (HS256 on Web Crypto) | Implemented and tested |
| Transform streaming, validation, rate limit, daily quota, global cost breaker, kill switch | Implemented and tested against a mock provider |
| Ask: typed answer blocks, one retry then a plain-text fallback, proposals always forced to need approval, tool arguments validated (real dates, offsets, end after start) | Implemented and tested against a mock provider. Blocks arrive after the model finishes; there is no token streaming yet |
| Logging: counters only, a type that cannot carry text, plus tests that a canary string never reaches any console method | Implemented and tested |
| **Device attestation** (Play Integrity, App Attest) | **Not implemented.** With the dev bypass off, `UnimplementedVerifier` rejects everything. See `docs/gateway-setup.md` |
| **A real AI provider** | **Not implemented.** Only `MockProvider` exists. Production refuses to start until one is added |
| **Durable per-device metering** | **Not implemented.** `InMemoryMeter` is per isolate. Production needs Durable Objects |
| Running on the Workers runtime (`wrangler dev`) | **Not run.** Wrangler was not available. `wrangler.toml` is unverified |

Because of the last three rows, this gateway cannot be deployed to production yet, on purpose.

## Security notes

- Prompt injection: Phase 2 has no tools and no secrets in any prompt, so hostile text inside the person's own selection
  can only change the output they asked for about that text. Revisit when Ask and actions arrive.
- Provider errors are never inspected or logged, because they can echo the request.
- The `app` version string from the client is free text; it is reduced to a conservative pattern before logging.
