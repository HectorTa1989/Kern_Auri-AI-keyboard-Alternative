# Kern: building plan

**An alternative to Auri: AI Keyboard & Assistant, built natively in Kotlin (Android) and Swift (iOS)**

Written 7 December 2026. "Kern" is a working name (the typographic term for the space between two letters). Search the App Store, Google Play and trademark registers before you commit to it. Backups: Lede, Slant, Pitch.

---

## 0. The plan on one page

**What you're building.** A keyboard with an assistant inside it. In any app, the person can dictate, fix, rephrase, translate and ask. A companion app holds longer conversations, recordings, transcripts and notes.

**Where it can beat Auri.**

1. **Android, natively.** Auri's listing covers iPhone, iPad, Mac, Apple Watch and Vision. One reviewer on that listing asks for Android and Windows. A first-class Kotlin keyboard fills a gap on day one.
2. **Edits you can see.** Writing tools return a *redline* (accept or reject each change), not a silently replaced paragraph.
3. **Trust you can verify.** A live mic baseline on the keyboard, a local ledger of exactly what left the device, and press-and-hold approval before the assistant acts.
4. **A look that comes from editing and print.** The visual language is ink separations, editor's marks and variable type. It avoids the usual AI vocabulary of gradients, sparkles, glowing orbs and chat bubbles.

**Ten decisions this plan makes.** Change any of them, but change them on purpose.

| # | Decision | Why |
|---|----------|-----|
| 1 | Android leads, iOS follows 4 to 6 weeks behind, both reach public beta together | Android iterates fast on a real device. iOS holds the riskiest unknown (dictation handoff), which gets spiked in parallel from week 1 |
| 2 | One shared `spec/` folder (design tokens, prompts, API contract, tool schemas, test vectors) feeds both apps | A solo developer cannot afford two drifting copies of the same logic |
| 3 | Fully native UI: Compose plus a custom Canvas key grid on Android; SwiftUI app plus UIKit key grid on iOS | Keyboard latency and memory limits rule out heavy abstractions |
| 4 | Manual DI (a composition root), MVVM, no Hilt or Dagger | Matches how you already build; fewer moving parts inside an IME |
| 5 | A thin, stateless edge gateway (Cloudflare Worker): no accounts, no stored text | API keys can't ship in an app; this is the closest thing to zero-backend that stays safe |
| 6 | Cloud-first AI, on-device as a capability-gated bonus | On-device GenAI support is narrow on both platforms (section 4.6) |
| 7 | Typing works with zero permissions; AI features need network (and Full Access on iOS) and degrade gracefully | App Store keyboard rules and basic trust |
| 8 | v1 languages: English plus one wedge language | Auri advertises 83 languages. Don't race that; win on quality in a few |
| 9 | RevenueCat (or Qonversion) for subscriptions on both stores | One entitlement model, no custom receipt validation |
| 10 | A TestFlight external build with the keyboard extension by week 3 | Surfaces App Review problems with keyboards and microphone handoff early |

**Biggest risk.** Dictation from the iOS keyboard. Keyboard extensions can't use the microphone themselves, so every iOS voice keyboard routes through its containing app. This is spiked first (section 7).

**Size.** About 22 weeks full-time solo to a public beta. The cut line if you fall behind: drop Library/Notes first, then Actions. Never cut the tone strip or the redline, because they are the product's identity.

---

## 1. What Auri is today

Source: Auri's App Store listing (a stored copy dated 6 November 2026). Claims below are the developer's own, not verified by me.

| Area | What the listing says |
|------|----------------------|
| Basics | Free with in-app purchases. Developer Upstate Media Inc. Rated 4.7 from about 1.3K ratings. Productivity category. Requires iOS 17.4 or later. iPhone, iPad, Mac, Watch and Vision |
| Keyboard | Swipe typing, 83 languages, six layouts (QWERTY, QWERTZ, QZERTY, AZERTY, Colemak, Dvorak), 30 themes, clipboard, personal dictionary, customizable and reorderable writing tools |
| Dictation | Five modes (Raw, Clean, Concise, Casual, Professional), a claimed 1.1% word error rate, on-device English option, a "Keep Mic Ready" window from 1 minute to 8 hours, Apple Watch remote dictation, Mac companion "Auri Voice" |
| Writing tools | Grammar fix, 22 paraphrase styles, translation into 31 languages, continue or draft from a topic |
| Ask | "Ask Auri" in the keyboard and the app. Multi-step actions with a confirm step: calendar, reminders, contacts, places, Gmail, Notion. Auto-picks model and answer form (text, chart, image, file) |
| App | Chat with personas, PDFs/photos/scans, visual answers (cards, comparisons, steps), file creation, memory the user can see and edit |
| Library | Record or import audio and video, paste a YouTube link, transcribe in 58 languages with speaker labels, then summarize. Markdown notes with export to PDF, DOCX, Markdown and more. Synced through the user's iCloud |
| Privacy claims | Not used for training, not shown in password or card fields, notes and chats encrypted in the user's iCloud |
| Pricing | Several subscription SKUs between $7.99 and $119.99 |

**What this means for you.**

- **Don't chase breadth.** Their keyboard-and-library surface took years. Match the *shape* of the product, then win on Android parity, on trust, and on how edits are shown.
- **Their iOS dictation is a "keep the mic ready" design.** The "Keep Mic Ready" setting is the tell: the app holds the microphone and the keyboard talks to it. You will build the same pattern on iOS (section 4.4), with the trade-offs it carries.
- **I could not see Auri's screenshots** from the listing text, so this plan does not critique their UI. Put their screenshots next to your wireframes before locking the design.
- **Don't copy their name, icon, mascot, copy or screenshots.** Build the same *classes* of feature in your own words and your own look.

---

## 2. Product scope

### 2.1 Principles

1. **Typing first.** If it isn't a good keyboard, nothing else matters. Typing works with no permissions and no network.
2. **The user sees the edit.** The assistant proposes, the person disposes.
3. **Nothing leaves silently.** Every request is logged locally with what was sent.
4. **Asks before acting.** Anything that writes to the outside world needs a deliberate approval.
5. **Fast beats clever.** A slightly worse answer in 600 ms beats a better one in 3 s, inside a keyboard.

### 2.2 Scope map

