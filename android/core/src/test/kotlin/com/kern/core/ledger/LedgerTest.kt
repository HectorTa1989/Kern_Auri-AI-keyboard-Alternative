package com.kern.core.ledger

import com.kern.core.keyboard.MemoryTextStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerTest {
    private val hour = 3600_000L
    @Test fun `records before the request and updates the outcome`() {
        var now = 1000L; val store = MemoryTextStore(); val l = Ledger(store, { now })
        val id = l.begin("fix", 12, context = true, memory = false, exactText = "hello there")
        assertEquals("sent", l.recent(1)[0].outcome); assertTrue(store.text!!.contains("hello there"))
        l.finish(id, "ok"); assertEquals("ok", l.recent(1)[0].outcome)
    }
    @Test fun `most recent first`() {
        var now = 0L; val l = Ledger(MemoryTextStore(), { now })
        l.begin("fix", 1, false, false, null); now = 5; l.begin("translate", 2, false, false, null)
        assertEquals(listOf("translate", "fix"), l.recent(10).map { it.task })
    }
    @Test fun `exact text is dropped after 24 hours but the entry stays`() {
        var now = 0L; val store = MemoryTextStore(); val l = Ledger(store, { now })
        l.begin("fix", 5, false, false, "secret words")
        now = 25 * hour; l.purge()
        val e = l.recent(1)[0]; assertNull(e.sentText); assertEquals(5, e.chars); assertTrue(!store.text!!.contains("secret"))
    }
    @Test fun `entries older than 30 days go`() {
        var now = 0L; val l = Ledger(MemoryTextStore(), { now }); l.begin("fix", 1, false, false, null)
        now = 31 * 24 * hour; l.purge(); assertTrue(l.recent(5).isEmpty())
    }
    @Test fun `can be set not to keep exact text at all`() {
        val store = MemoryTextStore(); val l = Ledger(store, { 0L }, storeExactText = false); l.begin("fix", 5, false, false, "secret"); assertTrue(!store.text!!.contains("secret"))
    }
    @Test fun `survives a restart and purges on load`() {
        var now = 0L; val store = MemoryTextStore(); Ledger(store, { now }).begin("fix", 5, true, true, "words")
        now = 30 * hour; val again = Ledger(store, { now }); val e = again.recent(1)[0]
        assertEquals("fix", e.task); assertTrue(e.context && e.memory); assertNull(e.sentText)
    }
    @Test fun `special characters survive storage`() {
        val store = MemoryTextStore(); val l = Ledger(store, { 0L }); l.begin("fix", 3, false, false, "line\n\"quote\" \uD83D\uDE00")
        assertEquals("line\n\"quote\" \uD83D\uDE00", Ledger(store, { 0L }).recent(1)[0].sentText)
    }
    @Test fun `clear removes everything`() { val store = MemoryTextStore(); val l = Ledger(store, { 0L }); l.begin("fix", 1, false, false, "x"); l.clear(); assertTrue(Ledger(store, { 0L }).recent(5).isEmpty()) }
}
