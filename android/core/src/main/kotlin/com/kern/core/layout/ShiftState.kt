package com.kern.core.layout

enum class ShiftMode { LOWER, SHIFT, CAPS }

/** Implements spec/redline/shift-state.md. Pure, no Android types. */
class ShiftState {
    var mode: ShiftMode = ShiftMode.LOWER
        private set
    var auto: Boolean = false
        private set
    private var lastTap: Long? = null

    fun shiftTap(t: Long) {
        val last = lastTap
        val double = last != null && t - last <= DOUBLE_TAP_MS
        lastTap = t
        when {
            double && mode != ShiftMode.CAPS -> { mode = ShiftMode.CAPS; auto = false }
            mode == ShiftMode.CAPS -> mode = ShiftMode.LOWER
            mode == ShiftMode.LOWER -> { mode = ShiftMode.SHIFT; auto = false }
            else -> { mode = ShiftMode.LOWER; auto = false }
        }
    }

    /** Returns true when the letter being typed should be upper case. */
    fun letter(): Boolean {
        val upper = mode != ShiftMode.LOWER
        if (mode == ShiftMode.SHIFT) { mode = ShiftMode.LOWER; auto = false }
        return upper
    }

    fun autoCap(on: Boolean) {
        if (mode == ShiftMode.LOWER && on) { mode = ShiftMode.SHIFT; auto = true }
        else if (mode == ShiftMode.SHIFT && auto && !on) { mode = ShiftMode.LOWER; auto = false }
    }

    fun reset() { mode = ShiftMode.LOWER; auto = false; lastTap = null }

    companion object { const val DOUBLE_TAP_MS = 300L }
}
