# Phase 5: actions (weeks 18 to 19)

**Depends on:** Phase 4. **Read first:** `CLAUDE.md`, plan sections 3.5, 3.6, 4.7, 4.8, 5.4.

## Mission

Let the assistant do things: add a calendar event, set a reminder, look up a contact. The model only proposes. The person approves with a press and hold. The device executes. The server never touches the calendar, reminders or contacts.

## Ground rules for this phase

- **An action never runs without approval.** Not on retry, not on resume, not in a background task. A unit test with a fake executor proves it.
- The stamp (press and hold) needs an accessible alternative: an explicit "Approve" action exposed to TalkBack and VoiceOver, and to switch control. Never rely on the gesture alone.
- Ask me before adding any OAuth connector. Gmail and Notion are out of scope for this phase.
- Every proposal and every outcome writes a ledger entry.

## Tasks, in order

### 5.1 Tool schemas (spec first)

1. `spec/tools/calendar.create.json`, `reminder.create.json`, `contact.lookup.json`, with strict JSON Schemas (types, required fields, length limits, time format with explicit offset).
2. `spec/vectors/tools.json`: valid calls, missing fields, bad dates, ambiguous times ("Friday" with no date context), time zones and daylight-saving edges, and hostile strings. Parsers and validators on both platforms pass the vectors.
3. The model is told the person's locale, time zone and current date and time in the prompt, supplied by the client.

### 5.2 Gateway

Extend `/v1/ask` with tool definitions and `tool_call` events (with `needs_approval: true`) and a continuation call where the client returns tool results. Keep it stateless. Multi-step flows are a sequence of proposals, each approved on its own. Add a cap on steps per request.

### 5.3 The proposal slip and the stamp

1. A yellow slip with 2 px corners showing exactly what will happen (title, date and time in the person's format, calendar or list name). Hold about 600 ms to approve; the slip fills as you hold; a firm haptic on completion. Releasing early cancels the hold.
2. Reduced-motion variant: no fill animation, same hold, same haptic.
3. Accessible alternative as above. Test with TalkBack and VoiceOver and give me the checklist.
4. A "Reject" action beside it. Multi-step flows use real numbered steps because this is a true sequence.
5. After approval, the slip settles into Key text with the outcome ("Added to Calendar").

### 5.4 Executors

| Action | Android | iOS |
|--------|---------|-----|
| Calendar event | `CalendarContract` with the calendar permissions | EventKit |
| Reminder | Local notification via `AlarmManager`, with exact-alarm permission handling verified in current docs | EventKit reminders |
| Contact lookup | `ContactsContract` | Contacts framework |

1. Verify each API and each permission model in current official docs and log them. On iOS, use the narrowest calendar access that works (verify the current write-only option).
2. Permission flow: ask in context, explain why, handle denial with a plain next step. Never ask for a permission before it is needed.
3. Idempotency: a retry after a crash can't create a duplicate event; use a stable proposal id and check before writing.
4. Contact lookup is read-only and returns only the fields needed; it never sends the full contact list to the server, only what the person chose to include in the prompt.

### 5.5 Allowed sources screen

Settings lists Calendar, Reminders and Contacts with a switch each. Turning a source off stops it immediately, including a proposal already waiting. A plain sentence under each says what the assistant can see and do.

### 5.6 Keyboard integration

Ask in the keyboard can show a slip. If the proposal needs more room than the keyboard has, show the slip in a sheet. Secure fields still disable Ask.

### 5.7 Tests

Fake executors for unit tests. A table-driven test that every path (normal, retry, resume, background, source-switched-off, denied permission) either shows a slip or does nothing. No path executes silently.

## Done means

- Calendar, reminder and contact flows work end to end on both platforms.
- The "never without approval" tests pass on both.
- Revoking a source stops it immediately.
- The accessibility checklist is ready for me to run.
- `docs/phase-5-verdict.md`: what's fragile (time parsing, permissions on Xiaomi's skin, exact alarms), ranked.

## Hand back to me

Running the TalkBack and VoiceOver checklist, and testing time zone edge cases on both phones.

## Report back

Use the format in `CLAUDE.md`.
