package app.zenithboard.ui.theme

import androidx.compose.ui.graphics.Color
import app.zenithboard.core.theme.ThemeDefinition

/** Names of the colour slots a user may override individually; same names as the theme JSON. */
object ColorSlots {
    const val KEYBOARD_BACKGROUND = "keyboardBackground"
    const val KEY_BACKGROUND = "keyBackground"
    const val KEY_PRESSED = "keyPressed"
    const val KEY_TEXT = "keyText"
    const val ACCENT = "accent"
    const val STRIP_BACKGROUND = "stripBackground"
    const val STRIP_TEXT = "stripText"
    const val PANEL_BACKGROUND = "panelBackground"
    const val PANEL_TEXT = "panelText"
    const val DIVIDER = "divider"

    val ALL: List<String> = listOf(
        KEYBOARD_BACKGROUND, KEY_BACKGROUND, KEY_PRESSED, KEY_TEXT, ACCENT,
        STRIP_BACKGROUND, STRIP_TEXT, PANEL_BACKGROUND, PANEL_TEXT, DIVIDER,
    )
}

/** Relative brightness of an ARGB colour, 0 (black) to 1 (white). */
fun luminance(argb: Long): Float {
    val r = (argb shr 16 and 0xFF).toInt()
    val g = (argb shr 8 and 0xFF).toInt()
    val b = (argb and 0xFF).toInt()
    return (0.299f * r + 0.587f * g + 0.114f * b) / 255f
}

/**
 * Linear blend from [from] to [to]; [fraction] 0 keeps [from], 1 gives [to]. Each channel
 * is rounded to the nearest value, so the half-way point between 0 and 255 is 128.
 */
fun blend(from: Long, to: Long, fraction: Float): Long {
    val t = fraction.coerceIn(0f, 1f)
    fun channel(shift: Int): Long {
        val a = from shr shift and 0xFF
        val b = to shr shift and 0xFF
        return (a + ((b - a) * t) + 0.5f).toLong() and 0xFF
    }
    return 0xFF000000L or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}

/** Black or white, whichever reads better on [argb]. */
fun contrastInk(argb: Long): Long = if (luminance(argb) > LUMINANCE_SPLIT) INK_DARK else INK_LIGHT

private const val LUMINANCE_SPLIT = 0.5f
const val INK_DARK = 0xFF1F1F1FL
const val INK_LIGHT = 0xFFFFFFFFL

/** Where the colours the user sees came from, in order of precedence. */
enum class ThemeSource { CUSTOM_THEME, COLOR_OVERRIDE, DYNAMIC_COLOR, PRESET, STOCK }

/**
 * Palette of one rendered keyboard, as ARGB values.
 *
 * `functionKey` (shift, backspace, enter) and `keyShadow` are derived from the base colours
 * so every theme, including a custom one, gets consistent function keys.
 */
data class KeyboardColors(
    val background: Long,
    val key: Long,
    val keyPressed: Long,
    val keyText: Long,
    val accent: Long,
    val stripBackground: Long,
    val stripText: Long,
    val panelBackground: Long,
    val panelText: Long,
    val divider: Long,
) {
    val isDark: Boolean get() = luminance(background) < 0.5f
    val functionKey: Long get() = blend(key, background, 0.5f)
    val accentInk: Long get() = contrastInk(accent)

    companion object {
        fun of(theme: ThemeDefinition): KeyboardColors = KeyboardColors(
            background = theme.keyboardBackground.toArgbLong(),
            key = theme.keyBackground.toArgbLong(),
            keyPressed = theme.keyPressed.toArgbLong(),
            keyText = theme.keyText.toArgbLong(),
            accent = theme.accent.toArgbLong(),
            stripBackground = theme.stripBackground.toArgbLong(),
            stripText = theme.stripText.toArgbLong(),
            panelBackground = theme.panelBackground.toArgbLong(),
            panelText = theme.panelText.toArgbLong(),
            divider = theme.divider.toArgbLong(),
        )
    }
}

/** ARGB int (negative when the alpha byte is set) as the unsigned value the UI blends with. */
fun Int.toArgbLong(): Long = toLong() and 0xFFFFFFFFL

/** Back to the Int ARGB that [ThemeDefinition] stores. */
fun Long.toArgbInt(): Int = toInt()

/** An unsigned ARGB value as a Compose colour. */
fun Long.toColor(): Color = Color(this)

/** A palette together with the icon pack the keyboard is drawn with. */
data class ResolvedTheme(
    val colors: KeyboardColors,
    val iconPackId: String,
    val source: ThemeSource,
)
