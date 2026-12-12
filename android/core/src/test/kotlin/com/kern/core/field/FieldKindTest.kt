package com.kern.core.field

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.kern.core.field.FieldKind.Companion as K
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldKindTest {
    @Test fun `every copied constant matches the real android constant`() {
        assertEquals(InputType.TYPE_MASK_CLASS, K.TYPE_MASK_CLASS); assertEquals(InputType.TYPE_CLASS_TEXT, K.TYPE_CLASS_TEXT)
        assertEquals(InputType.TYPE_CLASS_NUMBER, K.TYPE_CLASS_NUMBER); assertEquals(InputType.TYPE_CLASS_PHONE, K.TYPE_CLASS_PHONE)
        assertEquals(InputType.TYPE_CLASS_DATETIME, K.TYPE_CLASS_DATETIME); assertEquals(InputType.TYPE_MASK_VARIATION, K.TYPE_MASK_VARIATION)
        assertEquals(InputType.TYPE_TEXT_VARIATION_URI, K.TYPE_TEXT_VARIATION_URI)
        assertEquals(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, K.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        assertEquals(InputType.TYPE_TEXT_VARIATION_PASSWORD, K.TYPE_TEXT_VARIATION_PASSWORD)
        assertEquals(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, K.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
        assertEquals(InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT, K.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT)
        assertEquals(InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, K.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)
        assertEquals(InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, K.TYPE_TEXT_VARIATION_WEB_PASSWORD)
        assertEquals(InputType.TYPE_NUMBER_VARIATION_PASSWORD, K.TYPE_NUMBER_VARIATION_PASSWORD)
        assertEquals(InputType.TYPE_NUMBER_FLAG_DECIMAL, K.TYPE_NUMBER_FLAG_DECIMAL)
        assertEquals(InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS, K.TYPE_TEXT_FLAG_CAP_CHARACTERS)
        assertEquals(InputType.TYPE_TEXT_FLAG_CAP_WORDS, K.TYPE_TEXT_FLAG_CAP_WORDS)
        assertEquals(InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, K.TYPE_TEXT_FLAG_CAP_SENTENCES)
        assertEquals(InputType.TYPE_TEXT_FLAG_MULTI_LINE, K.TYPE_TEXT_FLAG_MULTI_LINE)
        assertEquals(InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, K.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        assertEquals(EditorInfo.IME_MASK_ACTION, K.IME_MASK_ACTION); assertEquals(EditorInfo.IME_ACTION_GO, K.IME_ACTION_GO)
        assertEquals(EditorInfo.IME_ACTION_SEARCH, K.IME_ACTION_SEARCH); assertEquals(EditorInfo.IME_ACTION_SEND, K.IME_ACTION_SEND)
        assertEquals(EditorInfo.IME_ACTION_NEXT, K.IME_ACTION_NEXT); assertEquals(EditorInfo.IME_ACTION_DONE, K.IME_ACTION_DONE)
        assertEquals(EditorInfo.IME_ACTION_PREVIOUS, K.IME_ACTION_PREVIOUS)
        assertEquals(EditorInfo.IME_FLAG_NO_ENTER_ACTION, K.IME_FLAG_NO_ENTER_ACTION)
        assertEquals(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING, K.IME_FLAG_NO_PERSONALIZED_LEARNING)
    }

    private fun kind(input: Int, ime: Int = 0) = FieldKind.from(input, ime)

    @Test fun `plain text uses the letters layer and is not private`() {
        val k = kind(InputType.TYPE_CLASS_TEXT)
        assertEquals("en-qwerty/letters", k.layoutRef); assertFalse(k.isPrivate); assertEquals(ReturnAction.NEWLINE, k.returnAction)
    }
    @Test fun `number decimal phone and datetime fields get the right layouts`() {
        assertEquals("number-pad/pad", kind(InputType.TYPE_CLASS_NUMBER).layoutRef)
        assertEquals("decimal-pad/pad", kind(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL).layoutRef)
        assertEquals("phone-pad/pad", kind(InputType.TYPE_CLASS_PHONE).layoutRef)
        assertEquals("en-qwerty/numbers", kind(InputType.TYPE_CLASS_DATETIME).layoutRef)
    }
    @Test fun `passwords are private in every spelling`() {
        for (v in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
            assertTrue(kind(InputType.TYPE_CLASS_TEXT or v).isPrivate)
        assertTrue(kind(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD).isPrivate)
        assertTrue(kind(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING).isPrivate)
        assertFalse(kind(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS).isPrivate)
    }
    @Test fun `a password variation on a number field does not make a text field private`() {
        assertFalse(kind(InputType.TYPE_CLASS_TEXT or 0x10).isPrivate)   // 0x10 is URI for text, password only for numbers
    }
    @Test fun `email and web fields use their own mapping`() {
        assertEquals(Layouts_text, kind(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS).layoutRef)
        assertEquals(Layouts_text, kind(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI).layoutRef)
    }
    @Test fun `auto capitalisation flags`() {
        assertEquals(AutoCap.SENTENCES, kind(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES).autoCap)
        assertEquals(AutoCap.WORDS, kind(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS).autoCap)
        assertEquals(AutoCap.CHARACTERS, kind(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS).autoCap)
        assertEquals(AutoCap.NONE, kind(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES).autoCap)
    }
    @Test fun `return key actions`() {
        assertEquals(ReturnAction.SEND, kind(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEND).returnAction)
        assertEquals(ReturnAction.SEARCH, kind(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEARCH).returnAction)
        assertEquals(ReturnAction.NEWLINE, kind(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION).returnAction)
        assertEquals(ReturnAction.NEWLINE, kind(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_UNSPECIFIED).returnAction)
        assertEquals(EditorInfo.IME_ACTION_DONE, FieldKind.editorActionCode(ReturnAction.DONE)); assertEquals(null, FieldKind.editorActionCode(ReturnAction.NEWLINE))
    }
    @Test fun `multi line and no suggestions`() {
        val k = kind(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        assertTrue(k.multiLine); assertTrue(k.noSuggestions)
    }
    private val Layouts_text = "en-qwerty/letters"
}
