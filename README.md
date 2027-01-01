# Kern

A keyboard with an assistant inside it. Native Kotlin on Android, native Swift on iOS. The plan is in
`docs/kern-building-plan.md`; the standing rules for AI-assisted work are in `CLAUDE.md`; the per-phase
prompts are in `docs/prompts/`.

**Status: read `docs/STATUS.md` first.** The Android keyboard builds in CI, and the iOS extension now has a basic typing grid backed by the Swift core. The gateway has a Workers AI adapter and a durable meter, but production still lacks attestation and live validation. Dictation, the full app experience, action executors, and subscriptions remain unfinished. Both keyboards still need real-phone validation.

## What is verified and what is not

| Part | State |
|------|-------|
| Design tokens (`spec/`) and both generated files | Generated and checked in CI. The generator, schema validation and contrast checker were run |
| Pure Kotlin in `android/core` (latency recorder, suggestion harness, layouts, shift state, redline engine) | Shared vectors and action-approval tests pass in the Android Gradle CI job |
| Android Gradle project, IME, app | GitHub CI passes unit tests, debug and release compilation, and release lint. No phone result yet |
| Swift packages `KernCore` and `KernUI` | KernCore tests pass on GitHub Actions Ubuntu 24.04 |
| iOS app and keyboard extension | Basic typing grid compiles in macOS CI; signed TestFlight and device use still unverified |
| Edge gateway (`edge/`) | 179 Node tests, typecheck and Wrangler dry bundle pass. Workers AI and durable metering have not run live. Attestation and strict cost limits still block production |
| All spikes | Code and test scripts are ready. **No result has been measured.** See `docs/phase-0-verdict.md` |

## First steps

1. Download the `kern-debug-apk` artifact from a passing `android` run and install it on the Redmi 10.
   Then run spikes S3 and S5 from `docs/spikes/`.
2. Supply the final Android application ID and iOS bundle prefix before store signing and attestation setup.
3. Run the Apple setup in `docs/ios-one-time-setup.md`, then test the keyboard and spikes S6, S1 and S2 on the iPhone.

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
