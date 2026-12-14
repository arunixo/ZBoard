package app.zenithboard.core.predict

/**
 * Ranks candidate words by combining three signals:
 *
 *  1. prefix completion from the [TrieDictionary] (what the user started typing),
 *  2. next-word association from the [NgramModel] (what usually follows the previous word),
 *  3. spelling correction when the typed fragment has no (or too few) completions.
 *
 * The engine is pure Kotlin: it knows nothing about Android, InputConnection or views,
 * which keeps it unit-testable and deterministic.
 */
class PredictionEngine(
    private val dictionary: TrieDictionary,
    private val ngrams: NgramModel,
) {

    /**
     * Returns up to [limit] suggestions for the fragment [prefix] typed so far.
     *
     * Suggestions are lowercase; the caller re-applies the user's own capitalisation
     * before committing, exactly like stock keyboards do.
     */
    fun suggest(prefix: String, previousWords: List<String>, limit: Int = 3): List<String> {
        val fragment = prefix.trim()
        if (fragment.isEmpty()) {
            val last = previousWords.lastOrNull()?.lowercase().orEmpty()
            return ngrams.predictNext(last, limit)
        }
        val last = previousWords.lastOrNull()?.lowercase().orEmpty()
        val scored = LinkedHashMap<String, Int>()

        for (candidate in dictionary.completePrefix(fragment, limit * 4)) {
            var score = candidate.frequency
            if (last.isNotEmpty()) score += ngrams.association(last, candidate.word) * NEXT_WORD_BONUS
            scored[candidate.word] = score
        }

        if (scored.size < limit) {
            for (candidate in dictionary.wordsWithinDistance(fragment, MAX_CORRECTION_DISTANCE, limit * 2)) {
                if (candidate.word in scored) continue
                // Only treat same-length neighbours as autocorrect candidates; longer
                // completions would surprise the user mid-word.
                if (candidate.word.length != fragment.length) continue
                var score = candidate.frequency + CORRECTION_BONUS
                if (last.isNotEmpty()) score += ngrams.association(last, candidate.word) * NEXT_WORD_BONUS
                scored[candidate.word] = score
            }
        }

        return scored.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
    }

    /** Feeds a finished word plus its predecessor into the session model. */
    fun observeWord(previous: String, word: String) {
        ngrams.observe(previous, word)
        dictionary.insert(word, TrieDictionary.SESSION_LEARNED_FREQUENCY)
    }

    /** Wipes all session learning. Called on field switch and when input hides. */
    fun resetSession() {
        ngrams.clear()
        dictionary.clearSession()
    }

    companion object {
        private const val NEXT_WORD_BONUS = 10
        private const val CORRECTION_BONUS = 40
        private const val MAX_CORRECTION_DISTANCE = 2
    }
}
