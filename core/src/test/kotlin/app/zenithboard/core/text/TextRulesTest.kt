package app.zenithboard.core.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextRulesTest {

    @Test
    fun capitalizesAfterSentenceTerminators() {
        assertTrue(TextRules.shouldCapitalizeAfter(null))
        assertTrue(TextRules.shouldCapitalizeAfter('.'))
        assertTrue(TextRules.shouldCapitalizeAfter('!'))
        assertTrue(TextRules.shouldCapitalizeAfter('?'))
        assertTrue(TextRules.shouldCapitalizeAfter('।'))
        assertTrue(TextRules.shouldCapitalizeAfter('。'))
        assertFalse(TextRules.shouldCapitalizeAfter('a'))
        assertFalse(TextRules.shouldCapitalizeAfter(','))
        assertFalse(TextRules.shouldCapitalizeAfter(' '))
    }

    @Test
    fun capitalizesFirstLetterOnly() {
        assertEquals("Hello", TextRules.capitalizeFirst("HELLO"))
        assertEquals("Hello", TextRules.capitalizeFirst("hello"))
        assertEquals("", TextRules.capitalizeFirst(""))
    }

    @Test
    fun suggestionsMatchTypedCapitalization() {
        assertEquals("Hello", TextRules.matchCapitalization("hello", "H"))
        assertEquals("Hello", TextRules.matchCapitalization("hello", "Hel"))
        assertEquals("hello", TextRules.matchCapitalization("hello", "h"))
        assertEquals("hello", TextRules.matchCapitalization("hello", ""))
    }

    @Test
    fun doubleSpacePeriodPreconditions() {
        assertTrue(TextRules.endsWithSingleSpace("hello "))
        assertFalse(TextRules.endsWithSingleSpace("hello"))
        assertFalse(TextRules.endsWithSingleSpace("hello  "))
        assertFalse(TextRules.endsWithSingleSpace(" "))
        assertFalse(TextRules.endsWithSingleSpace(""))
    }

    @Test
    fun extractsCurrentWordPrefix() {
        assertEquals("wor", TextRules.currentWordPrefix("hello wor"))
        assertEquals("", TextRules.currentWordPrefix("hello "))
        assertEquals("hello", TextRules.currentWordPrefix("hello"))
        assertEquals("", TextRules.currentWordPrefix(""))
    }

    @Test
    fun extractsPreviousWords() {
        assertEquals(listOf("b", "c"), TextRules.previousWords("a b c ", 2))
        assertEquals(listOf("a", "b", "c"), TextRules.previousWords("a b c", 5))
        assertTrue(TextRules.previousWords("", 3).isEmpty())
    }
}
