package com.kern.core.actions

import com.kern.core.GeneratedVectors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class ProposalLifecycleTest {
    private fun event(name: String) = when (name) {
        "shown" -> ProposalEvent.SHOWN; "holdCompleted" -> ProposalEvent.HOLD_COMPLETED; "holdCancelled" -> ProposalEvent.HOLD_CANCELLED
        "rejected" -> ProposalEvent.REJECTED; "sourceOn" -> ProposalEvent.SOURCE_ON; "sourceOff" -> ProposalEvent.SOURCE_OFF
        "permissionGranted" -> ProposalEvent.PERMISSION_GRANTED; "permissionDenied" -> ProposalEvent.PERMISSION_DENIED
        "executorOk" -> ProposalEvent.EXECUTOR_OK; "executorFailed" -> ProposalEvent.EXECUTOR_FAILED
        "backgrounded" -> ProposalEvent.BACKGROUNDED; "resumed" -> ProposalEvent.RESUMED; "retry" -> ProposalEvent.RETRY
        "restarted" -> ProposalEvent.RESTARTED; "expire" -> ProposalEvent.EXPIRE
        else -> throw AssertionError("unknown event $name")
    }
    private fun perm(name: String) = Permission.valueOf(name.uppercase())

    @Test fun `shared scenarios`() {
        assertTrue(GeneratedVectors.lifecycle.size >= 30)
        for (c in GeneratedVectors.lifecycle) {
            val m = ProposalLifecycle(perm(c.permission), c.sourceEnabled)
            val effects = c.events.mapNotNull { m.handle(event(it)) }.map { if (it == Effect.EXECUTE) "execute" else "requestPermission" }
            assertEquals("${c.name}: effects", c.effects, effects)
            val state = m.state.name.lowercase().split('_').mapIndexed { i, w -> if (i == 0) w else w.replaceFirstChar { it.uppercase() } }.joinToString("")
            assertEquals("${c.name}: state", c.state, state)
        }
    }

    /** Runs one sequence and checks every invariant from spec/actions/lifecycle.md. Returns the first violation, or null. */
    private fun violation(perm: Permission, src: Boolean, seq: IntArray, events: Array<ProposalEvent>): String? {
        val m = ProposalLifecycle(perm, src)
        var executes = 0
        var approvedWhilePending = false
        var abandoned = false
        var anyHold = false
        var anyEffect = false
        for (i in seq) {
            val e = events[i]
            val before = m.state
            val terminalBefore = m.isTerminal
            val srcBefore = m.sourceEnabled
            val permBefore = m.permission
            if (e == ProposalEvent.HOLD_COMPLETED) { anyHold = true; if (before == ProposalState.PENDING) approvedWhilePending = true }
            val fx = m.handle(e)
            if (fx != null) anyEffect = true
            if (fx == Effect.EXECUTE) {
                executes++
                val sourceNow = m.sourceEnabled
                val permNow = m.permission
                if (executes > 1) return "execute emitted twice"
                if (!approvedWhilePending) return "execute without an approval"
                if (!sourceNow) return "execute with the source off"
                if (permNow != Permission.GRANTED) return "execute without the permission"
                if (abandoned) return "execute after reject, expire or block"
            }
            if (terminalBefore && m.state != before) return "terminal state changed"
            if (m.state in setOf(ProposalState.REJECTED, ProposalState.EXPIRED, ProposalState.BLOCKED) && executes == 0) abandoned = true
            if (terminalBefore && fx != null) return "terminal state emitted an effect"
            if (e in setOf(ProposalEvent.BACKGROUNDED, ProposalEvent.RESUMED, ProposalEvent.RETRY) && (fx != null || m.state != before)) return "$e changed something"
            if (srcBefore && permBefore == Permission.GRANTED && false) return "unreachable"
        }
        if (!anyHold && anyEffect) return "effect without any approval"
        return null
    }

    @Test fun `every sequence of up to five events keeps the invariants`() {
        val events = ProposalEvent.values()
        val contexts = listOf(Permission.UNKNOWN, Permission.GRANTED, Permission.DENIED).flatMap { p -> listOf(true, false).map { p to it } }
        var count = 0L
        for (maxLen in 1..5) {
            val seq = IntArray(maxLen)
            val total = Math.pow(events.size.toDouble(), maxLen.toDouble()).toLong()
            for (n in 0 until total) {
                var x = n
                for (k in 0 until maxLen) { seq[k] = (x % events.size).toInt(); x /= events.size }
                for ((p, s) in contexts) {
                    val v = violation(p, s, seq, events)
                    if (v != null) throw AssertionError("$v: perm=$p src=$s events=${seq.map { events[it] }}")
                    count++
                }
            }
        }
        assertTrue("checked $count sequences", count > 4_000_000)
    }

    @Test fun `long random sequences keep the invariants`() {
        val events = ProposalEvent.values()
        val rnd = Random(2026)
        repeat(200_000) {
            val seq = IntArray(40) { rnd.nextInt(events.size) }
            val p = Permission.values()[rnd.nextInt(3)]
            val v = violation(p, rnd.nextBoolean(), seq, events)
            if (v != null) throw AssertionError("$v: perm=$p events=${seq.map { events[it] }}")
        }
    }

    @Test fun `the executor is reachable at all`() {
        val m = ProposalLifecycle(Permission.GRANTED, true)
        assertEquals(null, m.handle(ProposalEvent.SHOWN))
        assertEquals(Effect.EXECUTE, m.handle(ProposalEvent.HOLD_COMPLETED))
    }
}
