# Phase 0 verdict

Written 2026-12-07 at the end of the scaffolding. **No spike has a measured result.** Every device test needs
you and your phones. This page says what was built, what was checked, and what changed from the plan.

## Spike status

| Spike | Built | Needs | Verdict |
|-------|-------|-------|---------|
| S1 iOS mic handoff | App and keyboard code, IPC with 15 shared vectors, logs | TestFlight build, your iPhone | Awaiting device result |
| S2 iOS memory | Footprint and available-memory logging | Same build | Awaiting device result |
| S3 Compose in the IME | IME, Compose panel, latency probe | Android build, your Redmi 10 | Awaiting device result |
| S4 ML Kit GenAI in an IME | Nothing | A borrowed supported phone | Deferred |
| S5 font morph | Spike screen with both modes, font bundled | Android build, your Redmi 10 | Awaiting device result |
| S6 iOS CI to TestFlight | Workflow, fastlane, XcodeGen, setup guide | Your Apple setup | Awaiting your Apple setup |
| S7 suggestion approaches | Approach A harness, 7 tests passing, 104 sentences | A licensed word list, then a run | Partial. No evaluation |
| S8 App Review pre-flight | Reviewer notes, screen-recording script | You read 4.4.1, then submit | Draft |

## What was actually checked

- Design tokens: schema, generator, drift check and contrast checker all run; bad input fails them. Both generated files exist.
- Pure Kotlin (`android/core`): compiles with kotlinc 2.3.10; 12 of 12 tests pass.
- All JSON parses; YAML (workflows, `project.yml`) parses; Android XML is well-formed.
- Versions of AGP, Gradle, Compose, fonts: checked against official sources (see the verification log).

## What was not checked

Everything that needs the Android SDK, a Swift toolchain, Xcode or a phone. That is every Android and Swift file
except the pure Kotlin listed above. **Expect compile errors on the first CI run.** The first two CI runs are
part of the work, not a surprise.

## Likely first failures (Android)

1. Kotlin / Compose compiler version mismatch (comment in `libs.versions.toml`).
2. `FontVariation` opt-in requirement in `FontMorphSpike.kt`.
3. The ViewTree owner extension imports in `KernIme.kt`.
4. SDK platform 37 not installed on the runner.
5. A `gradle.properties` flag AGP 9.4 no longer accepts.

## Deviations from the Phase 0 prompt

| Prompt said | What I did | Why |
|-------------|-----------|-----|
| Long-press the globe key to open the iOS debug overlay | A separate "debug" key | A long-press on the globe is the system keyboard menu. Using it would break switching keyboards |
| Tokens in `KernUI/.../Tokens.swift` | Tokens in a separate `KernDesignTokens` target; `KernUI` holds SwiftUI helpers | So the memory-capped keyboard extension never links SwiftUI |
| `core` is "pure Kotlin where possible" | `core` is an Android library holding `AppContainer`; the logic files in it have no Android imports | The IME and app share one container without a circular dependency |
| Swift 6 | Swift 5 language mode | I could not compile. Swift 6 strict concurrency would add failures I can't see. Move to 6 once CI is green |
| 200-sentence test set | 104 | Add your own messages. Hold some out |
| Write up approaches B and C | Not done | I could not verify licences from primary sources |
| Compose BOM latest | 2026.09.00, not 2026.11.01 | The newer BOM needs compileSdk 37.1 |
| iOS `S5` | Android only | The spike as written targets the Redmi 10 |

## One thing the work turned up that changes the plan

Guideline 4.4.1, as quoted by developers, requires keyboards to provide **number and decimal keyboard types**.
The plan did not list them. The Phase 1 prompt must add them (`keyboardType` handling for `.numberPad`,
`.decimalPad`, `.phonePad` and similar), or a public build will be rejected. The Phase 0 keyboard has none, which is fine
for TestFlight testing but not for release. Read 4.4.1 on Apple's site to confirm the current text.

## Decisions I need from you before Phase 1

1. Wedge language (English only until you decide).
2. Bundle prefix and Android `applicationId`.
3. Whether to keep the name "Kern".

## Next

Push the repo. Fix the first CI failures. Run S3, S5 on the Redmi 10. Do the Apple setup and run S6, S1, S2.
Paste the numbers into the spike files. Then Phase 1.
