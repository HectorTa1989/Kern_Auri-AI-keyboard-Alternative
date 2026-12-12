package com.kern.core.redline

import com.kern.core.field.Capture
import com.kern.core.field.FakeField
import com.kern.core.field.TextContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedlineSessionTest {
    private fun session(f: FakeField, revised: String) = RedlineSession((TextContext.capture(f) as Capture.Ok).target, revised)

    @Test fun `accept all fixes the paragraph in the field`() {
        val f = FakeField("Intro\ni think teh plan is god\nOutro", 12)
        val s = session(f, "I think the plan is good")
        assertEquals(3, s.hunks.size); assertEquals("Accept all", s.primaryLabel())
        assertEquals(CommitResult.OK, s.commit(f)); assertEquals("Intro\nI think the plan is good\nOutro", f.text)
    }
    @Test fun `choosing individual hunks applies only those`() {
        val f = FakeField("i think teh plan is god", 5)
        val s = session(f, "I think the plan is good")
        s.toggle(1); assertEquals("Apply 1", s.primaryLabel()); assertTrue(s.isAccepted(1)); assertFalse(s.isAccepted(0))
        s.commit(f); assertEquals("i think the plan is god", f.text)
    }
    @Test fun `toggling twice un-chooses and out of range is ignored`() {
        val f = FakeField("i think teh plan", 3); val s = session(f, "I think the plan")
        s.toggle(0); s.toggle(0); s.toggle(99); assertEquals(0, s.acceptedCount); assertEquals("Accept all", s.primaryLabel())
    }
    @Test fun `commit refuses when the person kept typing`() {
        val f = FakeField("hello teh world", 8); val s = session(f, "hello the world")
        f.commit("!"); val typed = f.text
        assertEquals(CommitResult.TEXT_CHANGED, s.commit(f)); assertEquals(typed, f.text)
    }
    @Test fun `an unchanged result has no hunks`() { val f = FakeField("all fine here", 3); assertTrue(session(f, "all fine here").unchanged) }
    @Test fun `a heavy rewrite is flagged`() {
        val f = FakeField("Can you send me the file", 3); assertTrue(session(f, "Please forward the document when ready").heavy)
    }
    @Test fun `works on a selection`() {
        val f = FakeField("say teh word now", 4).also { it.selEnd = 7 }
        val s = session(f, "the"); s.commit(f); assertEquals("say the word now", f.text)
    }
    @Test fun `continue appends as one insertion`() {
        val f = FakeField("Thanks for your help.", 21); val t = (TextContext.capture(f) as Capture.Ok).target
        val s = RedlineSession(t, t.original + " Let me know if you need anything.")
        assertEquals(1, s.hunks.size); assertEquals(0, s.hunks[0].delCount)
        s.commit(f); assertEquals("Thanks for your help. Let me know if you need anything.", f.text)
    }
    @Test fun `translation replaces and refuses on change`() {
        val f = FakeField("hello world", 3); val t = (TextContext.capture(f) as Capture.Ok).target
        val r = ReplaceSession(t, "xin chao the gioi"); assertEquals(CommitResult.OK, r.commit(f)); assertEquals("xin chao the gioi", f.text)
        val f2 = FakeField("hello world", 3); val t2 = (TextContext.capture(f2) as Capture.Ok).target; f2.commit("x")
        assertEquals(CommitResult.TEXT_CHANGED, ReplaceSession(t2, "bad").commit(f2))
    }
    @Test fun `emoji in the original survive`() {
        val f = FakeField("hey \uD83D\uDE00 teh plan", 4); val s = session(f, "Hey \uD83D\uDE00 the plan"); s.commit(f)
        assertEquals("Hey \uD83D\uDE00 the plan", f.text)
    }
}
