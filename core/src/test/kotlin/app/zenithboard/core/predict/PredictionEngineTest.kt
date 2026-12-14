package app.zenithboard.core.predict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PredictionEngineTest {

    private fun engine(): PredictionEngine {
        val dictionary = TrieDictionary()
        dictionary.insert("he", 200)
        dictionary.insert("hello", 100)
        dictionary.insert("help", 90)
        dictionary.insert("heap", 80)
        dictionary.insert("world", 70)
        dictionary.insert("morning", 60)
        dictionary.insert("evening", 55)
        val ngrams = NgramModel()
        for ((first, second) in NgramModel.DEFAULT_SEEDS) ngrams.observe(first, second)
        return PredictionEngine(dictionary, ngrams)
    }

    @Test
    fun ranksPrefixCompletionsByFrequency() {
        assertEquals(listOf("he", "hello", "help"), engine().suggest("he", emptyList(), 3))
    }

    @Test
    fun predictsNextWordFromSeeds() {
        val suggestions = engine().suggest("", listOf("good"), 3)
        assertTrue("morning" in suggestions)
    }

    @Test
    fun correctsSameLengthTypoWhenNoCompletionExists() {
        assertEquals("help", engine().suggest("helo", emptyList(), 3).first())
    }

    @Test
    fun correctsTranspositionTypo() {
        assertEquals("world", engine().suggest("wrold", emptyList(), 3).first())
    }

    @Test
    fun nextWordAssociationBoostsCandidates() {
        val dictionary = TrieDictionary()
        dictionary.insert("morning", 100)
        dictionary.insert("night", 99)
        val ngrams = NgramModel()
        ngrams.observe("good", "night")
        ngrams.observe("good", "night")
        ngrams.observe("good", "morning")
        val engine = PredictionEngine(dictionary, ngrams)
        // "morning" has the higher corpus frequency, but "night" wins through association.
        assertEquals("night", engine.suggest("", listOf("good"), 2).first())
    }

    @Test
    fun sessionLearningAddsWordsImmediately() {
        val engine = engine()
        engine.observeWord("the", "zenithism")
        assertTrue("zenithism" in engine.suggest("zenith", emptyList(), 3))
    }

    @Test
    fun resetSessionDropsLearnedWords() {
        val engine = engine()
        engine.observeWord("the", "zenithism")
        engine.resetSession()
        assertTrue(engine.suggest("zenith", emptyList(), 3).isEmpty())
    }

    @Test
    fun emptyInputWithoutHistoryYieldsNothing() {
        assertTrue(engine().suggest("", emptyList(), 3).isEmpty())
    }
}
