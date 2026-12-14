package app.zenithboard.core.predict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrieDictionaryTest {

    private fun populated(): TrieDictionary = TrieDictionary().apply {
        insert("he", 200)
        insert("hello", 100)
        insert("help", 80)
        insert("heap", 60)
        insert("world", 50)
    }

    @Test
    fun completesPrefixSortedByFrequency() {
        val out = populated().completePrefix("he")
        assertEquals(listOf("he", "hello", "help", "heap"), out.map { it.word })
    }

    @Test
    fun prefixCompletionIsCaseInsensitive() {
        val out = populated().completePrefix("HE")
        assertEquals(listOf("he", "hello", "help", "heap"), out.map { it.word })
    }

    @Test
    fun correctsTyposWithinEditDistance() {
        val out = populated().wordsWithinDistance("helo", 1)
        assertEquals("hello", out.first().word)
    }

    @Test
    fun correctionDistanceTwoFindsWorld() {
        val out = populated().wordsWithinDistance("wrold", 2)
        assertEquals("world", out.first().word)
    }

    @Test
    fun lookupsAreCaseInsensitive() {
        val dictionary = populated()
        assertTrue(dictionary.contains("HELLO"))
        assertEquals(100, dictionary.frequencyOf("Hello"))
    }

    @Test
    fun sessionWordsSurviveUntilCleared() {
        val dictionary = populated()
        dictionary.insertSession("zenithism")
        assertTrue(dictionary.contains("zenithism"))
        dictionary.clearSession()
        assertFalse(dictionary.contains("zenithism"))
        assertTrue(dictionary.contains("hello"))
        assertEquals(5, dictionary.size())
    }

    @Test
    fun clearingSessionKeepsPrefixStructureIntact() {
        val dictionary = populated()
        dictionary.insertSession("helpline")
        assertTrue(dictionary.contains("helpline"))
        dictionary.clearSession()
        assertFalse(dictionary.contains("helpline"))
        assertTrue(dictionary.contains("help"))
        assertEquals(listOf("he", "hello", "help", "heap"), dictionary.completePrefix("he").map { it.word })
    }

    @Test
    fun allWordsReturnsEveryEntry() {
        assertEquals(5, populated().allWords().size)
    }

    @Test
    fun emptyAndBlankWordsAreIgnored() {
        val dictionary = TrieDictionary()
        dictionary.insert("   ")
        dictionary.insert("")
        assertEquals(0, dictionary.size())
    }
}
