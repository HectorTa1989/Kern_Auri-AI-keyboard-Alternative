# S4: does ML Kit GenAI work from an InputMethodService?

**Status: deferred. Nothing was built.**

Recorded from Google's ML Kit GenAI documentation (checked 2026-12-07 via search; see verification-log):

- On-device GenAI APIs (Gemini Nano through AICore) are available on a limited, named device list.
  The Redmi 10 is not a flagship and is not expected to be on it. Check the current list before assuming.
- Inference is permitted only when the app is the top foreground application; otherwise the API reports
  background use as blocked. Whether an `InputMethodService` counts is unknown. That is this spike's question.

Do this only if you can borrow a supported phone. Until then the cloud path is the only path.
