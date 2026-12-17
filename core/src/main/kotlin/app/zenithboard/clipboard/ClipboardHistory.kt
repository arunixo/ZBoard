package app.zenithboard.clipboard

/**
 * The clipboard panel's source: the texts copied while the keyboard was active,
 * newest first.
 *
 * Session-only by construction — the history lives in this object alone and is
 * dropped when the IME service is destroyed; nothing here is ever written to disk
 * or leaves the process. Both the number of entries ([capacity]) and the size of
 * each entry ([maxEntryChars]) are capped, so a careless source cannot grow the
 * heap by copying a novel into the clipboard.
 */
class ClipboardHistory(
    private val capacity: Int = DEFAULT_CAPACITY,
    private val maxEntryChars: Int = MAX_ENTRY_CHARS,
) {
    private val entries = ArrayDeque<String>()

    /**
     * Records [text] as the newest entry. Blank text is ignored, a re-copy moves
     * the text back to the front instead of duplicating it, and the oldest entries
     * fall off once [capacity] is exceeded.
     */
    @Synchronized
    fun record(text: String) {
        val clipped = text.take(maxEntryChars)
        if (clipped.isBlank()) return
        entries.remove(clipped)
        entries.addFirst(clipped)
        while (entries.size > capacity) entries.removeLast()
    }

    /** A point-in-time copy of the history, newest first. */
    @Synchronized
    fun snapshot(): List<String> = entries.toList()

    /** Drops the whole history — the panel's Clear button and every service teardown. */
    @Synchronized
    fun clear() {
        entries.clear()
    }

    companion object {
        const val DEFAULT_CAPACITY = 50
        const val MAX_ENTRY_CHARS = 4_000
    }
}
