package com.kern.core.keyboard

import com.kern.core.layout.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyGeometryTest {
    private val rows = Layouts.all.getValue("en-qwerty").layers.getValue("letters")
    private val rects = KeyGeometry.layout(rows, 10.0, 1000f, 400f, gap = 8f, padding = 4f)

    @Test fun `every key gets a rectangle inside the board`() {
        assertEquals(rows.sumOf { it.keys.size }, rects.size)
        for (r in rects) { assertTrue(r.left >= 0 && r.right <= 1000f && r.top >= 0 && r.bottom <= 400f); assertTrue(r.right > r.left && r.bottom > r.top) }
    }
    @Test fun `ten letters share the top row evenly`() {
        val top = rects.filter { it.row == 0 }
        assertEquals(10, top.size)
        val w = top.map { it.right - it.left }; assertTrue(w.max() - w.min() < 0.01f)
    }
    @Test fun `a hit on a key returns that key`() {
        val q = rects.first { (it.key as? CharKey)?.c == "q" }
        assertEquals("q", ((KeyGeometry.hit(rects, q.centerX, (q.top + q.bottom) / 2)!!.key) as CharKey).c)
    }
    @Test fun `a touch in the gap between keys goes to the nearer key, never nowhere`() {
        val q = rects.first { (it.key as? CharKey)?.c == "q" }; val w = rects.first { (it.key as? CharKey)?.c == "w" }
        val mid = (q.right + w.left) / 2
        assertNotNull(KeyGeometry.hit(rects, mid, (q.top + q.bottom) / 2))
        assertEquals("q", ((KeyGeometry.hit(rects, mid - 0.5f, (q.top + q.bottom) / 2)!!.key) as CharKey).c)
        assertEquals("w", ((KeyGeometry.hit(rects, mid + 0.5f, (q.top + q.bottom) / 2)!!.key) as CharKey).c)
    }
    @Test fun `a touch outside the board snaps to the nearest edge key`() {
        assertEquals(0, KeyGeometry.hit(rects, -50f, -50f)!!.row)
        assertEquals(rows.size - 1, KeyGeometry.hit(rects, 5000f, 5000f)!!.row)
    }
    @Test fun `a touch between rows goes to the closer row`() {
        val r0 = rects.filter { it.row == 0 }; val r1 = rects.filter { it.row == 1 }
        val boundary = (r0.maxOf { it.bottom } + r1.minOf { it.top }) / 2
        assertEquals(0, KeyGeometry.hit(rects, 500f, boundary - 1f)!!.row); assertEquals(1, KeyGeometry.hit(rects, 500f, boundary + 1f)!!.row)
    }
    @Test fun `spacers are never hit`() {
        val pad = KeyGeometry.layout(Layouts.all.getValue("number-pad").layers.getValue("pad"), 3.0, 300f, 400f)
        val spacer = pad.first { it.key is SpacerKey }
        assertFalse(KeyGeometry.hit(pad, spacer.centerX, (spacer.top + spacer.bottom) / 2)!!.key is SpacerKey)
    }
    @Test fun `inset rows are shifted`() {
        val a = rects.first { (it.key as? CharKey)?.c == "a" }; val q = rects.first { (it.key as? CharKey)?.c == "q" }
        assertTrue(a.left > q.left)
    }
    @Test fun `empty input gives nothing`() { assertNull(KeyGeometry.hit(emptyList(), 1f, 1f)); assertTrue(KeyGeometry.layout(emptyList(), 10.0, 100f, 100f).isEmpty()) }
}

class SuggesterTest {
    private val s = Suggester(Fixtures.words, null, Fixtures.bigrams)
    @Test fun `corrects typos and keeps case`() {
        assertEquals("the", s.correction("teh")); assertEquals("The", s.correction("Teh")); assertEquals("THE", s.correction("TEH"))
    }
    @Test fun `leaves known words, short words, and words with odd characters alone`() {
        assertNull(s.correction("hello")); assertNull(s.correction("x")); assertNull(s.correction("abc123")); assertNull(s.correction("e-mail")); assertNull(s.correction("zzzzzz"))
    }
    @Test fun `apostrophes count as letters`() { assertEquals("don't", s.correction("dont")); assertNull(s.correction("don't")) }
    @Test fun `empty prefix gives next words or the common fallback`() {
        assertEquals(listOf("same", "best"), s.suggest("", "the").map { it.text })
        assertEquals(listOf("the", "to", "i"), s.suggest("", null).map { it.text })
        assertEquals(listOf("the", "to", "i"), s.suggest("", "unknownword").map { it.text })
    }
    @Test fun `a prefix gives the typed word first and at most three`() {
        val out = s.suggest("th", null); assertEquals("th", out[0].text); assertTrue(out.size <= 3)
    }
    @Test fun `a typo gets corrections ahead of completions`() {
        val out = s.suggest("teh", null); assertEquals(Suggestion.Kind.TYPED, out[0].kind); assertEquals("the", out[1].text); assertEquals(Suggestion.Kind.CORRECTION, out[1].kind)
    }
    @Test fun `suggestions keep the typed capitalisation`() { assertTrue(s.suggest("Th", null).drop(1).all { it.text.first().isUpperCase() }) }
    @Test fun `trusted user words are offered and are not corrected`() {
        val u = UserDictionary(MemoryTextStore()); u.observe("kernel"); u.observe("kernel")
        val su = Suggester(Fixtures.words, u)
        assertNull(su.correction("kernel")); assertTrue(su.suggest("ker", null).any { it.text == "kernel" })
    }
}

class UserDictionaryTest {
    @Test fun `trusts a word after two sightings and not before`() {
        val u = UserDictionary(MemoryTextStore()); u.observe("Zork"); assertFalse(u.contains("zork")); u.observe("zork"); assertTrue(u.contains("ZORK"))
    }
    @Test fun `persists and reloads`() {
        val store = MemoryTextStore(); UserDictionary(store).apply { add("quill") }
        assertTrue(UserDictionary(store).contains("quill"))
    }
    @Test fun `ignores very short and very long words`() {
        val u = UserDictionary(MemoryTextStore()); u.add("a"); u.add("x".repeat(41)); assertFalse(u.contains("a")); assertFalse(u.contains("x".repeat(41)))
    }
    @Test fun `forget and clear`() {
        val store = MemoryTextStore(); val u = UserDictionary(store); u.add("one"); u.add("two"); u.forget("one")
        assertFalse(u.contains("one")); assertTrue(u.contains("two")); u.clear(); assertFalse(UserDictionary(store).contains("two"))
    }
    @Test fun `reads the dev dictionaries`() {
        var d: java.io.File? = java.io.File(".").canonicalFile
        while (d != null && !java.io.File(d, "spec/dictionary").exists()) d = d.parentFile
        val dir = java.io.File(d ?: throw AssertionError("spec/dictionary not found"), "spec/dictionary")
        val w = Dictionaries.words(java.io.File(dir, "en-dev-words.tsv").readLines().asSequence())
        assertTrue(w.size > 300); assertTrue("the" in w)
        val b = Dictionaries.bigrams(java.io.File(dir, "en-dev-bigrams.tsv").readLines().asSequence())
        assertTrue(b.getValue("thank").contains("you"))
    }
}
