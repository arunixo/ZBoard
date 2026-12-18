package app.zenithboard.core.predict

/**
 * The pure half of the system spell checker: which tokens are worth checking and
 * what to suggest for them.
 *
 * Deliberately conservative — a squiggle on a name or an acronym is worse than no
 * squiggle at all, so capitalised words (proper nouns and sentence starts),
 * acronyms, digits, apostrophes and short tokens are left alone. Only words the
 * dictionary cannot spell and that sit within [MAX_EDIT_DISTANCE] edits of a word
 * it does know are flagged, which is also what keeps non-English text quiet: a
 * word from another script never lands within two edits of an English word.
 */
object SpellCheckRules {

    /** Shortest token worth checking; one- and two-letter words are noise. */
    const val MIN_LENGTH = 3

    /** Typo range: one or two edits catches "teh" and "recieve" without false alarms. */
    const val MAX_EDIT_DISTANCE = 2

    private val WORD = Regex("[A-Za-z]+")

    /** The first letter-run of a checked chunk, or null when there is none. */
    fun firstWord(text: String): String? = WORD.find(text)?.value

    /** False for acronyms, names, sentence starts, digits and anything too short. */
    fun isCheckable(word: String): Boolean {
        if (word.length < MIN_LENGTH) return false
        if (word.any { !it.isLetter() }) return false
        if (word.all { it.isUpperCase() }) return false
        if (word[0].isUpperCase()) return false
        return true
    }

    /** The dictionary's closest known spellings for [word], most frequent first. */
    fun suggestions(
        dictionary: TrieDictionary,
        word: String,
        limit: Int,
    ): List<String> =
        if (limit <= 0) {
            emptyList()
        } else {
            dictionary.wordsWithinDistance(word, MAX_EDIT_DISTANCE, limit).map { it.word }
        }
}
