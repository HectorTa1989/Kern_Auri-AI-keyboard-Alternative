package com.kern.core.field

import com.kern.core.layout.Layouts

enum class AutoCap { NONE, WORDS, SENTENCES, CHARACTERS }
enum class ReturnAction { NEWLINE, GO, SEARCH, SEND, NEXT, DONE, PREVIOUS }

/** What the keyboard needs to know about the field it is typing into. Pure data, derived from EditorInfo's two ints. */
data class FieldKind(
    val layoutRef: String,          // "layoutId/layerId" from spec/layouts/keyboard-types.json
    val isPrivate: Boolean,         // password or "no personalized learning": no AI, no learning, no clipboard strip
    val autoCap: AutoCap,
    val returnAction: ReturnAction,
    val multiLine: Boolean,
    val noSuggestions: Boolean,
) {
    companion object {
        // Values copied from android.text.InputType and android.view.inputmethod.EditorInfo. FieldKindTest checks every
        // one of them against android.jar, so a wrong copy fails a test instead of misbehaving on a phone.
        const val TYPE_MASK_CLASS = 0xf
        const val TYPE_CLASS_TEXT = 1
        const val TYPE_CLASS_NUMBER = 2
        const val TYPE_CLASS_PHONE = 3
        const val TYPE_CLASS_DATETIME = 4
        const val TYPE_MASK_VARIATION = 0xff0
        const val TYPE_TEXT_VARIATION_URI = 0x10
        const val TYPE_TEXT_VARIATION_EMAIL_ADDRESS = 0x20
        const val TYPE_TEXT_VARIATION_PASSWORD = 0x80
        const val TYPE_TEXT_VARIATION_VISIBLE_PASSWORD = 0x90
        const val TYPE_TEXT_VARIATION_WEB_EDIT_TEXT = 0xa0
        const val TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS = 0xd0
        const val TYPE_TEXT_VARIATION_WEB_PASSWORD = 0xe0
        const val TYPE_NUMBER_VARIATION_PASSWORD = 0x10
        const val TYPE_NUMBER_FLAG_DECIMAL = 0x2000
        const val TYPE_TEXT_FLAG_CAP_CHARACTERS = 0x1000
        const val TYPE_TEXT_FLAG_CAP_WORDS = 0x2000
        const val TYPE_TEXT_FLAG_CAP_SENTENCES = 0x4000
        const val TYPE_TEXT_FLAG_MULTI_LINE = 0x20000
        const val TYPE_TEXT_FLAG_NO_SUGGESTIONS = 0x80000
        const val IME_MASK_ACTION = 0xff
        const val IME_ACTION_GO = 2
        const val IME_ACTION_SEARCH = 3
        const val IME_ACTION_SEND = 4
        const val IME_ACTION_NEXT = 5
        const val IME_ACTION_DONE = 6
        const val IME_ACTION_PREVIOUS = 7
        const val IME_FLAG_NO_ENTER_ACTION = 0x40000000
        const val IME_FLAG_NO_PERSONALIZED_LEARNING = 0x1000000

        fun from(inputType: Int, imeOptions: Int): FieldKind {
            val cls = inputType and TYPE_MASK_CLASS
            val variation = inputType and TYPE_MASK_VARIATION
            val textClass = cls == TYPE_CLASS_TEXT
            val password = (textClass && variation in setOf(TYPE_TEXT_VARIATION_PASSWORD, TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
                (cls == TYPE_CLASS_NUMBER && variation == TYPE_NUMBER_VARIATION_PASSWORD)
            val key = when (cls) {
                TYPE_CLASS_NUMBER -> if (inputType and TYPE_NUMBER_FLAG_DECIMAL != 0) "numberDecimal" else "number"
                TYPE_CLASS_PHONE -> "phone"
                TYPE_CLASS_DATETIME -> "datetime"
                else -> when {
                    textClass && (variation == TYPE_TEXT_VARIATION_EMAIL_ADDRESS || variation == TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS) -> "textEmailAddress"
                    textClass && (variation == TYPE_TEXT_VARIATION_URI || variation == TYPE_TEXT_VARIATION_WEB_EDIT_TEXT) -> "textUri"
                    else -> "text"
                }
            }
            val autoCap = when {
                !textClass -> AutoCap.NONE
                inputType and TYPE_TEXT_FLAG_CAP_CHARACTERS != 0 -> AutoCap.CHARACTERS
                inputType and TYPE_TEXT_FLAG_CAP_WORDS != 0 -> AutoCap.WORDS
                inputType and TYPE_TEXT_FLAG_CAP_SENTENCES != 0 -> AutoCap.SENTENCES
                else -> AutoCap.NONE
            }
            val noEnter = imeOptions and IME_FLAG_NO_ENTER_ACTION != 0
            val action = if (noEnter) ReturnAction.NEWLINE else when (imeOptions and IME_MASK_ACTION) {
                IME_ACTION_GO -> ReturnAction.GO; IME_ACTION_SEARCH -> ReturnAction.SEARCH; IME_ACTION_SEND -> ReturnAction.SEND
                IME_ACTION_NEXT -> ReturnAction.NEXT; IME_ACTION_DONE -> ReturnAction.DONE; IME_ACTION_PREVIOUS -> ReturnAction.PREVIOUS
                else -> ReturnAction.NEWLINE
            }
            val noLearning = imeOptions and IME_FLAG_NO_PERSONALIZED_LEARNING != 0
            return FieldKind(
                layoutRef = Layouts.androidInputTypes.getValue(key),
                isPrivate = password || noLearning,
                autoCap = autoCap,
                returnAction = action,
                multiLine = textClass && inputType and TYPE_TEXT_FLAG_MULTI_LINE != 0,
                noSuggestions = textClass && inputType and TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0,
            )
        }

        /** The Android editor-action code for a return key press, or null to insert a newline. */
        fun editorActionCode(a: ReturnAction): Int? = when (a) {
            ReturnAction.NEWLINE -> null; ReturnAction.GO -> IME_ACTION_GO; ReturnAction.SEARCH -> IME_ACTION_SEARCH
            ReturnAction.SEND -> IME_ACTION_SEND; ReturnAction.NEXT -> IME_ACTION_NEXT; ReturnAction.DONE -> IME_ACTION_DONE
            ReturnAction.PREVIOUS -> IME_ACTION_PREVIOUS
        }
    }
}
