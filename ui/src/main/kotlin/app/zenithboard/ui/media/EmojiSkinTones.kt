package app.zenithboard.ui.media

/**
 * Fitzpatrick skin-tone support. Only the gesture emoji ZenithBoard ships carry a tone;
 * the smiley faces in the catalogue are gradient yellow and take none, so [applies]
 * gates exactly the entries that would render correctly with a modifier appended.
 */
enum class SkinTone(val modifier: Int, val label: String) {
    DEFAULT(0, "Default"),
    LIGHT(0x1F3FB, "Light"),
    MEDIUM_LIGHT(0x1F3FC, "Medium-light"),
    MEDIUM(0x1F3FD, "Medium"),
    MEDIUM_DARK(0x1F3FE, "Medium-dark"),
    DARK(0x1F3FF, "Dark"),
}

object EmojiSkinTones {

    private val TONABLE: Set<Int> =
        setOf(
            0x1F44D, 0x1F44E, 0x1F44F, 0x1F64F, 0x1F4AA, 0x1F64C, 0x1F91D, 0x270C,
            0x1F44B, 0x1F590, 0x1F446, 0x1F447, 0x1F448, 0x1F449, 0x1F917, 0x1F450, 0x1F919,
        )

    /** True when this base emoji renders a meaningful variation for a skin tone. */
    fun applies(baseCodePoint: Int): Boolean = baseCodePoint in TONABLE

    /** [emoji] with [tone]'s modifier appended; DEFAULT returns the emoji unchanged. */
    fun apply(
        emoji: String,
        tone: SkinTone,
    ): String {
        if (tone == SkinTone.DEFAULT) return emoji
        val first = emoji.codePointAt(0)
        if (!applies(first)) return emoji
        return emoji + String(Character.toChars(tone.modifier))
    }
}
