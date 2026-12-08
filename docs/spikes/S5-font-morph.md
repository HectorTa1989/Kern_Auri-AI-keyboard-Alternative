# S5: is the variable-font tone morph smooth on the Redmi 10?

**Status: code written, never compiled, no result measured. Awaiting device result.**

## Question

Animating Anybody's `wdth` and `wght` on the selected tone label: does it hold the display's frame rate on the
Redmi 10? If not, do five pre-built instances cross-faded do better?

## Facts checked

Anybody is SIL OFL 1.1; axes `wdth` 50 to 150 and `wght` 100 to 900 (Google Fonts METADATA and OFL.txt, fetched
2026-12-07). The font file is bundled as `android/app/src/main/res/font/anybody_vf.ttf`; its licence text is in
`licenses/Anybody-OFL.txt`.

## Code

`android/app/.../FontMorphSpike.kt`. Open Kern, tap **S5: font morph test**.

- **Mode A, continuous:** a new typeface (new `FontVariation` settings) for every animation step. Simple, and
  possibly expensive. That is what is being measured.
- **Mode B, two static instances cross-faded.** The plan's fallback. Only two instances here (tight and as said);
  five would be built the same way.
- Frame intervals come from `Choreographer`. The screen shows p50, p95 and max for the active mode.

## How to run

1. Open the S5 screen. Note the refresh rate shown at the top.
2. Mode A: let it run 30 seconds. Tap **Read frame intervals**. Record.
3. Tap the mode line to switch to Mode B. Run 30 seconds. Record.

## Results (fill in)

Display refresh rate: ___ Hz. Nominal frame period: ___ ms.

| Mode | n | p50 ms | p95 ms | max ms | Looks smooth? |
|------|---|--------|--------|--------|---------------|
| A continuous | | | | | |
| B cross-fade | | | | | |

## Pass criteria

p95 frame interval no more than about 1.2 times the nominal period, and no visible stutter.

## Verdict: ______  (A, B, or neither)

## If both fail

Drop the morph to a discrete weight change per tone, keep the strip's meaning with colour and label only.
