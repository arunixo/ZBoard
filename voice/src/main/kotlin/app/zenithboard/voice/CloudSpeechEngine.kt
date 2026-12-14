package app.zenithboard.voice

import app.zenithboard.core.di.IoDispatcher
import app.zenithboard.core.json.MiniJson
import app.zenithboard.core.json.optString
import app.zenithboard.core.privacy.DenialReason
import app.zenithboard.core.privacy.NetworkDecision
import app.zenithboard.core.privacy.NetworkPurpose
import app.zenithboard.core.privacy.PrivacyGuard
import app.zenithboard.settings.HttpClientProvider
import app.zenithboard.settings.NetworkBlockedException
import app.zenithboard.settings.SettingsRepository
import app.zenithboard.settings.bearerAuthorization
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Transcribes a recording with an OpenAI-compatible transcription endpoint
 * (`POST /audio/transcriptions`, multipart `file` + `model`, JSON reply `{"text": ...}`)
 * using an API key the user brings. No key is bundled and none is requested by default:
 * nothing is sent until the user has stored one and the network policy allows the upload.
 *
 * The request travels through [HttpClientProvider], so Local-Only mode, the incognito
 * rule and the optional proxy tunnel all apply here without this class knowing about them.
 */
class CloudSpeechEngine(
    private val http: HttpClientProvider,
    private val settings: SettingsRepository,
    private val recorder: VoiceRecorder,
    @IoDispatcher private val io: CoroutineDispatcher,
    private val endpoint: String = DEFAULT_ENDPOINT,
    private val model: String = DEFAULT_MODEL,
) : SpeechEngine {

    override val isAvailable: Boolean
        get() = true

    private val endpointer = Endpointer()

    override suspend fun listen(fieldIncognito: Boolean, observer: ListenObserver): String {
        // Decided before a single sample is recorded: a refused upload must not leave the
        // microphone open, and an incognito field is only served when the user allowed it.
        val decision = http.decide(NetworkPurpose.VOICE_TRANSCRIPTION, fieldIncognito)
        if (decision is NetworkDecision.Denied) throw SpeechException(VoiceFailure.NETWORK_BLOCKED, decision.reason)
        val apiKey = settings.current().voiceApiKey?.takeIf { it.isNotBlank() }
            ?: throw SpeechException(VoiceFailure.NETWORK_BLOCKED, DenialReason.NO_CREDENTIAL)

        endpointer.reset()
        val audio = recorder.record(
            shouldStop = { level -> endpointer.shouldStop(level, System.currentTimeMillis()) },
            onLevel = observer::onLevel,
        )
        try {
            if (!endpointer.heardSpeech) throw SpeechException(VoiceFailure.NO_SPEECH)
            observer.onProcessing()
            return transcribe(audio, apiKey)
        } finally {
            audio.wipe()
        }
    }

    override fun stop() = recorder.stop()

    /** Sends [audio] as WAV and returns the transcript; throws [SpeechException] on any failure. */
    internal suspend fun transcribe(audio: PcmAudio, apiKey: String): String {
        val client = http.clientFor(NetworkPurpose.VOICE_TRANSCRIPTION)
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(FIELD_FILE, FILE_NAME, audio.toWav().toRequestBody(WAV))
            .addFormDataPart(FIELD_MODEL, model)
            .build()
        val request = Request.Builder()
            .url(endpoint)
            .post(body)
            .bearerAuthorization(apiKey)
            .build()

        val response = try {
            withContext(io) { client.newCall(request).execute() }
        } catch (blocked: NetworkBlockedException) {
            throw SpeechException(VoiceFailure.NETWORK_BLOCKED, DenialReason.LOCAL_ONLY_MODE, blocked)
        } catch (offline: IOException) {
            PrivacyGuard.logThrowable(TAG, "transcription request failed", offline)
            throw SpeechException(VoiceFailure.SERVICE_ERROR, cause = offline)
        }
        return response.use {
            val payload = it.body?.string().orEmpty()
            if (!it.isSuccessful) {
                PrivacyGuard.log(TAG, "transcription endpoint returned status=${it.code}")
                throw SpeechException(VoiceFailure.SERVICE_ERROR)
            }
            val text = runCatching { MiniJson.parse(payload).optString(FIELD_TEXT) }
                .getOrNull()
                ?.trim()
                .orEmpty()
            if (text.isEmpty()) throw SpeechException(VoiceFailure.NO_SPEECH)
            text
        }
    }

    companion object {
        const val DEFAULT_ENDPOINT = "https://api.openai.com/v1/audio/transcriptions"
        const val DEFAULT_MODEL = "gpt-transcribe"
        const val FIELD_FILE = "file"
        const val FIELD_MODEL = "model"
        const val FIELD_TEXT = "text"
        const val FILE_NAME = "speech.wav"
        val WAV = "audio/wav".toMediaType()
        private const val TAG = "ZenithVoice"
    }
}
