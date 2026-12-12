package com.kern.core.field

/** The few things the keyboard needs from the text field it types into. Wrapped around InputConnection on Android. */
interface FieldAccess {
    fun textBeforeCursor(n: Int): String
    fun textAfterCursor(n: Int): String
    /** The selected text, or null or empty when nothing is selected. */
    fun selectedText(): String?
    /** Inserts [text], replacing the selection if there is one. */
    fun commit(text: String)
    /** Deletes UTF-16 units around the cursor (what InputConnection.deleteSurroundingText counts). */
    fun deleteAroundCursor(before: Int, after: Int)
    /** True when the field wants the next letter capitalised (sentence start and so on). */
    fun capsNow(): Boolean
    /** Runs several edits as one batch (beginBatchEdit and endBatchEdit on a real field). */
    fun batch(block: () -> Unit) { block() }
}

/** The piece of text a tool works on, and enough to put the result back safely. */
data class Target(
    val kind: Kind,
    val original: String,
    val beforeLen: Int,          // UTF-16 units of [original] that sit before the cursor (paragraph targets)
    val afterLen: Int,           // ... and after it
    val contextBefore: String,   // up to 500 characters before the target, for context only
    val contextAfter: String,
) {
    enum class Kind { SELECTION, PARAGRAPH }
}

sealed interface Capture {
    data class Ok(val target: Target) : Capture
    data object Empty : Capture
    data object TooLong : Capture
}

object TextContext {
    const val MAX_CHARS = 2000
    private const val CONTEXT_CHARS = 500
    private const val WINDOW = 4000

    private fun codePoints(s: String) = s.codePointCount(0, s.length)

    /** The selection if there is one, otherwise the paragraph around the cursor. Never reads more than the target. */
    fun capture(f: FieldAccess, maxChars: Int = MAX_CHARS): Capture {
        val before = f.textBeforeCursor(WINDOW)
        val after = f.textAfterCursor(WINDOW)
        val sel = f.selectedText()
        if (!sel.isNullOrEmpty()) {
            if (sel.isBlank()) return Capture.Empty
            if (codePoints(sel) > maxChars) return Capture.TooLong
            return Capture.Ok(Target(Target.Kind.SELECTION, sel, 0, 0, before.takeLast(CONTEXT_CHARS), after.take(CONTEXT_CHARS)))
        }
        val beforePara = before.substringAfterLast('\n')
        val afterPara = after.substringBefore('\n')
        val original = beforePara + afterPara
        if (original.isBlank()) return Capture.Empty
        if (codePoints(original) > maxChars) return Capture.TooLong
        return Capture.Ok(Target(
            Target.Kind.PARAGRAPH, original, beforePara.length, afterPara.length,
            before.dropLast(beforePara.length).takeLast(CONTEXT_CHARS), after.drop(afterPara.length).take(CONTEXT_CHARS),
        ))
    }

    /**
     * Replaces the target with [newText] in one operation, but only if the field still holds exactly what was captured.
     * Returns false, changing nothing, when the person has typed or moved the cursor since.
     */
    fun commit(f: FieldAccess, t: Target, newText: String): Boolean {
        val now = capture(f)
        if (now !is Capture.Ok) return false
        val cur = now.target
        if (cur.kind != t.kind || cur.original != t.original || cur.beforeLen != t.beforeLen || cur.afterLen != t.afterLen) return false
        f.batch {
            if (t.kind == Target.Kind.PARAGRAPH) f.deleteAroundCursor(t.beforeLen, t.afterLen)
            f.commit(newText)
        }
        return true
    }
}
