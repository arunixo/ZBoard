package app.zenithboard.core.predict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpellCheckRulesTest {

    private fun dictionary(vararg words: String): TrieDictionary =
        TrieDictionary().apply { words.forEach { insert(it, frequency = 100) } }

    @Test
    fun firstWordTakesTheFirstLetterRun() {
        assertEquals("teh", SpellCheckRules.firstWord("teh cat"))
        assertEquals("cat", SpellCheckRules.firstWord("(cat)!"))
        assertNull(SpellCheckRules.firstWord("১২৩ ৪৫৬"))
        assertNull(SpellCheckRules.firstWord(""))
    }

    @Test
    fun plainLowercaseWordsAreCheckable() {
        assertTrue(SpellCheckRules.isCheckable("teh"))
        assertTrue(SpellCheckRules.isCheckable("recieve"))
    }

    @Test
    fun namesAcronymsAndShortTokensAreLeftAlone() {
        assertFalse(SpellCheckRules.isCheckable("Rangpur"))
        assertFalse(SpellCheckRules.isCheckable("API"))
        assertFalse(SpellCheckRules.isCheckable("ok"))
        assertFalse(SpellCheckRules.isCheckable("x1a"))
        assertFalse(SpellCheckRules.isCheckable("don't"))
    }

    @Test
    fun suggestionsAreTheClosestKnownSpellings() {
        val dict = dictionary("hello", "help", "world")
        assertEquals(listOf("hello", "help"), SpellCheckRules.suggestions(dict, "helo", 4))
    }

    @Test
    fun aWordFarFromEverythingGetsNoSuggestions() {
        val dict = dictionary("hello", "world")
        assertTrue(SpellCheckRules.suggestions(dict, "zzq", 4).isEmpty())
    }

    @Test
    fun zeroLimitMeansNoSuggestions() {
        val dict = dictionary("hello")
        assertTrue(SpellCheckRules.suggestions(dict, "helo", 0).isEmpty())
    }
}
