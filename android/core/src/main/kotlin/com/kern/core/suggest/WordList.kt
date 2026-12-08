package com.kern.core.suggest

/**
 * A frequency-ranked word list. This is the simplest thing that can answer spike S7 (approach A).
 * It scans linearly, which is fine for a harness over 10k to 50k words and is NOT the shipping engine.
 * Words must be lower case.
 */
class WordList(counts: Map<String, Long>) {
    private val freq: Map<String, Long> = counts
    private val ranked: List<String> = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key }).map { it.key }

    val size: Int get() = ranked.size
    operator fun contains(word: String) = word in freq
    fun frequency(word: String): Long = freq[word] ?: 0L

    /** Top-n completions of [prefix] by frequency, excluding the prefix itself only when it is not a word. */
    fun complete(prefix: String, n: Int = 3): List<String> =
        ranked.asSequence().filter { it.startsWith(prefix) }.take(n).toList()

    /** Candidates within [maxDistance], best first: lower distance wins, ties go to the more frequent word. */
    fun candidates(typed: String, maxDistance: Double, n: Int = 3): List<Pair<String, Double>> =
        ranked.asSequence()
            .map { it to WeightedEditDistance.distance(typed, it, maxDistance) }
            .filter { it.second <= maxDistance }
            .sortedWith(compareBy<Pair<String, Double>> { it.second }.thenByDescending { frequency(it.first) })
            .take(n).toList()
}
