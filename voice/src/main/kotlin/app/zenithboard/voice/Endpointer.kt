package app.zenithboard.voice

/**
 * Finds the end of an utterance from loudness alone, so the cloud engine can stop
 * recording without a second tap. Pure arithmetic over a stream of levels in 0..1.
 */
class Endpointer(
    private val speechThreshold: Float = SPEECH_THRESHOLD,
    private val trailingSilenceMillis: Long = TRAILING_SILENCE_MILLIS,
    private val noSpeechTimeoutMillis: Long = NO_SPEECH_TIMEOUT_MILLIS,
) {

    var heardSpeech = false
        private set

    private var silentSince: Long? = null
    // Null until the first reading; 0 is a valid timestamp, so it cannot double as "not started".
    private var startedAt: Long? = null

    fun reset() {
        heardSpeech = false
        silentSince = null
        startedAt = null
    }

    /**
     * Feeds one loudness reading taken at [nowMillis]; returns true once listening should stop.
     * The first reading marks the start of the session.
     */
    fun shouldStop(level: Float, nowMillis: Long): Boolean {
        val start = startedAt ?: nowMillis.also { startedAt = it }
        val loud = level >= speechThreshold
        if (loud) {
            heardSpeech = true
            silentSince = null
            return false
        }
        if (heardSpeech) {
            val since = silentSince ?: nowMillis.also { silentSince = it }
            return nowMillis - since >= trailingSilenceMillis
        }
        return nowMillis - start >= noSpeechTimeoutMillis
    }

    companion object {
        const val SPEECH_THRESHOLD = 0.18f
        const val TRAILING_SILENCE_MILLIS = 1_400L
        const val NO_SPEECH_TIMEOUT_MILLIS = 6_000L
    }
}
