package com.kern.core.suggest

import java.util.Random

/**
 * Spike S7 harness. Injects reproducible typos into known-good sentences, runs the autocorrect over them,
 * and counts what a user would feel: wrong corrections, missed typos, and keystrokes saved by completion.
 *
 * Read the results with care: they are only as meaningful as the word list and the sentences. Words missing
 * from the list (names, slang) look like typos to the engine, so a thin list inflates "wrong corrections".
 */
object SuggestionHarness {
    data class Metrics(
        val words: Int,
        val typosInjected: Int,
        val typosFixed: Int,
        val typosMissed: Int,
        val wrongCorrections: Int,       // a correct word changed, or a typo changed to a different wrong word
        val keystrokesTyped: Int,
        val keystrokesSavedByCompletion: Int,
    ) {
        val wrongCorrectionsPer1000Words: Double get() = if (words == 0) 0.0 else wrongCorrections * 1000.0 / words
        val fixRate: Double get() = if (typosInjected == 0) 0.0 else typosFixed.toDouble() / typosInjected
        val completionSavingRate: Double get() = if (keystrokesTyped == 0) 0.0 else keystrokesSavedByCompletion.toDouble() / keystrokesTyped
    }

    fun injectTypo(word: String, rnd: Random): String {
        if (word.length < 3) return word
        return when (rnd.nextInt(3)) {
            0 -> { val i = rnd.nextInt(word.length - 1); word.substring(0, i) + word[i + 1] + word[i] + word.substring(i + 2) }
            1 -> { val i = rnd.nextInt(word.length); val nb = KeyDistance.neighbours(word[i]); if (nb.isEmpty()) word else word.substring(0, i) + nb[rnd.nextInt(nb.size)] + word.substring(i + 1) }
            else -> { val i = rnd.nextInt(word.length); word.removeRange(i, i + 1) }
        }
    }

    /** Sentences are split on spaces; punctuation and case are stripped before testing. */
    fun evaluate(words: WordList, sentences: List<String>, typoRate: Double = 0.06, seed: Long = 42, completionN: Int = 3): Metrics {
        val rnd = Random(seed)
        val auto = Autocorrect(words)
        var n = 0; var injected = 0; var fixed = 0; var missed = 0; var wrong = 0; var typed = 0; var saved = 0
        for (s in sentences) for (raw in s.lowercase().split(' ')) {
            val w = raw.filter { it in 'a'..'z' || it == '\'' }
            if (w.isEmpty()) continue
            n++
            val isTypo = rnd.nextDouble() < typoRate
            val input = if (isTypo) injectTypo(w, rnd) else w
            val hasTypo = input != w
            if (hasTypo) injected++
            val out = auto.correct(input)
            when {
                hasTypo && out.output == w -> fixed++
                hasTypo && !out.changed -> missed++
                out.changed && out.output != w -> wrong++
            }
            if (!hasTypo) { // completion saving: shortest prefix after which the intended word is in the top-n
                typed += w.length
                val k = (1..w.length).firstOrNull { words.complete(w.substring(0, it), completionN).contains(w) } ?: w.length
                saved += w.length - k
            }
        }
        return Metrics(n, injected, fixed, missed, wrong, typed, saved)
    }
}
