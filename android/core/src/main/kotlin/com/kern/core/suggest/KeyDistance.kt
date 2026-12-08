package com.kern.core.suggest

/** QWERTY neighbours, used to make a slip to an adjacent key cheaper than a random substitution. */
object KeyDistance {
    private val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val pos: Map<Char, Pair<Int, Int>> =
        rows.flatMapIndexed { r, row -> row.mapIndexed { c, ch -> ch to (r to c) } }.toMap()

    fun adjacent(a: Char, b: Char): Boolean {
        val pa = pos[a] ?: return false
        val pb = pos[b] ?: return false
        return a != b && kotlin.math.abs(pa.first - pb.first) <= 1 && kotlin.math.abs(pa.second - pb.second) <= 1
    }

    fun neighbours(a: Char): List<Char> = pos.keys.filter { adjacent(a, it) }
}
