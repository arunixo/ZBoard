package app.zenithboard.ui.media

/**
 * How often each emoji was inserted from the panel, so the most-used ones can come back
 * first next time the panel opens. Counts live in memory for the lifetime of the process
 * only — nothing is written to disk and nothing is sent anywhere, in line with the
 * keyboard's privacy model. At most [MAX_TRACKED] emoji are tracked; past that the least
 * recently used falls off the end.
 */
object EmojiUsageTracker {
    const val MAX_TRACKED = 64

    /** Insertion-ordered so iteration order doubles as recency order. */
    private val counts = LinkedHashMap<String, Int>()

    /** Records one insertion of [character], an emoji string exactly as the panel shows it. */
    fun record(character: String) {
        if (character.isEmpty()) return
        // Re-inserting moves the entry to the end: fresh remove-then-put keeps recency
        // accurate and the map within its cap.
        val count = counts.remove(character) ?: 0
        counts[character] = count + 1
        while (counts.size > MAX_TRACKED) {
            counts.remove(counts.keys.first())
        }
    }

    /**
     * Most-used emoji first; ties break towards the more recently used. The list is
     * unfiltered — callers intersect it with the catalogue before showing anything.
     */
    fun recent(): List<String> =
        counts.entries
            .toList()
            .asReversed()
            .sortedByDescending { it.value }
            .map { it.key }

    /** Forgets every count (used by tests and by any future "clear recents" control). */
    fun clear() {
        counts.clear()
    }
}
