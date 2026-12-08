# Phase 2: gateway and writing tools (weeks 7 to 9)

**Depends on:** Phase 1. **Read first:** `CLAUDE.md`, plan sections 3.3 to 3.8, 4.5, 4.7, 5.3, 8.

## Mission

Ship the first AI features: Fix, Rephrase, Translate and Continue, each returning a redline you accept or reject per change, through a stateless gateway that never keeps user text. Make the tone strip real. Add the first version of the data ledger.

## Ground rules for this phase

- The gateway must not log request or response bodies. Write a test that fails if any logger call receives user text.
- Don't choose an AI provider yourself. Build the provider interface, a mock provider for tests, and one adapter behind an environment variable. Ask me which provider and models to use, with the cost trade-offs you verified from current pricing pages, before wiring the real one. Log sources and dates.
- The model returns the **full rewritten text**. The client computes the diff. Never ask the model for a diff format.

## Tasks, in order

### 2.1 API contract

1. `spec/api/openapi.yaml` for `POST /v1/session`, `POST /v1/transform` (SSE), `GET /v1/entitlement` (stub for now). Use the request and event shapes from plan section 4.5.
2. Error codes: `quota`, `rate`, `too_long`, `unsupported`, `provider`, `attestation`. Each maps to one plain-language user message from plan section 3.8.

### 2.2 Edge Worker (`edge/`)

1. Hono on Cloudflare Workers, TypeScript, `vitest`. Verify current Wrangler and Workers docs; log them.
2. `/v1/session`: accept an attestation payload and return a short-lived JWT. Implement Play Integrity and App Attest verification following current official docs. Put verification behind a flag with a clearly marked **dev bypass that cannot be enabled in production** (a test asserts this). Tell me which Google and Apple console steps I must do by hand.
3. `/v1/transform`: validates the task, style, language and length caps; loads the versioned prompt from `spec/prompts/` (bundled at build); streams SSE `delta`, `done`, `error` events.
4. Metering in Durable Objects or KV (justify the choice in a short note): per-device daily quotas, a global daily cost circuit-breaker, a manual kill switch.
5. Prompts as YAML in `spec/prompts/`: `fix`, `rephrase` (8 styles), `translate` (12 languages), `continue`. Each prompt states: return only the rewritten text, preserve meaning and names, preserve the language unless translating, never add commentary.
6. Logging: counters only (tokens, latency, error code, task, platform, app version).

### 2.3 Redline engine (spec first)

1. `spec/vectors/redline.json`: at least 50 cases covering plain English, punctuation-only changes, repeated words, emoji, CJK, right-to-left text, combining marks and Vietnamese diacritics in both NFC and NFD, empty input, identical input, and total rewrites.
2. Implement in `android/core` and `ios/Packages/KernCore`: normalise to NFC, tokenise on Unicode word boundaries (ICU `BreakIterator` on Android, `NLTokenizer` on iOS; verify behaviour differences and note them), word-level diff (Myers or patience), merge adjacent edits into hunks, build the final string from accepted hunks.
3. Rule: if more than about half the tokens changed, mark the result `heavy`, and the UI shows before and after instead of marks.
4. Both platforms pass all vectors in CI.

### 2.4 Gateway client

SSE client on both platforms (OkHttp SSE or a small custom reader on Android; `URLSession` bytes on iOS; verify and log). Session token refresh. Timeouts, cancellation (stop streaming when the person taps away), and exponential backoff only for idempotent failures. Every call writes a ledger entry **before** the request leaves.

### 2.5 Tone strip and tools, for real

1. Tone selection (As said, Tidy, Tight, Easy, Formal) feeds the `style` of Rephrase and later dictation. Persist the selection.
2. The tool row: Fix, Rephrase, Translate, Ask (Ask stays "coming soon").
3. Text input: the selection if any, otherwise the current paragraph, capped at 2,000 characters. Send only that text.
4. Android: `InputConnection` reads. iOS: `textDocumentProxy` context and selected text. iOS context is limited; document what you can and can't read.
5. Redline sheet per plan section 3.5: struck magenta deletions, underlined magenta insertions, tap a mark to accept or reject that hunk, footer actions "Reject" and "Accept all". Commit once as a single replace. If the field text changed since the request, abort with "The text changed. Run Fix again."
6. Translate shows the result with the original beneath it, no marks. Continue shows the appended text as an insertion.
7. The registration wait state (plan 3.6) when waiting longer than 400 ms; plain fade under reduced motion.
8. Secure fields: tools are disabled with the note from plan section 3.8.
9. Errors use the copy table in plan section 3.8.

### 2.6 Ledger v1

Local store (Room, Core Data) of `LedgerEntry`: time, task, characters sent, whether context or memory was included, outcome. A simple screen under the Keyboard destination. An expandable "exact text sent" stored locally and purged after 24 hours by default (setting). Verify iOS: the keyboard writes entries into a shared container the app reads; check what Full Access allows and log it.

### 2.7 Evals

`spec/evals/fix.jsonl`, `rephrase.jsonl`, `translate.jsonl` (100 cases each to start; I will review the sets), and a script that runs a prompt version against the sets and writes scores. Don't spend money on an LLM judge run without asking me first.

## Done means

- Gateway tests pass, including the "no body in logs" test and the "dev bypass can't reach production" test.
- Redline vectors pass on both platforms.
- With a mock provider, all four tools work end to end on both keyboards. With the real provider, they work once I give you the key as a secret.
- Time-to-first-token and full-result timings are logged for me to read; no invented numbers.
- `docs/phase-2-verdict.md` with the cost per task you measured against the real provider, if I enabled it.

## Hand back to me

Provider choice and keys, Play Integrity and App Attest console setup, and reviewing the 300 eval cases.

## Report back

Use the format in `CLAUDE.md`.
