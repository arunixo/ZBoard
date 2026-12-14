package app.zenithboard.voice

import app.zenithboard.core.translate.TranslationEngine
import app.zenithboard.core.translate.TranslationResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTranslationCoordinatorTest {

    private class FakeEngine(override val isLocal: Boolean) : TranslationEngine {
        var answer: TranslationResult? = null
        var lastFieldIncognito: Boolean? = null

        override suspend fun translate(
            text: String,
            sourceLanguage: String?,
            targetLanguage: String,
            fieldIncognito: Boolean,
        ): TranslationResult? {
            lastFieldIncognito = fieldIncognito
            return answer?.copy(original = text)
        }
    }

    private val local = FakeEngine(isLocal = true)
    private val cloud = FakeEngine(isLocal = false)
    private val coordinator = VoiceTranslationCoordinator(local, cloud)

    private val bengali = "\u09A7\u09A8\u09CD\u09AF\u09AC\u09BE\u09A6"

    @Test
    fun translationOffReturnsThePolishedOriginal() = runTest {
        val out = coordinator.process("hello there", "en", translationEnabled = false, fieldIncognito = false)
        assertEquals("Hello there.", out)
        assertNull(coordinator.pending.value)
    }

    @Test
    fun aTranscriptAlreadyInTheTargetLanguageIsPolishedOnly() = runTest {
        local.answer = TranslationResult("x", "table", "bn", "en", true)
        val out = coordinator.process("hello there", "en", translationEnabled = true, fieldIncognito = false)
        assertEquals("Hello there.", out)
        assertNull(coordinator.pending.value)
    }

    @Test
    fun aDifferentLanguageHoldsTheResultForTheOverlay() = runTest {
        local.answer = TranslationResult("x", "thank you", "bn", "en", true)
        val out = coordinator.process(bengali, "en", translationEnabled = true, fieldIncognito = false)
        assertNull(out)
        assertEquals("thank you", coordinator.pending.value!!.translated)
        assertTrue(coordinator.pending.value!!.usedLocal)
    }

    @Test
    fun incognitoGoesLocalFirstAndTheCloudIsNeverAsked() = runTest {
        local.answer = TranslationResult("x", "thanks", "bn", "en", true)
        coordinator.process(bengali, "en", translationEnabled = true, fieldIncognito = true)
        assertEquals(true, local.lastFieldIncognito)
        assertNull(cloud.lastFieldIncognito)
    }

    @Test
    fun aLocalMissFallsBackToTheCloud() = runTest {
        local.answer = null
        cloud.answer = TranslationResult("x", "cloud words", "bn", "en", false)
        val out = coordinator.process(bengali, "en", translationEnabled = true, fieldIncognito = false)
        assertNull(out)
        assertEquals(false, cloud.lastFieldIncognito!!)
        assertEquals("cloud words", coordinator.pending.value!!.translated)
    }

    @Test
    fun whenNoEngineCoversItThePolishedOriginalIsCommitted() = runTest {
        local.answer = null
        cloud.answer = null
        val out = coordinator.process(bengali, "en", translationEnabled = true, fieldIncognito = false)
        assertEquals("$bengali.", out)
        assertNull(coordinator.pending.value)
    }

    @Test
    fun resolveClearsTheOverlay() = runTest {
        local.answer = TranslationResult("x", "thanks", "bn", "en", true)
        coordinator.process(bengali, "en", translationEnabled = true, fieldIncognito = false)
        coordinator.resolve()
        assertNull(coordinator.pending.value)
    }
}
