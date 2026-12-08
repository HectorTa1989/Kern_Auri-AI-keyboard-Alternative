# Phase 1: typing core (weeks 3 to 6)

**Depends on:** Phase 0 verdicts. **Read first:** `CLAUDE.md`, `docs/phase-0-verdict.md`, plan sections 3.3 to 3.5, 4.3, 4.4, 5.1, 8.1.

## Mission

Build a keyboard I would use every day, with no AI in it yet. If it isn't good, nothing later matters. Android leads; iOS follows about a week behind. By week 3 an external TestFlight build with the keyboard extension must be submitted.

## Ground rules for this phase

- Typing must work with zero permissions and no network. On iOS it must work with Full Access off.
- Use the S3 and S5 verdicts: if Compose in the IME was slow, build the panels with plain Views.
- Don't add AI calls in this phase. The tone strip and tool row exist as UI only.
- Ask me which wedge language to include before building any non-English layout. Until I answer, English only.

## Tasks, in order

### 1.1 Shared layout data and vectors

1. `spec/layouts/schema.json` and `spec/layouts/en-qwerty.json`: rows, keys, legends, long-press alternates, key widths, layers (letters, numbers, symbols, shift, caps lock).
2. `spec/vectors/layout-parse.json` and `spec/vectors/shift-state.json`: cases for the shift and caps-lock state machine (tap, double-tap, auto-cap on and off).
3. Implement the parser and the state machine in `android/core` and `ios/Packages/KernCore`. Both pass the vectors in CI.

### 1.2 Android key grid

1. A custom `View` on a `Canvas`. Own hit-testing with touch slop, multi-touch (a second finger down while the first is still down), key preview or no preview as a setting, long-press popup for alternates, repeating backspace.
2. All colours, radii (key radius 9) and fonts from generated tokens. Key legends use the system font. Themes: Proof (light), Plate (dark), and one more of your choice that obeys the ink rules. Follow system dark mode by default.
3. Haptics: Off, Light, Medium. Optional key sounds: Off, Soft, System. Verify the correct Android feedback constants in current docs.
4. Auto-capitalisation from `EditorInfo.initialCapsMode`. Return-key action from `imeOptions`. Respect `inputType` (email, URL, number, password).
5. **Secure and private fields.** Password input variations and `IME_FLAG_NO_PERSONALIZED_LEARNING` put the keyboard in private mode: no learning, no clipboard strip, no suggestions logging. Show the plain-language note from plan section 3.8 where the AI row will go.
6. Keyboard height and rotation. Test layouts for a small phone and a tablet width.
7. Instrument key-down to drawn-frame latency and write p50 and p95 to a file I can `adb pull`. Give me the PowerShell commands and a results template. Mark "awaiting device result".

### 1.3 Android suggestions and autocorrect

1. Implement the S7 winner (default: trie plus bigram plus edit distance weighted by key-to-key distance). Word list in a compact memory-mapped format. Check and log the licence of every word list.
2. A user dictionary in Room. Learning is off in private mode.
3. Suggestion strip: three slots, typeset with the page face only if the memory and speed budget allows; otherwise the system font. Undo-autocorrect on backspace.
4. Evaluate with the S7 harness. Record keystrokes saved and wrong autocorrections per 1,000 words in `docs/spikes/S7-...`. Do not tune against the test set; keep a held-out half.

### 1.4 Clipboard strip

A strip of recent clipboard entries, stored locally, deletable, off in private mode. Verify current Android clipboard-access rules for the default input method, and log them.

### 1.5 Tone strip and tool row as UI only

Render the strip and row from plan section 3.5. Tone selection changes state and the label's variable-font axes (per S5 verdict) but calls nothing. Tool buttons show "coming soon" in a debug build only. Reduced-motion fallback required.

### 1.6 iOS key grid

1. UIKit key grid in `KernKeyboard`, driven by the same layout JSON. Tokens from the generated Swift file.
2. Next-keyboard key using the current proper API; honour `needsInputModeSwitchKey`.
3. Auto-capitalisation and return-key type from the text document proxy traits.
4. Suggestions with `UITextChecker` and `UILexicon`. Verify both are usable in keyboard extensions; log it. Show up to three suggestions.
5. Full Access off: everything above works. Full Access on adds nothing yet.
6. The debug overlay from Phase 0 stays. Log available memory at launch and every 30 seconds.
7. Haptics: verify whether they need Full Access; log it and handle both cases.

### 1.6b Number and decimal keyboard types (found in Phase 0)

Apple's keyboard guideline, as quoted by developers, requires number and decimal keyboard types. Read guideline 4.4.1 on developer.apple.com first and log the exact current text. Then handle the text document proxy's `keyboardType` values (number pad, decimal pad, phone pad, and the rest) with an appropriate layout, on both platforms where the OS has an equivalent (`inputType` number and phone classes on Android). A public iOS build must not ship without this.

### 1.7 TestFlight external submission (week 3)

Using the S8 notes, prepare the external build for beta app review. Update `docs/ios-one-time-setup.md` if a new step is needed. I submit it; you prepare everything and tell me exactly what to paste where.

## Done means

- Both keyboards type, delete, capitalise, switch layers and show suggestions in English. Private fields behave.
- Shared vectors pass on both platforms in CI.
- Results templates for Android latency and iOS memory are ready for me; no invented numbers anywhere.
- `docs/phase-1-verdict.md`: a list of every quality gap you know about, ranked by how likely a user is to hit it.

## Hand back to me

Daily-driving the Android build for a week and reporting wrong autocorrections. Running latency and memory checklists. The TestFlight submission.

## Report back

Use the format in `CLAUDE.md`.
