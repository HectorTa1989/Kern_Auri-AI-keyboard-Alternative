package com.kern.core.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardHistoryTest {
    @Test fun `newest first, deduplicated, capped`() {
        val h = ClipboardHistory(max = 3)
        for (t in listOf("a", "b", "c", "d")) h.add(t)
        assertEquals(listOf("d", "c", "b"), h.items())
        h.add("b"); assertEquals(listOf("b", "d", "c"), h.items())
    }
    @Test fun `ignores blank and oversize text and trims`() {
        val h = ClipboardHistory(maxChars = 5)
        assertFalse(h.add("   ")); assertFalse(h.add("toolong")); assertTrue(h.add("  ok  ")); assertEquals(listOf("ok"), h.items())
    }
    @Test fun `remove and clear`() { val h = ClipboardHistory(); h.add("a"); h.add("b"); h.remove("a"); assertEquals(listOf("b"), h.items()); h.clear(); assertTrue(h.items().isEmpty()) }
}
