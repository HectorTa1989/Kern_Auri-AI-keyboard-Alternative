# S3: does Compose in the IME work and stay fast on the Redmi 10?

**Status: code written, never compiled, no result measured. Awaiting device result.**

## Question

Can a `ComposeView` live inside an `InputMethodService` (with the three ViewTree owners set by hand), and does
key feedback stay within one frame on the Redmi 10?

## Code

`android/ime/.../KernIme.kt` implements `LifecycleOwner`, `ViewModelStoreOwner` and `SavedStateRegistryOwner`,
sets them on the IME window's decor view, and hosts `ProbePanel` (Compose) above `ProbeKeyboardView` (Canvas).

Two numbers are recorded, in milliseconds, by `LatencyRecorder`:

- `touch_to_ondraw`: `MotionEvent.eventTime` to the start of `onDraw`. CPU side only, not display time.
- `frame_total`: `FrameMetrics.TOTAL_DURATION` for frames within 300 ms after a touch.

Neither is photon latency. They are comparable between builds and phones, which is what this spike needs.

## How to run (Windows PowerShell, Redmi 10)

```powershell
# 1. Install the APK (from the CI artifact `kern-debug-apk`, or a local build)
adb install -r app-debug.apk

# 2. On the phone: open Kern, "Turn on Kern", then "Choose Kern as the active keyboard"
# 3. Tap the Try it field. Tap the "a" key about 100 times at a normal pace, then a few backspaces.
#    Tap the tone labels in the Compose strip a few times to prove it recomposes.
# 4. Open Kern again and tap "Show S3 latency summary". Or pull the CSV the keyboard wrote:
adb exec-out run-as com.kern.app cat files/s3-latency.csv
```

## Results (fill in)

| Label | n | p50 ms | p95 ms | max ms |
|-------|---|--------|--------|--------|
| touch_to_ondraw | | | | |
| frame_total | | | | |

Also note: does the Compose strip render? Does tapping a tone label change its weight? Any crash on first show or
after hiding and re-showing the keyboard? Display refresh rate: ___ Hz (S5 screen shows it).

## Pass criteria

Compose renders and recomposes. `frame_total` p95 within one frame period of the display (16.7 ms at 60 Hz,
11.1 ms at 90 Hz). If the display is 90 Hz, say which target you used.

## Verdict: ______

## If it fails

Build the panels with plain `View`s. The key grid is already a plain `View`.
