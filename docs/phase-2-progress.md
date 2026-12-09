# Phase 2 progress (the gateway only)

Written 2026-12-09. Phase 2 is **not** done. This is the gateway half, which could be built and tested with Node.
The client half (SSE clients, the redline sheet, the tone strip wiring, the ledger) is waiting, for the reasons below.

## Built and checked

| Piece | Checked how |
|-------|-------------|
| API contract `spec/api/openapi.yaml` (session, transform with SSE, entitlement) | Passes `openapi-spec-validator` (OpenAPI 3.0.3). CI runs it |
| Four versioned prompts (fix; rephrase with 8 styles; translate with 12 languages; continue) and a generator that bundles them | Generator validates structure and fails on drift in CI. 9 prompt tests |
| Gateway: session, transform (SSE), entitlement stub, daily quota, per-minute rate limit, global cost breaker, kill switch | 50 tests under Node, plus `tsc --noEmit` clean |
| Fail-closed configuration | 8 tests: unset environment is production; production refuses the mock provider, the dev bypass, a short secret |
| "Dev bypass cannot reach production" (prompt requirement) | Config tests, plus a worker-entry test that an unsafe config throws instead of serving |
| "No request or response text in logs" (prompt requirement) | A canary string is sent through success, validation-failure, bad-JSON and provider-error paths (including a provider error that echoes the text); no console method ever receives it. The log type has no free-text field |
| HS256 JWT on Web Crypto | 6 tests: tamper, expiry, wrong secret, `alg: none`, malformed |

**Mutation checks.** I broke five things on purpose. The tests caught four: logging the request text, enabling the dev
bypass in production, skipping the quota check, and logging provider error text. The fifth (removing the `alg` header check) survived
because it is redundant: an unsigned token already fails signature verification.

## Not built, and why

| Prompt item | Reason |
|-------------|--------|
| Real Play Integrity and App Attest verification | Needs your Google and Apple accounts and real tokens. `UnimplementedVerifier` rejects everything, so production issues no tokens. See `docs/gateway-setup.md` |
| A real provider adapter | Your decision: provider, models, cost. Only `MockProvider` exists |
| Durable Object metering | Decide with the provider; needs the Workers runtime to test. `InMemoryMeter` is per isolate and not valid for production |
| Running on Workers (`wrangler dev`) | Wrangler not available here. Only Web-standard APIs are used, but it has never run there |
| 300 eval cases (`spec/evals/*.jsonl`) and the eval runner | You said you would review the sets; writing 300 cases you then discard isn't useful. Say if you want a seed set of 20 per task |
| Prompt quality | **No prompt has been run against a real model.** They are drafts |
| SSE clients (Kotlin, Swift), tone strip wiring, redline sheet, ledger | The Android and iOS bases have never compiled |

## Versions npm resolved today

`hono 5.0.0`, `vitest 5.1.2`, `typescript 7.0.2`, `yaml 2.9.1`, all pinned exactly with a lockfile. These are newer than
what I know well. The tests pass, which checks the behaviour I used, but skim their changelogs before relying on them.

## Decisions I need from you

1. AI provider and models (with the cost trade-offs you verify), or tell me to research and propose.
2. Whether to write the 20-per-task seed eval sets now.
3. The three open Phase 0 decisions (wedge language, bundle prefix and applicationId, name).
