package app.zenithboard.core.translate

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalTranslationEngineTest {

    private val engine = LocalTranslationEngine()

    @Test
    fun commonBengaliPhrasesTranslateOffline() = runBlocking {
        val result = engine.translate("\u09A7\u09A8\u09CD\u09AF\u09AC\u09BE\u09A6", null, Languages.ENGLISH)
        assertEquals("thank you", result!!.translated)
        assertEquals(Languages.BENGALI, result.sourceLanguage)
        assertTrue(result.usedLocal)
    }

    @Test
    fun englishPhrasesTranslateBackIntoBengali() = runBlocking {
        val result = engine.translate("Thank you", Languages.ENGLISH, Languages.BENGALI)
        assertEquals("\u09A7\u09A8\u09CD\u09AF\u09AC\u09BE\u09A6", result!!.translated)
        assertFalse(result.usedLocal.not())
    }

    @Test
    fun trailingSentencePunctuationIsStrippedBeforeMatching() = runBlocking {
        val result = engine.translate("\u09A7\u09A8\u09CD\u09AF\u09AC\u09BE\u09A6!", null, Languages.ENGLISH)
        assertEquals("thank you", result!!.translated)
    }

    @Test
    fun knownWordsTranslateOneByOne() = runBlocking {
        val result = engine.translate("\u0986\u09AE\u09BF \u09AD\u09BE\u09B2\u09CB", null, Languages.ENGLISH)
        assertEquals("I good", result!!.translated)
    }

    @Test
    fun unknownTextReturnsNull() = runBlocking {
        assertNull(engine.translate("zzzqqq", Languages.ENGLISH, Languages.BENGALI))
    }

    @Test
    fun identicalLanguagesAreRefused() = runBlocking {
        assertNull(engine.translate("hello", Languages.ENGLISH, Languages.ENGLISH))
    }

    @Test
    fun blankTextReturnsNull() = runBlocking {
        assertNull(engine.translate("!", null, Languages.ENGLISH))
    }
}
