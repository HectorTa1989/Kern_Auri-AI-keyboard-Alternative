# edge: the Kern gateway

A stateless Cloudflare Worker (Hono, TypeScript). No accounts, no stored text. Phase 2 covers `POST /v1/session`,
`POST /v1/transform` and `POST /v1/ask` (both server-sent events) and `GET /v1/entitlement` (a stub). The contract is `spec/api/openapi.yaml`;
the prompts are `spec/prompts/*.yaml`, bundled into `src/generated/prompts.ts` by `npm run generate`.

```
npm ci
npm run generate:check   # bundled prompts match spec/prompts
npm run typecheck
npm test                 # gateway tests, run under Node; they use only Web-standard APIs
npm exec -- wrangler deploy --dry-run  # bundle and config check; no deployment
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
| **A real AI provider** | Workers AI adapter and binding added for `@cf/google/gemma-4-26b-a4b-it`. Tested with a fake binding; no live inference or quality/latency evaluation yet. Transform responses arrive after the whole model completion |
| **Durable per-device metering** | SQLite Durable Object implementation added for per-device rate and daily limits plus a global token counter. Typecheck and Wrangler dry bundle pass. It has not been runtime tested on Workers; the token budget is checked before requests and charged after, so concurrent requests may cross its threshold |
| Wrangler bundle | `wrangler deploy --dry-run` passes. Runtime requests and live inference have not been tested |

Device attestation, metering runtime tests and strict cost limits still block production. The default Wrangler environment is production; use `npm exec -- wrangler dev --env development` for the mock gateway. Workers AI calls, including local calls with a remote binding, can incur charges. Never use the development bypass for a public deployment.

## Security notes

- Prompt injection: Phase 2 has no tools and no secrets in any prompt, so hostile text inside the person's own selection
  can only change the output they asked for about that text. Revisit when Ask and actions arrive.
- Provider errors are never inspected or logged, because they can echo the request.
- The `app` version string from the client is free text; it is reduced to a conservative pattern before logging.
