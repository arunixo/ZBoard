package app.zenithboard.spell

import android.service.textservice.SpellCheckerService
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import app.zenithboard.core.predict.SpellCheckRules
import app.zenithboard.core.predict.TrieDictionary
import app.zenithboard.engine.PredictiveEngine
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The system spell checker behind the squiggly underlines: standard text fields
 * anywhere on the phone ask it about each word, and the platform draws the red
 * line and offers the suggestions in its own popup — the keyboard never sees any
 * of it.
 *
 * It checks against the same bundled dictionary the keyboard types with, warmed
 * up once in the background. Only English sessions produce results (the bundled
 * word list is English), and only words [SpellCheckRules] considers safely
 * checkable are flagged, so names, acronyms and other scripts stay clean.
 * Nothing about the checked text is stored or sent anywhere.
 */
@AndroidEntryPoint
class ZenithSpellCheckService : SpellCheckerService() {

    @Inject lateinit var dictionary: TrieDictionary

    @Inject lateinit var predictive: PredictiveEngine

    override fun createSession(): Session = DictionarySession()

    inner class DictionarySession : Session() {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        override fun onCreate() {
            // The word list loads once per process; checks that arrive before it is
            // ready simply pass unflagged rather than blocking the caller.
            scope.launch { predictive.warmUp() }
        }

        override fun onGetSuggestions(
            textInfo: TextInfo,
            suggestionsLimit: Int,
        ): SuggestionsInfo {
            // The bundled dictionary is English: any other locale stays unmarked.
            if (!getLocale().startsWith("en")) return neutral()
            val word = SpellCheckRules.firstWord(textInfo.text.orEmpty()) ?: return neutral()
            if (!SpellCheckRules.isCheckable(word)) return neutral()
            if (dictionary.size() == 0) return neutral()
            if (dictionary.contains(word)) return inDictionary()
            val suggestions = SpellCheckRules.suggestions(dictionary, word, suggestionsLimit)
            return SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO, suggestions.toTypedArray())
        }

        override fun onClose() {
            scope.cancel()
        }

        /** Nothing to say about this chunk: the platform leaves it unmarked. */
        private fun neutral() = SuggestionsInfo(0, emptyArray())

        /** The word is spelled correctly: no underline, no popup. */
        private fun inDictionary() = SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY, emptyArray())
    }
}
