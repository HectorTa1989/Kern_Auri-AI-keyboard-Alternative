# Phase 3: dictation (weeks 10 to 13)

**Depends on:** Phase 2 and the S1 verdict. **Read first:** `CLAUDE.md`, `docs/spikes/S1-*.md`, plan sections 3.6, 4.4, 4.5, 5.2, 8.1.

## Mission

Tap the mic in any app, speak, and get text in the tone you chose, with a baseline that honestly shows whether the microphone is open. Android records inside the keyboard. iOS records in the app and the keyboard displays and inserts.

## Ground rules for this phase

- No private APIs. No detecting or returning to the host app. Follow the S1 verdict for how the iOS session starts; if S1 failed or is still "awaiting device result", ask me before building the iOS half.
- Audio is never stored on the server and never logged. Transcripts are never logged.
- The mic indicator and the baseline must never disagree. If the mic is open, the baseline shows it.
- Ask me which ASR provider to use, with verified current pricing, latency and streaming support. Build a provider interface plus a mock; wire one real adapter after I choose.

## Tasks, in order

### 3.1 Gateway: `WS /v1/dictate`

1. Add to `openapi.yaml` (or an adjacent AsyncAPI note): binary frames of 16 kHz mono PCM16; server events `partial`, `final`, `cleaned`, `error`.
2. Auth with the session JWT. Per-session limits: max duration, max bytes. Quota checks by audio seconds. Close with a clear code at the limit.
3. Tone behaviour from plan section 5.2: As said (no LLM pass), Tidy, Tight, Easy, Formal. The cleanup runs as a streaming pass with prompts in `spec/prompts/dictation-*.yaml`. Keep fillers out, keep the final version of a self-correction, format numbers, times and lists.
4. Personal vocabulary: accept a short list in the session start message; pass to the ASR as hints and to the cleanup prompt. Cap its length.
5. Tests with a mock ASR and mock LLM. A test asserts no audio or text reaches a logger.

### 3.2 Android dictation

1. `DictationEngine` in `core`: `AudioRecord` at 16 kHz mono, a small on-device voice activity detector (choose one, verify its licence and size, log it), WebSocket streaming of 100 to 200 ms chunks, partial text shown in a preview strip with a cyan bar, and **one commit** on stop. Keep the raw transcript for the session so a tap on "As said" swaps the committed text back.
2. Permission flow: the IME can't show the dialog, so launch a transparent permission activity on the first mic tap and return cleanly to the host app.
3. The baseline: absent when the mic is off, a live cyan line when open. Reduced-motion variant.
4. Personal vocabulary screen (add, edit, delete). Names from contacts only if I enable that and the person grants it.
5. No network: show "Couldn't reach the server. Your text wasn't sent." and offer to save the recording to the Library (schema stub only; the Library comes in Phase 4).
6. Interruptions: phone call, another app taking the mic, keyboard hidden mid-recording, screen off. Define and implement each.

### 3.3 iOS dictation (the containing-app pattern)

1. Session holder in the app: `AVAudioSession` and `AVAudioEngine`, background audio mode, a "mic ready" window with a setting (default 5 minutes; choices 1, 5, 15, 30 minutes, with a clear explanation of the system mic indicator). Verify the exact audio session category and options in current docs.
2. IPC: a Darwin notification for signalling plus an App Group file for payloads. Define the message format in `spec/` (start, stop, cancel, partial, final, state, error) with versioned vectors for encode and decode; both sides must pass them.
3. Keyboard side: the mic key toggles recording when the window is open; if it isn't, show the plain-copy instruction ("Dictation needs Kern open once. Tap Start, then switch back.") with the baseline absent. Inserts text with the document proxy on `final`.
4. Starting the session: implement exactly the path the S1 verdict supports. Optionally add a Control Center control or widget to start the window; verify current API names before using them.
5. Handle interruptions (calls, Siri, route changes, another app's audio), system suspension and the app being killed. When the app dies, the keyboard must notice within a few seconds and show the off state.
6. Needs Full Access; if it's off, say so plainly in the keyboard and never nag.

### 3.4 Measurement harness

On both platforms log, per dictation: stop-to-first-partial, stop-to-final, stop-to-commit, tone, audio seconds, outcome. Write to a local file. Provide the 20-cycle test script across three host apps with a results template. Mark "awaiting device result".

### 3.5 Quotas and cost visibility

Show remaining free dictation time in the keyboard's settings screen. Do not build the paywall yet.

## Done means

- Android: dictation works in at least three host apps, in all five tones, with undo to "As said".
- iOS: the full path works according to the S1 verdict, or the documented fallback is implemented.
- Gateway tests pass. IPC vectors pass on both sides.
- Measurement harness and test scripts are ready for me. No invented numbers.
- `docs/phase-3-verdict.md` listing what broke in interruptions and what is still fragile.

## Hand back to me

ASR provider and keys. Running the 20-cycle tests on the Redmi 10 and iPhone 13 Pro. Reporting how it feels when switching apps.

## Report back

Use the format in `CLAUDE.md`.
