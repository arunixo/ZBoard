package app.zenithboard.voice

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Speech engine built on the device's own recognizer service (`android.speech`).
 *
 * ZenithBoard hands nothing to the network here: the audio is captured by the system's
 * recognizer service, a separate process outside this app. With [preferOffline] the intent
 * carries `EXTRA_PREFER_OFFLINE`, which asks that service to use its on-device model. An
 * honest limit of this design: whether a vendor's recognizer service honours the request is
 * not something an app can verify or enforce, which is why Local-Only users who need a
 * guarantee are pointed at an in-process acoustic model (the neural slot of the engine).
 *
 * Raw audio buffers offered by the service in `onBufferReceived` are deliberately ignored,
 * and nothing heard is ever written to disk.
 */
class SystemSpeechEngine(private val context: Context, private val preferOffline: Boolean = true) : SpeechEngine {

    override val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var recognizer: SpeechRecognizer? = null

    override suspend fun listen(fieldIncognito: Boolean, observer: ListenObserver): String =
        withContext(Dispatchers.Main) {
            if (!isAvailable) throw SpeechException(VoiceFailure.UNAVAILABLE)
            // fieldIncognito is deliberately not consulted: the device's recognizer is used
            // exactly the same way in an incognito field, which is what keeps voice typing
            // available there without any upload.

            val active = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = active
            try {
                suspendCancellableCoroutine { continuation ->
                    active.setRecognitionListener(object : RecognitionListener {
                        override fun onResults(results: Bundle) {
                            val text = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                ?.trim()
                            if (text.isNullOrEmpty()) {
                                continuation.resumeWithException(SpeechException(VoiceFailure.NO_SPEECH))
                            } else {
                                continuation.resume(text)
                            }
                        }

                        override fun onError(error: Int) {
                            continuation.resumeWithException(SpeechException(failureFor(error)))
                        }

                        override fun onRmsChanged(rmsdB: Float) {
                            observer.onLevel(levelFrom(rmsdB))
                        }

                        override fun onBeginningOfSpeech() = Unit
                        override fun onBufferReceived(buffer: ByteArray?) = Unit
                        override fun onEndOfSpeech() = Unit
                        override fun onPartialResults(partialResults: Bundle?) = Unit
                        override fun onReadyForSpeech(params: Bundle?) = Unit
                        override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    })
                    active.startListening(recognizerIntent())
                    continuation.invokeOnCancellation { active.cancel() }
                }
            } finally {
                // The recognizer service is a separate process: on some vendor builds
                // stopListening/cancel throw when the session already ended, and destroy
                // throws when called twice. None of that may escape — the session result
                // (or its cancellation) matters, the teardown result does not.
                runCatching { active.stopListening() }
                runCatching { active.cancel() }
                runCatching { active.destroy() }
                recognizer = null
            }
        }

    /** Ends the utterance; the service then delivers its final result. */
    override fun stop() {
        val active = recognizer ?: return
        mainHandler.post {
            if (recognizer === active) runCatching { active.stopListening() }
        }
    }

    private fun recognizerIntent(): android.content.Intent =
        android.content.Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, java.util.Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (preferOffline) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }

    companion object {

        /** Maps the recognizer's error codes onto the small set the UI and logs know. */
        internal fun failureFor(error: Int): VoiceFailure = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceFailure.NO_SPEECH
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceFailure.NO_PERMISSION
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_SERVER,
            -> VoiceFailure.SERVICE_ERROR
            else -> VoiceFailure.SERVICE_ERROR
        }

        /** RecognitionListener reports RMS in dB (roughly -10 at silence up to 10 at loud speech). */
        internal fun levelFrom(rmsdB: Float): Float =
            if (rmsdB.isNaN()) 0f else ((rmsdB - SILENCE_DB) / (LOUD_DB - SILENCE_DB)).coerceIn(0f, 1f)

        private const val SILENCE_DB = -2f
        private const val LOUD_DB = 10f
    }
}
