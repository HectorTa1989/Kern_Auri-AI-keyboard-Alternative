# S7: which suggestion approach for Android?

**Status: approach A harness written and its logic tested. No evaluation run. Approaches B and C not written up.**

## What exists

`android/core/src/main/kotlin/com/kern/core/suggest/`:

- `KeyDistance` (QWERTY neighbours), `WeightedEditDistance` (adjacent-key substitution 0.6, transposition 0.6,
  insert/delete/other substitution 1.0), `WordList` (frequency-ranked, linear scan), `Autocorrect`,
  `SuggestionHarness`.
- `SuggestionTest.kt`: 7 tests, run and passing (with the core tests: 12 of 12 under kotlinc 2.3.10; the Gradle
  run is not done).
- `spec/evals/typing-sentences.txt`: **104** everyday messages. The prompt asked for 200. Add your own typical
  messages to reach 200 and, importantly, to hold out half untouched while you tune.

## What the harness measures

It injects reproducible typos (adjacent swap, neighbour-key substitution, dropped letter) into known-good
sentences at a set rate, runs autocorrect, and reports: typos fixed, typos missed, **wrong corrections per 1,000
words**, and **keystrokes saved by top-3 completion**.

## Why there are no results

There is no shipping word list yet. A word list must be frequency-ranked, large enough, and licensed for a
closed-source commercial app. I did not pick one, because I could not verify a licence in this session. Running the
harness on a tiny list would produce numbers that mean nothing: names and slang absent from the list look like typos,
which inflates wrong corrections.

## Next step

Choose a word list and check its licence (and any share-alike terms). Then run:

```kotlin
val metrics = SuggestionHarness.evaluate(WordList(counts), sentences, typoRate = 0.06, seed = 42)
```

## Approaches B and C

Not written. Candidates to evaluate and licence-check from primary sources before any code is copied or reused:
AOSP's keyboard engine, FlorisBoard, and a custom engine over your own corpus. **Do not assume any licence here;
read each repository's LICENSE.** GPL-licensed code cannot go into this closed-source app.

## Verdict: ______
