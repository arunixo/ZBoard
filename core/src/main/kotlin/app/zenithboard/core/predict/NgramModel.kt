package app.zenithboard.core.predict

/**
 * Bigram next-word model with a small hand-seeded corpus of frequent transitions.
 *
 * Seeded knowledge and observations from the current session are stored separately:
 * [clear] wipes only what the user taught the model, so a fresh input field still
 * predicts from the bundled seeds. Everything lives in memory; nothing here touches
 * disk, which is what the privacy constitution requires of anything that has seen
 * what the user typed.
 */
class NgramModel(seeds: List<Pair<String, String>> = emptyList()) {

    private val seeded = HashMap<String, HashMap<String, Int>>(256)
    private val session = HashMap<String, HashMap<String, Int>>(64)
    private val seededTokens = HashSet<String>()
    private val sessionTokens = HashSet<String>()

    init {
        for ((first, second) in seeds) record(seeded, seededTokens, first, second)
    }

    /** Records that [next] followed [previous] once during this session. */
    fun observe(previous: String, next: String) {
        record(session, sessionTokens, previous, next)
    }

    private fun record(table: HashMap<String, HashMap<String, Int>>, tokens: HashSet<String>, previous: String, next: String) {
        val prev = previous.trim().lowercase()
        val nxt = next.trim().lowercase()
        if (prev.isEmpty() || nxt.isEmpty() || prev.length > MAX_TOKEN_LENGTH || nxt.length > MAX_TOKEN_LENGTH) return
        val row = table.getOrPut(prev) { HashMap(4) }
        row[nxt] = (row[nxt] ?: 0) + 1
        tokens.add(prev)
        tokens.add(nxt)
    }

    /** How many times [next] followed [previous], seeds and session observations combined. */
    fun association(previous: String, next: String): Int {
        val prev = previous.trim().lowercase()
        val nxt = next.trim().lowercase()
        return (seeded[prev]?.get(nxt) ?: 0) + (session[prev]?.get(nxt) ?: 0)
    }

    /** Every token seen after [previous] with its combined count. */
    fun successors(previous: String): Map<String, Int> {
        val prev = previous.trim().lowercase()
        val merged = HashMap<String, Int>()
        seeded[prev]?.forEach { (token, count) -> merged[token] = count }
        session[prev]?.forEach { (token, count) -> merged[token] = (merged[token] ?: 0) + count }
        return merged
    }

    /** Total observations behind [previous]; 0 when the model has never seen it. */
    fun totalCount(previous: String): Int = successors(previous).values.sum()

    /** Number of distinct tokens the model knows, seeds included. */
    fun vocabularySize(): Int = seededTokens.size + sessionTokens.count { it !in seededTokens }

    /** Most likely next tokens after [previous], strongest first. */
    fun predictNext(previous: String, limit: Int = 5): List<String> {
        if (limit <= 0) return emptyList()
        return successors(previous)
            .entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
    }

    /** Forgets every observation made during this session; the seeds stay. */
    fun clear() {
        session.clear()
        sessionTokens.clear()
    }

    companion object {

        private const val MAX_TOKEN_LENGTH = 32

        /**
         * Seeds covering the most common English transitions so next-word prediction
         * is useful from the very first keystroke, before any session learning.
         */
        val DEFAULT_SEEDS: List<Pair<String, String>> = listOf(
            "good" to "morning", "good" to "evening", "good" to "night", "good" to "afternoon",
            "thank" to "you", "thanks" to "a", "thanks" to "so", "please" to "let",
            "how" to "are", "how" to "is", "how" to "much", "how" to "many", "how" to "about",
            "what" to "is", "what" to "are", "what" to "about", "what" to "time",
            "where" to "is", "where" to "are", "when" to "is", "when" to "will",
            "who" to "is", "why" to "is", "why" to "did", "which" to "is",
            "see" to "you", "talk" to "to", "speak" to "with", "hear" to "from",
            "let" to "me", "let" to "us", "make" to "sure", "take" to "care",
            "a" to "lot", "a" to "little", "a" to "few", "a" to "good",
            "of" to "course", "at" to "least", "as" to "soon", "as" to "well",
            "in" to "the", "on" to "the", "to" to "the", "for" to "the",
            "with" to "you", "for" to "you", "with" to "me", "for" to "me",
            "i" to "am", "i" to "will", "i" to "have", "i" to "think", "i" to "just",
            "i" to "don", "i" to "can", "i" to "was", "i" to "need", "i" to "love",
            "you" to "are", "you" to "can", "you" to "will", "you" to "should",
            "it" to "is", "it" to "was", "it" to "will", "it" to "does",
            "we" to "are", "we" to "will", "we" to "have", "we" to "can",
            "is" to "the", "is" to "a", "is" to "that", "was" to "the", "was" to "a",
            "will" to "be", "would" to "be", "can" to "be", "should" to "be",
            "have" to "a", "has" to "been", "had" to "been", "do" to "you",
            "don" to "t", "can" to "t", "won" to "t", "isn" to "t",
            "the" to "same", "the" to "best", "the" to "first", "the" to "next",
            "be" to "there", "come" to "here", "get" to "it", "got" to "it",
            "no" to "problem", "no" to "worries", "not" to "sure", "not" to "yet",
            "yes" to "please", "yes" to "of", "sounds" to "good", "looks" to "good",
            "feels" to "good", "hope" to "you", "hope" to "so", "miss" to "you",
            "see" to "it", "call" to "me", "text" to "me", "email" to "me",
            "right" to "now", "right" to "away", "see" to "if", "check" to "it",
            "by" to "the", "so" to "much", "so" to "far", "very" to "good",
            "very" to "much", "last" to "night", "next" to "time", "this" to "is",
            "that" to "is", "there" to "is", "there" to "are", "tonight" to "at",
        )

        /** A model that already knows the bundled English transitions. */
        fun withDefaultSeeds(): NgramModel = NgramModel(DEFAULT_SEEDS)
    }
}
