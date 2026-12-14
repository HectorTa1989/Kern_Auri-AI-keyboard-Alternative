package com.kern.core.net

import com.kern.core.field.FakeField
import com.kern.core.field.FieldKind
import com.kern.core.keyboard.MemoryTextStore
import com.kern.core.keyboard.Tone
import com.kern.core.ledger.Ledger
import com.kern.core.redline.CommitResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakePort(var reply: (TransformRequest) -> String = { it.text }) : GatewayPort {
    val requests = mutableListOf<TransformRequest>()
    var error: GatewayException? = null
    var ledgerCheck: (() -> Unit)? = null
    override fun transform(req: TransformRequest, cancel: Cancel, onEvent: (TransformEvent) -> Unit): TransformResult {
        ledgerCheck?.invoke(); requests.add(req)
        error?.let { throw it }
        return TransformResult(reply(req), 1, 1)
    }
}

class ToolFlowTest {
    private val text = FieldKind.from(FieldKind.TYPE_CLASS_TEXT, 0)
    private class Rig(val gw: FakePort = FakePort(), val queue: MutableList<() -> Unit>? = null) {
        val store = MemoryTextStore(); val ledger = Ledger(store, { 0L })
        val states = mutableListOf<ToolState>()
        val flow = ToolFlow(ledger, gw, { queue?.add(it) ?: it() }, { it() })
        fun run(tool: Tool, f: FakeField, kind: FieldKind, tone: Tone = Tone.TIDY, lang: String? = null) = flow.run(tool, f, kind, tone, lang) { states.add(it) }
    }

    @Test fun `fix returns a redline and applying it fixes the field`() {
        val r = Rig(FakePort { "I think the plan is good" }); val f = FakeField("i think teh plan is god", 5)
        r.run(Tool.FIX, f, text)
        assertEquals(ToolState.Waiting(Tool.FIX, "i think teh plan is god"), r.states[0])
        val s = r.states.last() as ToolState.Redline; assertEquals(3, s.session.hunks.size)
        assertEquals(CommitResult.OK, r.flow.apply(f)); assertEquals("I think the plan is good", f.text)
    }

    @Test fun `the ledger entry exists before the request is made`() {
        val gw = FakePort(); val r = Rig(gw)
        gw.ledgerCheck = { assertEquals(1, r.ledger.recent(5).size); assertEquals("sent", r.ledger.recent(1)[0].outcome) }
        r.run(Tool.FIX, FakeField("hello", 2), text); assertEquals("ok", r.ledger.recent(1)[0].outcome); assertEquals(1, gw.requests.size)
    }

    @Test fun `private fields never reach the gateway or the ledger`() {
        val r = Rig(); val pw = FieldKind.from(FieldKind.TYPE_CLASS_TEXT or FieldKind.TYPE_TEXT_VARIATION_PASSWORD, 0)
        r.run(Tool.FIX, FakeField("secret", 3), pw)
        assertEquals(ToolState.Message("AI is off in password fields."), r.states.last()); assertTrue(r.gw.requests.isEmpty()); assertTrue(r.ledger.recent(5).isEmpty())
    }

    @Test fun `empty and oversize text are handled without a request`() {
        val r = Rig(); r.run(Tool.FIX, FakeField("   ", 1), text)
        assertEquals("Nothing to work on yet. Type or select some text.", (r.states.last() as ToolState.Message).text)
        r.run(Tool.FIX, FakeField("a".repeat(2001), 3), text)
        assertEquals("That text is too long. Select a shorter part.", (r.states.last() as ToolState.Message).text); assertTrue(r.gw.requests.isEmpty())
    }

    @Test fun `rephrase uses the tone's style and translate the chosen language`() {
        val r = Rig(); r.run(Tool.REPHRASE, FakeField("hello there", 2), text, Tone.TIGHT); r.run(Tool.REPHRASE, FakeField("hello there", 2), text, Tone.AS_SAID)
        r.run(Tool.TRANSLATE, FakeField("hello there", 2), text, lang = "vi"); r.run(Tool.TRANSLATE, FakeField("hello there", 2), text)
        assertEquals(listOf("shorter", "clearer", null, null), r.gw.requests.map { it.style }); assertEquals(listOf(null, null, "vi", "en"), r.gw.requests.map { it.targetLang })
    }

    @Test fun `translate gives a replacement that is applied whole`() {
        val r = Rig(FakePort { "xin chao" }); val f = FakeField("hello", 2)
        r.run(Tool.TRANSLATE, f, text, lang = "vi"); assertTrue(r.states.last() is ToolState.Replacement)
        assertEquals(CommitResult.OK, r.flow.apply(f)); assertEquals("xin chao", f.text)
    }

