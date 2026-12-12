package com.kern.ime

import android.view.inputmethod.InputConnection
import com.kern.core.field.FieldAccess

/** The text field behind the keyboard, as [FieldAccess]. Looks the connection up each time because it changes between fields. */
class InputConnectionField(private val ic: () -> InputConnection?, private val inputType: () -> Int) : FieldAccess {
    override fun textBeforeCursor(n: Int): String = ic()?.getTextBeforeCursor(n, 0)?.toString() ?: ""
    override fun textAfterCursor(n: Int): String = ic()?.getTextAfterCursor(n, 0)?.toString() ?: ""
    override fun selectedText(): String? = ic()?.getSelectedText(0)?.toString()
    override fun commit(text: String) { ic()?.commitText(text, 1) }
    override fun deleteAroundCursor(before: Int, after: Int) { ic()?.deleteSurroundingText(before, after) }
    override fun capsNow(): Boolean = (ic()?.getCursorCapsMode(inputType()) ?: 0) != 0
    override fun batch(block: () -> Unit) {
        val c = ic()
        c?.beginBatchEdit()
        try { block() } finally { c?.endBatchEdit() }
    }
}
