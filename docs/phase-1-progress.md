# Phase 1 progress (partial)

Written 2026-12-08. Phase 1 is **not** done. This records the part that could be built and checked without a
phone, an Android SDK, a Swift toolchain or a Mac, and what is deliberately waiting.

## Built and checked

| Piece | What exists | Checked how |
|-------|-------------|-------------|
| Layout data (prompt 1.1) | `spec/layouts/`: English QWERTY with letters, numbers and symbols layers; number, decimal and phone pads; `keyboard-types.json` mapping every iOS `UIKeyboardType` and the main Android input types to a layer | Node validator (12 vectors that must fail or pass, plus every real layout). Kotlin tests on the generated data: row widths, backspace/space/return/globe present, layer targets exist, no duplicate characters, number/decimal/phone map to pad layouts. 7 tests pass |
| Number, decimal and phone layouts (prompt 1.6b) | The three pad layouts and the mapping. The shipped keyboards don't use them yet | Same as above |
| Shift state machine (prompt 1.1) | `spec/redline/shift-state.md`, 22 shared vectors, Kotlin `ShiftState`, Swift `ShiftState` | Kotlin passes all 22. A mutation test (double-tap window 300 to 299 ms) is caught |
| Generated code | `scripts/generate-code.mjs` writes `Layouts.kt`, `Layouts.swift` and the Kotlin test-vector data; `--check` fails on drift | Run, and `--check` passes. CI runs it |
| **Redline engine** (this is Phase 2 prompt 2.3, pulled forward because it needs no device) | `spec/redline/README.md` (the contract), Node reference implementation, Kotlin and Swift implementations, 23 tokenizer and 32 diff vectors | Kotlin agrees with the independent Node reference on every vector. Accept-all and reject-all invariants hold on every case and on 500 random edit sequences. A mutation test (diff tie-break flipped) is caught |

All 26 Kotlin tests pass under kotlinc 2.3.10 on JDK 21 (the 12 from Phase 0 plus 14 new, counted by class: 7
layouts, 1 shift, 6 redline).

## Found while building

- **The "heavy" rule was wrong.** Reviewing the first vectors showed one-word edits (`hello` to `Hello`, `e mail` to `e-mail`)
  counted as rewrites, because on very short text any change is over half the tokens. The rule now needs at least
  four non-space tokens on one side. This is in `spec/redline/README.md` section 5.
- A KDoc comment containing `/*` is a nested comment start in Kotlin. Avoid writing glob patterns like `spec/layouts/*.json` in comments.

## Not started, and why

| Prompt item | Waiting for |
|-------------|-------------|
| 1.2 Android key grid, themes, haptics, secure fields | The first green Android CI run. More unverified Android code on top of an uncompiled base isn't a good idea. S3 and S5 results also decide panel technology |
| 1.3 Suggestions and autocorrect | A licensed word list (S7). The engine and harness exist; the data doesn't |
| 1.4 Clipboard strip | Same as 1.2 |
| 1.5 Tone strip UI | S5 verdict |
| 1.6 iOS key grid | S6 (CI to TestFlight) and S2 (memory) |
| 1.7 TestFlight submission | You, and S6 |
| Wedge language layouts | Your answer. English only until then |

## Risks specific to this work

1. **Android's `BreakIterator` is ICU-backed and may segment differently from the JDK's.** The unit tests run on the
   JDK. Add an instrumented test on the Redmi 10 that runs the tokenizer vectors on the real runtime.
2. **Swift and Kotlin use different Unicode versions** for character categories and grapheme rules. The vectors avoid
   exotic scripts, but a mismatch could appear in `swift test` on Linux. The first CI run will say.
3. `Layouts.swift` is a large literal. It is split into one static per layout to keep Swift's type checker happy,
   but it has never been compiled.
4. Pad layouts have no return key (the host field decides). Email and URL fields use the letters layer for now;
   dedicated layers with `@` and `.com` keys are a Phase 1.x item.

## What I need from you

1. Push, and tell me what the first `android`, `spec-check` and `ios` runs report. Fix-forward from there.
2. Spike results (S3, S5 on the Redmi 10; S6, S1, S2 on the iPhone).
3. The three decisions in `phase-0-verdict.md`: wedge language, bundle prefix and applicationId, the name.
