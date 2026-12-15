package app.zenithboard.voice

import app.zenithboard.core.di.ApplicationScope
import app.zenithboard.core.privacy.NetworkPurpose
import app.zenithboard.core.privacy.PrivacyGuard
import app.zenithboard.settings.HttpClientProvider
import app.zenithboard.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The single owner of voice input.
 *
 * One session at a time: [start] routes it to the device's recognizer or to the cloud
 * engine according to the user's mode and the network policy, [stop] ends the utterance and
 * [cancel] abandons it. The keyboard observes [state] and [level] and commits the text of a
 * [VoiceState.Finished] session; nothing is persisted by this class, so an incognito field
 * leaves no trace of what was said beyond the text the user asked to type.
 */
@Singleton
class VoiceInputManager
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val http: HttpClientProvider,
        @OnDeviceSpeech private val onDeviceEngine: SpeechEngine,
        @CloudSpeech private val cloudEngine: SpeechEngine,
        @ApplicationScope private val scope: CoroutineScope,
    ) {

        @Volatile
        private var session: Job? = null

        private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
        val state: StateFlow<VoiceState> = _state.asStateFlow()

        private val _level = MutableStateFlow(0f)
        val level: StateFlow<Float> = _level.asStateFlow()

        /** True while a session is recording or transcribing. */
        val isActive: Boolean
            get() = _state.value is VoiceState.Listening || _state.value is VoiceState.Processing

        /** Starts a session for the field being edited; ignored while another session runs. */
        fun start(fieldIncognito: Boolean) {
            // One recording at a time: a second tap while listening is a no-op, the key
            // toggles through [cancel] elsewhere. While the previous transcript is still
            // being processed, however, a new start is a "barge-in": the stale session is
            // abandoned so the microphone is free again instead of staying stuck.
            if (_state.value is VoiceState.Listening) return
            if (_state.value is VoiceState.Processing) cancel()
            _level.value = 0f
            _state.value = VoiceState.Listening
            session = scope.launch {
                val selection = VoiceRouter.select(
                    mode = settings.current().voiceMode,
                    onDeviceAvailable = onDeviceEngine.isAvailable,
                    cloudDecision = http.decide(NetworkPurpose.VOICE_TRANSCRIPTION, fieldIncognito),
                )
                val engine = when (selection) {
                    is VoiceRouter.Selection.Routed ->
                        if (selection.route == VoiceRoute.ON_DEVICE) onDeviceEngine else cloudEngine

                    is VoiceRouter.Selection.Refused -> {
                        PrivacyGuard.log(TAG, "voice refused kind=${selection.failure.name}")
                        _state.value = VoiceState.Failed(selection.failure, selection.reason)
                        return@launch
                    }
                }
                _state.value = try {
                    VoiceState.Finished(engine.listen(fieldIncognito, SessionObserver()))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (refused: SpeechException) {
                    PrivacyGuard.log(TAG, "voice failed kind=${refused.failure.name}")
                    VoiceState.Failed(refused.failure, refused.reason)
                } catch (failure: Exception) {
                    PrivacyGuard.logThrowable(TAG, "voice session failed", failure)
                    VoiceState.Failed(VoiceFailure.SERVICE_ERROR)
                }
                _level.value = 0f
            }
        }

        /** Ends the utterance; the session goes on to transcribe what was heard. */
        fun stop() {
            onDeviceEngine.stop()
            cloudEngine.stop()
        }

        /** Abandons the session; whatever was heard is discarded. */
        fun cancel() {
            stop()
            session?.cancel()
            session = null
            _level.value = 0f
            _state.value = VoiceState.Idle
        }

        /**
         * Releases everything voice holds. Called when the input method service is
         * destroyed: the recognizers are told to stop and the session job is dropped, so
         * no recorder can outlive the keyboard that started it.
         */
        fun release() {
            cancel()
        }

        /** Returns from Finished or Failed to Idle once the keyboard has shown the outcome. */
        fun acknowledge() {
            if (_state.value is VoiceState.Finished || _state.value is VoiceState.Failed) {
                _state.value = VoiceState.Idle
            }
        }

        private inner class SessionObserver : ListenObserver {
            override fun onLevel(level: Float) {
                _level.value = level.coerceIn(0f, 1f)
            }

            override fun onProcessing() {
                _level.value = 0f
                _state.value = VoiceState.Processing
            }
        }

        private companion object {
            const val TAG = "ZenithVoice"
        }
    }
