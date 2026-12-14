package app.zenithboard.core.predict

/**
 * Ranks candidate words by combining four signals:
 *
 *  1. prefix completion from the [TrieDictionary] (what the user started typing),
 *  2. next-word association from the n-gram table (what usually follows the previous word),
 *  3. spelling correction when the typed fragment has no (or too few) completions,
 *  4. an optional neural [LanguageModel] that is blended in between words when one is attached.
 *
 * The engine is pure Kotlin: it knows nothing about Android, InputConnection or views,
 * which keeps it unit-testable and deterministic.
 */
class PredictionEngine(
    private val dictionary: TrieDictionary,
    private val ngrams: NgramModel,
    private val neural: NeuralLanguageModel? = null,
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
            return nextTokenPrediction(previousWords.map { it.lowercase() }, limit).map { it.token }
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

    /**
     * Next-token prediction for the moment between words.
     *
     * Both models are normalised to 0..1 before blending, so a neural backend with a
     * different output range cannot drown out the n-gram table. With no neural model
     * attached the result is the plain n-gram ranking.
     */
    fun nextTokenPrediction(context: List<String>, limit: Int = 3): List<ScoredToken> {
        if (limit <= 0) return emptyList()
        val normalized = context.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val pool = limit * CANDIDATE_POOL
        val blended = HashMap<String, Double>()

        for (candidate in ngramModel.topNext(normalized, pool)) {
            blended[candidate.token] = (blended[candidate.token] ?: 0.0) + (1.0 - NEURAL_WEIGHT) * candidate.score
        }
        if (neural?.isAvailable == true) {
            for (candidate in neural.topNext(normalized, pool)) {
                blended[candidate.token] = (blended[candidate.token] ?: 0.0) + NEURAL_WEIGHT * candidate.score
            }
        }

        return blended.entries
            .map { ScoredToken(it.key, it.value) }
            .sortedWith(compareByDescending<ScoredToken> { it.score }.thenBy { it.token })
            .take(limit)
    }

    /** Feeds a finished word plus its predecessor into the session model. */
    fun observeWord(previous: String, word: String) {
        ngrams.observe(previous, word)
        dictionary.insertSession(word)
    }

    /** Wipes all session learning. Called on field switch and when input hides. */
    fun resetSession() {
        ngrams.clear()
        dictionary.clearSession()
        neural?.resetSession()
    }

    private val ngramModel = NgramLanguageModel(ngrams)

    companion object {
        private const val NEXT_WORD_BONUS = 10
        private const val CORRECTION_BONUS = 40
        private const val MAX_CORRECTION_DISTANCE = 2
        private const val CANDIDATE_POOL = 4
        const val NEURAL_WEIGHT = 0.3
    }
}
