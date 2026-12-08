# S6: can GitHub Actions take the keyboard extension to TestFlight?

**Status: workflow, fastlane lane and XcodeGen spec written, never run. Awaiting your Apple setup.**

## Steps

1. Do `docs/ios-one-time-setup.md`.
2. Push to `main`. Watch the `ios` workflow:
   - `core-tests` (Linux): `swift test` on `KernCore`. This should pass without any Apple account.
   - `build` (macOS): XcodeGen then an unsigned device build. First real compile of every Swift file.
   - `beta` (macOS): only with `IOS_BETA=true`. Signing and upload.
3. Install from TestFlight on the iPhone. Enable the keyboard.

## Record

| Job | Result | First error (paste) | Fix |
|-----|--------|---------------------|-----|
| core-tests | | | |
| build | | | |
| beta | | | |

## Pass criteria

The TestFlight build installs on the iPhone and the keyboard can be enabled and typed with.

## Verdict: ______

## Likely first failures (guesses, in order of probability)

1. A Swift compile error somewhere. Nothing has been compiled yet.
2. `os_proc_available_memory`, `task_info` or `AVAudioApplication` call shapes.
3. XcodeGen `${}` or `$()` handling in `project.yml`; the xcconfig include.
4. Signing: API key role, App Group not on both App IDs, or cloud signing not permitted.
5. The runner image's Xcode version versus the iOS 17 deployment target (should be fine).
