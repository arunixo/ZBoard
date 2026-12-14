package app.zenithboard.voice

import app.zenithboard.core.text.ScriptDetector
import app.zenithboard.core.text.TranscriptPolisher
import app.zenithboard.core.translate.TranslationEngine
import app.zenithboard.core.translate.TranslationResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns a finished dictation into the text that lands in the field: script detection,
 * the polish pass, and — when the user asked for it and the transcript is not already in
 * the target language — translation.
 *
 * The offline engine always runs first, in incognito fields and in Local-Only mode too;
 * the cloud engine is only a fallback for text the offline table cannot cover, and it
 * consults the network policy itself before sending anything. When a translation exists
 * it is held in [pending] for the overlay: nothing is committed until the user taps.
 */
@Singleton
class VoiceTranslationCoordinator
    @Inject
    constructor(
        @LocalTranslate private val local: TranslationEngine,
        @CloudTranslate private val cloud: TranslationEngine,
    ) {

        private val _pending = MutableStateFlow<TranslationResult?>(null)

        /** The translation waiting for the user's decision, or null. */
        val pending: StateFlow<TranslationResult?> = _pending.asStateFlow()

        /**
         * @return the text to commit directly, or null when a translation is waiting in
         * [pending] for the overlay.
         */
        suspend fun process(
            transcript: String,
            targetLanguage: String,
            translationEnabled: Boolean,
            fieldIncognito: Boolean,
        ): String? {
            val source = ScriptDetector.detect(transcript)
            val polished = TranscriptPolisher.polish(transcript)
            if (!translationEnabled || source == targetLanguage) return polished
            val result =
                local.translate(polished, source, targetLanguage, fieldIncognito)
                    ?: cloud.translate(polished, source, targetLanguage, fieldIncognito)
            if (result == null) return polished
            _pending.value = result
            return null
        }

        /** Clears the overlay once the user resolved it, or the field lost focus. */
        fun resolve() {
            _pending.value = null
        }
    }
