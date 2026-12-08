# Phase 0: spikes and scaffolding (weeks 1 to 2)

**Depends on:** nothing. **Read first:** `CLAUDE.md`, plan sections 3.3, 4.1, 4.2, 4.4, 7.1 and 11.

## Mission

Stand up the monorepo, the generators and CI for both platforms, then run the eight spikes so that every risky assumption in the plan has a written verdict before feature work starts. A spike ends in numbers and a decision, not in a demo.

## Ground rules for this phase

- You can't run my phones. For every spike that needs a device, produce the code, the instrumentation and a results template in `docs/spikes/`, mark it "awaiting device result", and stop for me. Never write a pass you didn't observe.
- If a one-time manual step is needed in the Apple Developer portal, App Store Connect or Google Play Console, list exactly what I must click or create, and wait. Don't try to automate account setup.

## Tasks, in order

### 0.1 Scaffold

1. Create the layout in `CLAUDE.md`. Copy the plan to `docs/kern-building-plan.md`. Add `.editorconfig`, `.gitignore` (Android, Xcode, Node, generated files) and a proprietary `LICENSE` placeholder.
2. Write a short honest `README.md`: what exists, what doesn't, how to build each part.
3. Create `docs/verification-log.md` with the header row, ready for entries.

### 0.2 Tokens pipeline

1. Create `spec/tokens/tokens.json` from plan section 3.3 exactly. Add a JSON Schema for it.
2. Write a small generator script (Node or Python, no heavy dependencies). Output `android/core/src/main/kotlin/.../Tokens.kt` and `ios/Packages/KernUI/Sources/KernUI/Tokens.swift`. Both must be marked "generated, do not edit".
3. Colours need light and dark variants on both platforms. Tone axes become a typed map.
4. Add `spec-check.yml`: regenerate, then fail if `git diff` is not empty.
5. Check the licence and axis ranges of Anybody and Literata against their official sources. Log them. Don't bundle font files until both are confirmed open-source and compatible with a commercial closed-source app.

### 0.3 Android scaffold

1. Gradle with Kotlin DSL and a version catalog. Modules: `app`, `ime`, `core`. `minSdk 26`. Current stable AGP and Kotlin; verify versions from official release notes and log them.
2. A minimal `InputMethodService`: manifest service with the bind permission, the `android.view.InputMethod` intent filter, the method XML, and a settings activity that walks the user through enabling and selecting the keyboard. It types the letter "a" and backspace. Nothing else.
3. `KernApp` and `AppContainer` as in plan section 4.3.
4. Give me Windows PowerShell commands to: enable developer options on a Xiaomi phone, pair wireless debugging (`adb pair`, `adb connect`), install the debug build, and read logs with `adb logcat` filtered by our tag.

### 0.4 iOS scaffold and CI (spike S6)

1. `ios/project.yml` (XcodeGen): app target `Kern`, extension target `KernKeyboard` (keyboard extension point, `RequestsOpenAccess` true), an App Group, a Keychain access group, local packages `KernCore` and `KernUI`. Deployment target iOS 17.
2. `KernCore` has no UIKit and no SwiftUI imports, so its tests run on Linux.
3. `fastlane` lanes: `test`, `beta` (build, sign, upload to TestFlight using an App Store Connect API key).
4. `.github/workflows/ios.yml`: a Linux job that runs `swift test` on `KernCore`; a macOS job that installs XcodeGen, generates the project, builds, and on `main` runs `beta`. Cache Swift packages. Keep macOS minutes low and say so in a comment.
5. Write `docs/ios-one-time-setup.md`: the exact list of things I must do by hand (App IDs for app and extension, App Group, certificates or the match approach, API key, GitHub secrets names). Then stop and wait for me before testing the workflow.
6. The keyboard extension for now: a plain view with one button that inserts "a". Needs a visible next-keyboard (globe) key using the proper input-mode-switch API; verify names in current Apple docs.

### 0.5 iOS debug overlay

Long-press the globe key to open an overlay with: the last 50 log lines (written to a file in the App Group), `os_proc_available_memory()` (verify availability inside extensions), and a "copy logs" action that the app can show and share. This is how we debug without Instruments.

### 0.6 The spikes

For each spike create `docs/spikes/S<n>-<name>.md` with: question, method, instrumentation, results table (empty if awaiting me), verdict (pass, fail, partial), and the fallback decision from plan section 7.1.

- **S1, iOS mic handoff.** App holds an `AVAudioSession` and `AVAudioEngine` with background audio mode. Keyboard toggles it via a Darwin notification plus App Group file. Log every start, stop, interruption and kill. Provide the test script: 20 cycles across Notes, Safari and a messaging app, on a 5-minute window. Do **not** use private APIs and do **not** try to detect or return to the host app.
- **S2, iOS memory.** Log available memory at launch, after the tone strip stub, after the redline sheet stub, and after 5 minutes of use.
- **S3, Compose in the IME.** Host a `ComposeView` with the three ViewTree owners set on the decor view. Measure key-down to next drawn frame and log p50 and p95 to a file I can `adb pull`.
- **S4, ML Kit GenAI in an IME.** Deferred. Write the stub doc, record the device-list finding from plan section 4.6, and do nothing else unless I borrow a supported phone.
- **S5, font morph.** A throwaway screen that animates `wdth` and `wght` on one label, with a frame-time readout, plus the static-instances fallback. I'll run it on the Redmi 10.
- **S7, suggestion approaches.** Build a small harness in `core` and a 200-sentence test set. Metrics: keystrokes saved, wrong autocorrections per 1,000 words. Implement approach A (trie plus edit distance), and write up B and C from verified sources with licences. Don't implement B or C unless asked.
- **S8, App Review pre-flight.** Draft the TestFlight external-review notes, the Full Access explanation text, and a screen recording script for the reviewer. Read Apple's current keyboard rules directly and quote the exact guideline numbers in your notes.

## Done means

- `spec-check` passes. Android hello-keyboard builds. iOS workflow is written; running it end to end waits on my one-time setup.
- Eight spike docs exist. Each is either complete with measured numbers, or "awaiting device result" with a ready test script.
- `docs/verification-log.md` has an entry for every external fact you relied on.
- A one-page `docs/phase-0-verdict.md` summarising each spike's verdict and what changes in the plan because of it.

## Hand back to me

My Apple and Google account steps, device runs for S1, S2, S3 and S5, and the decision on the wedge language if a spike result touches it.

## Report back

Use the format in `CLAUDE.md`.
