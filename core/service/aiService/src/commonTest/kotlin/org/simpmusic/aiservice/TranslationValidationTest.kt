package org.simpmusic.aiservice

import kotlin.test.Test
import kotlin.test.assertFailsWith

class TranslationValidationTest {
    @Test fun blankAndInstrumentalLinesDoNotRejectSuccessfulTranslation() {
        validateTranslatedWords(listOf("", "♫", "hello", "", ""), listOf("", "♫", "こんにちは", "", ""))
    }
    @Test fun unchangedLyricsAreRejected() {
        assertFailsWith<IllegalArgumentException> { validateTranslatedWords(listOf("hello"), listOf("hello")) }
    }
    @Test fun truncatedLyricsAreRejected() {
        assertFailsWith<IllegalArgumentException> { validateTranslatedWords(listOf("one", "two"), listOf("一")) }
    }
    @Test fun blankAnswerIsRejected() {
        assertFailsWith<IllegalArgumentException> { validateTranslatedWords(listOf("hello"), listOf("")) }
    }
    @Test fun emptyLyricsAreRejected() {
        assertFailsWith<IllegalArgumentException> { validateTranslatedWords(emptyList(), emptyList()) }
    }
}
