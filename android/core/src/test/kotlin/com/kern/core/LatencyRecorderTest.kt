package com.kern.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LatencyRecorderTest {
    @Test fun `nearest rank percentiles on 1 to 100`() {
        val r = LatencyRecorder()
        for (i in 1..100) r.record("k", i.toDouble())
        assertEquals(50.0, r.percentile("k", 50.0)!!, 0.0)
        assertEquals(95.0, r.percentile("k", 95.0)!!, 0.0)
        assertEquals(100.0, r.percentile("k", 100.0)!!, 0.0)
    }

    @Test fun `single sample is every percentile`() {
        val r = LatencyRecorder(); r.record("k", 7.5)
        assertEquals(7.5, r.percentile("k", 50.0)!!, 0.0)
        assertEquals(7.5, r.percentile("k", 95.0)!!, 0.0)
    }

    @Test fun `unknown label has no percentile`() {
        assertNull(LatencyRecorder().percentile("nope", 50.0))
    }

    @Test fun `csv has header and one row per label`() {
        val r = LatencyRecorder(); r.record("a", 1.0); r.record("b", 2.0)
        val lines = r.toCsv().trim().lines()
        assertEquals("label,count,p50_ms,p95_ms,max_ms", lines[0])
        assertEquals(3, lines.size)
    }

    @Test(expected = IllegalArgumentException::class) fun `negative sample rejected`() {
        LatencyRecorder().record("k", -1.0)
    }
}
