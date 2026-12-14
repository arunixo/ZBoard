package app.zenithboard.voice

import app.zenithboard.core.privacy.DenialReason

/** Why a voice session ended without text. Fixed constants, so they are safe to log and show. */
enum class VoiceFailure {
    /** The app has not been granted RECORD_AUDIO. */
    NO_PERMISSION,

    /** This device offers no speech recognizer the app can talk to. */
    UNAVAILABLE,

    /** The network policy refused the upload (Local-Only, an incognito field, or no API key). */
    NETWORK_BLOCKED,

    /** The microphone could not be opened or stopped delivering samples. */
    AUDIO_CAPTURE,

    /** The speech service or the cloud endpoint returned an error. */
    SERVICE_ERROR,

    /** Listening ended before any speech was detected. */
    NO_SPEECH,
}

/** Lifecycle of one voice session; observed by the keyboard's overlay. */
sealed interface VoiceState {
    data object Idle : VoiceState
    data object Listening : VoiceState
    data object Processing : VoiceState
    data class Finished(val text: String) : VoiceState
    data class Failed(val failure: VoiceFailure, val reason: DenialReason? = null) : VoiceState
}

/** Raised by an engine when a session cannot produce text. */
class SpeechException(
    val failure: VoiceFailure,
    val reason: DenialReason? = null,
    cause: Throwable? = null,
) : Exception(failure.name, cause)
