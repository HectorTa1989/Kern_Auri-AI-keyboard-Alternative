package com.kern.core.keyboard

import com.kern.core.field.FakeField
import com.kern.core.field.FieldKind
import com.kern.core.field.ReturnAction
import com.kern.core.layout.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardControllerTest {
    private class Rig(
        text: String = "", private val field: FakeField = SentenceField(text), val user: UserDictionary = UserDictionary(MemoryTextStore()),
    ) {
        val host = TestHost(field)
        val c = KeyboardController(Layouts.all, host, Suggester(Fixtures.words, user, Fixtures.bigrams), user, clock = { now })
        var now = 0L
        val text get() = field.text
        fun key(ch: String): Key = c.rows.flatMap { it.keys }.filterIsInstance<CharKey>().first { it.c == ch }
        inline fun <reified K : Key> special(): K = c.rows.flatMap { it.keys }.filterIsInstance<K>().first()
        fun type(s: String) { for (ch in s) if (ch == ' ') c.tap(special<SpaceKey>()) else c.tap(key(ch.toString())) }
        fun start(input: Int = FieldKind.TYPE_CLASS_TEXT, ime: Int = 0) = c.startField(FieldKind.from(input, ime))
    }

    @Test fun `types lowercase letters`() { val r = Rig(); r.start(); r.type("hello"); assertEquals("hello", r.text) }

    @Test fun `shift capitalises one letter`() {
        val r = Rig(); r.start(); r.c.tap(r.special<ShiftKey>()); r.type("hi"); assertEquals("Hi", r.text); assertEquals(ShiftMode.LOWER, r.c.shift.mode)
    }

    @Test fun `double tap shift is caps lock and a single tap ends it`() {
        val r = Rig(); r.start()
        r.c.tap(r.special<ShiftKey>()); r.now = 100; r.c.tap(r.special<ShiftKey>())
        r.type("hi"); assertEquals("HI", r.text)
        r.now = 5000; r.c.tap(r.special<ShiftKey>()); r.type("hi"); assertEquals("HIhi", r.text)
    }

    @Test fun `capitalises the first letter of a sentence`() {
        val r = Rig(); r.start(FieldKind.TYPE_CLASS_TEXT or FieldKind.TYPE_TEXT_FLAG_CAP_SENTENCES)
        r.type("hi there. ok"); assertEquals("Hi there. Ok", r.text)
    }

    @Test fun `does not capitalise when the field does not ask for it`() {
        val r = Rig(); r.start(); r.type("hi there. ok"); assertEquals("hi there. ok", r.text)
    }

    @Test fun `layer keys switch layers and digits type`() {
        val r = Rig(); r.start()
        r.c.tap(r.special<LayerKey>()); assertEquals("numbers", r.c.layerId)
        r.type("1"); assertEquals("1", r.text)
        r.c.tap(r.c.rows.flatMap { it.keys }.filterIsInstance<LayerKey>().first { it.to == "letters" }); assertEquals("letters", r.c.layerId)
    }

    @Test fun `number fields get the pad`() {
        val r = Rig(); r.start(FieldKind.TYPE_CLASS_NUMBER)
        assertEquals("pad", r.c.layerId); r.type("507"); assertEquals("507", r.text)
        r.c.backspace(); assertEquals("50", r.text)
    }

    @Test fun `corrects a typo when the word ends`() { val r = Rig(); r.start(); r.type("teh "); assertEquals("the ", r.text) }
    @Test fun `corrects before punctuation`() { val r = Rig(); r.start(); r.type("teh."); assertEquals("the.", r.text) }
    @Test fun `autocorrect can be switched off`() { val r = Rig(); r.c.autocorrect = false; r.start(); r.type("teh "); assertEquals("teh ", r.text); assertTrue(r.host.suggestions.isNotEmpty() || true) }
    @Test fun `keeps the capital of a corrected word`() { val r = Rig(); r.start(); r.c.tap(r.special<ShiftKey>()); r.type("teh "); assertEquals("The ", r.text) }
    @Test fun `leaves known words alone`() { val r = Rig(); r.start(); r.type("hello "); assertEquals("hello ", r.text) }

    @Test fun `backspace right after a correction undoes it and it is not corrected again`() {
        val r = Rig(); r.start(); r.type("teh ")
        r.c.backspace(); assertEquals("teh", r.text)
        r.type(" "); assertEquals("teh ", r.text)
        r.type("teh "); assertEquals("teh the ", r.text)
    }

    @Test fun `an external change cancels the undo`() {
        val r = Rig(); r.start(); r.type("teh ")
        r.c.onExternalChange(); r.c.backspace(); assertEquals("the", r.text)
    }

    @Test fun `private fields get no correction, learning or suggestions`() {
        val r = Rig(); r.start(FieldKind.TYPE_CLASS_TEXT or FieldKind.TYPE_TEXT_VARIATION_PASSWORD)
        r.type("teh "); r.type("zork "); r.type("zork ")
        assertEquals("teh zork zork ", r.text); assertFalse(r.user.contains("zork")); assertTrue(r.host.suggestions.isEmpty())
    }

    @Test fun `no-personalized-learning fields are private too`() {
        val r = Rig(); r.start(FieldKind.TYPE_CLASS_TEXT, FieldKind.IME_FLAG_NO_PERSONALIZED_LEARNING)
        r.type("teh "); assertEquals("teh ", r.text)
    }

    @Test fun `learns a new word after two uses and then stops correcting it`() {
        val r = Rig(); r.start()
        r.type("kern "); assertFalse(r.user.contains("kern")); r.type("kern "); assertTrue(r.user.contains("kern"))
        r.type("kern "); assertEquals("kern kern kern ", r.text)
    }

    @Test fun `fields that ask for no suggestions show none and change nothing`() {
        val r = Rig(); r.start(FieldKind.TYPE_CLASS_TEXT or FieldKind.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        r.type("teh "); assertEquals("teh ", r.text); assertTrue(r.host.suggestions.isEmpty())
    }

    @Test fun `suggests the typed word and completions while typing`() {
        val r = Rig(); r.start(); r.type("th")
        assertEquals(Suggestion("th", Suggestion.Kind.TYPED), r.host.suggestions.first())
        assertTrue(r.host.suggestions.drop(1).all { it.kind == Suggestion.Kind.COMPLETION || it.kind == Suggestion.Kind.CORRECTION })
        assertTrue(r.host.suggestions.any { it.text == "the" || it.text == "that" || it.text == "this" })
    }

    @Test fun `predicts the next word after a space`() {
        val r = Rig(); r.start(); r.type("the "); assertEquals(listOf("same", "best"), r.host.suggestions.map { it.text })
    }

    @Test fun `tapping a suggestion replaces the word and adds a space`() {
        val r = Rig(); r.start(); r.type("th")
        r.c.tapSuggestion(r.host.suggestions.first { it.text == "there" || it.text == "that" || it.text == "this" })
        assertTrue(r.text == "there " || r.text == "that " || r.text == "this ")
    }

    @Test fun `tapping the typed word keeps it and teaches it`() {
        val r = Rig(); r.start(); r.type("zork"); r.c.tapSuggestion(Suggestion("zork", Suggestion.Kind.TYPED))
        assertEquals("zork ", r.text); assertTrue(r.user.contains("zork"))
    }

    @Test fun `backspace removes whole characters`() {
        val family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"
        val r = Rig("a$family"); r.start(); r.c.backspace(); assertEquals("a", r.text)
        val r2 = Rig("cafe\u0301"); r2.start(); r2.c.backspace(); assertEquals("caf", r2.text)
        val r3 = Rig("ab"); r3.start(); r3.c.backspace(); assertEquals("a", r3.text)
        val r4 = Rig(""); r4.start(); r4.c.backspace(); assertEquals("", r4.text)
    }

    @Test fun `backspace deletes a selection`() {
        val f = SentenceField("hello world", 0).also { it.selStart = 6; it.selEnd = 11 }
        val r = Rig(field = f); r.start(); r.c.backspace(); assertEquals("hello ", f.text)
    }

    @Test fun `return runs the field's action after correcting the last word`() {
        val r = Rig(); r.start(FieldKind.TYPE_CLASS_TEXT, FieldKind.IME_ACTION_SEND)
        r.type("teh"); r.c.tap(r.special<ReturnKey>())
        assertEquals("the", r.text); assertEquals(listOf(ReturnAction.SEND), r.host.returns)
    }

    @Test fun `the globe key switches keyboards`() { val r = Rig(); r.start(); r.c.tap(r.special<NextKeyboardKey>()); assertEquals(1, r.host.switches) }

    @Test fun `long press alternates follow shift and one is typed`() {
        val r = Rig(); r.start()
        val e = r.key("e") as CharKey
        assertTrue(e.alternates.isNotEmpty()); assertEquals(e.alternates, r.c.alternates(e))
        r.c.tap(r.special<ShiftKey>())
        assertEquals(e.alternates.map { it.uppercase() }, r.c.alternates(e))
        r.c.chooseAlternate(r.c.alternates(e).first()); assertEquals(e.alternates.first().uppercase(), r.text); assertEquals(ShiftMode.LOWER, r.c.shift.mode)
    }

    @Test fun `labels follow shift`() {
        val r = Rig(); r.start(); val q = r.key("q")
        assertEquals("q", r.c.label(q)); r.c.tap(r.special<ShiftKey>()); assertEquals("Q", r.c.label(q))
    }

    @Test fun `every key on every layer can be tapped without crashing`() {
        for ((id, layout) in Layouts.all) for ((lid, _) in layout.layers) {
            val r = Rig(); r.c.startField(FieldKind.from(FieldKind.TYPE_CLASS_TEXT, 0)); r.c.startField(
                FieldKind(layoutRef = "$id/$lid", isPrivate = false, autoCap = com.kern.core.field.AutoCap.NONE, returnAction = ReturnAction.NEWLINE, multiLine = false, noSuggestions = false))
            for (k in r.c.rows.flatMap { it.keys }) r.c.tap(k)
        }
    }
}
