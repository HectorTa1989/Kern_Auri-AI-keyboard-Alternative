package com.kern.core.net

import com.kern.core.GeneratedVectors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SseParserTest {
    @Test fun `shared vectors`() {
        assertTrue(GeneratedVectors.sse.size >= 20)
        for (c in GeneratedVectors.sse) {
            val p = SseParser()
            val got = c.chunks.flatMap { p.feed(it) }
            assertEquals(c.name, c.events, got)
        }
    }
}
