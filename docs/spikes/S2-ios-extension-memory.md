# S2: does the iOS keyboard stay inside its memory cap?

**Status: instrumentation written, never compiled, no result measured. Awaiting device result.**

## Question

Developer reports put the keyboard extension cap around 30 to 48 MB; Apple does not publish it. How close does the
Phase 0 keyboard get, and how much room is left for the tone strip and redline sheet?

## Instrumentation

`DebugOverlayView.memorySnapshot()` returns `availMB` (`os_proc_available_memory()`, what the extension may still
allocate) and `footprintMB` (`phys_footprint` from `task_info`, what the limit is measured against). They are
logged at launch, every 30 seconds, and when the overlay opens. `availMB + footprintMB` is a rough estimate of the
cap on this device.

Both APIs are used from memory of Apple's headers and have not been compiled. If either fails to build, fix the
call and note it in `docs/verification-log.md`.

## How to run

1. Install, enable Kern with Full Access. Open Notes, select Kern.
2. Type for a minute. Open the overlay (debug key). Copy the log into the table.
3. Leave the keyboard up for 5 minutes. Copy the log again.
4. Switch away and back ten times. Copy again.

## Results (fill in)

| Moment | availMB | footprintMB | Estimated cap (sum) |
|--------|---------|-------------|---------------------|
| Launch | | | |
| After 1 min typing | | | |
| After 5 min | | | |
| After 10 switches | | | |

## Pass criteria

Footprint stays flat across the 10 switches (no growth), and `availMB` at launch is large enough that adding
the tone strip and redline sheet stays under the estimated cap with a margin you are comfortable with.
Phase 0 sets no absolute number; decide the margin from your own measurement.

## Verdict: ______

## If it fails

Cut SwiftUI panels from the extension, shrink the font subset, simplify the layout. `KernDesignTokens` already
keeps SwiftUI out of the extension.
