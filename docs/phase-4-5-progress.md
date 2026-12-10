# Ask and tool schemas: the device-free half of Phases 4 and 5

Written 2026-12-09. Phases 4 and 5 are **not** done. This is the gateway side, which Node can check. No Kotlin or Swift
client for any of it exists yet, and no screen.

## Built and checked

| Piece | Checked how |
|-------|-------------|
| Answer blocks: `spec/blocks/schema.json`, and a normaliser that turns a model's JSON into clean blocks, drops or reduces anything invalid, caps blocks (20) and proposals (3) | 33 vectors (`spec/vectors/blocks.json`). Python `jsonschema` independently confirms every expected output matches the schema and that the schema rejects six kinds of broken block |
| Tool schemas for `calendar.create`, `reminder.create`, `contact.lookup`, and a validator that adds what a schema cannot say: real calendar dates (leap years), UTC offsets from -12:00 to +14:00, end after start compared as instants | 45 vectors (`spec/vectors/tools.json`). Python `jsonschema` independently confirms the structural verdict on all 44 that have a schema |
| `POST /v1/ask`: request validation, routing (`auto`, `fast`, `think`), memory and time context in the prompt, one retry on an invalid reply, fallback to plain text, kill switch, shared daily quota | 40 tests against a mock provider |
| **Approval is forced by the server.** Every proposal gets `needsApproval: true` and a server-assigned id whatever the model says. Proposals are dropped entirely when the client did not enable tools | Tests, and a mutation check (below) |
| Placeholders in the prompt are filled in a single pass, so text in the person's memory like `$&` or `{{tools}}` cannot corrupt or inject into it | A test, and a mutation check |
| Logs for Ask carry counters only | Canary tests: conversation, memory, model output and provider errors never reach any console method |

| **Client-side approval rule: the proposal lifecycle** (`spec/actions/lifecycle.md`): one small state machine per proposal; the executor may run only when it returns the `execute` effect | 30 shared scenarios. **Every sequence of up to five events from six starting contexts (about 4.5 million) is checked** against five invariants, plus 200,000 random 40-event sequences. Kotlin runs all of it; the Swift mirror has the same scenarios and checks every sequence up to four events |

All 166 edge tests pass under Node and the TypeScript check is clean. The 30 Kotlin tests in `android/core` pass (the 26 earlier ones plus 4 for the lifecycle).

**Lifecycle mutation checks.** I broke the machine seven ways: executing with a denied permission, re-running after a crash,
letting `retry` re-run a failed action, letting a rejection overwrite a finished action, letting resuming the app approve a waiting
proposal, executing when the source switch is off, and no longer blocking a pending proposal when the source is turned off.
Five were caught by the exhaustive invariants, one by a scenario (the state differed, but no action could run either way), and one
survived because it is an equivalent mutant: turning a source off while waiting for permission already blocks the proposal, so the
extra source check on permission-granted is unreachable defence in depth.

**Mutation checks.** I broke eight things on purpose: trusting the model's approval flag, allowing proposals when tools are
off, skipping argument validation, ignoring offsets when comparing end and start, expanding placeholders with the unsafe
string replacement, logging the conversation, and two earlier ones. All were caught. Two of my first attempts at a mutation
survived, but only because the mutations were badly built (one could not change behaviour, one did not recreate the bug); the
faithful versions were caught.

## Bugs the tests found in my own work

1. **Every numeric UTC offset was rejected.** A leftover line in the date parser returned null for `+07:00`; only `Z` worked.
   The tool vectors caught it before anything depended on it.
2. **A wrong vector.** I had written "end before start across offsets" with an end that was in fact an hour later. The
   TypeScript validator disagreed, I checked the arithmetic, and the vector was wrong. The corrected version tests the
   interesting case (the text sorts one way, the instants the other), and its valid mirror image was added.

## Not built

| Item | Why |
|------|-----|
| Token streaming for Ask | Blocks are sent after the model finishes. Streaming partial blocks is a later change; the contract (`block` events then `done`) already allows it |
| Five personas | The Phase 4 prompt says propose and wait. Candidates below |
| Kotlin and Swift block parsers and renderers, the Ask screen, memory, Library, notes | The Android and iOS bases have never compiled |
| Executors and the press-and-hold approval slip (Phase 5) | The decision logic is done and verified (above). The slip UI, the haptics, the accessible alternative and the calendar, reminder and contact executors need the Android and iOS bases to compile first |
| Ask quota of its own | Ask counts against the same daily allowance as transform. Decide when pricing is decided |
| Real model behaviour | **No prompt has run against a real model.** Whether a model reliably returns this JSON is unknown. The retry and fallback exist because it won't always |

## Decision: compare blocks changed shape

The plan's example had `columns: ["Plan A","Plan B"]` with rows like `["Price","..."]`, which doesn't line up. The contract now
says every row has exactly as many cells as there are columns, and the first column holds row labels (its header may be
empty). The model prompt says so.

## Persona candidates (pick five, rename freely)

| Name | One line |
|------|----------|
| Editor | Tightens and corrects. Offers a better version, not a lecture |
| Explainer | Explains something simply, with one example |
| Coach | Asks one useful question and gives one concrete next step |
| Translator | Answers in the language you ask for, notes nuance briefly |
| Plain | Short, neutral, no flourish. The default feel |

## Decisions I need from you

1. The five personas (or edit the table).
2. Whether Ask should have its own daily limit.
3. The earlier open ones: AI provider and models; wedge language; bundle prefix and `applicationId`; the name.
