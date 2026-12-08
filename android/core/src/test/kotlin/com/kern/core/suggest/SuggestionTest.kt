package com.kern.core.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SuggestionTest {
    private val words = WordList(
        mapOf("the" to 1000L, "there" to 400L, "their" to 300L, "this" to 500L, "that" to 600L, "hello" to 200L,
            "help" to 150L, "world" to 100L, "word" to 120L, "meeting" to 90L, "tomorrow" to 80L, "dinner" to 70L)
    )

    @Test fun `adjacent keys are cheaper than random substitutions`() {
        assertEquals(0.6, WeightedEditDistance.distance("hello", "gello"), 1e-9)   // g is next to h
        assertEquals(1.0, WeightedEditDistance.distance("hello", "pello"), 1e-9)   // p is far from h
    }

    @Test fun `transposition costs less than two edits`() {
        assertEquals(0.6, WeightedEditDistance.distance("teh", "the"), 1e-9)
    }

    @Test fun `limit short circuits`() {
        assertEquals(Double.MAX_VALUE, WeightedEditDistance.distance("abcdef", "uvwxyz", 1.0), 0.0)
    }

    @Test fun `known words are left alone and typos are fixed`() {
        val a = Autocorrect(words)
        assertFalse(a.correct("hello").changed)
        assertEquals("the", a.correct("teh").output)
        assertEquals("meeting", a.correct("meeitng").output)
    }

    @Test fun `far words are not forced into the list`() {
        assertFalse(Autocorrect(words).correct("zzzzzz").changed)
    }

    @Test fun `completion is frequency ranked`() {
        assertEquals(listOf("the", "that", "this"), words.complete("th", 3))
    }

    @Test fun `harness is reproducible`() {
        val s = listOf("hello there the meeting tomorrow", "this dinner that world")
        assertEquals(SuggestionHarness.evaluate(words, s, 0.3, 7), SuggestionHarness.evaluate(words, s, 0.3, 7))
    }
}
