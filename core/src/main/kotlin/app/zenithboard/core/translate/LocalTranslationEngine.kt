package app.zenithboard.core.translate

import app.zenithboard.core.text.ScriptDetector

/**
 * The offline translator: a hand-curated phrase and word table for the Bengali-English
 * pair ZenithBoard ships scripts for. Coverage is deliberately small — it exists so
 * translation keeps working with no network, no account and no key, and the translation
 * overlay makes it obvious which of the two engines produced a result. Unknown text
 * returns null so the caller can fall back to a cloud engine (if the user allows one).
 */
class LocalTranslationEngine : TranslationEngine {
    override val isLocal: Boolean = true

    override suspend fun translate(
        text: String,
        sourceLanguage: String?,
        targetLanguage: String,
        fieldIncognito: Boolean,
    ): TranslationResult? {
        val source = sourceLanguage ?: ScriptDetector.detect(text)
        if (source == targetLanguage) return null
        val key = normalise(text, source)
        if (key.isEmpty()) return null
        val table =
            if (source == Languages.BENGALI) {
                BENGALI_TO_ENGLISH
            } else {
                BENGALI_TO_ENGLISH.entries.associate { it.value to it.key }
            }
        table[key]?.let { translated -> return finished(text, translated, source, targetLanguage) }
        // Whole-string miss: a word-by-word pass for entries the table knows one by one.
        val words = key.split(' ')
        if (words.size > 1 && words.all { table.containsKey(it) }) {
            return finished(text, words.joinToString(" ") { table.getValue(it) }, source, targetLanguage)
        }
        return null
    }

    /** Trims, collapses spacing and strips sentence punctuation; Latin is lower-cased. */
    private fun normalise(
        text: String,
        source: String,
    ): String {
        var result = text.trim().replace(WHITESPACE, " ").trimEnd { it in SENTENCE_ENDS }
        if (source == Languages.ENGLISH) result = result.lowercase()
        return result
    }

    private fun finished(
        original: String,
        translated: String,
        source: String,
        target: String,
    ): TranslationResult = TranslationResult(original, translated, source, target, usedLocal = true)

