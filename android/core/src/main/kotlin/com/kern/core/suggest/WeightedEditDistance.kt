package com.kern.core.suggest

/**
 * Damerau-Levenshtein with keyboard-aware costs: insert/delete 1.0, substitute 1.0 (0.6 for adjacent keys),
 * adjacent transposition 0.6. Returns early once every cell in a row exceeds [limit].
 */
object WeightedEditDistance {
    const val INSERT_DELETE = 1.0
    const val SUBSTITUTE = 1.0
    const val SUBSTITUTE_ADJACENT = 0.6
    const val TRANSPOSE = 0.6

    fun distance(a: String, b: String, limit: Double = Double.MAX_VALUE): Double {
        if (a == b) return 0.0
        val n = a.length
        val m = b.length
        if (kotlin.math.abs(n - m) * INSERT_DELETE > limit) return Double.MAX_VALUE
        var prev2 = DoubleArray(m + 1)
        var prev = DoubleArray(m + 1) { it * INSERT_DELETE }
        var cur = DoubleArray(m + 1)
        for (i in 1..n) {
            cur[0] = i * INSERT_DELETE
            var rowMin = cur[0]
            for (j in 1..m) {
                val sub = when {
                    a[i - 1] == b[j - 1] -> 0.0
                    KeyDistance.adjacent(a[i - 1], b[j - 1]) -> SUBSTITUTE_ADJACENT
                    else -> SUBSTITUTE
                }
                var best = minOf(prev[j] + INSERT_DELETE, cur[j - 1] + INSERT_DELETE, prev[j - 1] + sub)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) best = minOf(best, prev2[j - 2] + TRANSPOSE)
                cur[j] = best
                if (best < rowMin) rowMin = best
            }
            if (rowMin > limit) return Double.MAX_VALUE
            val t = prev2; prev2 = prev; prev = cur; cur = t
        }
        return prev[m]
    }
}
