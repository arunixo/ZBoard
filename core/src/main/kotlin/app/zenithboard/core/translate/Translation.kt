package app.zenithboard.core.translate

/**
 * Result of translating one piece of text. The overlay shows [original] and [translated]
 * side by side, and [usedLocal] tells the user whether the offline engine or a cloud
 * service produced the answer.
 */
data class TranslationResult(
    val original: String,
    val translated: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    /** True when the built-in offline engine produced it; false for cloud engines. */
    val usedLocal: Boolean,
)

/**
 * A translator the voice pipeline can call before committing a transcript. Engines are
 * either the built-in offline table or a user-keyed cloud endpoint; which one runs is a
 * privacy decision made by the caller, never by the engine itself.
 */
interface TranslationEngine {
    /** True when this engine needs no network and no credential. */
    val isLocal: Boolean

    /**
     * Translates [text] towards [targetLanguage]. When [sourceLanguage] is null the
     * engine detects the script itself. [fieldIncognito] is the privacy state of the
     * field being typed into; a cloud engine consults the network policy with it, an
     * offline engine ignores it. Returns null when this engine cannot translate the
     * text (same language, no coverage), so the caller can try the next engine.
     */
    suspend fun translate(
        text: String,
        sourceLanguage: String?,
        targetLanguage: String,
        fieldIncognito: Boolean = false,
    ): TranslationResult?
}

/** The languages ZenithBoard ships today, by ISO 639-1 code. */
object Languages {
    const val ENGLISH = "en"
    const val BENGALI = "bn"
}
