# S1: can the iOS keyboard drive a mic session held by the app?

**Status: code written, never compiled, no result measured. Awaiting device result.**

## Question

Keyboard extensions can't capture audio (Apple's archived keyboard documentation says custom keyboards have no
microphone access; developer forum threads agree). So the containing app holds the mic and the keyboard sends
start and stop. Does that survive switching between host apps, for a 5-minute window, 20 times?

## What this spike tests, and what it does not

Tests: **option 1** from plan section 4.4, the person opens Kern, starts a mic window, switches back, and the
keyboard toggles recording. Does not test: the keyboard launching the app (option 3, review-risky) or a Control
Center or widget start (option 2). Audio is discarded; only a level is measured. No transcription.

## Code

- App: `ios/Kern/MicSession.swift`, `ContentView.swift`. States off, ready, recording. Heartbeat every second.
- Keyboard: `ios/KernKeyboard/MicBridge.swift`, `KeyboardViewController.swift`. Mic key toggles; state older
  than 3.5 s shows as "app not running".
- IPC: `ios/Packages/KernCore/.../IPC.swift`, vectors in `spec/vectors/ipc-v1.json` (15 cases).
- Logs: `logs/app.log` and `logs/keyboard.log` in the App Group. The debug key on the keyboard shows both.

## How to run (iPhone, TestFlight build)

1. Install from TestFlight. Enable Kern with Full Access (`docs/ios-one-time-setup.md`, step 7).
2. Open Kern. Pick 5 min. Tap **Open mic window**. Allow the microphone when asked.
3. Go to Notes. Select Kern. Tap **mic**, wait 2 seconds, tap **mic** again. That is one cycle.
4. Repeat for 20 cycles total: 7 in Notes, 7 in Safari's address bar or a search field, 6 in a messaging app.
5. Back in Kern, read the log. Each `command ... latencyMs=` line is command-to-app delay.
6. Also try, and note what happens: lock the phone for 30 seconds and unlock; take a phone call or play a
   Siri request; leave the window open past 5 minutes; swipe Kern away in the app switcher.

## Results (fill in)

| Cycle | Host app | Keyboard showed state change? | latencyMs (from app.log) | Notes |
|-------|----------|-------------------------------|--------------------------|-------|
| 1 | Notes | | | |
| ... | | | | |

| Event | What happened |
|-------|---------------|
| Phone locked 30 s | |
| Call or Siri | |
| Window elapsed at 5 min | |
| App swiped away | Keyboard shows "Open Kern and start a mic window" within ___ s? |

## Pass criteria (plan section 7.1)

20 of 20 cycles complete across three host apps, command-to-app latency under 1 s, and the app is not killed
during the window.

## Verdict: ______

## If it fails

iOS v1 dictation happens inside the app, with an Insert button in the keyboard. Android keeps in-keyboard dictation.
