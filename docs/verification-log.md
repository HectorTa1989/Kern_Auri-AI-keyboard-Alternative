# Verification log

Every external fact this repo relies on. "Verified" means I read it in a primary or clearly authoritative source
or ran it. "Unverified" means written from memory or a secondary source and must be checked. Dates are 2026-12-07
unless stated. Sources I could only reach through search results are marked (search).

## Verified

| SQLite Durable Object RPC, SQL storage and class export configuration | [Cloudflare getting started](https://developers.cloudflare.com/durable-objects/get-started/), [SQLite storage API](https://developers.cloudflare.com/durable-objects/api/sqlite-storage-api/), checked 2027-01-01 | Wrangler dry bundle passes; live runtime behavior and cost accounting remain unverified |

| iOS custom keyboard text proxy can insert/delete, read context and selection, inspect input traits, and move the insertion point | [Apple UITextDocumentProxy](https://developer.apple.com/documentation/uikit/uitextdocumentproxy) and [text interaction guide](https://developer.apple.com/documentation/uikit/handling-text-interactions-in-custom-keyboards), checked 2027-01-01 | Used for `ProxyField`; the mapping of Character counts to host field offsets still needs device tests |

| Workers AI `AI` binding and Gemma 4 model ID | [Cloudflare Workers AI bindings](https://developers.cloudflare.com/workers-ai/configuration/bindings/) and [Gemma 4 model page](https://developers.cloudflare.com/workers-ai/models/gemma-4-26b-a4b-it/), checked 2027-01-01 | Wrangler dry bundles production and development configs; inference response is checked with a fake binding, not a live model |

| AGP 9.5.0 fixes the library `sourceSets` ClassCastException seen in Android CI; it supports Gradle 9.6.0 and API 37 | [Android Gradle plugin 9.5.0 release notes](https://developer.android.com/build/releases/agp-9-5-0-release-notes), checked 2027-01-01 | Updated `android/gradle/libs.versions.toml`; awaiting CI rerun |

| What | Source | Verdict |
|------|--------|---------|
| AGP 9.4.0 (September 2026) exists and needs Gradle 9.6.0; AGP 9.3 needs 9.5.0; AGP 9.2 needs 9.4.1 | developer.android.com AGP 9.4, 9.3, 9.2 release notes (search) | Used AGP 9.4.0 and Gradle 9.6.0. I did not confirm 9.4.x is the newest stable. A later patch may exist |
| AGP 9 has built-in Kotlin; do not apply `org.jetbrains.kotlin.android`; JDK 17 minimum | AGP 9.0 release notes (search) | Build files follow this |
| AGP 10.0 is planned for late 2026; opt-out flags for built-in Kotlin and the new DSL go away | AGP roadmap page (search) | Not used. Don't set `android.builtInKotlin=false` |
| Compose BOM 2026.11.01 is the November '26 stable release and requires Kotlin 2.2+ and compileSdk 37.1; Compose 1.12+ needs compileSdk 37 and AGP 9 | Android Developers blog and Compose setup docs (search) | Chose BOM **2026.09.00** with compileSdk 37 to avoid the 37.1 requirement. Upgrade later on purpose |
| `activity-compose` 1.13.0 | Compose setup doc snippet (search) | Used |
| Anybody: SIL OFL, axes wdth 50 to 150, wght 100 to 900 | `google/fonts` `ofl/anybody/METADATA.pb` and `OFL.txt`, fetched from raw.githubusercontent.com | Bundled in the S5 screen. Licence text in `licenses/` |
| Literata: SIL OFL, axes opsz 7 to 72, wght 200 to 900, supports Vietnamese | `google/fonts` METADATA.pb (search) and `OFL.txt` fetched | Not bundled yet |
| Gradle wrapper files for 9.6.0 | `gradle/gradle` tag v9.6.0 on raw.githubusercontent.com. The jar has the zip signature | Checksum not compared (services.gradle.org unreachable here). Regenerate with `./gradlew wrapper --gradle-version 9.6.0` if in doubt |
| Contrast: Key on Stock 15.64:1; magenta on Stock 4.58:1; cyan on Stock 3.45:1 | `scripts/check-contrast.mjs` (WCAG formula), run locally | Matches the plan's figures |
| Pure Kotlin compiles and 12 tests pass | kotlinc 2.3.10 on JVM 21, real test files run through a JUnit shim | Gradle's own JUnit run not done |
| Tokens JSON validates against its schema, and a bad value fails both ajv-cli and the generator | `ajv-cli@5.0.0` and the generator, run locally | CI runs the same commands |
| Keyboard extensions: no network and no writing to the shared group container by default (reading permitted); Full Access enables both | Apple, "Configuring open access for a custom keyboard" (search) | Phase 0 needs Full Access for the mic key and logs |
| Custom keyboards have no microphone access (iOS 8 era documentation) | Apple Documentation Archive, Custom Keyboard (search) | Consistent with developer forum threads cited in the plan. Old, so treat as a floor |
| Apple engineer: no public API to identify or return to the host app; 4.4.1 forbids launching other apps besides Settings | Apple Developer Forums threads (search); earlier session | Not Apple's official documentation |
| ML Kit GenAI is limited to named devices and inference only in the top foreground app | Google ML Kit GenAI docs (search, earlier session) | S4 deferred |
| Auri's feature list, platforms, pricing | App Store listing, stored copy dated 2026-11-06 | Developer claims |

| Redline engine: Kotlin (JDK 21) and the Node 22 reference (`Intl.Segmenter`) agree on 23 tokenizer vectors, 32 diff vectors and 22 shift vectors; invariants hold on 500 random edits | `scripts/redline-reference.mjs`, `scripts/gen-redline-vectors.mjs`, Kotlin tests run locally | Two mutations (tie-break, double-tap window) are caught by the vectors |
| Layout validator rejects bad layouts and accepts the real ones | `scripts/test-layouts.mjs`, run locally | CI runs it |

| Gateway behaviour (session, transform streaming, validation, limits, kill switch, fail-closed config, logging) | 50 vitest tests under Node 22 plus `tsc --noEmit`; 4 of 5 deliberate mutations caught, the fifth is a redundant check | Never run on the Workers runtime |
| OpenAPI 3.0.3 contract is valid | `openapi-spec-validator`, run locally | CI runs it |
| npm resolved `hono 5.0.0`, `vitest 5.1.2`, `typescript 7.0.2`, `yaml 2.9.1` on 2026-12-09 | `npm install --save-exact`, lockfile committed, 0 audit findings reported | Newer than my own knowledge; skim changelogs |

| Ask gateway, block normaliser and tool validator behave as specified | 166 vitest tests under Node 22, `tsc --noEmit`, 45 tool and 33 block vectors; Python `jsonschema` independently agrees on the schemas; 8 deliberate mutations caught | Never run on the Workers runtime, never against a real model |

| Proposal lifecycle never emits `execute` without an approval, twice, after reject/expire/block, or with the source off or permission missing | Kotlin: 30 scenarios, ~4.5 million exhaustive sequences (length up to 5, 6 contexts), 200,000 random sequences; 7 deliberate breakages (5 caught by invariants, 1 by a scenario, 1 equivalent) | Swift mirror written, not compiled. The real executors, and the real UI that sends `holdCompleted`, are not built |

| Whole Android project compiles against a real `android.jar` (API 36) | kotlinc 2.3.10 with the framework jar from GitHub (Reginer/aosp-android-jar) | Proves framework API usage, not behaviour on a phone, and not Gradle |
| Swift KernCore (pure Foundation) builds and 85 tests pass | Swift 5.10 on Linux (SwiftWasm release toolchain from GitHub) | UIKit code is not covered. CI uses Swift 6.0 and has never run |
| Kotlin client and tool flow work against the real Node gateway over HTTP | `scripts/e2e.sh`, passing | |
| Gateway never splits a character across stream events | Unit tests, an app-level test feeding one UTF-16 unit at a time, and a mutation check | Found by a live Swift test; the Swift live suite was not re-confirmed after the fix (sandbox timeouts) |

## Unverified (written from memory; check before relying on them)

| What | Where it is used | How it will show up |
|------|------------------|---------------------|
| Kotlin 2.3.10 is compatible with the KGP that AGP 9.4.0 resolves, and with the Compose compiler plugin at the same version | `android/gradle/libs.versions.toml` | Gradle reports a Kotlin/Compose version mismatch. Fix per the comment in that file. One doc snippet showed a Compose plugin at 2.4.10, so a newer Kotlin exists |
| `FontVariation.width/weight`, `Font(resId, variationSettings=...)` are stable (no OptIn needed) | `FontMorphSpike.kt` | Compile error naming the opt-in |
| `androidx.lifecycle.setViewTreeLifecycleOwner`, `setViewTreeViewModelStoreOwner`, `androidx.savedstate.setViewTreeSavedStateRegistryOwner` extension imports | `KernIme.kt` | Unresolved reference. Use the `ViewTree...Owner.set(view, owner)` static form |
| `android.useAndroidX` and `nonTransitiveRClass` are still accepted by AGP 9.4 | `gradle.properties` | Warning or error at configure time |
| Gradle can auto-download SDK platform 37 on a GitHub runner | `android.yml` | Build fails asking for licences or the platform |
| `os_proc_available_memory()` is reachable with `import os`; `task_info`/`task_vm_info` code shape | `DebugOverlay.swift` | Swift compile error |
| `AVAudioApplication.requestRecordPermission()` async form (iOS 17) | `MicSession.swift` | Swift compile error |
| `UIInputViewController.hasFullAccess`, `needsInputModeSwitchKey`, `handleInputModeList(from:with:)` | `KeyboardViewController.swift` | Swift compile error |
| XcodeGen: `configFiles`, `entitlements.properties`, `info.properties`, `$(VAR)` pass-through | `ios/project.yml` | `xcodegen generate` error, or a wrong plist |
| fastlane action parameters (`app_store_connect_api_key`, `build_app`, `upload_to_testflight`) | `ios/fastlane/Fastfile` | Lane error |
| Cloud signing through an App Store Connect API key with `-allowProvisioningUpdates` works for your account role | `Fastfile` | Signing error. Fall back to `match` |
| `swift-actions/setup-swift@v2` accepts `6.0`; `macos-latest` has a suitable Xcode | `ios.yml` | Workflow error |
| Guideline 4.4.1's exact current wording, including number and decimal keyboard types | `docs/spikes/S8-*.md` | Read it on developer.apple.com |
| Word-list and keyboard-engine licences | S7 | Not chosen, so not checked |
| Android runtime's `BreakIterator` segments ZWJ emoji and combining marks the same as JDK 21's | Redline tokenizer on device | Add an instrumented test on the Redmi 10 |
| Swift's `Character` segmentation and `generalCategory` match Kotlin and JS on every tokenizer vector | `RedlineTests.swift` | `swift test` on the Linux runner |
| `precomposedStringWithCanonicalMapping` is available in swift-corelibs-foundation on Linux | `Redline.swift` | Compile or runtime failure in `core-tests` |
| `Layouts.swift` type-checks in reasonable time | `Layouts.swift` | "Expression too complex" or a slow build |
| Play Integrity and App Attest verification flows as outlined in `docs/gateway-setup.md` | Future `AttestationVerifier` implementations | Read Google's and Apple's current docs first |
| The gateway runs unchanged on the Cloudflare Workers runtime; `wrangler.toml` and `compatibility_date` are valid | `edge/` | `wrangler dev` |
| Streaming `ReadableStream` `pull` semantics behave the same on Workers as under Node | `src/app.ts` | Run it on Workers and disconnect a client mid-stream |
| A real model returns the block JSON reliably enough that the one retry and the plain-text fallback are rarely needed | `/v1/ask` | Run the prompt against the chosen provider and count retries and fallbacks |
| Real UTC offsets range from -12:00 to +14:00 (the validator's bounds) | `src/tools.ts` | Check the IANA tz database if a country changes its offset |
| `sourceSets.getByName("main").assets.srcDir(...)` works under AGP 9.4's DSL | `android/ime/build.gradle.kts` | Gradle sync error |
| Real behaviour of the keyboard on a phone: touch feel, latency, haptics, other apps' InputConnection quirks, Xiaomi background limits | `android/ime`, `android/app` | Run spikes S3 and S5 and use it |
| iOS `UITextDocumentProxy` adapter semantics (Character units, `adjustTextPosition`) | Not written yet | Write and test on the iPhone |
