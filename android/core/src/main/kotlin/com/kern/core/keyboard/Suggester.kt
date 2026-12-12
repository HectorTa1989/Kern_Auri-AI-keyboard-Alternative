package com.kern.core.keyboard

import com.kern.core.suggest.WordList

data class Suggestion(val text: String, val kind: Kind) { enum class Kind { TYPED, CORRECTION, COMPLETION, NEXT } }

/** Pure functions over a word list: three suggestions for the strip, a correction for a finished word. */
class Suggester(
    private val words: WordList,
    private val user: UserDictionary? = null,
    private val bigrams: Map<String, List<String>> = emptyMap(),
    private val maxDistance: Double = 1.2,
) {
    private val fallbackNext = listOf("the", "to", "i")

    fun known(lower: String) = lower in words || user?.contains(lower) == true

    private fun completions(lower: String, n: Int): List<String> {
        val own = words.complete(lower, n + 1)
        val mine = user?.trustedWords()?.keys?.filter { it.startsWith(lower) && it != lower } ?: emptyList()
        return (mine + own).filter { it != lower }.distinct().take(n)
    }

    fun suggest(prefix: String, previousWord: String?): List<Suggestion> {
        if (prefix.isEmpty()) {
            val next = bigrams[previousWord?.lowercase()] ?: fallbackNext
            return next.take(3).map { Suggestion(it, Suggestion.Kind.NEXT) }
        }
        val lower = prefix.lowercase()
        val out = ArrayList<Suggestion>()
        out.add(Suggestion(prefix, Suggestion.Kind.TYPED))
        val comps = completions(lower, 3).map { Suggestion(matchCase(prefix, it), Suggestion.Kind.COMPLETION) }
        val fixes = if (known(lower)) emptyList() else words.candidates(lower, maxDistance, 2).map { Suggestion(matchCase(prefix, it.first), Suggestion.Kind.CORRECTION) }
        // Alternate completion, correction, completion... so a half-typed word still shows what it is likely to become,
        // and a typo still shows its fix, instead of one kind crowding out the other.
        for (i in 0 until maxOf(comps.size, fixes.size)) { comps.getOrNull(i)?.let(out::add); fixes.getOrNull(i)?.let(out::add) }
        return out.distinctBy { it.text }.take(3)
    }

    /** The replacement for a finished word, or null to leave it alone. Case follows what was typed. */
    fun correction(typed: String): String? {
        if (typed.length < 2 || typed.any { !(it.isLetter() || it == '\'' || it == '\u2019') }) return null
        val lower = typed.lowercase()
        if (known(lower)) return null
        val best = words.candidates(lower, maxDistance, 1).firstOrNull() ?: return null
        return matchCase(typed, best.first)
    }

    companion object {
        fun matchCase(typed: String, word: String): String = when {
            typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() } -> word.uppercase()
            typed.first().isUpperCase() -> word.replaceFirstChar { it.uppercase() }
            else -> word
        }
    }
}
