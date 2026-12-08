# Phase 4: the app (weeks 14 to 17)

**Depends on:** Phases 2 and 3. **Read first:** `CLAUDE.md`, plan sections 3.4 to 3.6, 4.5, 4.7, 5.4, 5.5.

## Mission

Build the companion app: Ask as a document (typeset answer blocks, no chat bubbles), personas, visible memory, and a Library for recordings, transcripts, summaries and Markdown notes. Add Ask to the keyboard.

## Ground rules for this phase

- Answers are a closed set of typed blocks rendered natively. No WebViews for answers. Unknown blocks fall back to a paragraph.
- Memory is local and visible. The person can see, edit, switch off and delete every fact. "Without using my memory" skips it.
- Navigation has three destinations only: Ask, Library, Keyboard.
- No cards. Structure comes from ink bars, whitespace and the single "slip" element reserved for things awaiting approval (used in Phase 5).
- Ask me before choosing a PDF or Markdown library; prefer platform APIs.

## Tasks, in order

### 4.1 Answer blocks (spec first)

1. `spec/blocks/schema.json` with block types `paragraph`, `steps`, `compare`, `chart`, `table`, `place`, `proposal`. `proposal` renders as a placeholder until Phase 5.
2. `spec/vectors/blocks.json`: valid blocks, malformed blocks, unknown types, oversize inputs, nested edge cases. Parsers on both platforms pass all vectors; invalid input never crashes.
3. Renderers per platform following plan section 3.4: `steps` is a true numbered sequence; `compare` is a typeset table with a left ink bar; `chart` uses the token colours with labels and patterns so colour isn't the only signal (draw simple bar and line charts yourself; verify before adding any chart library, and log its licence).

### 4.2 `POST /v1/ask`

1. Stateless: the client sends the transcript, mode (`auto`, `fast`, `think`), persona id, the memory profile (or none), and optional attached note excerpts. Streams text deltas and completed blocks, then `done`.
2. The model is prompted to answer in the block schema. Validate server-side; if invalid, retry once, then return a single paragraph.
3. Routing for `auto` in a small, documented function (task length, question type). "Think longer" and "Show as blocks" are re-asks with an explicit mode.
4. Five personas as short system prompts in `spec/prompts/personas/`. Propose five names and one-line descriptions, then wait for my pick.
5. Quotas and kill switch reuse Phase 2 machinery. Still no bodies in logs.

### 4.3 Ask screen (app)

1. Each exchange is a section of one document. The person's line has a small cyan bar and system-face text; the answer is set in the page face, Key colour.
2. Under any answer: "Think longer" and "Show as blocks". Streaming text uses the registration wait state when idle longer than 400 ms.
3. Composer at the bottom: text field, mic (reuses Phase 3 dictation in-app), attach (a Library note). No sparkle glyphs anywhere.
4. Empty state and error copy from plan section 3.8, same voice.

### 4.4 Ask in the keyboard

A compact answer: one block, with Insert and Copy. Context: selected text or clipboard if the person allows. In secure fields it's disabled. Each call writes a ledger entry.

### 4.5 Memory

1. Local `MemoryFact`: text, source (which chat, when), created, enabled. A Memory screen to edit, switch off and delete. A "remember that..." request creates a fact and shows a small undo chip under the reply. Correcting a fact retires the old one.
2. A short profile (aim under about 500 tokens) is built from enabled facts and sent with Ask unless "without using my memory" is in the question. Record in the ledger whether memory was included.

### 4.6 Library: record, transcribe, summarise

1. Recording: Android foreground service with a notification; iOS background audio mode. Opus or AAC (verify platform encoders and log). Interrupted recordings are saved, not lost.
2. `POST /v1/transcribe/jobs`: signed upload (verify the storage option and its cost; ask me before enabling anything that bills), job id, status polling, transcript with timestamped segments. Speaker labels only if the chosen provider supports them; otherwise omit the field.
3. Chunked, resumable upload on both platforms. Retries survive process death (WorkManager on Android; background `URLSession` on iOS).
4. Transcript view in the page face with tap-to-seek. Summary templates (meeting notes, checklist, summary) as prompts in `spec/prompts/`.
5. Audio is deleted from the server after the job completes; test it.

### 4.7 Notes

1. Markdown notes with headings, checklists and links. Android: `BasicTextField` with a `VisualTransformation`; iOS: `UITextView` with TextKit 2 attributes. Tables and images are v1.x; don't build them.
2. Dictate into a note using the Phase 3 engine.
3. Export: Markdown and PDF using platform APIs. Test a long note and non-Latin text.

### 4.8 Library screen (proof sheet)

A grid of typeset thumbnails: title in the voice face at a size where it reads as texture, first lines in the page face. Search by text. No icon-and-row list.

### 4.9 Storage and sync

1. Android: Room, encrypted with a key held in the Keystore (verify current guidance; the Jetpack Security-Crypto library has been deprecated, so don't depend on it without checking).
2. iOS: Core Data with `NSPersistentCloudKitContainer`, sensitive fields as encrypted values where supported. Verify and log the current behaviour, including what happens when iCloud is off.
3. No cross-platform sync in v1. Say so in the settings screen.

## Done means

- Block parsers pass all vectors on both platforms. Ask works end to end with auto, think and block modes.
- Memory screen matches what is actually sent (verify against the ledger).
- A recording becomes a transcript, a summary and a note, and exports to Markdown and PDF.
- `docs/phase-4-verdict.md`: known gaps, and what I should test by hand over a full day of real use.

## Hand back to me

Persona picks, storage and ASR billing decisions, and a full day of real use.

## Report back

Use the format in `CLAUDE.md`.
