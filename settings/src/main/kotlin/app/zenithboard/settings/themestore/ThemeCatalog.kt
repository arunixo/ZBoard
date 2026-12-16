package app.zenithboard.settings.themestore

import app.zenithboard.core.json.JsonValue
import app.zenithboard.core.json.MiniJson
import app.zenithboard.core.json.optArray
import app.zenithboard.core.theme.ThemeDefinition
import app.zenithboard.core.theme.ThemeParser

/**
 * The online theme store's catalogue document: a small JSON file listing complete
 * theme definitions. One bad entry never hides the rest — entries that fail to parse
 * are skipped, and only a structurally broken document is an error.
 */
object ThemeCatalog {

    class CatalogException(message: String) : RuntimeException(message)

    /** Every well-formed theme in [json], in document order. */
    fun parse(json: String): List<ThemeDefinition> {
        val root = MiniJson.parse(json)
        if (root !is JsonValue.Obj) throw CatalogException("Catalogue root must be a JSON object")
        return root.optArray("themes").mapNotNull { entry ->
            if (entry !is JsonValue.Obj) return@mapNotNull null
            runCatching { ThemeParser.parse(MiniJson.write(entry)) }.getOrNull()
        }
    }

    /**
     * Serialises a theme back into the JSON shape [ThemeParser] reads, so an applied
     * store theme is stored exactly like any other custom theme.
     */
    fun write(theme: ThemeDefinition): String {
        fun hex(color: Int): String = "#%08X".format(color)
        return buildString {
            append("{")
            append("\"id\":").append(MiniJson.write(JsonValue.Str(theme.id))).append(',')
            append("\"name\":").append(MiniJson.write(JsonValue.Str(theme.name))).append(',')
            append("\"dark\":").append(if (theme.isDark) "true" else "false").append(',')
            append("\"keyboardBackground\":\"").append(hex(theme.keyboardBackground)).append("\",")
            append("\"keyBackground\":\"").append(hex(theme.keyBackground)).append("\",")
            append("\"keyPressed\":\"").append(hex(theme.keyPressed)).append("\",")
            append("\"keyText\":\"").append(hex(theme.keyText)).append("\",")
            append("\"accent\":\"").append(hex(theme.accent)).append("\",")
            append("\"stripBackground\":\"").append(hex(theme.stripBackground)).append("\",")
            append("\"stripText\":\"").append(hex(theme.stripText)).append("\",")
            append("\"panelBackground\":\"").append(hex(theme.panelBackground)).append("\",")
            append("\"panelText\":\"").append(hex(theme.panelText)).append("\",")
            append("\"divider\":\"").append(hex(theme.divider)).append("\"")
            append("}")
        }
    }

    /** The store entry point; served from the repository, updated without an app release. */
    const val CATALOG_URL = "https://raw.githubusercontent.com/arunixo/ZenithBoard/main/themes/catalog.json"

    /** Shipped in the APK so the store opens instantly and works offline. */
    const val BUNDLED_CATALOG = "themes/catalog.json"

    /** Convenience for callers that only need the identity of a stored custom theme. */
    fun storedThemeId(customThemeJson: String?): String? =
        customThemeJson?.let { json -> runCatching { ThemeParser.parse(json).id }.getOrNull() }

    /** True when [id] names the theme currently saved as the user's custom theme. */
    fun isApplied(id: String, customThemeJson: String?): Boolean = storedThemeId(customThemeJson) == id
}
