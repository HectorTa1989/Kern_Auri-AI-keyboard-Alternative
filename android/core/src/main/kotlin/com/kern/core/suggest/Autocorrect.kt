package com.kern.core.suggest

/** Replace a word that is not in the list with its nearest candidate, if one is close enough. */
class Autocorrect(private val words: WordList, private val maxDistance: Double = 1.2) {
    data class Result(val output: String, val changed: Boolean)

    fun correct(typed: String): Result {
        if (typed.isEmpty() || typed in words) return Result(typed, false)
        val best = words.candidates(typed, maxDistance, 1).firstOrNull() ?: return Result(typed, false)
        return Result(best.first, true)
    }
}
