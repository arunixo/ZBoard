package app.zenithboard.core.theme

import app.zenithboard.core.json.JsonValue
import app.zenithboard.core.json.MiniJson
import app.zenithboard.core.json.optBool
import app.zenithboard.core.json.optString

/**
 * A keyboard colour scheme. Every field is an ARGB int so the view layer can apply
 * themes without touching resource lookups — themes are pure data, presets ship in
 * code and user themes arrive as JSON files.
 */
data class ThemeDefinition(
    val id: String,
    val name: String,
    val isDark: Boolean,
    val keyboardBackground: Int,
    val keyBackground: Int,
    val keyPressed: Int,
    val keyText: Int,
    val accent: Int,
    val stripBackground: Int,
    val stripText: Int,
    val panelBackground: Int,
    val panelText: Int,
    val divider: Int,
)

object ThemeParser {

    class ThemeParseException(message: String) : RuntimeException(message)

    /**
     * Reads a theme file. Every slot the file leaves out, and the `dark` flag when it is
     * absent, come from [base]; so a theme that only sets an accent stays a complete,
     * readable palette on top of the theme it was chosen over.
     */
    fun parse(json: String, base: ThemeDefinition = ThemePresets.STOCK_LIGHT): ThemeDefinition {
        val value = MiniJson.parse(json)
        if (value !is JsonValue.Obj) {
            throw ThemeParseException("Theme root must be a JSON object")
        }
        val id = value.optString("id") ?: throw ThemeParseException("Theme is missing 'id'")
        val name = value.optString("name") ?: id
        return base.copy(
            id = id,
            name = name,
            isDark = value.optBool("dark", base.isDark),
            keyboardBackground = color(value, "keyboardBackground", base.keyboardBackground),
            keyBackground = color(value, "keyBackground", base.keyBackground),
            keyPressed = color(value, "keyPressed", base.keyPressed),
            keyText = color(value, "keyText", base.keyText),
            accent = color(value, "accent", base.accent),
            stripBackground = color(value, "stripBackground", base.stripBackground),
            stripText = color(value, "stripText", base.stripText),
            panelBackground = color(value, "panelBackground", base.panelBackground),
            panelText = color(value, "panelText", base.panelText),
            divider = color(value, "divider", base.divider),
        )
    }

    /** Accepts `#RRGGBB` and `#AARRGGBB`. */
    fun parseColor(hex: String): Int {
        val digits = hex.removePrefix("#").removePrefix("0x").removePrefix("0X")
        return when (digits.length) {
            6 -> ((0xFFL shl 24) or digits.toLong(16)).toInt()
            8 -> digits.toLong(16).toInt()
            else -> throw ThemeParseException("Invalid color '$hex'")
        }
    }

    private fun color(
        value: JsonValue,
        key: String,
        fallback: Int,
    ): Int = value.optString(key)?.let { parseColor(it) } ?: fallback
}

/**
 * Built-in presets, written for this keyboard. `stock_light` is the default: a light grey
 * surface, white keys and a blue accent. `stock_dark` is its dark counterpart; the rest
 * range from the bright Aurora and Ocean to the warm Sunset and the pale Sakura.
 */
object ThemePresets {

    val STOCK_LIGHT = ThemeDefinition(
        id = "stock_light",
        name = "Stock Light",
        isDark = false,
        keyboardBackground = 0xFFF1F3F4.toInt(),
        keyBackground = 0xFFFFFFFF.toInt(),
        keyPressed = 0xFFDADCE0.toInt(),
        keyText = 0xFF202124.toInt(),
        accent = 0xFF1A73E8.toInt(),
        stripBackground = 0xFFF1F3F4.toInt(),
        stripText = 0xFF202124.toInt(),
        panelBackground = 0xFFFFFFFF.toInt(),
        panelText = 0xFF202124.toInt(),
        divider = 0xFFDADCE0.toInt(),
    )

