package com.kern.core.keyboard

import com.kern.core.field.FakeField
import com.kern.core.field.FieldAccess
import com.kern.core.field.ReturnAction
import com.kern.core.suggest.WordList

/** A field whose caps mode follows sentence starts, like a real text field with CAP_SENTENCES. */
class SentenceField(text: String = "", cursor: Int = text.length) : FakeField(text, cursor) {
    override fun capsNow(): Boolean {
        val b = text.substring(0, selStart)
        return b.isEmpty() || Regex("(^|[.!?]\\s+|\\n)$").containsMatchIn(b)
    }
}

class TestHost(private val f: FieldAccess) : KeyboardHost {
    override val field: FieldAccess get() = f
    val returns = mutableListOf<ReturnAction>()
    var switches = 0
    var redraws = 0
    var suggestions: List<Suggestion> = emptyList()
    val feedback = mutableListOf<Feedback>()
    override fun returnKey(action: ReturnAction) { returns.add(action) }
    override fun switchKeyboard() { switches++ }
    override fun redraw() { redraws++ }
    override fun suggestionsChanged(list: List<Suggestion>) { suggestions = list }
    override fun feedback(f: Feedback) { feedback.add(f) }
}

object Fixtures {
    val words = WordList(mapOf(
        "the" to 1000L, "there" to 400L, "this" to 500L, "that" to 600L, "thanks" to 300L, "thank" to 250L, "you" to 900L, "hi" to 300L,
        "ok" to 200L, "is" to 800L, "it" to 700L, "a" to 900L, "i" to 950L, "to" to 980L, "and" to 970L, "hello" to 200L, "world" to 100L,
        "help" to 150L, "meeting" to 90L, "tomorrow" to 80L, "don't" to 120L, "cafe" to 40L,
    ))
    val bigrams = mapOf("the" to listOf("same", "best"), "thank" to listOf("you"))
}
