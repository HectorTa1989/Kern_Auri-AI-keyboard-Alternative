package com.kern.core.field

/** A plain in-memory field for the end-to-end run (the unit tests have their own). */
class FakeFieldForE2E(var text: String, var selStart: Int, var selEnd: Int = selStart) : FieldAccess {
    override fun textBeforeCursor(n: Int) = text.substring(maxOf(0, selStart - n), selStart)
    override fun textAfterCursor(n: Int) = text.substring(selEnd, minOf(text.length, selEnd + n))
    override fun selectedText(): String? = if (selEnd > selStart) text.substring(selStart, selEnd) else null
    override fun commit(text: String) { this.text = this.text.substring(0, selStart) + text + this.text.substring(selEnd); selStart += text.length; selEnd = selStart }
    override fun deleteAroundCursor(before: Int, after: Int) { text = text.substring(0, selStart - before) + text.substring(selEnd + after); selStart -= before; selEnd = selStart }
    override fun capsNow() = false
}