    val STOCK_DARK = ThemeDefinition(
        id = "stock_dark",
        name = "Stock Dark",
        isDark = true,
        keyboardBackground = 0xFF1F2021.toInt(),
        keyBackground = 0xFF3C4043.toInt(),
        keyPressed = 0xFF5F6368.toInt(),
        keyText = 0xFFE8EAED.toInt(),
        accent = 0xFF8AB4F8.toInt(),
        stripBackground = 0xFF1F2021.toInt(),
        stripText = 0xFFE8EAED.toInt(),
        panelBackground = 0xFF1F2021.toInt(),
        panelText = 0xFFE8EAED.toInt(),
        divider = 0xFF3C4043.toInt(),
    )

    val AURORA = ThemeDefinition(
        id = "aurora",
        name = "Aurora",
        isDark = true,
        keyboardBackground = 0xFF14121F.toInt(),
        keyBackground = 0xFF2A2440.toInt(),
        keyPressed = 0xFF3B3358.toInt(),
        keyText = 0xFFE9E4FF.toInt(),
        accent = 0xFF7C4DFF.toInt(),
        stripBackground = 0xFF14121F.toInt(),
        stripText = 0xFFE9E4FF.toInt(),
        panelBackground = 0xFF1C1830.toInt(),
        panelText = 0xFFE9E4FF.toInt(),
        divider = 0xFF2A2440.toInt(),
    )

    val OCEAN = ThemeDefinition(
        id = "ocean",
        name = "Ocean",
        isDark = true,
        keyboardBackground = 0xFF0B1E2D.toInt(),
        keyBackground = 0xFF12384F.toInt(),
        keyPressed = 0xFF1B4D6A.toInt(),
        keyText = 0xFFD6F0FF.toInt(),
        accent = 0xFF29B6F6.toInt(),
        stripBackground = 0xFF0B1E2D.toInt(),
        stripText = 0xFFD6F0FF.toInt(),
        panelBackground = 0xFF0F2A3D.toInt(),
        panelText = 0xFFD6F0FF.toInt(),
        divider = 0xFF12384F.toInt(),
    )

    val SUNSET = ThemeDefinition(
        id = "sunset",
        name = "Sunset",
        isDark = true,
        keyboardBackground = 0xFF2B1408.toInt(),
        keyBackground = 0xFF4E2A12.toInt(),
        keyPressed = 0xFF6B3A1C.toInt(),
        keyText = 0xFFFFE9D2.toInt(),
        accent = 0xFFFF8A50.toInt(),
        stripBackground = 0xFF2B1408.toInt(),
        stripText = 0xFFFFE9D2.toInt(),
        panelBackground = 0xFF3B1D0C.toInt(),
        panelText = 0xFFFFE9D2.toInt(),
        divider = 0xFF4E2A12.toInt(),
    )

    val SAKURA = ThemeDefinition(
        id = "sakura",
        name = "Sakura",
        isDark = false,
        keyboardBackground = 0xFFFFF0F4.toInt(),
        keyBackground = 0xFFFFFFFF.toInt(),
        keyPressed = 0xFFFFD9E4.toInt(),
        keyText = 0xFF5D3A45.toInt(),
        accent = 0xFFF06292.toInt(),
        stripBackground = 0xFFFFF0F4.toInt(),
        stripText = 0xFF5D3A45.toInt(),
        panelBackground = 0xFFFFF7FA.toInt(),
        panelText = 0xFF5D3A45.toInt(),
        divider = 0xFFFFD9E4.toInt(),
    )

    val MIDNIGHT = ThemeDefinition(
        id = "midnight",
        name = "Midnight",
        isDark = true,
        keyboardBackground = 0xFF0E0E10.toInt(),
        keyBackground = 0xFF1C1C21.toInt(),
        keyPressed = 0xFF2A2A31.toInt(),
        keyText = 0xFFC9C9D1.toInt(),
        accent = 0xFF6C8CFF.toInt(),
        stripBackground = 0xFF0E0E10.toInt(),
        stripText = 0xFFC9C9D1.toInt(),
        panelBackground = 0xFF141417.toInt(),
        panelText = 0xFFC9C9D1.toInt(),
        divider = 0xFF1C1C21.toInt(),
    )

    val ALL: List<ThemeDefinition> = listOf(
        STOCK_LIGHT,
        STOCK_DARK,
        AURORA,
        OCEAN,
        SUNSET,
        SAKURA,
        MIDNIGHT,
    )

    fun byId(id: String): ThemeDefinition? = ALL.firstOrNull { it.id == id }
}
