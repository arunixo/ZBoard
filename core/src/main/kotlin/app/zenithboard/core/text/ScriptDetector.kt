package app.zenithboard.core.text

/**
 * Minimal script detection for the voice-and-translation pipeline: which of the scripts
 * ZenithBoard ships the transcript was spoken in. Bengali is the only non-Latin script
 * today, so everything that is not Bengali is treated as Latin.
 */
object ScriptDetector {
    const val BENGALI = "bn"
    const val LATIN = "en"

    private const val BENGALI_FIRST = 0x0980
    private const val BENGALI_LAST = 0x09FF
    private const val ZWNJ = 0x200C
    private const val ZWJ = 0x200D

    /** True for characters in the Bengali block plus its zero-width joiners. */
    fun isBengali(c: Char): Boolean =
        c.code in BENGALI_FIRST..BENGALI_LAST || c.code == ZWNJ || c.code == ZWJ

    /**
     * The dominant script of [text]: Bengali when more Bengali letters than Latin letters
     * appear, Latin otherwise. Digits, punctuation and whitespace do not vote.
     */
    fun detect(text: String): String {
        var bengali = 0
        var latin = 0
        for (c in text) {
            when {
                isBengali(c) -> bengali++
                c.isLetter() && c.code < 0x250 -> latin++
            }
        }
        return if (bengali > latin) BENGALI else LATIN
    }
}