| Capability | v1 (public beta) | v1.x | v2 |
|-----------|------------------|------|----|
| Typing engine | English plus one wedge language, tap typing, basic autocorrect and next-word, 3 themes, clipboard strip | Swipe typing, AZERTY/QWERTZ/Dvorak/Colemak, 4 more languages, personal dictionary | More languages, sloppy-typing key targets |
| Dictation | Cloud streaming, five tones on the tone strip, personal vocabulary | On-device engine where supported, custom instructions | Watch / Wear OS, desktop |
| Writing tools | Fix, Rephrase (8 styles), Translate (12 languages), Continue, all as redlines | Custom styles, longer text, "explain this change" | Per-app tone memory |
| Ask in keyboard | Ask with selected text or clipboard as context | Attach a Library note | Voice-first Ask |
| Actions | Calendar, reminders, contacts, all with press-and-hold approval | Places, email drafts | Notion, MCP connectors, Gmail (see 4.8) |
| App chat | Auto, Fast and Think routing, 5 personas, "answer blocks" (typeset visual answers) | Image and file creation | Agents on a schedule |
| Library | Record, transcribe, summarize, Markdown notes, export to Markdown and PDF | Import audio/video, YouTube links, speaker labels | DOCX export, cross-platform E2E sync |
| Memory | Visible memory list with undo chips (cheap, high trust) | Per-app scoping | |
| Trust | Data ledger, live mic baseline, no AI in secure fields | BYOK (bring your own API key) | |

**Wedge language.** Pick one non-English language where AI keyboards are weak and you can personally test quality. Vietnamese (Telex and VNI input with tone-mark-aware cleanup) is a candidate worth validating, but it is a hypothesis, not a finding. Choose it only if you can recruit native testers.

---

## 3. Design language: "Proof"

### 3.1 Concept

The product edits text. So its visual language comes from how text gets edited and printed: **proof marks, ink separations and type that changes shape.** Not from "AI".

Three ideas carry it, and only the first one is allowed to be loud:

1. **The tone strip (the memorable thing).** Dictation and rewrite tones sit on one draggable strip above the keys. As you slide between tones, the strip's own letterforms reshape along a variable font's width and weight axes. "Tight" physically condenses. "As said" relaxes and widens. The UI shows what the tone *feels like* instead of labelling it.
2. **Redline, not replace.** Every writing tool returns marks on your text: struck-through deletions, underlined insertions, each one accepted or rejected on its own.
3. **Ink means something.** Three inks, each with one job, never decoration (3.3).

Quiet supporting details: a **registration** wait state (three ink layers drift out of register and snap into place when the answer lands), a **stamp** gesture (press and hold) to approve actions, and a **baseline** that tells the truth about the microphone.

### 3.2 Defaults I rejected, and why

| Rejected | Why |
|----------|-----|
| Violet-to-blue gradients, sparkle glyphs, glowing orbs | The instantly recognisable "AI app" look |
| Chat bubbles with avatars | The conversation is a *document*, not a messenger |
| Warm cream paper, high-contrast serif, clay accent | A very common generated look; says "editorial" about everything |
| Near-black with one neon accent | The other common generated look |
| Typewriter / vintage nostalgia | Signals heritage, not editing. Proofing is closer to what the product does |
| Identical rounded cards with the same soft shadow | Hides hierarchy. Here structure comes from ink bars and whitespace |

### 3.3 Tokens

Source of truth is `spec/tokens/tokens.json`, generated into `Tokens.kt` and `Tokens.swift`. Never hand-edit the generated files.

```json
{
  "color": {
    "stock":   { "light": "#EEF1EF", "dark": "#111315", "role": "page" },
    "key":     { "light": "#16181B", "dark": "#ECEFEE", "role": "committed text, and all body text" },
    "cyan":    { "light": "#0088C7", "dark": "#2BB8F0", "role": "what the user said or is saying (marks and bars only)" },
    "magenta": { "light": "#D4006F", "dark": "#FF4DA3", "role": "what the assistant proposes (strike, underline, hunk bars)" },
    "yellow":  { "light": "#FFE600", "dark": "#FFE94A", "role": "waiting for approval (highlight behind text)" }
  },
  "type": {
    "voice":  { "family": "Anybody",  "axes": { "wght": [100, 900], "wdth": [50, 150] }, "use": "tone strip, headlines, empty states, paywall" },
    "page":   { "family": "Literata", "axes": { "wght": [200, 900], "opsz": [7, 72] },   "use": "answers, notes, transcripts" },
    "system": { "family": "SF Pro / Roboto",                                              "use": "key legends and dense settings only" }
  },
  "scale": { "caption": 12, "body": 17, "lead": 22, "title": 28, "display": 44, "morph": 72 },
  "shape": { "key": 9, "sheet": 28, "slip": 2, "default": 0 },
  "space": { "unit": 4 },
  "tone_axes": {
    "as_said": { "wdth": 130, "wght": 300 },
    "tidy":    { "wdth": 100, "wght": 400 },
    "tight":   { "wdth": 62,  "wght": 500 },
    "easy":    { "wdth": 112, "wght": 350 },
    "formal":  { "wdth": 88,  "wght": 560 }
  }
}
```

**Checks before you build on these (do not skip):**

- Confirm both families' axis ranges and their open-source licence (both are published as open-source fonts, but verify before bundling).
- Contrast, my own arithmetic, so re-check with a tool: Key on Stock is far above 7:1. Magenta on Stock is about 4.6:1, enough for large text and marks. Cyan on Stock is about 3.4:1, so cyan is **bars and underlines only, never body text**. Dictated text stays Key with a cyan bar beside it.
- Colour never carries meaning alone. Deletions are struck through, insertions underlined, approvals have a text label.

**Semantic rules for ink**

| Ink | Means | Example |
|-----|-------|---------|
| Key | Committed, yours, final | The text once accepted |
| Cyan | What you said, still settling | Live dictation, with a 3 px bar at its left edge |
| Magenta | What the assistant proposes | Strike and underline in a redline, hunk bars |
| Yellow | Waiting for you | The slip behind an action the assistant wants approved |

### 3.4 Type and layout rules

