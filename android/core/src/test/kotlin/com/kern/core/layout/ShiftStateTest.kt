package com.kern.core.layout

import com.kern.core.GeneratedVectors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShiftStateTest {
    @Test fun `shared vectors`() {
        assertTrue(GeneratedVectors.shift.size >= 20)
        for (c in GeneratedVectors.shift) {
            val s = ShiftState()
            val upper = ArrayList<Boolean>()
            for (ev in c.events) when (ev.e) {
                "shiftTap" -> s.shiftTap(ev.t)
                "letter" -> upper.add(s.letter())
                "other" -> {}
                "autoCap" -> s.autoCap(ev.v)
                "reset" -> s.reset()
                else -> throw AssertionError("unknown event ${ev.e}")
            }
            assertEquals("${c.name}: uppercase", c.uppercase, upper)
            assertEquals("${c.name}: mode", c.mode, s.mode.name.lowercase())
        }
    }
}
