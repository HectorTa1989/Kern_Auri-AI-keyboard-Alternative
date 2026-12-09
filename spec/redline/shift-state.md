# Shift state machine: the contract

State: `mode` in {lower, shift, caps}, `auto` (true when `shift` came from auto-capitalisation), `lastTap` (ms or none).
Double-tap window: **300 ms, inclusive**.

Events and rules (apply in this order):

- `shiftTap(t)`: `double = lastTap != none && t - lastTap <= 300`; then `lastTap = t`; then
  - if `double` and `mode != caps`: `mode = caps`, `auto = false`
  - else if `mode == caps`: `mode = lower`
  - else if `mode == lower`: `mode = shift`, `auto = false`
  - else (`shift`): `mode = lower`, `auto = false`
- `letter`: result is upper case when `mode != lower`. If `mode == shift`: `mode = lower`, `auto = false`.
- `other` (space, digit, punctuation, return): no change.
- `autoCap(v)`: if `mode == lower` and `v`: `mode = shift`, `auto = true`. If `mode == shift`, `auto` and not `v`:
  `mode = lower`, `auto = false`. Otherwise no change. (Manual shift and caps lock are never touched.)
- `reset` (new field or keyboard shown): `mode = lower`, `auto = false`, `lastTap = none`.
