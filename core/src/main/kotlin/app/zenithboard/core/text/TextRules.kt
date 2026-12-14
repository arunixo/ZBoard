package app.zenithboard.core.text

/**
 * Pure text transformation rules shared by the IME layer: sentence
 * capitalisation, double-space-to-period and capitalisation-preserving
 * suggestion rendering. No Android imports so every rule is unit tested.
 */
object TextRules {

    private val SENTENCE_TERMINATORS = charArrayOf('.', '!', '?', '।', '؟', '。', '…')

    fun isSentenceTerminator(c: Char): Boolean = c in SENTENCE_TERMINATORS

    /** A brand new field, or the previous char ended a sentence. */
    fun shouldCapitalizeAfter(previous: Char?): Boolean =
        previous == null || isSentenceTerminator(previous)

    fun capitalizeFirst(word: String): String =
        if (word.isEmpty())
            word
        else
            word.substring(0, 1).uppercase() + word.substring(1).lowercase()

    /**
     * Re-applies the capitalisation the user typed onto a suggestion. `helo` picks
     * `Hello` when the user typed an uppercase first letter, otherwise stays lower.
     */
    fun matchCapitalization(suggestion: String, typed: String): String {
        val first = typed.firstOrNull() ?: return suggestion
        return if (first.isUpperCase()) capitalizeFirst(suggestion) else suggestion
    }

    /**
     * True when `text` ends with exactly one space after a word — the state from
     * which a second space becomes a period+space (double-space period rule).
     */
    fun endsWithSingleSpace(text: String): Boolean {
        if (!text.endsWith(' ')) return false
        val before = text.dropLast(1)
        return before.isNotEmpty() && !before.endsWith(' ')
    }

    /** True when the fragment is only whitespace, i.e. between words. */
    fun isWhitespaceOnly(text: String): Boolean = text.isNotBlank() && text.trim().isEmpty()

    /** Strips a trailing space so a suggestion can replace the current word cleanly. */
    fun currentWordPrefix(textBeforeCursor: String): String {
        val fragment = textBeforeCursor.dropLastWhile { it != ' ' }
        return textBeforeCursor.substring(fragment.length)
    }

    fun previousWords(textBeforeCursor: String, count: Int): List<String> {
        val trimmed = textBeforeCursor.trim()
        if (trimmed.isEmpty()) return emptyList()
        return trimmed.split(Regex("\\s+")).takeLast(count).filter { it.isNotBlank() }
    }
}
