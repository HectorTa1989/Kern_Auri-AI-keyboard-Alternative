package com.kern.core.redline

import com.kern.core.GeneratedVectors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class RedlineTest {
    @Test fun `tokenizer vectors`() {
        assertTrue(GeneratedVectors.tokenize.size >= 20)
        for (c in GeneratedVectors.tokenize) assertEquals(c.name, c.tokens, Redline.tokenize(c.text))
    }

    @Test fun `diff vectors`() {
        assertTrue(GeneratedVectors.diff.size >= 30)
        for (c in GeneratedVectors.diff) {
            val r = Redline.diff(c.original, c.revised)
            assertEquals("${c.name}: hunks", c.hunks, r.hunks)
            assertEquals("${c.name}: heavy", c.heavy, r.heavy)
        }
    }

    @Test fun `accept all gives the revision and reject all gives the original`() {
        for (c in GeneratedVectors.diff) {
            val r = Redline.diff(c.original, c.revised)
            assertEquals("${c.name}: accept all", Redline.normalize(c.revised), Redline.apply(c.original, r.hunks, r.hunks.indices.toSet()))
            assertEquals("${c.name}: reject all", Redline.normalize(c.original), Redline.apply(c.original, r.hunks, emptySet()))
        }
    }

    @Test fun `accepting one hunk leaves the others alone`() {
        val r = Redline.diff("i think teh plan is god", "I think the plan is good")
        assertEquals(3, r.hunks.size)
        assertEquals("i think the plan is god", Redline.apply("i think teh plan is god", r.hunks, setOf(1)))
        assertEquals("I think teh plan is good", Redline.apply("i think teh plan is god", r.hunks, setOf(0, 2)))
    }

    @Test fun `hunks are ordered and never overlap`() {
        for (c in GeneratedVectors.diff) {
            var end = 0
            for (h in Redline.diff(c.original, c.revised).hunks) {
                assertTrue("${c.name}: overlap", h.at >= end)
                end = h.at + h.delCount
            }
        }
    }

    @Test fun `random edits keep the round trip invariants`() {
        val rnd = Random(1234)
        val pool = listOf("the", "plan", "is", "good", "teh", "I", "i", "caf\u00E9", "don't", "e-mail", "very", "bad", "idea", "\uD83D\uDE00", "Hello,", "world.", "\u65E5\u672C", "\u0645\u0631\u062D\u0628\u0627", "ch\u00E0o", "5pm")
        repeat(500) {
            val words = MutableList(1 + rnd.nextInt(14)) { pool[rnd.nextInt(pool.size)] }
            val original = words.joinToString(" ")
            repeat(1 + rnd.nextInt(4)) {
                when (rnd.nextInt(4)) {
                    0 -> if (words.isNotEmpty()) words.removeAt(rnd.nextInt(words.size))
                    1 -> words.add(rnd.nextInt(words.size + 1), pool[rnd.nextInt(pool.size)])
                    2 -> if (words.isNotEmpty()) words[rnd.nextInt(words.size)] = pool[rnd.nextInt(pool.size)]
                    else -> if (words.isNotEmpty()) { val i = rnd.nextInt(words.size); words[i] = words[i].uppercase() }
                }
            }
            val revised = words.joinToString(" ")
            val r = Redline.diff(original, revised)
            assertEquals("accept all: [$original] -> [$revised]", Redline.normalize(revised), Redline.apply(original, r.hunks, r.hunks.indices.toSet()))
            assertEquals("reject all: [$original] -> [$revised]", Redline.normalize(original), Redline.apply(original, r.hunks, emptySet()))
        }
    }
}
