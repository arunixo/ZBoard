package app.zenithboard.ui.media

import app.zenithboard.core.text.FuzzyMatcher

/**
 * Searchable index over the emoji names — the Fuse.js equivalent, hand written. Scoring
 * is [FuzzyMatcher]: prefix and word-start matches rank above in-order subsequences, so
 * "smil", "smiling face" and even "smling" all find the smileys. The whole catalogue is
 * in memory (150 entries), so a scan is cheaper than any index structure would be, and
 * no network is involved.
 */
class EmojiSearchIndex {

    /** Emoji matching [query], strongest match first; an empty query shows everything. */
    fun search(
        query: String,
        limit: Int = 24,
    ): List<MediaItem> {
        val tokens = query.trim().lowercase().split(WHITESPACE).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return EmojiCatalog.all.take(limit)
        val scored = HashMap<MediaItem, Int>()
        for (item in EmojiCatalog.all) {
            val name = EmojiCatalog.nameOf(item.id)
            val score = tokens.minOf { token -> FuzzyMatcher.score(token, name) }
            if (score > 0) scored[item] = score
        }
        return scored.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
    }

    private companion object {
        val WHITESPACE = Regex("\\s+")
    }
}