- **Two custom families, one system face.** Anybody for expression, Literata for reading, the system font for key legends (speed, legibility and memory inside the keyboard).
- **Left-aligned everything** except key legends. Measure under 66 characters. Literata at 1.5 line height.
- **Sentence case.** No ALL-CAPS labels, no tracked-out eyebrows, no numbered markers unless the content is a real sequence (the only real sequence in the product is multi-step actions).
- **No cards.** Separation comes from a 3 px ink bar at the left edge, whitespace on a 4-point grid, and one "slip" element (a paper slip with 2 px corners) used only for things awaiting approval.
- **Two radii that mean something.** Keys 9, sheets 28 (top corners only), slips 2, everything else square.

### 3.5 Wireframes

**Keyboard**

```
┌────────────────────────────────────────┐
│ ▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁▁ │  baseline: absent = mic off, live cyan line = mic open
│  As said   Tidy   T i g h t   Easy   Formal │  tone strip, drag to morph the type
│  Fix    Rephrase    Translate    Ask   │  tools (reorderable in settings)
├────────────────────────────────────────┤
│  q  w  e  r  t  y  u  i  o  p           │
│   a  s  d  f  g  h  j  k  l             │
│  ⇧  z  x  c  v  b  n  m  ⌫              │
│ 123   🌐      space       🎙     return  │
└────────────────────────────────────────┘
```

**Redline sheet (after tapping Fix)**

```
┌────────────────────────────────────────┐
│ Hey Sara, ~~i~~ I wanted to follow up      │  magenta strike = delete
│ on the ~~the~~ proposal ___we sent___.        │  magenta underline = insert
│▌ 3 changes        Reject    Accept all  │  tap any mark to accept or reject only that one
└────────────────────────────────────────┘
```

**Ask, as a document (app)**

```
│▌ What's on Thursday?                     cyan bar, small, system face
│
│  Two things. Standup at 9:30 and a       Literata, large, Key
│  dentist slot at 4.
│
│  ┌────────────────────────────┐
│  │ Reminder: call landlord     │          yellow slip = needs you
│  │ Fri 9:00                    │
│  └── hold to approve ─────────┘
```

**Library as a proof sheet:** a grid of tiny typeset page thumbnails (title in Anybody at a size where it reads as texture, first lines in Literata), not a list of rows with icons.

**Navigation:** three destinations only. *Ask*, *Library*, *Keyboard* (setup, tones, tools, memory, ledger).

### 3.6 Signature moments

| Moment | Behavior | Reduced-motion fallback |
|--------|----------|-------------------------|
| Tone morph | Dragging across the strip interpolates `wdth` and `wght` of the selected label, with a haptic detent at each tone | Instant switch, no interpolation |
| Registration wait | While waiting more than 400 ms, the preview text is drawn three times (cyan, magenta, Key) with a small offset that settles to zero on arrival | Plain fade |
| Stamp to approve | Press and hold about 600 ms, the slip fills yellow, a firm haptic lands on release | Same, no fill animation |
| Baseline | Flat line absent when the mic is off; live level in cyan when it's open | Static cyan line |
| Redline settle | Accepted marks collapse into Key text | Instant |

Spend the motion budget here and nowhere else: no fade-in-on-scroll, no hover or press animations on every control.

### 3.7 How the tone morph ships on each platform

```kotlin
// Compose (API 26+). Verify the FontVariation API names in your Compose version.
fun voice(wdth: Float, wght: Int) = FontFamily(
    Font(R.font.anybody_vf, variationSettings = FontVariation.Settings(
        FontVariation.width(wdth), FontVariation.weight(wght)))
)
```

```swift
// UIKit/SwiftUI. 'wdth' = 0x77647468, 'wght' = 0x77676874. Use the PostScript name of the bundled file.
func voiceFont(size: CGFloat, wdth: CGFloat, wght: CGFloat) -> UIFont {
    let axes: [Int: CGFloat] = [0x77647468: wdth, 0x77676874: wght]
    let key = UIFontDescriptor.AttributeName(rawValue: kCTFontVariationAttribute as String)
    let desc = UIFontDescriptor(fontAttributes: [.name: "Anybody-Regular", key: axes])
    return UIFont(descriptor: desc, size: size)
}
```

**Performance guard.** Animate axes only on the single selected label, not the whole strip. If it janks on the Redmi 10, pre-render the five tones as static font instances and cross-fade between them. Decide in the Phase 0 spike (S5). In the iOS keyboard extension, bundle only a small subset of the voice font to stay inside the memory cap.

### 3.8 Voice and microcopy

Plain verbs, sentence case, active voice. The same action keeps the same name everywhere.

| Situation | Copy |
|-----------|------|
| Tools | Fix · Rephrase · Translate · Ask |
| Accepting an edit | Accept all / Reject. The toast says "Accepted" |
| No network | "Couldn't reach the server. Your text wasn't sent." |
| Mic needs setup (iOS) | "Dictation needs Kern open once. Tap Start, then switch back." |
| Empty Library | "Nothing here yet. Record a voice note or paste a link to a recording." |
| Secure field | "AI is off in password fields." |

### 3.9 Accessibility floor

- TalkBack and VoiceOver labels on every key and tool. On Android the key grid is a custom `View`, so it needs an `AccessibilityNodeProvider`; on iOS each key is an accessibility element.
- Respect reduced motion, large text in the app (the keyboard height itself is fixed), and high contrast.
- No colour-only meaning (3.3).

### 3.10 Brand

App icon: a lowercase "k" in Key on Stock, with faint cyan and magenta ghosts offset a few pixels (a misregistered print). The ghost offset is the brand's recurring "off-register, then snapped" motif and shows up again in the wait state.

---

## 4. Architecture

### 4.1 Repository layout

