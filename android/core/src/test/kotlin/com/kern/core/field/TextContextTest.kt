package com.kern.core.field

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A text field in memory with a cursor or a selection, behaving like InputConnection. */
open class FakeField(var text: String, var selStart: Int, var selEnd: Int = selStart, var caps: Boolean = false) : FieldAccess {
    override fun textBeforeCursor(n: Int) = text.substring(maxOf(0, selStart - n), selStart)
    override fun textAfterCursor(n: Int) = text.substring(selEnd, minOf(text.length, selEnd + n))
    override fun selectedText(): String? = if (selEnd > selStart) text.substring(selStart, selEnd) else null
    override fun commit(text: String) { this.text = this.text.substring(0, selStart) + text + this.text.substring(selEnd); selStart += text.length; selEnd = selStart }
    override fun deleteAroundCursor(before: Int, after: Int) { text = text.substring(0, selStart - before) + text.substring(selEnd + after); selStart -= before; selEnd = selStart }
    override fun capsNow() = caps
}

class TextContextTest {
    private fun ok(c: Capture) = (c as? Capture.Ok)?.target ?: throw AssertionError("expected a target, got $c")

    @Test fun `a selection wins over the paragraph`() {
        val f = FakeField("Hello big world", 6, 9)
        val t = ok(TextContext.capture(f))
        assertEquals(Target.Kind.SELECTION, t.kind); assertEquals("big", t.original); assertEquals("Hello ", t.contextBefore); assertEquals(" world", t.contextAfter)
    }
    @Test fun `with no selection it takes the paragraph around the cursor`() {
        val f = FakeField("First line.\nSecond lin here.\nThird.", 22)
        val t = ok(TextContext.capture(f))
        assertEquals(Target.Kind.PARAGRAPH, t.kind); assertEquals("Second lin here.", t.original)
        assertEquals(10, t.beforeLen); assertEquals(6, t.afterLen)
        assertEquals("First line.\n", t.contextBefore); assertEquals("\nThird.", t.contextAfter)
    }
    @Test fun `blank text is empty and oversize text is refused`() {
        assertEquals(Capture.Empty, TextContext.capture(FakeField("   ", 1)))
        assertEquals(Capture.Empty, TextContext.capture(FakeField("", 0)))
        assertEquals(Capture.TooLong, TextContext.capture(FakeField("a".repeat(2001), 5)))
        assertTrue(TextContext.capture(FakeField("a".repeat(2000), 5)) is Capture.Ok)
        assertEquals(Capture.TooLong, TextContext.capture(FakeField("x " + "b".repeat(2100), 0, 2100)))
    }
    @Test fun `limits count characters, not UTF-16 units`() {
        assertTrue(TextContext.capture(FakeField("\uD83D\uDE00".repeat(2000), 10)) is Capture.Ok)
        assertEquals(Capture.TooLong, TextContext.capture(FakeField("\uD83D\uDE00".repeat(2001), 10)))
    }
    @Test fun `commit replaces a selection`() {
        val f = FakeField("Hello big world", 6, 9)
        val t = ok(TextContext.capture(f))
        assertTrue(TextContext.commit(f, t, "small")); assertEquals("Hello small world", f.text)
    }
    @Test fun `commit replaces the whole paragraph in one go, emoji included`() {
        val f = FakeField("Intro\nhey \uD83D\uDE00 teh plan\nOutro", 14)
        val t = ok(TextContext.capture(f))
        assertEquals("hey \uD83D\uDE00 teh plan", t.original)
        assertTrue(TextContext.commit(f, t, "Hey \uD83D\uDE00 the plan")); assertEquals("Intro\nHey \uD83D\uDE00 the plan\nOutro", f.text)
    }
    @Test fun `commit refuses when the text changed since the capture`() {
        val f = FakeField("Hello teh world", 8)
        val t = ok(TextContext.capture(f))
        f.commit("x")      // the person typed a character
        val before = f.text
        assertFalse(TextContext.commit(f, t, "Hello the world")); assertEquals(before, f.text)
    }
    @Test fun `commit refuses when the cursor moved`() {
        val f = FakeField("Hello teh world", 8)
        val t = ok(TextContext.capture(f))
        f.selStart = 3; f.selEnd = 3
        assertFalse(TextContext.commit(f, t, "Hello the world")); assertEquals("Hello teh world", f.text)
    }
    @Test fun `commit refuses when a selection was replaced by a different one`() {
        val f = FakeField("one two three", 0, 3)
        val t = ok(TextContext.capture(f))
        f.selStart = 4; f.selEnd = 7
        assertFalse(TextContext.commit(f, t, "ONE")); assertEquals("one two three", f.text)
    }
    @Test fun `context is trimmed to 500 characters`() {
        val f = FakeField("a".repeat(900) + "\nmid\n" + "b".repeat(900), 903)
        val t = ok(TextContext.capture(f))
        assertEquals("mid", t.original); assertEquals(500, t.contextBefore.length); assertEquals(500, t.contextAfter.length)
    }
}
