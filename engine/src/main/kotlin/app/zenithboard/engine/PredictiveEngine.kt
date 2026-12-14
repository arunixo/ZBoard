package app.zenithboard.engine

import app.zenithboard.core.predict.PredictionEngine
import app.zenithboard.core.predict.TrieDictionary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/** What the engine knows about the field it is typing into. */
data class FieldContext(
    /** The editor asked for no personalised learning (incognito tab, private chat). */
    val incognito: Boolean,
    /** The editor is a password or PIN field. */
    val password: Boolean,
) {
    /** Words typed here must never be learned, whatever the user typed. */
    val learningAllowed: Boolean
        get() = !incognito && !password
}

enum class SuggestionKind { COMPLETION, NEXT_WORD, CORRECTION }

data class Suggestion(val text: String, val kind: SuggestionKind)

/**
 * Android-facing facade over the pure [PredictionEngine].
 *
 * It owns the dictionary life cycle (load once, on a background dispatcher) and turns
 * the engine's ranking into typed [Suggestion]s for the suggestion strip. Learning is
 * refused for incognito and password fields before anything reaches the session model.
 */
class PredictiveEngine(
    private val core: PredictionEngine,
    private val dictionary: TrieDictionary,
    private val dictionarySource: DictionarySource,
    private val defaultDispatcher: CoroutineDispatcher,
) {

    private val warmedUp = AtomicBoolean(false)
    private val warmUpLock = Mutex()

    /** Loads the bundled word list once; later calls return immediately. */
    suspend fun warmUp() {
        if (warmedUp.get()) return
        warmUpLock.withLock {
            if (warmedUp.get()) return
            withContext(defaultDispatcher) {
                for ((word, frequency) in dictionarySource.words()) dictionary.insert(word, frequency)
            }
            warmedUp.set(true)
        }
    }

    /**
     * Loads an extra word list into the live dictionary (a downloaded language pack)
     * without restarting anything. Returns the number of words actually added; words the
     * dictionary already knows are refreshed but not counted twice.
     */
    suspend fun installDictionary(source: DictionarySource): Int {
        warmUp()
        var added = 0
        withContext(defaultDispatcher) {
            for ((word, frequency) in source.words()) {
                val before = dictionary.size()
                dictionary.insert(word, frequency)
                if (dictionary.size() > before) added++
            }
        }
        return added
    }

    /** Up to [limit] suggestions for the current typing position. */
    suspend fun suggestions(typed: String, context: List<String>, limit: Int = MAX_SUGGESTIONS): List<Suggestion> {
        warmUp()
        val fragment = typed.trim()
        return withContext(defaultDispatcher) {
            if (fragment.isEmpty()) {
                core.nextTokenPrediction(context, limit).map { Suggestion(it.token, SuggestionKind.NEXT_WORD) }
            } else {
                val completions = dictionary.completePrefix(fragment, limit).map { it.word }.toSet()
                core.suggest(fragment, context, limit).map { word ->
                    Suggestion(word, if (word in completions) SuggestionKind.COMPLETION else SuggestionKind.CORRECTION)
                }
            }
        }
    }

    /**
     * Learns a word the user committed, unless the field forbids learning or the "word"
     * is not something worth remembering (punctuation, very short fragments).
     */
    fun onWordCommitted(previousWord: String?, word: String, field: FieldContext) {
        if (!field.learningAllowed) return
        if (word.length < MIN_LEARNABLE_LENGTH || !word.all { it.isLetterOrDigit() }) return
        core.observeWord(previousWord.orEmpty(), word)
    }

    /** Forgets every word and transition learned in the current session. */
    fun resetSession() = core.resetSession()

    /** How many words the live dictionary holds right now (health check). */
    suspend fun dictionarySize(): Int {
        warmUp()
        return dictionary.size()
    }

    /** Whether one specific word is in the live dictionary (health check). */
    suspend fun knows(word: String): Boolean {
        warmUp()
        return dictionary.contains(word)
    }

    companion object {
        const val MAX_SUGGESTIONS = 3
        const val MIN_LEARNABLE_LENGTH = 2
    }
}
