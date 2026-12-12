package com.kern.core.keyboard

import com.kern.core.suggest.WordList

/** Reads the tab-separated dictionary files in spec/dictionary. Lines starting with # are comments. */
object Dictionaries {
    fun words(lines: Sequence<String>): WordList {
        val m = LinkedHashMap<String, Long>()
        for (l in lines) {
            if (l.isBlank() || l.startsWith("#")) continue
            val p = l.split('\t'); if (p.size < 2) continue
            val c = p[1].trim().toLongOrNull() ?: continue
            m[p[0].trim().lowercase()] = c
        }
        return WordList(m)
    }

    fun bigrams(lines: Sequence<String>): Map<String, List<String>> {
        val m = LinkedHashMap<String, List<String>>()
        for (l in lines) {
            if (l.isBlank() || l.startsWith("#")) continue
            val p = l.split('\t'); if (p.size < 2) continue
            m[p[0].trim().lowercase()] = p[1].split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        }
        return m
    }
}
