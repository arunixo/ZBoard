package app.zenithboard.core.privacy

/**
 * The only logging door in the process. By default there is no sink at all, so a call in
 * a release build costs one branch and writes nothing. Debug installs attach a sink, and
 * every message passes through [DataSanitizer] before it reaches that sink.
 *
 * There is deliberately no overload that accepts user content: callers describe what
 * happened ("voice session failed", "suggestion count=3"), never what was typed.
 */
object PrivacyGuard {

    @Volatile
    var sink: ((tag: String, message: String) -> Unit)? = null

    fun log(tag: String, message: String) {
        sink?.invoke(tag, DataSanitizer.sanitize(message))
    }

    fun logThrowable(tag: String, where: String, throwable: Throwable) {
        log(tag, "$where: ${DataSanitizer.sanitizeThrowable(throwable)}")
    }

    /** Mentions user content in a log line by shape only: its length, never its characters. */
    fun describe(content: CharSequence?): String = DataSanitizer.describe(content)
}

/** The closed vocabulary of analytics events. Adding one is a deliberate, reviewed act. */
enum class AnalyticsEvent {
    SUGGESTION_SHOWN,
    SUGGESTION_ACCEPTED,
    GLIDE_COMPLETED,
    VOICE_STARTED,
    VOICE_COMPLETED,
    VOICE_FAILED,
    TRANSLATION_COMPLETED,
}

/** The only dimensions an event may carry. All of them are numbers; none is free text. */
enum class AnalyticsDimension { COUNT, DURATION_MS, MODE, KIND }

/**
 * Gate in front of the analytics transport.
 *
 * The signature makes a content leak impossible without reflection: an event is an enum
 * constant and its dimensions are an enum key paired with a Long. In Local-Only mode the
 * gate drops everything before it reaches the transport.
 */
class AnalyticsGate(
    private val localOnly: () -> Boolean,
    private val transport: (AnalyticsEvent, Map<AnalyticsDimension, Long>) -> Unit,
) {

    fun track(event: AnalyticsEvent, dimensions: Map<AnalyticsDimension, Long> = emptyMap()) {
        if (localOnly()) return
        transport(event, dimensions)
    }
}
