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

    /**
     * The panel's ordering: with an empty [query], [recents] (most-used first) lead and
     * the catalogue fills the rest of the page — unknown or duplicated characters in
     * [recents] are dropped, and the result still holds exactly [limit] items when the
     * catalogue is big enough. A non-empty [query] behaves exactly like [search].
     */
    fun searchWithRecents(
        recents: List<String>,
        query: String,
        limit: Int = 24,
    ): List<MediaItem> {
        if (query.isNotBlank()) return search(query, limit)
        val seen = HashSet<String>()
        val ordered = ArrayList<MediaItem>(limit)
        for (character in recents) {
            if (!seen.add(character)) continue
            val item = BY_CHARACTER[character] ?: continue
            ordered += item
            if (ordered.size == limit) return ordered
        }
        for (item in EmojiCatalog.all) {
            if (!seen.add(item.title)) continue
            ordered += item
            if (ordered.size == limit) return ordered
        }
        return ordered
    }

    private companion object {
        val WHITESPACE = Regex("\\s+")

        /** Emoji strings as the panel shows them, for the recents lookup. */
        val BY_CHARACTER: Map<String, MediaItem> = EmojiCatalog.all.associateBy { it.title }
    }
}
