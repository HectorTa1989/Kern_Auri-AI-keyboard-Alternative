# Kern

A keyboard with an assistant inside it. Native Kotlin on Android, native Swift on iOS. The plan is in
`docs/kern-building-plan.md`; the standing rules for AI-assisted work are in `CLAUDE.md`; the per-phase
prompts are in `docs/prompts/`.

**Status: Phase 0 (spikes and scaffolding), plus the device-free parts of Phase 1, the redline engine and the gateway half of Phase 2. See `docs/phase-1-progress.md`, `docs/phase-2-progress.md` and `docs/phase-4-5-progress.md`.** Nothing here is a product yet. The Android keyboard types
"a" and backspace. The iOS keyboard types "a", space and backspace and tests the microphone handoff.
Both exist to measure things on real phones.

## What is verified and what is not

| Part | State |
|------|-------|
| Design tokens (`spec/`) and both generated files | Generated and checked in CI. The generator, schema validation and contrast checker were run |
| Pure Kotlin in `android/core` (latency recorder, suggestion harness, layouts, shift state, redline engine) | Compiled with kotlinc 2.3.10 and 30 tests pass, including shared vectors cross-checked against a Node reference and an exhaustive check of the action-approval state machine. Gradle was not run |
| Android Gradle project, IME, app, S3 and S5 screens | **Written, never compiled.** No Android SDK in the authoring environment. The `android` workflow is the first real build |
| Swift packages `KernCore` and `KernUI` | **Written, never compiled.** No Swift toolchain in the authoring environment. The `ios` workflow's Linux job is the first real test run |
| iOS app, keyboard extension, XcodeGen spec, fastlane | **Written, never compiled.** No Mac. First run is spike S6 |
| Edge gateway (`edge/`): session, transform and Ask (typed blocks, validated tool proposals), limits, fail-closed config | 166 tests pass under Node 22 and the typecheck is clean. Never run on the Workers runtime. **No real attestation and no real AI provider exist yet**, so it cannot be deployed. See `edge/README.md` |
| All spikes | Code and test scripts are ready. **No result has been measured.** See `docs/phase-0-verdict.md` |

## First steps

1. Push the repo to GitHub. The `spec-check` and `android` workflows run on their own. Fix whatever the
   first Android run reports (see "Likely first failures" in `docs/phase-0-verdict.md`).
2. Download the `kern-debug-apk` artifact from the `android` run and install it on the Redmi 10.
   Then run spikes S3 and S5 from `docs/spikes/`.
3. Do the one-time Apple setup in `docs/ios-one-time-setup.md`, then run spikes S6, S1 and S2.

## Commands (Windows PowerShell)

```powershell
# regenerate design tokens after editing spec/tokens/tokens.json (needs Node 22)
node scripts/generate-tokens.mjs
node scripts/generate-tokens.mjs --check
node scripts/check-contrast.mjs
node scripts/generate-code.mjs          # Layouts.kt, Layouts.swift, Kotlin test vectors (add --check in CI)
node scripts/test-layouts.mjs
node scripts/gen-redline-vectors.mjs    # re-freezes the redline vectors from the Node reference

# Android, from the android folder (needs JDK 17 or newer and the Android SDK; Android Studio brings both)
.\gradlew.bat :core:testDebugUnitTest :app:assembleDebug

# install over Wi-Fi debugging (pair once, then connect)
adb pair <ip>:<pairing-port>
adb connect <ip>:<port>
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

## Placeholders you must replace before publishing

- Android `applicationId` (`com.kern.app`, in `android/app/build.gradle.kts`). It is permanent once published.
- iOS bundle prefix (`com.kern.placeholder`, in `ios/Config/Kern.xcconfig` or the `KERN_BUNDLE_PREFIX` repository variable).
- The name "Kern" itself. Search the stores and trademark registers first.

## Licences

Proprietary. Third-party components and fonts are listed in `THIRD_PARTY_LICENSES.md`.