    @Test fun `continue appends one insertion with a space between`() {
        val r = Rig(FakePort { " Let me know if you need anything." }); val f = FakeField("Thanks for your help.", 21)
        r.run(Tool.CONTINUE, f, text); val s = r.states.last() as ToolState.Redline; assertEquals(1, s.session.hunks.size)
        r.flow.apply(f); assertEquals("Thanks for your help. Let me know if you need anything.", f.text)
        val r2 = Rig(FakePort { "Let me know." }); val f2 = FakeField("Thanks.", 7); r2.run(Tool.CONTINUE, f2, text); r2.flow.apply(f2); assertEquals("Thanks. Let me know.", f2.text)
    }

    @Test fun `a result with no changes says so instead of showing an empty redline`() {
        val r = Rig(); r.run(Tool.FIX, FakeField("all fine here", 3), text); assertEquals("Looks good. No changes needed.", (r.states.last() as ToolState.Message).text)
    }

    @Test fun `surrounding whitespace follows the original not the model`() {
        assertEquals("  hello\n", ToolFlow.matchEdges("  hi\n", "\n hello  ")); assertEquals("hello", ToolFlow.matchEdges("hi", " hello\n"))
    }

    @Test fun `a blank answer is a provider error`() {
        val r = Rig(FakePort { "  \n" }); r.run(Tool.FIX, FakeField("hello", 2), text)
        assertEquals("Something went wrong on our side. Try again.", (r.states.last() as ToolState.Message).text)
    }

    @Test fun `gateway errors become the person's message and are recorded`() {
        val r = Rig(); r.gw.error = GatewayException("quota")
        r.run(Tool.FIX, FakeField("hello", 2), text)
        assertEquals("You've used today's free allowance. It resets at midnight.", (r.states.last() as ToolState.Message).text); assertEquals("quota", r.ledger.recent(1)[0].outcome)
        r.gw.error = GatewayException("network", sent = false); r.run(Tool.FIX, FakeField("hello", 2), text)
        assertEquals("Couldn't reach the server. Your text wasn't sent.", (r.states.last() as ToolState.Message).text)
    }

    @Test fun `an answer that arrives after the person moved on is ignored`() {
        val queue = mutableListOf<() -> Unit>(); val r = Rig(FakePort { "HELLO" }, queue)
        r.run(Tool.FIX, FakeField("hello", 2), text)            // request 1 is queued, not yet run
        r.run(Tool.REPHRASE, FakeField("hello", 2), text)       // request 2 replaces it
        queue.toList().forEach { it() }
        assertEquals(1, r.states.count { it is ToolState.Redline }); assertEquals(Tool.REPHRASE, (r.states.last() as ToolState.Redline).tool)
        assertEquals(listOf("cancelled", "ok"), r.ledger.recent(2).reversed().map { it.outcome })
    }

    @Test fun `cancelling clears the state and drops the late answer`() {
        val queue = mutableListOf<() -> Unit>(); val r = Rig(queue = queue)
        r.run(Tool.FIX, FakeField("hello", 2), text); r.flow.cancel(); queue.toList().forEach { it() }
        assertEquals(ToolState.Idle, r.flow.state); assertTrue(r.states.none { it is ToolState.Redline })
    }

    @Test fun `an unexpected exception still ends the waiting state`() {
        val r = Rig(FakePort { throw IllegalStateException("boom with the text inside") })
        r.run(Tool.FIX, FakeField("hello", 2), text)
        assertEquals("Something went wrong on our side. Try again.", (r.states.last() as ToolState.Message).text); assertEquals("provider", r.ledger.recent(1)[0].outcome)
    }

    @Test fun `applying with nothing proposed does nothing`() { val r = Rig(); assertNull(r.flow.apply(FakeField("x", 1))) }

    @Test fun `applying after the person kept typing is refused`() {
        val r = Rig(FakePort { "Hello" }); val f = FakeField("hello", 5); r.run(Tool.FIX, f, text); f.commit("!")
        assertEquals(CommitResult.TEXT_CHANGED, r.flow.apply(f)); assertEquals("hello!", f.text)
    }

    @Test fun `context goes along only when there is some`() {
        val r = Rig(); r.run(Tool.FIX, FakeField("hello", 2), text); assertNull(r.gw.requests[0].before); assertFalse(r.ledger.recent(1)[0].context)
        r.run(Tool.FIX, FakeField("Intro\nhello", 8), text); assertEquals("Intro\n", r.gw.requests[1].before); assertTrue(r.ledger.recent(1)[0].context)
    }
}
