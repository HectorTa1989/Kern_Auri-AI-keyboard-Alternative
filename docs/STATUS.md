# Status and handover

Written 2026-12-15, updated after the Workers AI adapter and release gate work. Read this first.

## What exists

| Area | State |
|------|-------|
| Design tokens, layouts, shift state, redline engine, approval state machine | Done. One spec in `spec/`, implemented in Kotlin, Swift and (for the reference and tokens) Node, all passing the same vectors |
| Gateway (`edge/`): session, transform (SSE), Ask with typed blocks and validated tool proposals, limits, fail-closed config, logging | 179 tests pass. A Cloudflare Workers AI adapter and SQLite Durable Object meter are written. **Not production ready**: no real attestation, the meter has not been runtime tested, live inference has not been evaluated, and the token budget is not a strict reservation |
| **Android keyboard** (`android/`) | Written, framework-only (no Compose, no AndroidX): Canvas key grid, layers, shift, long-press alternates, backspace repeat, autocorrect with undo, suggestions, clipboard strip, tone strip with variable-font morph, tool row, redline sheet, language picker, ledger, accessibility nodes, haptics. Companion app: setup, settings, ledger screen, font-morph spike |
| **Swift logic** (`ios/Packages/KernCore`) | Same logic as Android in pure Swift: controller, suggester, text capture, redline session, ledger, SSE, gateway client, tool flow |
| **iOS keyboard UI** | A UIKit button grid now uses `KernCore` layouts and typing logic, including text field type selection. The strips, redline sheet, suggestion presentation, settings and AI tools are not yet connected; device touch behavior is untested |

## How it was checked, and what that does and does not prove

| Check | Result |
|-------|--------|
| Kotlin core: 174 tests under kotlinc 2.3.10 | Pass |
| Android Gradle tests, debug and release compilation, release lint on GitHub Actions | Pass after upgrading to AGP 9.5.0; debug APK artifact produced. Device behavior remains untested |
| Gateway: 179 vitest tests, typecheck, Wrangler dry bundle | Pass; Workers runtime requests and live AI still untested |
| Swift KernCore on GitHub Actions Ubuntu 24.04 | Pass; live gateway tests still require `KERN_E2E_URL` |
| Kotlin end-to-end against the live Node gateway (`scripts/e2e.sh`) | Pass: streaming, redline apply, quota, cancel in milliseconds, Unicode, unreachable server |
| Swift live tests against the live gateway | The first run **found a real bug** (below). I fixed it and could not re-confirm the Swift live run afterwards: the sandbox cut the runs off. **Run it yourself** (commands below) |
| Mutation checks (breaking code on purpose) | Used on the gateway, redline, lifecycle and the Unicode fix; the tests caught them |

Compiling against `android.jar` proves the framework API usage is valid. It does **not** prove the keyboard behaves well on a phone: touch feel, latency, MIUI quirks, haptics and other apps' real `InputConnection` behaviour are untested. No phone has run any of this.

## Bugs the checks found in my own work

1. The letters layer had no `.` or `,` key, so a sentence could not be typed. Found by the controller tests.
2. The date parser rejected every numeric UTC offset (`+07:00`).
3. A wrong "end before start across offsets" test vector.
4. **The gateway streamed half an emoji** when a piece of text was split inside a surrogate pair, and Swift silently dropped the event. Fixed in the gateway (`edge/src/unicode.ts` holds back a first half) and both clients now raise an error on a malformed event instead of skipping it.
5. The Kotlin tool flow could have left the UI "waiting" forever on an unexpected exception. It now always ends the wait.

## Run it on your machine

```powershell
# Gateway (Node 22)
cd edge; npm ci; npm test; npm run dev:server     # dev gateway on http://0.0.0.0:8787 (fake AI, dev attestation)

# Android (JDK 17+, Android Studio; phone on the same Wi-Fi as the gateway)
cd android; .\gradlew.bat :core:testDebugUnitTest :app:assembleDebug
# install the APK, open Kern, turn the keyboard on, set the gateway address to http://<your PC's IP>:8787

# Swift logic (Swift 5.9 or newer; the CI job uses 6.0)
cd ios/Packages/KernCore; swift test
# live check against a running dev gateway. Do this one: it was not re-confirmed after the fix
$env:KERN_E2E_URL="http://127.0.0.1:8787"; swift test --filter GatewayClientLiveTests

# Whole-repo checks
node scripts/generate-tokens.mjs --check; node scripts/generate-code.mjs --check; node scripts/test-layouts.mjs
```

`scripts/e2e.sh` (the Kotlin end-to-end) needs bash, `kotlinc` and an `android.jar`; adapt the paths or skip it.

## Likely first problems

1. **Android device behavior**: Gradle CI now passes with AGP 9.5.0, but typing latency, other apps' input connections and Redmi 10 memory usage remain unmeasured.
2. `sourceSets.getByName("main").assets.srcDir("../../spec/dictionary")` in `android/ime/build.gradle.kts` is untested under AGP 9.
3. Cleartext http to your dev gateway is allowed only in debug builds (`app/src/debug/AndroidManifest.xml`).
4. The keyboard needs the gateway address set in Kern's settings before the tools do anything. Typing needs nothing.
5. **iOS**: XcodeGen and unsigned device compilation run in CI. Fastlane signing and TestFlight have not run. The extension will need an App Transport Security exception for a local http gateway (`NSAllowsLocalNetworking`); not added yet.

## What is left, by phase

| Phase | Left to do |
|-------|-----------|
| 0 | Run the spikes on your phones (S1, S2, S3, S5, S6) and fill in the spike docs. Apple one-time setup |
| 1 | **iOS UIKit keyboard UI** (key grid, strips, tone strip, tool row, sheet) on top of KernCore. Android: measure latency and memory on the Redmi 10. A licensed word list to replace the development dictionary |
| 2 | Real device attestation (Play Integrity, App Attest). Runtime-test durable metering and make its cost cap strict. iOS gateway wiring. Eval sets. Run the Workers AI adapter against a real model |
| 3 | **Dictation**: not started on either platform. Needs an ASR provider decision, a gateway endpoint, Android recording and voice-activity detection, and the iOS app-holds-the-mic flow (spike S1 first) |
| 4 | **The app**: Ask screen with typed blocks (gateway side is done), personas, memory, Library (record, transcribe, summarise), notes, export, storage. Nothing built on the client |
| 5 | Action executors (calendar, reminders, contacts) and the press-and-hold approval slip. The decision logic is done and exhaustively checked; the UI and executors are not |
| 6 | Subscriptions, paywall, onboarding, privacy audit, accessibility pass, crash reporting, store assets, beta |

## Decisions I still need from you

AI provider and models; the wedge language; bundle prefix and Android `applicationId`; the name "Kern"; the five personas (`docs/phase-4-5-progress.md`).

## Deviations from the original plan, on purpose

- **Android UI is plain Views, not Compose.** It can be compile-checked without Maven, and it removes the Kotlin/Compose version-matching risk. Spike S3 (Compose inside the keyboard) is therefore moot. Porting the app screens (not the keyboard) to Compose later is reasonable if you prefer it.
- **The dictionary is development-only.** `spec/dictionary/*` was hand-written with no recorded provenance or licence. It is not shippable.
- **Autocorrect and suggestions** use a linear scan over the word list. Fine for the development list; needs a trie and a measurement on the Redmi 10 before a real list ships.
- Ask streams whole blocks after the model finishes, not tokens.
