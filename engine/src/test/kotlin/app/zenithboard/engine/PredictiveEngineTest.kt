package app.zenithboard.engine

import app.zenithboard.core.predict.NgramModel
import app.zenithboard.core.predict.PredictionEngine
import app.zenithboard.core.predict.TrieDictionary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PredictiveEngineTest {

    private class FakeDictionarySource(var loads: Int = 0) : DictionarySource {
        override fun words(): List<Pair<String, Int>> {
            loads++
            return listOf("hello" to 100, "help" to 90, "world" to 70, "morning" to 60, "night" to 59)
        }
    }

    private val normalField = FieldContext(incognito = false, password = false)
    private val incognitoField = FieldContext(incognito = true, password = false)
    private val passwordField = FieldContext(incognito = false, password = true)

    private fun engine(source: DictionarySource = FakeDictionarySource()): PredictiveEngine {
        val dictionary = TrieDictionary()
        val core = PredictionEngine(dictionary, NgramModel.withDefaultSeeds())
        return PredictiveEngine(core, dictionary, source, Dispatchers.Unconfined)
    }

    @Test
    fun bundledWordsAreLoadedExactlyOnce() = runTest {
        val source = FakeDictionarySource()
        val engine = engine(source)

        engine.warmUp()
        engine.warmUp()
        engine.suggestions("he", emptyList())
        engine.suggestions("w", emptyList())

        assertEquals(1, source.loads)
    }

    @Test
    fun typedFragmentYieldsCompletionsAndCorrections() = runTest {
        val engine = engine()

        val completions = engine.suggestions("he", emptyList())
        val corrections = engine.suggestions("helo", emptyList())

        assertEquals(listOf("hello", "help"), completions.map { it.text })
        assertTrue(completions.all { it.kind == SuggestionKind.COMPLETION })
        assertEquals("help", corrections.first().text)
        assertEquals(SuggestionKind.CORRECTION, corrections.first().kind)
    }

    @Test
    fun betweenWordsTheEnginePredictsTheNextWord() = runTest {
        val engine = engine()

        val suggestions = engine.suggestions("", listOf("good"))

        assertTrue("morning" in suggestions.map { it.text })
        assertTrue(suggestions.all { it.kind == SuggestionKind.NEXT_WORD })
    }

    @Test
    fun committedWordsAreLearnedInOrdinaryFields() = runTest {
        val engine = engine()

        engine.onWordCommitted("the", "zenithism", normalField)

        assertTrue(engine.suggestions("zenith", emptyList()).map { it.text }.contains("zenithism"))
    }

    @Test
    fun nothingIsLearnedInIncognitoOrPasswordFields() = runTest {
        val engine = engine()

        engine.onWordCommitted("the", "zenithism", incognitoField)
        engine.onWordCommitted("the", "hunter2x", passwordField)

        assertTrue(engine.suggestions("zenith", emptyList()).isEmpty())
        assertTrue(engine.suggestions("hunter", emptyList()).isEmpty())
    }

    @Test
    fun punctuationAndSingleLettersAreNeverLearned() = runTest {
        val engine = engine()

        engine.onWordCommitted("the", "...", normalField)
        engine.onWordCommitted("a", "b", normalField)

        assertTrue(engine.suggestions("..", emptyList()).isEmpty())
    }

    @Test
    fun resetSessionDropsLearnedWordsButKeepsTheBundledOnes() = runTest {
        val engine = engine()
        engine.onWordCommitted("the", "zenithism", normalField)

        engine.resetSession()

        assertTrue(engine.suggestions("zenith", emptyList()).isEmpty())
        assertEquals("hello", engine.suggestions("hello", emptyList()).first().text)
    }
}

class WordListParserTest {

    @Test
    fun parsesWordAndFrequencyLines() {
        assertEquals("hello" to 900, WordListParser.parseLine("hello 900"))
        assertEquals("hello" to 900, WordListParser.parseLine("  hello\t900  "))
    }

    @Test
    fun aWordWithoutAFrequencyGetsTheDefault() {
        assertEquals("hello" to WordListParser.DEFAULT_FREQUENCY, WordListParser.parseLine("hello"))
    }

    @Test
    fun blankLinesAndCommentsAreSkipped() {
        assertEquals(null, WordListParser.parseLine(""))
        assertEquals(null, WordListParser.parseLine("   "))
        assertEquals(null, WordListParser.parseLine("# common English words"))
    }
}
