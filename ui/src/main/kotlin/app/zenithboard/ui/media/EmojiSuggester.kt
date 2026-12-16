package app.zenithboard.ui.media

/**
 * Context emoji: the strip swaps word suggestions for reaction candidates when the text
 * before the cursor gives a clear signal ("how do I …" offers thinking faces, a thank-you
 * offers folded hands). Pure rules over the last words only — nothing is sent anywhere
 * to decide them, and a password field never sees this at all.
 */
object EmojiSuggester {

    /** Up to [limit] emoji for the text being typed; empty when nothing signals a mood. */
    fun suggest(
        textBeforeCursor: String,
        limit: Int = 3,
    ): List<String> {
        val window = textBeforeCursor.takeLast(LAST_WORDS).lowercase()
        for ((pattern, emoji) in RULES) {
            if (pattern.containsMatchIn(window)) return emoji.take(limit)
        }
        return emptyList()
    }

    private const val LAST_WORDS = 80

    private const val BENGALI_THANKS = "\u09A7\u09A8\u09CD\u09AF\u09AC\u09BE\u09A6"
    private const val BENGALI_LOVE = "\u09AD\u09BE\u09B2\u09CB\u09AC\u09BE\u09B8\u09BF"
    private const val BENGALI_DONE = "\u09B6\u09C7\u09B7"

    /**
     * Ordered rules: the first match wins, so the question rule (checked first) outranks
     * the thanks rule for "why thank you". Bengali triggers share their rule with the
     * English ones. Every pattern runs with Java's Unicode character-class flag, because
     * the default `\b` only understands ASCII letters and would never fire on Bengali.
     */
    private val RULES: List<Pair<Regex, List<String>>> =
        listOf(
            rule("\\?\\s*$|^(who|what|when|where|why|how)\\b") to listOf("\uD83E\uDD14", "\u2753", "\uD83D\uDE42"),
            rule("\\b(thanks|thank|dhonnobad|$BENGALI_THANKS)\\b") to listOf("\uD83D\uDE4F", "\uD83D\uDE0A", "\uD83D\uDC4D"),
            rule("\\b(happy|birthday|congrat|great|awesome|shubho)\\b") to listOf("\uD83C\uDF89", "\uD83C\uDF82", "\uD83D\uDC4F"),
            rule("\\b(love|miss|adore|bhalobashi|$BENGALI_LOVE)\\b") to listOf("\u2764\uFE0F", "\uD83D\uDE0D"),
            rule("\\b(sorry|sad|rip|rest in peace|dukkhito)\\b") to listOf("\uD83D\uDE22", "\uD83E\uDD17"),
            rule("\\b(done|fixed|ok|okay|shesh|$BENGALI_DONE)\\b") to listOf("\u2705", "\uD83D\uDD25"),
            rule("\\b(late|night|morning|tired|sleep)\\b") to listOf("\u23F0", "\uD83D\uDE34"),
            rule("\\b(laugh|funny|lol|joke)\\b") to listOf("\uD83D\uDE02", "\uD83D\uDE04"),
        )

    /** Compiles a trigger pattern with Unicode-aware word boundaries (`(?U)`). */
    private fun rule(pattern: String): Regex = Regex("(?U)$pattern")
}
