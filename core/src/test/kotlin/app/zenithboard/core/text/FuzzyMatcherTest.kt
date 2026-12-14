package app.zenithboard.core.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzyMatcherTest {

    @Test
    fun anExactMatchScoresHighest() {
        val exact = FuzzyMatcher.score("copy", "copy")
        val prefix = FuzzyMatcher.score("cop", "copy")
        assertTrue(exact > prefix)
    }

    @Test
    fun aPrefixBeatsAMidWordSubsequence() {
        val prefix = FuzzyMatcher.score("cop", "copy it")
        val subsequence = FuzzyMatcher.score("cop", "record player")
        assertTrue(prefix > subsequence)
        assertTrue(subsequence > 0)
    }

    @Test
    fun aWordStartMatchBeatsASubsequence() {
        val wordStart = FuzzyMatcher.score("sel", "select all")
        val subsequence = FuzzyMatcher.score("sel", "insert date")
        assertTrue(wordStart > subsequence)
    }

    @Test
    fun matchingIsCaseInsensitive() {
        assertEquals(FuzzyMatcher.score("COPY", "copy"), FuzzyMatcher.score("copy", "copy"))
    }

    @Test
    fun aMissingLetterReturnsZero() {
        assertEquals(0, FuzzyMatcher.score("zz", "copy"))
    }

    @Test
    fun anEmptyQueryMatchesNothing() {
        assertEquals(0, FuzzyMatcher.score("  ", "copy"))
    }

    @Test
    fun rankOrdersMatchesStrongestFirst() {
        val ranked = FuzzyMatcher.rank("co", listOf("paste", "copy", "console", "cut"), 3)
        assertEquals("copy", ranked.first())
        assertTrue(ranked.contains("console"))
    }
}