```
kern/
├─ spec/                      # single source of truth for both apps
│  ├─ tokens/tokens.json      # -> generated Tokens.kt and Tokens.swift (Style Dictionary or a small script)
│  ├─ prompts/*.yaml          # tone, fix, rephrase, translate, ask, cleanup (versioned)
│  ├─ api/openapi.yaml        # gateway contract
│  ├─ tools/*.json            # agent tool schemas (calendar.create, reminder.create, ...)
│  ├─ vectors/*.json          # shared test vectors: diff engine, Telex/VNI, tone mapping, answer blocks
│  └─ evals/*.jsonl           # golden sets for rewrite, translate, dictation cleanup
├─ android/
│  ├─ app/                    # Compose app, Application class, composition root (AppContainer)
│  ├─ ime/                    # InputMethodService, key grid, tone strip, redline sheet
│  ├─ core/                   # models, diff engine, tone logic, gateway client (pure Kotlin where possible)
│  └─ feature-*/              # ask, library, notes, settings
├─ ios/
│  ├─ project.yml             # XcodeGen spec (you commit this, not the .xcodeproj)
│  ├─ Packages/KernCore       # pure Swift: models, diff, tone, API client (tests run on Linux CI)
│  ├─ Packages/KernUI         # tokens + SwiftUI components
│  ├─ Kern/                   # SwiftUI app
│  └─ KernKeyboard/           # keyboard extension (UIKit key grid, small SwiftUI panels)
├─ edge/                      # Cloudflare Worker (Hono + TypeScript). FastAPI works too; same contract
└─ .github/workflows/         # android.yml, ios.yml, edge.yml, spec-check.yml
```

**The rule that keeps two native apps sane:** anything pure (diff, Telex/VNI composition, tone mapping, answer-block parsing, token generation) is specified once as JSON test vectors in `spec/vectors/` and implemented twice. Both implementations must pass the same vectors in CI.

### 4.2 Setup assumptions (edit if wrong)

This plan assumes a Windows PC with no dedicated GPU, no Mac, a Redmi 10 and an iPhone 13 Pro as your test devices, and your usual constraints: manual DI, free or on-device options first, honest READMEs. What follows from that:

| Fact | Consequence |
|------|-------------|
| No Mac | iOS is built and signed in GitHub Actions. Use **XcodeGen** (edit `project.yml` on Windows), **fastlane** and an App Store Connect API key, and upload every main-branch build to TestFlight. Keep `KernCore` free of UIKit so its tests run on a Linux runner. macOS minutes cost more than Linux ones on private repos (check current GitHub pricing), so keep the iOS workflow lean and cache Swift packages |
| No Instruments on iOS | Build a **debug overlay** into the keyboard (long-press the globe key): last 50 log lines, `os_proc_available_memory()`, last dictation state. Logs are written to the App Group so the app can show and share them |
| No dedicated GPU | The Android emulator will crawl. Develop on the **physical Redmi 10 over Wi-Fi adb** |
| Redmi 10 is a low-end device | It is your performance floor. If the keyboard is smooth there, it is smooth on most phones. It is also not on Google's ML Kit GenAI device list (section 4.6), so cloud is the default path |
| iPhone 13 Pro | Fine for the keyboard, TestFlight and dictation testing. It can't run Apple's on-device foundation model (that needs an Apple Intelligence device, iPhone 15 Pro or newer; verify), so on-device LLM paths on iOS can't be tested on it |
| Prefer free and on-device | LLM and ASR calls cost money per use. The plan keeps cost off you with quotas, a Pro tier and, in v1.x, BYOK |

### 4.3 Android (Kotlin)

**Stack.** Kotlin, Jetpack Compose for the app, a hybrid for the IME (below), coroutines and Flow, Room, DataStore, WorkManager, OkHttp (SSE and WebSocket), kotlinx.serialization. Min SDK 26 (needed for variable-font axes). Manual DI.

```kotlin
class AppContainer(app: Application) {
    val settings = SettingsStore(app)
    val gateway = GatewayClient(app, settings)
    val transform = TransformRepository(gateway)
    val dictation = DictationEngine(app, gateway)
    val ledger = LedgerStore(app)
}

class KernApp : Application() {
    lateinit var container: AppContainer
    override fun onCreate() { super.onCreate(); container = AppContainer(this) }
}

class KernIme : InputMethodService() {
    // The IME and the app share a process by default, so no IPC is needed between them.
    private val c get() = (application as KernApp).container
}
```

**IME specifics that bite:**

- **Hybrid UI.** Draw the key grid in a custom `View` on a `Canvas` and do your own hit-testing (the latency-critical path). Use Compose only for panels (tone strip, redline sheet, tool row). If you host a `ComposeView` in the IME window, you must set the three ViewTree owners (lifecycle, ViewModelStore, SavedStateRegistry) on the window's decor view yourself. This is a known gotcha, which is why it's spike S3.
- **Text access.** Use `InputConnection`: `getSelectedText`, `getTextBeforeCursor`, `getTextAfterCursor`, `commitText`. Commit a redline as **one** replace, never live while previewing (many apps misbehave with composing regions).
- **Microphone.** An IME can record if `RECORD_AUDIO` is granted, but it can't show a permission dialog. Launch a transparent permission `Activity` from the IME on first mic tap.
- **Secure and private fields.** Check `EditorInfo.inputType` for the password variations and `IME_FLAG_NO_PERSONALIZED_LEARNING`. In those fields, turn off AI, learning, clipboard suggestions and dictation upload. Show "AI is off in password fields."
- **Xiaomi's skin** can restrict background work aggressively. Test uploads and WorkManager jobs with battery saver on.
- **Storage.** Room for notes and chats. For encryption at rest use the Android Keystore directly or Tink; the Jetpack Security-Crypto library has been deprecated, so verify before depending on it.

### 4.4 iOS (Swift)

**Stack.** Swift 6 toolchain with iOS 17 as the minimum deployment target (use `if #available` for newer APIs), SwiftUI for the app, UIKit for the key grid, Core Data with `NSPersistentCloudKitContainer` for notes and chats (CloudKit sync, with sensitive fields in encrypted values), Keychain access groups, App Group container, Swift Concurrency.

**Targets.** `Kern` (app), `KernKeyboard` (keyboard extension), later `KernWatch` and a macOS target. Packages: `KernCore`, `KernUI`.

**Keyboard extension rules that shape the design**

