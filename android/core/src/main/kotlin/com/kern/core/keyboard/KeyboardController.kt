package com.kern.core.keyboard

import com.kern.core.field.AutoCap
import com.kern.core.field.FieldAccess
import com.kern.core.field.FieldKind
import com.kern.core.field.ReturnAction
import com.kern.core.layout.*
import java.text.BreakIterator
import java.util.Locale

enum class Feedback { KEY, SPECIAL }

/** What the controller needs from the surrounding keyboard service. Implemented over InputConnection on Android. */
interface KeyboardHost {
    val field: FieldAccess
    fun returnKey(action: ReturnAction)
    fun switchKeyboard()
    fun redraw()
    fun suggestionsChanged(list: List<Suggestion>)
    fun feedback(f: Feedback)
}

/**
 * All the typing behaviour, with no Android types: layers, shift and auto-capitalisation, key output, autocorrect with
 * one-tap undo, learning, suggestions, long-press alternates and backspace by whole character. The view only draws and
 * forwards touches. In private fields nothing is corrected, learned or suggested.
 */
class KeyboardController(
    private val layouts: Map<String, Layout>,
    private val host: KeyboardHost,
    private val suggester: Suggester? = null,
    private val user: UserDictionary? = null,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private class Correction(val original: String, val corrected: String, val terminator: String)

    val shift = ShiftState()
    var kind: FieldKind = FieldKind.from(FieldKind.TYPE_CLASS_TEXT, 0)
        private set
    private var layout: Layout = layouts.getValue("en-qwerty")
    var layerId: String = "letters"
        private set
    private var lastCorrection: Correction? = null
    private var suppress: String? = null

    /** The person's setting. Off means typos are left alone; suggestions still show. */
    var autocorrect: Boolean = true

    val rows: List<Row> get() = layout.layers.getValue(layerId)
    val layoutWidth: Double get() = layout.width
    private val isText get() = layout.kind == "text"
    private val aiOff get() = kind.isPrivate

    fun startField(newKind: FieldKind) {
        kind = newKind
        val (id, layer) = newKind.layoutRef.split('/')
        layout = layouts.getValue(id)
        layerId = layer
        shift.reset(); lastCorrection = null; suppress = null
        refreshAfterEdit()
    }

    /** Text or cursor changed behind our back (the app edited it, the person moved the cursor). */
    fun onExternalChange() { lastCorrection = null; refreshAfterEdit() }

    fun isUpperCase() = shift.mode != ShiftMode.LOWER

    fun label(k: Key): String = when (k) {
        is CharKey -> if (isUpperCase() && k.c.first().isLetter()) (k.shift ?: k.c.uppercase()) else k.c
        is LayerKey -> k.label
        is SpaceKey -> "space"
        else -> ""
    }

    fun tap(key: Key) {
        when (key) {
            is CharKey -> { typeChar(key); host.feedback(Feedback.KEY) }
            is SpaceKey -> { terminate(" "); host.feedback(Feedback.KEY) }
            is ReturnKey -> { terminate(""); host.returnKey(kind.returnAction); lastCorrection = null; refreshAfterEdit(); host.feedback(Feedback.SPECIAL) }
            is BackspaceKey -> { backspace(); host.feedback(Feedback.KEY) }
            is ShiftKey -> { shift.shiftTap(clock()); host.redraw(); host.feedback(Feedback.SPECIAL) }
            is LayerKey -> { layerId = key.to; host.redraw(); refreshAfterEdit(); host.feedback(Feedback.SPECIAL) }
            is NextKeyboardKey -> host.switchKeyboard()
            is SpacerKey -> {}
        }
    }

    fun alternates(key: CharKey): List<String> =
        key.alternates.map { if (isUpperCase()) it.uppercase(Locale.ROOT) else it }

    fun chooseAlternate(alt: String) {
        shift.letter()
        host.field.commit(alt)
        lastCorrection = null
        refreshAfterEdit()
        host.feedback(Feedback.KEY)
    }

    fun backspace() {
        val f = host.field
        val lc = lastCorrection
        lastCorrection = null
        if (lc != null) {                       // undo the autocorrection we just made
            f.batch { f.deleteAroundCursor(lc.corrected.length + lc.terminator.length, 0); f.commit(lc.original) }
            suppress = lc.original
        } else if (!f.selectedText().isNullOrEmpty()) {
            f.commit("")
        } else {
            val n = lastGraphemeLength(f.textBeforeCursor(16))
            if (n > 0) f.deleteAroundCursor(n, 0)
        }
        refreshAfterEdit()
    }

    fun tapSuggestion(s: Suggestion) {
        val f = host.field
        val prefix = trailingWord(f.textBeforeCursor(MAX_WORD))
        if (s.kind == Suggestion.Kind.TYPED) {
            if (!aiOff && prefix.length >= 2) user?.add(prefix)
            f.commit(" ")
        } else {
            f.batch { f.deleteAroundCursor(prefix.length, 0); f.commit(s.text + " ") }
        }
        lastCorrection = null; suppress = null
        refreshAfterEdit()
        host.feedback(Feedback.KEY)
    }

    // ------------------------------------------------------------------------------------------------------------

    private fun typeChar(k: CharKey) {
        val c = k.c
        val isLetter = c.first().isLetter()
        if (isLetter) {
            val upper = shift.letter()
            host.field.commit(if (upper) (k.shift ?: c.uppercase(Locale.ROOT)) else c)
            lastCorrection = null; suppress = null
            refreshAfterEdit()
        } else if (c in TERMINATORS) {
            terminate(c)
        } else {
            host.field.commit(c)
            lastCorrection = null; suppress = null
            refreshAfterEdit()
        }
    }

    /** Ends a word with [t] (a space, punctuation, or nothing for return): correct it, learn it, then type [t]. */
    private fun terminate(t: String) {
        val f = host.field
        val word = trailingWord(f.textBeforeCursor(MAX_WORD))
        var correctedTo: String? = null
        if (isText && !aiOff && !kind.noSuggestions && suggester != null && word.isNotEmpty()) {
            if (autocorrect && !word.equals(suppress, ignoreCase = true)) correctedTo = suggester.correction(word)
            if (correctedTo == null && word.length >= 2 && !suggester.known(word.lowercase())) user?.observe(word)
        }
        if (correctedTo != null) {
            f.batch { f.deleteAroundCursor(word.length, 0); f.commit(correctedTo + t) }
            lastCorrection = if (t.isNotEmpty()) Correction(word, correctedTo, t) else null
        } else {
            if (t.isNotEmpty()) f.commit(t)
            lastCorrection = null
        }
        suppress = null
        refreshAfterEdit()
    }

    private fun refreshAfterEdit() {
        shift.autoCap(kind.autoCap != AutoCap.NONE && layerId == "letters" && host.field.capsNow())
        host.redraw()
        if (!isText || aiOff || kind.noSuggestions || suggester == null) { host.suggestionsChanged(emptyList()); return }
        val before = host.field.textBeforeCursor(MAX_WORD * 2)
        val prefix = trailingWord(before)
        val prev = trailingWord(before.dropLast(prefix.length).trimEnd()).ifEmpty { null }
        host.suggestionsChanged(suggester.suggest(prefix, prev))
    }

    companion object {
        const val TERMINATORS = ".,!?;:"
        private const val MAX_WORD = 48

        /** The letters and apostrophes immediately before the cursor. */
        fun trailingWord(before: String): String {
            var i = before.length
            while (i > 0 && (before[i - 1].isLetter() || before[i - 1] == '\'' || before[i - 1] == '\u2019')) i--
            return before.substring(i)
        }

        /** Length in UTF-16 units of the last user-perceived character, so one backspace removes a whole emoji or accented letter. */
        fun lastGraphemeLength(s: String): Int {
            if (s.isEmpty()) return 0
            val bi = BreakIterator.getCharacterInstance(Locale.ROOT)
            bi.setText(s)
            val end = bi.last()
            val start = bi.previous()
            return if (start == BreakIterator.DONE) s.length else end - start
        }
    }
}
