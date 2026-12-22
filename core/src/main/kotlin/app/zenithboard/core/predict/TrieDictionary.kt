package app.zenithboard.core.predict

/**
 * In-memory trie dictionary for prefix completion and spelling correction.
 *
 * Everything lives in the heap of the IME process only: nothing here touches disk,
 * SharedPreferences or any database, and [clear] is called whenever the input
 * session ends so learned words vanish with the session (privacy constitution).
 */
class TrieDictionary {

    data class WordCandidate(val word: String, val frequency: Int)

    private class Node {
        val children = HashMap<Char, Node>(4)
        var frequency = 0
        val isWord: Boolean get() = frequency > 0
    }

    private val root = Node()
    private var wordCount = 0
    private var revision = 0

    /** Number of distinct words currently stored. */
    fun size(): Int = wordCount

    /**
     * Bumped on every mutation so caches over [allWords] (the gesture decoder's
     * word snapshot) can drop their copy without re-walking the trie each decode.
     */
    fun version(): Int = revision

    /**
     * Inserts (or refreshes) a word. Frequency semantics: larger wins, so a bundled
     * corpus and session observations can share the same structure without clobbering
     * each other.
     */
    fun insert(word: String, frequency: Int = 1) {
        val normalized = word.trim().lowercase()
        if (normalized.isEmpty() || frequency <= 0) return
        var node = root
        for (c in normalized) node = node.children.getOrPut(c) { Node() }
        if (!node.isWord) wordCount++
        if (frequency > node.frequency) node.frequency = frequency
        revision++
    }

    fun contains(word: String): Boolean = findNode(word.trim().lowercase())?.isWord == true

    fun frequencyOf(word: String): Int = findNode(word.trim().lowercase())?.frequency ?: 0

    /**
     * Inserts a word learned during the current session. Session words are tagged
     * explicitly so [clearSession] can drop them without touching the bundled corpus.
     */
    fun insertSession(word: String) {
        val normalized = word.trim().lowercase()
        if (normalized.isEmpty()) return
        insert(normalized, SESSION_LEARNED_FREQUENCY)
        sessionWords.add(normalized)
    }

    /** Removes every session-learned word; keeps the bundled corpus intact. */
    fun clearSession() {
        for (word in sessionWords) remove(word)
        sessionWords.clear()
    }

    private fun remove(word: String) {
        if (word.isEmpty()) return
        val path = ArrayList<Node>(word.length)
        var node: Node = root
        for (c in word) {
            node = node.children[c] ?: return
            path.add(node)
        }
        if (!path.last().isWord) return
        path.last().frequency = 0
        wordCount--
        revision++
        for (i in path.indices.reversed()) {
            val current = path[i]
            if (i == 0 || current.children.isNotEmpty() || current.isWord) break
            path[i - 1].children.remove(word[i])
        }
    }

    private val sessionWords = HashSet<String>()

    /**
     * All words starting with [prefix], best frequency first.
     *
     * [maxCollect] bounds the subtree walk so a pathological prefix cannot make a
     * single keystroke expensive.
     */
    fun completePrefix(prefix: String, limit: Int = 12, maxCollect: Int = 400): List<WordCandidate> {
        val normalized = prefix.trim().lowercase()
        if (normalized.isEmpty() || limit <= 0) return emptyList()
        val start = findNode(normalized) ?: return emptyList()
        val collected = ArrayList<WordCandidate>()
        collectWords(start, StringBuilder(normalized), maxCollect, collected)
        return collected.sortedByDescending { it.frequency }.take(limit)
    }

    /** Snapshot of every stored word with its frequency (used by the gesture decoder). */
    fun allWords(): List<WordCandidate> {
        val out = ArrayList<WordCandidate>(wordCount)
        collectWords(root, StringBuilder(), Int.MAX_VALUE, out)
        return out
    }

    private fun collectWords(node: Node, prefix: StringBuilder, remaining: Int, out: ArrayList<WordCandidate>) {
        if (out.size >= remaining) return
        if (node.isWord) out.add(WordCandidate(prefix.toString(), node.frequency))
        for ((c, child) in node.children) {
            if (out.size >= remaining) return
            prefix.append(c)
            collectWords(child, prefix, remaining, out)
            prefix.deleteCharAt(prefix.length - 1)
        }
    }

    /**
     * Words within [maxDistance] Damerau-free Levenshtein edits of [word], using the
     * classic trie walk with a per-node dynamic programming row: cheap because shared
     * prefixes are scored exactly once.
     */
    fun wordsWithinDistance(word: String, maxDistance: Int, limit: Int = 8): List<WordCandidate> {
        val target = word.trim().lowercase()
        if (target.isEmpty() || maxDistance < 0) return emptyList()
        val firstRow = IntArray(target.length + 1) { it }
        val out = ArrayList<WordCandidate>()
        searchLevenshtein(root, StringBuilder(), target, firstRow, maxDistance, out)
        return out.sortedByDescending { it.frequency }.take(limit)
    }

    private fun searchLevenshtein(
        node: Node,
        builder: StringBuilder,
        target: String,
        previousRow: IntArray,
        maxDistance: Int,
        out: ArrayList<WordCandidate>,
    ) {
        for ((c, child) in node.children) {
            val row = IntArray(target.length + 1)
            row[0] = previousRow[0] + 1
            for (i in 1..target.length) {
                val substitution = previousRow[i - 1] + if (c == target[i - 1]) 0 else 1
                row[i] = minOf(row[i - 1] + 1, previousRow[i] + 1, substitution)
            }
            builder.append(c)
            if (child.isWord && row[target.length] <= maxDistance) {
                out.add(WordCandidate(builder.toString(), child.frequency))
            }
            if (row.min() <= maxDistance) {
                searchLevenshtein(child, builder, target, row, maxDistance, out)
            }
            builder.deleteCharAt(builder.length - 1)
        }
    }

    private fun findNode(word: String): Node? {
        var node = root
        for (c in word) {
            node = node.children[c] ?: return null
        }
        return node
    }

    companion object {
        /** Frequencies at or above this value belong to the bundled corpus, not the session. */
        const val SESSION_LEARNED_FREQUENCY = 1_000_000
    }
}
