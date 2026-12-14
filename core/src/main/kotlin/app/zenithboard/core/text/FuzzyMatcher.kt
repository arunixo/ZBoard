package app.zenithboard.core.text

/**
 * Small dependency-free fuzzy scorer for search fields (the command palette and emoji
 * search). Scoring favours, in order: exact match, prefix, word-start match, then an
 * in-order subsequence with a compactness bonus. A query that is not a subsequence of
 * the target scores 0.
 */
object FuzzyMatcher {

    /** Match score for [query] against [target]; 0 means "no match". */
    fun score(
        query: String,
        target: String,
    ): Int {
        val q = query.trim().lowercase()
        val t = target.lowercase()
        if (q.isEmpty() || t.isEmpty()) return 0
        if (t == q) return PERFECT
        var best = 0
        if (t.startsWith(q)) best = PREFIX - (t.length - q.length)
        if (t.split(WORD_SPLIT).any { it.startsWith(q) }) best = maxOf(best, WORD_START - (t.length - q.length))
        val subsequence = subsequenceScore(q, t)
        if (subsequence > 0) best = maxOf(best, subsequence)
        return best
    }

    /**
     * Scores [query] against every entry of [targets] and returns the best [limit]
     * matches, strongest first. Entries with a zero score are left out.
     */
    fun rank(
        query: String,
        targets: List<String>,
        limit: Int = 8,
    ): List<String> =
        targets
            .map { it to score(query, it) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }

    /**
     * Walks the target once, rewarding every query character consumed in order and
     * charging for the characters skipped between hits.
     */
    private fun subsequenceScore(
        query: String,
        target: String,
    ): Int {
        var index = 0
        var score = SUBSEQUENCE
        for (c in target) {
            if (index < query.length && c == query[index]) {
                index++
                score += HIT
            } else if (index > 0) {
                score -= SKIP
            }
        }
        if (index < query.length) return 0
        return maxOf(score, 1)
    }

    private val WORD_SPLIT = Regex("[^\\p{L}\\p{N}]+")

    private const val PERFECT = 1_000
    private const val PREFIX = 800
    private const val WORD_START = 700
    private const val SUBSEQUENCE = 400
    private const val HIT = 20
    private const val SKIP = 1
}
