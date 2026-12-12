package com.kern.core.keyboard


/**
 * The five tones on the tone strip. They set the style of Rephrase now and the cleanup of dictation later.
 * Axis values come from spec/tokens (KernTokens.toneAxes); this file owns only the ids, labels and the mapping.
 */
enum class Tone(val id: String, val label: String, val rephraseStyle: String?) {
    AS_SAID("as_said", "As said", null),
    TIDY("tidy", "Tidy", "clearer"),
    TIGHT("tight", "Tight", "shorter"),
    EASY("easy", "Easy", "casual"),
    FORMAL("formal", "Formal", "formal");

    companion object {
        fun byId(id: String?): Tone = values().firstOrNull { it.id == id } ?: TIDY
    }
}

/** The languages Translate offers: code and name, in the order the sheet lists them. Matches spec/prompts/translate.yaml. */
object TranslateLanguages {
    val all: List<Pair<String, String>> = listOf(
        "en" to "English", "es" to "Spanish", "fr" to "French", "de" to "German", "pt" to "Portuguese", "it" to "Italian",
        "vi" to "Vietnamese", "ja" to "Japanese", "ko" to "Korean", "zh-Hans" to "Chinese (Simplified)", "ru" to "Russian", "ar" to "Arabic",
    )
}
