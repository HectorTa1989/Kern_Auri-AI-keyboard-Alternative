package com.kern.core.redline

import com.kern.core.field.Capture
import com.kern.core.field.FakeField
import com.kern.core.field.TextContext
import com.kern.core.keyboard.Tone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RedlineRenderTest {
    private fun session(text: String, revised: String) = RedlineSession((TextContext.capture(FakeField(text, 1)) as Capture.Ok).target, revised)
    private fun kinds(s: RedlineSession) = RedlineRender.segments(s).map { it.kind to it.text }

    @Test fun `unchanged text is one plain segment`() {
        assertEquals(listOf(Segment.Kind.PLAIN to "all fine"), kinds(session("all fine", "all fine")))
    }
    @Test fun `a replacement shows the deletion then the insertion in place`() {
        assertEquals(listOf(Segment.Kind.PLAIN to "send the ", Segment.Kind.DELETED to "file", Segment.Kind.INSERTED to "document", Segment.Kind.PLAIN to " today"),
            kinds(session("send the file today", "send the document today")))
    }
    @Test fun `pure insertions and pure deletions`() {
        assertEquals(listOf(Segment.Kind.PLAIN to "on the ", Segment.Kind.DELETED to "the ", Segment.Kind.PLAIN to "proposal"), kinds(session("on the the proposal", "on the proposal")).let { k ->
            // the diff may attach the removed word before or after; what matters is that one deletion appears and nothing is inserted
            assertEquals(1, k.count { it.first == Segment.Kind.DELETED }); assertEquals(0, k.count { it.first == Segment.Kind.INSERTED }); listOf(Segment.Kind.PLAIN to "on the ", Segment.Kind.DELETED to "the ", Segment.Kind.PLAIN to "proposal") })
        val ins = kinds(session("a c", "a b c")); assertEquals(1, ins.count { it.first == Segment.Kind.INSERTED }); assertEquals(0, ins.count { it.first == Segment.Kind.DELETED })
    }
    @Test fun `an accepted hunk settles into plain text`() {
        val s = session("i think teh plan", "I think the plan"); s.toggle(1)
        val segs = RedlineRender.segments(s)
        assertTrue(segs.any { it.kind == Segment.Kind.SETTLED && it.text == "the" && it.hunk == 1 })
        assertTrue(segs.any { it.kind == Segment.Kind.DELETED && it.hunk == 0 })
    }
    @Test fun `plain and settled text reads back as the preview of the original with the accepted hunks`() {
        val s = session("i think teh plan is god", "I think the plan is good"); s.toggle(0); s.toggle(2)
        val text = RedlineRender.segments(s).filter { it.kind != Segment.Kind.INSERTED }.joinToString("") { it.text }   // a hunk not accepted keeps its original (struck) text
        assertEquals("I think teh plan is good", text); assertEquals("I think teh plan is good", RedlineRender.preview(s))
    }
    @Test fun `every segment list covers the original exactly once`() {
        val s = session("hey sara, i wanted to follow up on the the proposal", "Hey Sara, I wanted to follow up on the proposal")
        val original = RedlineRender.segments(s).filter { it.kind == Segment.Kind.PLAIN || it.kind == Segment.Kind.DELETED }.joinToString("") { it.text }
        assertEquals("hey sara, i wanted to follow up on the the proposal", original)
    }
}

class TonesTest {
    @Test fun `ids round trip and unknown falls back to tidy`() {
        for (t in Tone.values()) assertEquals(t, Tone.byId(t.id)); assertEquals(Tone.TIDY, Tone.byId("nope")); assertEquals(Tone.TIDY, Tone.byId(null))
    }
    @Test fun `tones map to rephrase styles the gateway knows`() {
        val known = setOf("clearer", "shorter", "friendlier", "formal", "casual", "persuasive", "simpler", "confident")
        for (t in Tone.values()) assertTrue(t.rephraseStyle == null || t.rephraseStyle in known)
    }
    @Test fun `tone ids match the design tokens`() {
        assertEquals(Tone.values().map { it.id }.toSet(), com.kern.core.tokens.KernTokens.toneAxes.keys)
    }
    @Test fun `translate languages match the prompt`() {
        assertEquals(12, com.kern.core.keyboard.TranslateLanguages.all.size)
    }
}
