package app.zenithboard.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where a dictation session may send its audio and transcript. The route is decided
 * once, at session start, from the user's mode switches and the field's privacy state —
 * never per-frame — so the pipeline cannot silently drift between local and cloud
 * halfway through a sentence.
 */
enum class SessionPolicy {
    /**
     * The on-device recognizer only. Chosen when no cloud key is configured, when the
     * user set Local-Only mode, or when the field is private and cloud-in-incognito is
     * off. The default of the defaults.
     */
    ON_DEVICE_ONLY,

    /**
     * The on-device recognizer runs first; the cloud engine is only consulted if it
     * failed or produced nothing. Local work is never skipped when the policy allows
     * cloud at all — that is what "local-first" means here.
     */
    LOCAL_FIRST_CLOUD_FALLBACK,
}

/**
 * The session-policy decision, pure and total: given the four switches, there is exactly
 * one answer. A private field without the explicit cloud-in-incognito opt-in stays
 * ON_DEVICE_ONLY no matter what else is configured — the opt-in can unlock the cloud for
 * incognito fields, but nothing can unlock it for a password field, which never reaches
 * voice at all (the controller refuses to open the panel there). The engine choice
 * itself (on-device vs cloud) remains [VoiceRouter]'s job; this decides whether the
 * cloud is even admissible for the session.
 */
fun resolveSessionPolicy(
    localOnlyMode: Boolean,
    fieldIncognito: Boolean,
    cloudInIncognito: Boolean,
    hasCloudKey: Boolean,
): SessionPolicy {
    if (!hasCloudKey || localOnlyMode) return SessionPolicy.ON_DEVICE_ONLY
    if (fieldIncognito && !cloudInIncognito) return SessionPolicy.ON_DEVICE_ONLY
    return SessionPolicy.LOCAL_FIRST_CLOUD_FALLBACK
}

/**
 * The dictation pipeline's session lifecycle: start, barge-in, stop, cancel, release.
 *
 * The pipeline is the single door the input service walks through — it never touches
 * [VoiceInputManager] directly — so every entry point is guarded the same way: a start
 * while a session is Processing is a barge-in (the stale session is cancelled first,
 * the microphone never wedges), a stop/cancel on an idle pipeline is a no-op, and
 * [release] tears the recognizers down on the service's onDestroy.
 */
@Singleton
class VoiceTranslationPipeline
    @Inject
    constructor(
        private val voice: VoiceInputManager,
    ) {
        private val _route = MutableStateFlow(SessionPolicy.ON_DEVICE_ONLY)

        /** The policy the live (or most recent) session was admitted under. */
        val route: StateFlow<SessionPolicy> = _route.asStateFlow()

        /** Mirrors the underlying manager so the UI can show the live microphone. */
        val state: StateFlow<VoiceState> get() = voice.state

        /** The recording level, for the overlay's waveform. */
        val level: StateFlow<Float> get() = voice.level

        /** True while a session is listening or processing. */
        val isActive: Boolean get() = voice.isActive

        /**
         * Opens a dictation session under the policy the switches imply. Returns the
         * policy so the caller can log or display it; the session itself starts with the
         * on-device recognizer in every policy — cloud is a fallback, never the first tap.
         */
        fun start(
            fieldIncognito: Boolean,
            localOnlyMode: Boolean,
            cloudInIncognito: Boolean,
            hasCloudKey: Boolean,
        ): SessionPolicy {
            val decided = resolveSessionPolicy(localOnlyMode, fieldIncognito, cloudInIncognito, hasCloudKey)
            _route.value = decided
            // Barge-in is the manager's semantics: a start over a Processing session
            // cancels the stale one first, so a double tap can never wedge the microphone.
            voice.start(fieldIncognito)
            return decided
        }

        /** The user finished: hand the transcript over (the overlay takes it from here). */
        fun stop() {
            voice.stop()
        }

        /** The user dismissed, or the field moved on: drop everything uncommitted. */
        fun cancel() {
            voice.cancel()
        }

        /**
         * The host paused the input view (rotation, a fullscreen surface, a race):
         * audio capture is stopped and released now, not at onDestroy, so the
         * microphone indicator goes dark while no keyboard is showing.
         */
        fun pauseForHost() {
            voice.cancel()
        }

        /** The service is dying: recognizers and audio released for good. */
        fun release() {
            voice.release()
        }
    }
