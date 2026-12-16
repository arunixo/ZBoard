package app.zenithboard.core.text

/**
 * Deterministic cleanup for dictated text: spoken sentences arrive without punctuation
 * and often without capitalisation, and they carry filler sounds ("um", "uh") the
 * speaker never meant to send. The polisher drops those fillers and fixes layout —
 * punctuation, spacing and case — but never rewrites a word that remains, so what the
 * user said stays what the user said.
 */
object TranscriptPolisher {

    /** Cleaned-up transcript: fillers dropped, trimmed, single-spaced, capitalised and terminated. */
    fun polish(transcript: String): String {
        var text = transcript.trim().replace(WHITESPACE, " ")
        if (text.isEmpty()) return text
        val withoutFillers = FILLER_SOUNDS.replace(text) { match -> match.groupValues[1] }
        if (withoutFillers != text) {
            // Removing a filler can orphan its punctuation ("um, hello" → ", hello") or
            // leave a doubled space; repair the layout before the sentence pass runs.
            text =
                withoutFillers
                    .replace(WHITESPACE, " ")
                    .replace(SPACE_BEFORE_PUNCTUATION, "$1")
                    .trim { it.isWhitespace() || it in ",.;:!?" }
            if (text.isEmpty()) return text
        }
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

    /**
     * Spoken filler sounds that carry no meaning: "um", "uh", "erm", "hmm" and friends,
     * each delimited by whitespace or the ends of the transcript (so "uh-huh" survives).
     * The leading whitespace is kept in the replacement so neighbouring words stay apart;
     * the layout repair in [polish] collapses whatever that leaves behind.
     */
    private val FILLER_SOUNDS = Regex("(?i)(^|\\s)(um+|uh+|erm+|er|hmm+|mm+|ah+)(?=$|\\s|[.,!?;:])")

    /** A space that drifted in front of punctuation ("hello um." → "hello ."). */
    private val SPACE_BEFORE_PUNCTUATION = Regex("\\s+([.,!?;:])")
}
