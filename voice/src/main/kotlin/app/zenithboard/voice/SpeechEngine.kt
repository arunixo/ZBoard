package app.zenithboard.voice

/** Something that turns what the microphone hears into text. */
interface SpeechEngine {

    /** True when the engine can run on this device right now, before any recording starts. */
    val isAvailable: Boolean

    /**
     * Records until [stop] is called or the engine detects the end of the utterance,
     * reports loudness while listening, and returns the transcript.
     *
     * [fieldIncognito] tells the engine that the edited field forbids personalised
     * learning. An engine that needs the network refuses unless the network policy allows
     * the upload; an on-device engine ignores the flag and simply works.
     */
    suspend fun listen(fieldIncognito: Boolean, observer: ListenObserver): String

    /** Ends the utterance; [listen] returns, or fails, shortly afterwards. */
    fun stop()
}

/** Progress callbacks of one [SpeechEngine.listen] call. */
interface ListenObserver {
    /** Loudness of the last audio frame, 0..1. */
    fun onLevel(level: Float)

    /** Recording is over and the audio is being turned into text. */
    fun onProcessing() = Unit
}

/** Supplies raw audio to an engine that transcribes it itself. */
interface VoiceRecorder {

    /**
     * Records until [stop] is called or [shouldStop] returns true for a loudness reading,
     * reporting each reading through [onLevel]. Returns everything that was heard.
     */
    suspend fun record(shouldStop: (Float) -> Boolean, onLevel: (Float) -> Unit): PcmAudio

    /** Ends the recording started by the current [record] call. */
    fun stop()
}
