package app.zenithboard.core.predict

/** A candidate for the next token with its score in the range 0..1. */
data class ScoredToken(val token: String, val score: Double)

/**
 * Contract for any next-token model, from a bigram table to an on-device neural network.
 *
 * Context is ordered oldest-first, exactly as the user typed it; an empty context means
 * "start of text". Scores are only comparable inside one model, so blending happens in
 * [PredictionEngine] and never inside an implementation.
 */
interface LanguageModel {

    /** Number of distinct tokens the model can enumerate; 0 when it has no vocabulary table. */
    val vocabularySize: Int

    /** Probability that [token] follows [context], or 0 when the pair is unknown. */
    fun probability(context: List<String>, token: String): Double

    /** The [limit] highest-scoring tokens after [context], best first. */
    fun topNext(context: List<String>, limit: Int): List<ScoredToken>

    /** Forgets everything learned at runtime; bundled knowledge stays. */
    fun resetSession()
}

/** Exposes the bigram [NgramModel] through the [LanguageModel] contract. */
class NgramLanguageModel(private val ngrams: NgramModel) : LanguageModel {

    override val vocabularySize: Int
        get() = ngrams.vocabularySize()

    override fun probability(context: List<String>, token: String): Double {
        val previous = context.lastOrNull() ?: return 0.0
        val total = ngrams.totalCount(previous)
        if (total == 0) return 0.0
        return ngrams.association(previous, token).toDouble() / total
    }

    override fun topNext(context: List<String>, limit: Int): List<ScoredToken> {
        val previous = context.lastOrNull() ?: return emptyList()
        val total = ngrams.totalCount(previous)
        if (total == 0 || limit <= 0) return emptyList()
        return ngrams.successors(previous)
            .map { ScoredToken(it.key, it.value.toDouble() / total) }
            .sortedByDescending { it.score }
            .take(limit)
    }

    override fun resetSession() = ngrams.clear()
}

/**
 * Backend contract for a neural next-token model. An implementation wraps an on-device
 * inference runtime and must never touch the network: the whole point of the interface is
 * that predictions can stay on the device.
 */
interface NeuralBackend {

    /** True once the weights are loaded and the two methods below may be called. */
    val isReady: Boolean

    /** Tokens the model itself proposes for [context], best guess first; may be empty. */
    fun propose(context: List<String>, limit: Int): List<String>

    /** Relative score for each candidate given [context]; values need not be normalised. */
    fun score(context: List<String>, candidates: List<String>): DoubleArray

    /** Drops any runtime state that depends on what the user has typed. */
    fun resetSession() = Unit
}

/**
 * Neural next-token model behind the [LanguageModel] contract — the intentional stub of
 * this architecture.
 *
 * The blending, ranking and fallback paths in [PredictionEngine] are fully exercised with
 * this class in place, and wiring a real runtime later means supplying a [NeuralBackend]
 * and nothing else. Until then the stub reports no vocabulary and emits no candidates, so
 * every prediction falls back to the n-gram model.
 */
class NeuralLanguageModel(private val backend: NeuralBackend) : LanguageModel {

    /** True when a real backend is attached; the engine only queries the model when this is set. */
    val isAvailable: Boolean
        get() = backend.isReady

    override val vocabularySize: Int
        get() = 0

    override fun probability(context: List<String>, token: String): Double {
        if (!backend.isReady) return 0.0
        return backend.score(context, listOf(token)).firstOrNull()?.coerceIn(0.0, 1.0) ?: 0.0
    }

    override fun topNext(context: List<String>, limit: Int): List<ScoredToken> {
        if (!backend.isReady || limit <= 0) return emptyList()
        val candidates = backend.propose(context, limit * CANDIDATE_OVERFETCH)
        if (candidates.isEmpty()) return emptyList()
        val scores = backend.score(context, candidates)
        return candidates.indices
            .map { ScoredToken(candidates[it], scores[it].coerceIn(0.0, 1.0)) }
            .sortedByDescending { it.score }
            .take(limit)
    }

    override fun resetSession() = backend.resetSession()

    private companion object {
        const val CANDIDATE_OVERFETCH = 2
    }
}