    private companion object {
        private val WHITESPACE = Regex("\\s+")

        /** Bengali ends sentences with the vertical bar U+0964; the others are shared. */
        private val SENTENCE_ENDS = setOf('.', ',', '!', '?', ';', ':', 0x0964.toChar())

        /** Phrases and single words, Bengali to English. Values must be lower-case. */
        private val BENGALI_TO_ENGLISH: Map<String, String> =
            mapOf(
                // Greetings and phrases
                "\u0995\u09C7\u09AE\u09A8 \u0986\u099B\u09C7\u09A8" to "how are you",
                "\u0995\u09C7\u09AE\u09A8 \u0986\u099B\u09CB" to "how are you",
                "\u0986\u09AE\u09BF \u09AD\u09BE\u09B2\u09CB \u0986\u099B\u09BF" to "I am fine",
                "\u0985\u09A8\u09C7\u0995 \u09A7\u09A8\u09CD\u09AF\u09AC\u09BE\u09A6" to "thank you very much",
                "\u09B6\u09C1\u09AD \u09B8\u0995\u09BE\u09B2" to "good morning",
                "\u09B6\u09C1\u09AD \u09B8\u09A8\u09CD\u09A7\u09CD\u09AF\u09BE" to "good evening",
                "\u09B6\u09C1\u09AD \u09B0\u09BE\u09A4\u09CD\u09B0\u09BF" to "good night",
                "\u09AD\u09BE\u09B2\u09CB \u09A5\u09BE\u0995\u09AC\u09C7\u09A8" to "take care",
                "\u0986\u09AC\u09BE\u09B0 \u09A6\u09C7\u0996\u09BE \u09B9\u09AC\u09C7" to "see you again",
                "\u09AC\u09C1\u099D\u09A4\u09C7 \u09AA\u09BE\u09B0\u099B\u09BF \u09A8\u09BE" to "I do not understand",
                "\u0986\u09AE\u09BE\u0995\u09C7 \u09B8\u09BE\u09B9\u09BE\u09AF\u09CD\u09AF \u0995\u09B0\u09C1\u09A8" to "help me",
                "\u098F\u0995\u099F\u09C1 \u0985\u09AA\u09C7\u0995\u09CD\u09B7\u09BE \u0995\u09B0\u09C1\u09A8" to "please wait a moment",
                "\u098F\u0996\u09A8 \u0995\u09DF\u099F\u09BE \u09AC\u09BE\u099C\u09C7" to "what time is it",
                "\u0995\u09A4 \u09A6\u09BE\u09AE" to "how much does it cost",
                "\u09A0\u09BF\u0995 \u0986\u099B\u09C7" to "all right",
                "\u0995\u09CD\u09B7\u09AE\u09BE \u0995\u09B0\u09AC\u09C7\u09A8" to "excuse me",
                "\u0986\u09B8\u09B8\u09BE\u09B2\u09BE\u09AE\u09C1 \u0986\u09B2\u09BE\u0987\u0995\u09C1\u09AE" to "peace be upon you",
                // Words
                "\u09A7\u09A8\u09CD\u09AF\u09AC\u09BE\u09A6" to "thank you",
                "\u09B9\u09CD\u09AF\u09BE\u09B2\u09CB" to "hello",
                "\u09B9\u09CD\u09AF\u09BE\u0981" to "yes",
                "\u09A8\u09BE" to "no",
                "\u09A6\u09C1\u0983\u0996\u09BF\u09A4" to "sorry",
                "\u09AD\u09BE\u09B2\u09CB\u09AC\u09BE\u09B8\u09BF" to "I love you",
                "\u09B8\u09C1\u09AA\u09CD\u09B0\u09AD\u09BE\u09A4" to "good morning",
                "\u0986\u09AE\u09BF" to "I",
                "\u0986\u09AE\u09B0\u09BE" to "we",
                "\u09A4\u09C1\u09AE\u09BF" to "you",
                "\u0986\u09AA\u09A8\u09BF" to "you",
                "\u09AD\u09BE\u09B2\u09CB" to "good",
                "\u0996\u09BE\u09B0\u09BE\u09AA" to "bad",
                "\u09AC\u09DC" to "big",
                "\u099B\u09CB\u099F" to "small",
                "\u09A8\u09A4\u09C1\u09A8" to "new",
                "\u09AA\u09BE\u09A8\u09BF" to "water",
                "\u0996\u09BE\u09AC\u09BE\u09B0" to "food",
                "\u09AD\u09BE\u09A4" to "rice",
                "\u09AE\u09BE\u099B" to "fish",
                "\u09A6\u09C1\u09A7" to "milk",
                "\u099A\u09BE" to "tea",
                "\u09AC\u09BE\u09DC\u09BF" to "home",
                "\u0995\u09BE\u099C" to "work",
                "\u09AC\u0987" to "book",
                "\u09AC\u09A8\u09CD\u09A7\u09C1" to "friend",
                "\u09AE\u09BE" to "mother",
                "\u09AC\u09BE\u09AC\u09BE" to "father",
                "\u09AD\u09BE\u0987" to "brother",
                "\u09AC\u09CB\u09A8" to "sister",
                "\u0986\u099C" to "today",
                "\u0995\u09BE\u09B2" to "tomorrow",
                "\u0997\u09A4\u0995\u09BE\u09B2" to "yesterday",
                "\u098F\u0996\u09A8" to "now",
                "\u09B8\u09AE\u09AF\u09DF" to "time",
                "\u099F\u09BE\u0995\u09BE" to "money",
                "\u09A6\u09BE\u09AE" to "price",
                "\u09A6\u09CB\u0995\u09BE\u09A8" to "shop",
                "\u09B0\u09BE\u09B8\u09CD\u09A4\u09BE" to "road",
                "\u0997\u09BE\u09DC\u09BF" to "car",
                "\u0995\u09CB\u09A5\u09BE\u09AF\u09DF" to "where",
                "\u0995\u0996\u09A8" to "when",
                "\u0995\u09C7\u09A8" to "why",
                "\u0995\u09C0\u09AD\u09BE\u09AC\u09C7" to "how",
                "\u0995\u09C0" to "what",
            )
    }
}
