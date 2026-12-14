package app.zenithboard.core.text

/**
 * Deterministic cleanup for dictated text: spoken sentences arrive without punctuation
 * and often without capitalisation. The polisher never rewrites words — only layout:
 * punctuation, spacing and case — so what the user said stays what the user said.
 */
object TranscriptPolisher {

    /** Cleaned-up transcript: trimmed, single-spaced, capitalised and terminated. */
    fun polish(transcript: String): String {
        var text = transcript.trim().replace(WHITESPACE, " ")
        if (text.isEmpty()) return text
        text = STANDALONE_I.replace(text) { match -> match.groupValues[1] + "I" }
        text = capitaliseSentences(text)
        if (text.last().isLetterOrDigit()) text += "."
        return text
    }

    /** Capitalises the first letter of every sentence. */
    private fun capitaliseSentences(text: String): String {
        val builder = StringBuilder(text.length)
        var capitalise = true
        for (c in text) {
            builder.append(if (capitalise) c.uppercaseChar() else c)
            capitalise =
                when {
                    c == '.' || c == '!' || c == '?' -> true
                    c.isWhitespace() -> capitalise
                    else -> false
                }
        }
        return builder.toString()
    }

    private val WHITESPACE = Regex("\\s+")

    /** A lowercase "i" standing on its own, as in dictated speech ("i said so"). */
    private val STANDALONE_I = Regex("(^|\\s)i(?=$|\\s|[.,!?;:])")
}
