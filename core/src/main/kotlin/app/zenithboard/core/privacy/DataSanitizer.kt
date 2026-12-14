package app.zenithboard.core.privacy

/**
 * Redacts personally identifiable spans from anything that could ever reach a log
 * or an error report. The keyboard logs nothing in release builds at all; this
 * sanitizer is the second line of defence for debug builds and crash reports.
 */
object DataSanitizer {

    private val urlPattern = Regex("(?:https?://|www\\.)\\S+", RegexOption.IGNORE_CASE)
    private val ipv4Pattern = Regex("(?<!\\d)(?:\\d{1,3}\\.){3}\\d{1,3}(?!\\d)")
    private val emailPattern = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val phonePattern = Regex("(?<![0-9])\\+?[0-9][0-9\\s().-]{7,}[0-9](?![0-9])")
    private val longTokenPattern = Regex("\\b[A-Za-z0-9+/=]{24,}\\b")

    fun sanitize(message: String): String =
        message
            .replace(urlPattern, REDACTED_URL)
            .replace(ipv4Pattern, REDACTED_NETWORK)
            .replace(emailPattern, REDACTED_CONTACT)
            .replace(phonePattern, REDACTED_CONTACT)
            .replace(longTokenPattern, REDACTED_TOKEN)

    fun sanitizeThrowable(throwable: Throwable): String =
        sanitize("${throwable.javaClass.simpleName}: ${throwable.message.orEmpty()}")

    /**
     * Replaces user content with a shape-only description. Used when a diagnostic line
     * should mention that content existed without carrying any of its characters.
     */
    fun describe(content: CharSequence?): String = if (content == null) "none" else "len=${content.length}"

    const val REDACTED_URL = "[redacted-url]"
    const val REDACTED_NETWORK = "[redacted-network]"
    const val REDACTED_CONTACT = "[redacted-contact]"
    const val REDACTED_TOKEN = "[redacted-token]"

    private val REDACTION_MARKERS = listOf(REDACTED_URL, REDACTED_NETWORK, REDACTED_CONTACT, REDACTED_TOKEN)

    fun isRedacted(text: String): Boolean = REDACTION_MARKERS.any { text.contains(it) }
}