- Apple's App Review Guideline 4.4.1 (as the developer community quotes it) requires that a keyboard stay functional without Full Access and not launch apps other than Settings. So **typing works with Full Access off**, and AI features say clearly why they need it.
- The extension has a small memory cap. Developer reports on Apple's forums put it around 30 to 48 MB; Apple doesn't publish a number. Stay conservative: no large fonts, no on-device models, no heavy SwiftUI trees on the key path. Watch `os_proc_available_memory()` in the debug overlay.
- iOS shows the system keyboard in secure text fields automatically, so you don't need password-field detection there.
- For autocorrect and next-word on iOS, start with **`UITextChecker`** (spelling guesses and completions) and **`UILexicon`** (`requestSupplementaryLexicon`, which gives contact names and the user's text replacements). Both are available to keyboard extensions and cost nothing.

**Dictation on iOS: the containing-app pattern**

Keyboard extensions can't capture audio themselves, so the app captures and the keyboard displays.

```
Keyboard extension --(Darwin notification + App Group file)--> Kern app
   ^   shows baseline, inserts text via textDocumentProxy        holds AVAudioSession, streams PCM to gateway
   +--------(partial and final text via App Group)---------------+
```

How the session *starts* is the open problem. Options to spike, in order of preference:

1. **Start from outside the keyboard.** The person opens Kern, taps Start, picks how long the mic stays ready (default short, for example 5 minutes), and switches back. While the window is open, the keyboard's mic key just toggles recording. This mirrors how Auri's "Keep Mic Ready" setting appears to work.
2. **Start from system surfaces:** a Control Center control, a widget or a Shortcut. (The Action Button is only on newer iPhones, so not on your 13 Pro.)
3. **Keyboard launches the app directly.** Developers on Apple's forums report `extensionContext.open` works in debug builds, but a developer's own App Review question cites Guideline 4.4.1 against it, and an Apple engineer confirmed there is no public API to identify the host app or return to it. Treat this as review-risky; only use it if a TestFlight external review accepts it.

Be honest in the product: while the mic window is open, iOS shows its microphone indicator. The baseline on the keyboard and a visible window length make that explicit.

**iOS build and signing without a Mac**

- `project.yml` (XcodeGen) defines the app, the keyboard extension (its own App ID, its own provisioning profile, App Group capability), packages and schemes.
- `fastlane` lanes: `test` (Linux for `KernCore`, macOS for the rest), `beta` (build, sign with the API key, upload to TestFlight).
- Add the privacy manifest (`PrivacyInfo.xcprivacy`) from the start; it is easier than retrofitting.

### 4.5 Gateway (edge)

A stateless Cloudflare Worker (Hono, TypeScript). FastAPI is a fine substitute because the contract is what matters.

| Endpoint | Purpose |
|----------|---------|
| `POST /v1/session` | Device attestation in (Play Integrity on Android, App Attest on iOS), short-lived JWT out. No accounts, no PII |
| `POST /v1/transform` | Fix, rephrase, translate, continue. Streams over SSE |
| `POST /v1/ask` | Chat and tool calls. Stateless: the client sends the transcript each time. Streams text, answer blocks and `tool_call` events |
| `WS /v1/dictate` | Binary 16 kHz PCM frames in; `partial`, `final` and `cleaned` events out |
| `POST /v1/transcribe/jobs` | Long audio: signed upload URL, job id, poll or callback; speaker labels where the ASR provider supports them |
| `GET /v1/entitlement` | Pro or free plus remaining quota (backed by RevenueCat webhooks) |

```json
// POST /v1/transform
{
  "task": "rephrase",
  "style": "formal",
  "text": "hey sara, i wanted to follow up on the the proposal we sent",
  "context": { "before": "", "after": "" },
  "client": { "platform": "android", "app": "1.0.0", "locale": "en-US" }
}
// SSE events: {"type":"delta","text":"..."} ... {"type":"done","usage":{"in":41,"out":38}}  |  {"type":"error","code":"quota"}
```

```json
// tool call the model asks the DEVICE to run (the device executes; the server never touches the calendar)
{ "type": "tool_call", "id": "t1", "name": "reminder.create",
  "args": { "title": "Call landlord", "due": "2026-12-11T09:00:00+07:00" },
  "needs_approval": true }
```

**Rules**

- **Provider abstraction.** One interface, swappable providers. Route by task: small fast model for fix and translate; mid model for rephrase; larger model only for "Think". Choose the models and check their current pricing at build time. I haven't priced any provider here.
- **No stored text.** Log counters (tokens, audio seconds, latency, error codes). Never log bodies.
- **Metering.** Per-device quotas in Durable Objects or KV, a global daily cost circuit-breaker, and per-task limits (max characters).
- **Prompts live in `spec/prompts/`** and are versioned; the gateway loads them, so you can fix a prompt without an app release.

### 4.6 On-device AI (capability-gated)

Treat on-device as a bonus on supported devices, behind one interface:

```
interface Capability { fun available(): Boolean }   // per task: asr, fix, rephrase, translate
route = if (settings.preferOnDevice && capability.available()) onDevice else cloud
```

What I found, so you don't have to rediscover it:

- **Android.** Google's ML Kit GenAI APIs (Gemini Nano through AICore) offer proofreading, rewriting, summarization and speech recognition on a limited, named device list (Pixel 9 and newer, plus selected flagships from Samsung, Xiaomi, OnePlus and others). The Redmi 10 isn't on it. Per Google's documentation, inference is only permitted when the app is the **top foreground application**; otherwise you get `BACKGROUND_USE_BLOCKED`. Whether that includes an `InputMethodService` is unknown, which is spike S4. The speech-recognition "basic mode" targets devices on API 31 or higher.
- **iOS.** Apple's Foundation Models framework and the newer speech APIs need recent OS versions and, for the language model, an Apple Intelligence device. Verify device coverage before promising anything.
- **Fallback for older devices.** An open-source speech model (WhisperKit on Core ML for iOS, whisper.cpp or sherpa-onnx on Android) is a v1.x item. It will not fit inside the iOS keyboard extension; it would live in the app.

### 4.7 Data, sync and privacy

**Entities** (local): `Note`, `Recording`, `Transcript` (segments, speakers), `ChatSession` / `Turn` (blocks), `MemoryFact` (text, source, created, enabled), `LedgerEntry` (time, task, characters sent, context included, memory included), `ToneProfile`, `CustomInstruction`, `ToolSource` (enabled flags).

**Sync**

- **iOS:** CloudKit private database. No server of yours involved.
- **Android:** no equivalent. v1 keeps data on-device with optional export. v1.x can use Google Drive's app data folder or a similar per-user store.
- **Cross-platform sync** (a person with an iPhone and an Android tablet) is a v2 item: end-to-end encrypted blobs with a client-held key. Be upfront that it isn't in v1.

**Privacy behaviors (these are product features, not legal copy)**

1. No AI, learning, clipboard suggestions or dictation upload in secure fields.
2. No keystroke logging. Only text the person explicitly sends through a tool leaves the device.
3. **The data ledger.** A screen listing recent requests: task, size, whether memory or context was included, and an expandable "exact text sent" that is stored locally and auto-purged (default 24 hours).
4. **Memory you can see.** One screen listing every remembered fact with its origin; edit, switch off or delete. "Without using my memory" in a question skips it.
5. Gateway logs hold counters only.
6. Fill in the Apple privacy manifest and Google Play Data safety form from the actual data flows in this section, not from templates.

### 4.8 Actions and connectors

The device executes every action. The model only proposes a `tool_call`; the person approves with press-and-hold; the device runs it.

| Action | Android | iOS | Phase |
|--------|---------|-----|-------|
| Calendar event | `CalendarContract` | EventKit | v1 |
| Reminder | Local notification via `AlarmManager` (Android has no system reminders store; Google Tasks needs OAuth) | EventKit reminders | v1 |
| Contact lookup | `ContactsContract` | Contacts framework | v1 |
| Places | A free provider (for example OpenStreetMap-based search) first; paid Places API later | MapKit `MKLocalSearch` | v1.x |
| Email | Draft via an intent, no account scopes | Draft via the mail composer | v1.x |
| Gmail read/send | Gmail's read scopes are classed as restricted and need extra Google verification for public apps. Check current requirements and cost before promising this | same | v2 |
| Notion | Public OAuth integration, tokens in Keystore | same, tokens in Keychain | v2 |

Use OAuth with PKCE, store tokens in the Keystore or Keychain, and show an "allowed sources" list in settings with an off switch for each one.

---

## 5. Feature build specs

### 5.1 Keyboard engine

**Pipeline:** touch, then key resolution, then (for Vietnamese) a composition state machine, then commit, then suggestions and autocorrect.

- **Layouts are data.** One JSON file per language and layout (rows, keys, long-press alternates). Generate both platforms' key grids from it.
- **Android prediction (v1).** A bundled frequency-ranked word list in a compact memory-mapped trie, a bigram table for next-word, autocorrect by edit distance weighted by key-to-key distance, and a user dictionary in Room. Check every word-list licence.
- **iOS prediction (v1).** `UITextChecker` plus `UILexicon`. If quality disappoints in beta, build your own engine in `KernCore` later.
- **Swipe typing (v1.x).** Match the gesture path against the trie (the SHARK2 family of algorithms).
- **Vietnamese (if you choose it as the wedge).** Telex and VNI as a pure state machine with shared test vectors. Normalize to NFC everywhere.
- **Auto-capitalization and return key.** Android: `EditorInfo.initialCapsMode` and `imeOptions`. iOS: `autocapitalizationType` and `returnKeyType`.
- **Number, decimal and phone layouts (found in Phase 0).** Apple's guideline 4.4.1, as developers quote it, requires number and decimal keyboard types. Read the current text on developer.apple.com, then handle the host field's keyboard type on iOS and the `inputType` number and phone classes on Android. Don't ship a public iOS build without it.
- **Emoji (v1).** Use the system switcher on iOS and the system emoji panel on Android; build your own later.
- **Reference, don't copy.** Open-source keyboards are good references for IME lifecycle quirks. Check each licence first. GPL code can't go into a closed-source app (several popular forks are GPL; verify). Permissively licensed sources such as AOSP's keyboard are safer to learn from, with attribution; verify the licence of each dictionary file too.

### 5.2 Dictation pipeline

1. **Capture.** Android `AudioRecord` at 16 kHz mono PCM16. iOS `AVAudioEngine` tap, resampled to 16 kHz, in the app (section 4.4).
2. **Voice activity detection** on-device to endpoint speech and skip silence. Pick a small permissively licensed VAD; verify the licence.
3. **Stream** 100 to 200 ms chunks over the WebSocket. Partial results appear as cyan-barred text in the keyboard's preview strip, not in the host field.
4. **Tones decide the post-processing.**
   - *As said:* raw ASR text, no language-model pass (fastest).
   - *Tidy:* provider formatting plus a streaming cleanup pass: drop fillers, keep the final version of a self-correction, format numbers, times and lists.
   - *Tight:* Tidy plus condensing.
   - *Easy:* Tidy in a casual register.
   - *Formal:* Tidy in a professional register.
5. **Commit once**, on stop. Keep the raw transcript for the session so one tap on "As said" swaps the committed text back.
6. **Personal vocabulary** (names, product terms) goes to the ASR provider as hints and to the cleanup prompt. On iOS, `UILexicon` supplies contact names for free.
7. **Failure.** No network: "Couldn't reach the server. Your text wasn't sent." Offer to save the recording to the Library so the words aren't lost.

**Latency targets (hypotheses to test, not promises).** As said: final text within about 500 ms of stopping. Tidy: within about 900 ms. For reference, Auri's own release notes claim typical English dictation processing in under half a second, so that is the bar people will compare against.

### 5.3 Writing tools and the redline

**Input.** The selection if there is one, otherwise the current paragraph, capped (start at 2,000 characters). Send only that text, never the whole field.

**Output.** The model returns the *complete* rewritten text, streamed. Don't ask it for a diff format. The client computes the diff:

1. Normalize both strings to NFC. Tokenize on Unicode word boundaries (ICU `BreakIterator` on Android, `NLTokenizer` on iOS).
2. Run a word-level diff (Myers or patience).
3. Merge adjacent edits into **hunks**.
4. Render each hunk as a mark: struck text in magenta for deletions, underline for insertions.

```json
{ "hunks": [
  { "id": "h1", "range": [10, 11], "del": "i",       "ins": "I" },
  { "id": "h2", "range": [31, 38], "del": "the the", "ins": "the" }
] }
```

**Rules**

- Tap a mark to accept or reject that hunk. "Accept all" and "Reject" are the footer actions.
- **Commit once.** Build the final string from the accepted hunks and replace the original span in a single operation. If the field's text changed since the request, abort and say "The text changed. Run Fix again."
- **When a redline stops helping.** If more than about half the tokens changed (a heavy rephrase), show before and after as two typeset blocks with "Replace" and "Keep original", because a page of marks is unreadable.
- **Translate** is a replacement: show the result with the original beneath it, no marks.
- **Continue** appends text as a magenta-underlined insertion to accept or reject.
- **Tests.** Fifty shared vectors, including emoji, CJK, right-to-left text and Vietnamese diacritics (NFC versus NFD is the classic bug).

### 5.4 Ask and answer blocks

Instead of a wall of text or a WebView, the model answers in a **closed set of typed blocks** that both apps render natively:

```json
{ "blocks": [
  { "type": "paragraph", "text": "Two things on Thursday." },
  { "type": "steps",   "items": ["Standup 9:30", "Dentist 16:00"] },
  { "type": "compare", "columns": ["Plan A", "Plan B"], "rows": [["Price", "..."]] },
  { "type": "chart",   "kind": "bar", "series": [] },
  { "type": "proposal","tool": "reminder.create", "args": {} }
] }
```

- Validate against a JSON Schema in `spec/`. Anything unknown falls back to a paragraph.
- Render as typeset layout, not cards. `steps` is a true numbered sequence; `compare` is a typeset table with an ink bar; `proposal` is the yellow slip with press-and-hold.
- **Routing.** The client sends `mode: auto`. The server picks the model. The person can tap "Think longer" or "Show as blocks" under any answer.
- **In the keyboard,** Ask returns one compact block with Insert and Copy, or a slip for an action.
- **Memory.** Send a short profile (aim under about 500 tokens) unless the person says "without using my memory".
- **Personas.** Five in v1, written as short system prompts in `spec/prompts/`.
- **Web search** is a provider-side tool; v1.x.

### 5.5 Library and notes

- **Record.** Android: foreground service with a notification. iOS: background audio mode. Save as Opus or AAC.
- **Upload.** Chunked and resumable. Job status in the Library. Transcript with timestamped segments; speaker labels where the provider supports them.
- **Summaries.** Templates: meeting notes, checklist, summary. Each is a prompt in `spec/prompts/`.
- **Notes.** Markdown. Android: `BasicTextField` with a `VisualTransformation` for live formatting. iOS: `UITextView` with TextKit 2 attributes. Tables and images in v1.x.
- **Export.** Markdown and PDF in v1 (`PdfDocument` on Android, `UIGraphicsPDFRenderer` on iOS). DOCX later.
- **UI.** The proof-sheet grid from section 3.5.

---

## 6. Roadmap

Assumes full-time solo work. Android leads; iOS follows. Every phase ends with a build you can install on both phones.

| Phase | Weeks | Build | Exit criteria |
|-------|-------|-------|---------------|
| **0. Spikes and scaffolding** | 1 to 2 | Repo, `spec/` generators, CI for both platforms, spikes S1 to S8 (section 7) | Keyboard extension on your iPhone 13 Pro from TestFlight. Hello-keyboard on the Redmi 10. Written verdict for every spike |
| **1. Typing core** | 3 to 6 | Key grids, English layout, suggestions and autocorrect, themes (Proof light, Plate dark, one more), clipboard strip, haptics, secure-field handling | You use it as your daily keyboard on Android for a week. p95 key latency inside budget on the Redmi 10. **Week 3: external TestFlight build submitted** |
| **2. Gateway and writing tools** | 7 to 9 | Worker with session, transform, metering. Tone strip. Fix, Rephrase, Translate, Continue as redlines. The ledger (first version) | Redline passes all shared vectors on both platforms. Time to first token inside budget. Quota and kill switch work |
| **3. Dictation** | 10 to 13 | Android in-IME dictation. iOS containing-app pattern. Five tones. Personal vocabulary. The baseline | 20 consecutive dictations across three host apps on each platform with no loss. Latency targets measured and recorded |
| **4. The app** | 14 to 17 | Ask as a document with answer blocks, personas, memory screen, Library (record, transcribe, summarize), Markdown notes, export | A full day of real use without opening another note or chat app. Memory and ledger screens are accurate |
| **5. Actions** | 18 to 19 | Calendar, reminders, contacts with the stamp approval, plus the allowed-sources screen | An action never runs without approval. Revoking a source stops it immediately |
| **6. Trust, paywall, polish, beta** | 20 to 22 | RevenueCat paywall, onboarding, privacy manifest and Data safety form, accessibility pass, crash reporting, store listings | Public TestFlight and Play closed or open testing live. Crash-free sessions above your target. Accessibility checklist passed |
| **After beta** | | Swipe typing, more layouts and languages, on-device engines, Watch and Wear OS, desktop, cross-platform sync, BYOK | Driven by beta data |

**Cut line.** Behind schedule: drop Library and Notes first, then Actions. Don't cut the redline, the tone strip, the ledger or typing quality.

**Kill and pivot criteria.** If S1 fails or App Review rejects the iOS mic pattern, ship iOS v1 with dictation inside the app and an "insert" button in the keyboard, and keep full in-keyboard dictation on Android. If your typing engine cannot reach "good enough" on Android by the end of week 6, extend Phase 1 rather than layering AI on a keyboard people will remove.

---

## 7. Spikes and risks

### 7.1 Phase 0 spikes

| # | Question | How to test | Pass | If it fails |
|---|----------|-------------|------|-------------|
| S1 | Can the iOS keyboard drive a mic session held by the app, across host apps? | Minimal app plus keyboard on the iPhone 13 Pro. Darwin notification and App Group file. 5-minute window | 20 start/stop cycles across Notes, Safari and a messaging app, text arrives in under 1 s, app not killed | iOS dictation happens in the app; keyboard inserts |
| S2 | Does the iOS extension stay inside its memory cap? | Debug overlay with `os_proc_available_memory()` while using the tone strip and redline sheet | Comfortably under the lowest reported cap (about 30 MB) | Cut SwiftUI panels, shrink the font subset, simplify |
| S3 | Does Compose in the IME work and stay fast on the Redmi 10? | Host a `ComposeView` with the three ViewTree owners; measure key-down to drawn frame | p95 within one frame (about 16 ms) for key feedback | Panels become plain Views |
| S4 | Does ML Kit GenAI work from an `InputMethodService`? | Needs a supported phone (borrow one; the Redmi 10 isn't on the list) | Works, or returns a clear status | Cloud only. **Defer to v1.x if you can't borrow a device** |
| S5 | Is the variable-font tone morph smooth on the Redmi 10? | Animate `wdth` and `wght` on one label | 60 fps without dropped frames | Pre-render five static instances and cross-fade |
| S6 | Can GitHub Actions take an empty keyboard extension to TestFlight? | XcodeGen, fastlane, API key, extension App ID and App Group | Installs and enables on the iPhone 13 Pro | Fix signing now, before any feature work |
| S7 | Which suggestion approach for Android? | Compare 3 approaches on 200 sentences: keystrokes saved, wrong autocorrections per 1,000 words | Beats stock keyboard on wrong corrections | Reduce scope; ship fewer languages |
| S8 | Does App Review accept the keyboard, Full Access prompt and mic window? | External TestFlight (beta app review) in week 3 | Approved | Adjust before the public build, not after |

### 7.2 Risk register

| Risk | Impact | Mitigation |
|------|--------|------------|
| The iOS mic pattern breaks or is rejected, or a new iOS release changes it | High | S1 and S8 early. Fallback path above. Developer reports show host-app APIs already changed in iOS 26.4, so don't depend on host-app detection |
| LLM or ASR cost runs away | High | Per-device quotas, a global circuit-breaker, per-task character caps, attestation required, meter before you scale |
| Autocorrect quality makes people uninstall | High | S7. Beta metric: wrong autocorrections per 1,000 words. Don't ship the keyboard until it beats your own daily driver |
| Low-end Android performance | Medium | The Redmi 10 is the benchmark device, so every phase is measured on it |
| Full Access and mic distrust | Medium | Ledger, baseline, plain-language onboarding, typing that works without permissions |
| Gmail verification cost and delay | Medium | Not in v1 (section 4.8) |
| Scope creep across two platforms | High | The cut line in section 6. Shared `spec/` and vectors |
| Name or trademark conflict | Medium | Search registers now; keep the backups ready |
| Copying Auri too closely | Medium | Section 1. Own names, own icon, own copy, own UI |

---

## 8. Quality

### 8.1 Budgets (hypotheses to confirm on device)

| Metric | Budget |
|--------|--------|
| Key-down to visual feedback | Within one frame, p95, on the Redmi 10 |
| Keyboard cold show | About 300 ms Android, about 400 ms iOS |
| iOS extension memory | Well under about 30 MB; measure, don't assume |
| Fix or Translate, first token | About 500 ms p50 on a good connection |
| Fix or Translate, full result (about 200 characters) | About 1.5 s p50 |
| Dictation, As said | About 500 ms after stop |
| Dictation, Tidy | About 900 ms after stop |
| Idle battery while the mic window is open | Measured in Phase 3, then set |

### 8.2 Testing layers

1. **Shared vectors** for diff, Telex/VNI, tone mapping and answer blocks, run in CI on both platforms.
2. **Unit tests** on pure logic; the Swift package runs on Linux.
3. **Snapshot tests** for token output and key components.
4. **Prompt evals.** Golden sets in `spec/evals/` scored by an LLM judge, with human spot checks on a sample. Re-run on every prompt change. Track "accepted hunks / proposed hunks" in beta as a quality signal.
5. **Device matrix.** Redmi 10 (floor), your Pixel-class or other Android if you can borrow one (for S4), iPhone 13 Pro. Add a cloud device farm for coverage later.
6. **Accessibility pass** with TalkBack and VoiceOver before beta.

---

## 9. Business and launch

- **Free tier.** Typing and a daily allowance of dictation minutes and AI actions. Start with a small number, measure real cost per dictation minute and per rewrite in beta, then set quotas so a free user's daily cost is something you can afford.
- **Pro.** Unlimited use, all themes and layouts, longer text. Offer monthly and annual. Auri's listing shows weekly and annual SKUs; whether to offer a weekly plan is your call, and the trust-first positioning argues against leading with it.
- **BYOK (v1.x).** A bring-your-own-key option appeals to technical users and takes cost off you.
- **Subscriptions.** RevenueCat or Qonversion, entitlements checked by the gateway.
- **Store pages.** Your screenshots are your design: show the tone strip mid-morph and a redline, not a phone with a purple gradient.
- **Beta.** TestFlight and Play testing. Check Google's current closed-testing requirements for new developer accounts before you plan dates.
- **Landing page.** Next.js, which you already use, with a demo of the tone morph.

---

## 10. What was verified and what wasn't

**Checked for this plan**

- **Auri's features, platforms, ratings and pricing:** the App Store listing (stored copy dated 6 November 2026). Developer claims, unverified by me.
- **iOS keyboards can't capture the microphone and route through the containing app; the memory cap is roughly 30 to 48 MB; no public API identifies or returns to the host app:** Apple Developer Forums threads from developers, including an Apple engineer's answer on the host-app question. These are not Apple's official documentation.
- **ML Kit GenAI device list and the top-foreground restriction:** Google's ML Kit GenAI documentation.

**From my own knowledge, not checked in this session. Verify before relying on them**

- Font axis ranges and licences for Anybody and Literata.
- The Apple Intelligence device requirement (iPhone 15 Pro or newer).
- The exact wording of App Review Guideline 4.4.1. Read it directly.
- Gmail scope classification and its verification requirements.
- `UITextChecker` and `UILexicon` availability inside keyboard extensions, and Compose font-variation API names in your version.
- Licences of any keyboard code or dictionaries you consider reusing.
- Google Play closed-testing rules for new accounts.
- Provider pricing. I priced nothing.

---

## 11. Your first 72 hours

**Day 1**
- Create the repo, `spec/tokens/tokens.json` and the generator for `Tokens.kt` and `Tokens.swift`.
- Android: a hello-world `InputMethodService` that types "a" on the Redmi 10.
- iOS: XcodeGen project with an empty keyboard extension, a GitHub Actions workflow, and a fastlane lane (spike S6).

**Day 2**
- iOS: install from TestFlight on the iPhone 13 Pro, enable the keyboard, add the debug overlay and memory readout.
- Android: Canvas key grid with a frame-time log.

**Day 3**
- Minimal S1 prototype: keyboard toggles a mic session held by the app.
- Compose tone strip with the variable-font morph, measured on the Redmi 10 (S5).

By the end of day 3 you will know whether the two scariest assumptions hold: the iOS mic handoff and the Redmi 10's headroom.
