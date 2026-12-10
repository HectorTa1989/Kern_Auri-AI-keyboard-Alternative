# Proposal lifecycle: the contract

The device-side rule behind "an action never runs without approval". One machine per proposal id. Pure logic, no UI,
no OS calls: the executor is called only when the machine returns the `execute` effect.

**Context** (changes independently of the state): `permission` is `unknown`, `granted` or `denied`; `sourceEnabled` is a
boolean (the allowed-sources switch for this action's source).

**States:** `pending`, `awaitingPermission`, `executing`, and the terminal `done`, `failed`, `rejected`, `expired`, `blocked`.
Terminal states never change and never emit an effect.

**Events:** `shown`, `holdCompleted` (the press-and-hold finished, or the accessible Approve action was used),
`holdCancelled`, `rejected`, `sourceOn`, `sourceOff`, `permissionGranted`, `permissionDenied`, `executorOk`,
`executorFailed`, `backgrounded`, `resumed`, `retry`, `restarted` (the process was killed and the state reloaded), `expire`.

**Effects:** `execute`, `requestPermission`.

## Rules

1. `permissionGranted` / `permissionDenied` set the context's permission in every state. `sourceOn` / `sourceOff` set
   `sourceEnabled` in every state.
2. `pending`:
   - `holdCompleted`: if the source is off, go to `blocked`. Else by permission: `granted` go to `executing` and emit
     `execute`; `denied` go to `blocked`; `unknown` go to `awaitingPermission` and emit `requestPermission`.
   - `rejected` goes to `rejected`. `expire` goes to `expired`. `sourceOff` goes to `blocked`.
   - Everything else does nothing.
3. `awaitingPermission`:
   - `permissionGranted`: if the source is on, go to `executing` and emit `execute`; else `blocked`.
   - `permissionDenied` goes to `blocked`. `sourceOff` goes to `blocked`.
   - `rejected` goes to `rejected`. `expire` goes to `expired`. `restarted` goes back to `pending` (the approval is lost, so the person
     must approve again).
   - Everything else does nothing.
4. `executing`: `executorOk` goes to `done`, `executorFailed` goes to `failed`, `restarted` goes to `failed` (the outcome is
   unknown and the action is never re-run; the executor checks the proposal id before writing). `sourceOff` and
   `rejected` do nothing, because the action is already in flight. Everything else does nothing.
5. `backgrounded`, `resumed` and `retry` never change state or emit effects, in any state.

## Invariants (checked exhaustively in the tests)

- `execute` is emitted at most once per proposal.
- `execute` is only ever emitted when a `holdCompleted` arrived while the state was `pending`, the source was on and
  the permission was `granted` at that moment.
- A sequence with no `holdCompleted` emits no effect at all.
- After `rejected`, `expired` or `blocked`, `execute` is never emitted.
- Terminal states never change.
