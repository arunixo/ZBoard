package app.zenithboard.core.theme

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * Reads Rboard / Gboard community theme packs — the `.pack` and `.zip` files the
 * Rboard community shares (a pack is a zip of theme zips, each a `metadata.json`
 * plus a `variables.css` palette; a lone theme zip opens the same way). The only
 * thing the keyboard needs from a theme is its colour scheme: every `@def
 * web_color_* #hex` in `variables.css` maps onto a [ThemeDefinition] slot, and
 * anything the file leaves out falls back to the stock palette for that mode —
 * so a half-finished community theme still yields a complete, readable
 * keyboard. Preview images, style sheets and pack metadata are ignored: they
 * describe how Gboard paints, not which colours this keyboard uses.
 */
object RboardPackParser {

    private val COLOR_DEF = Regex("""@def\s+(web_color_\w+)\s+(#[0-9a-fA-F]{6}|#[0-9a-fA-F]{8})\s*;""")

    /**
     * All themes found in [pack], in file order. Not a zip, a zip with no theme
     * inside, or a theme with no readable palette is simply worth zero themes —
     * the caller turns that into an honest message rather than an error.
     * [sourceName] names a lone theme zip opened directly (its file name);
     * inside a pack every theme names itself.
     */
    fun parse(
        pack: ByteArray,
        sourceName: String? = null,
    ): List<ThemeDefinition> {
        val themes = mutableListOf<ThemeDefinition>()
        val ids = mutableSetOf<String>()
        val collect: (ThemeDefinition?) -> Unit = { theme ->
            if (theme != null) {
                val unique = uniqueId(theme.id, ids)
                ids += unique
                themes += if (unique == theme.id) theme else theme.copy(id = unique)
            }
        }
        if (pack.rootHasMetadata()) {
            // A lone theme zip opened directly: metadata.json sits at its root.
            collect(readThemeZip(pack, sourceName?.substringBeforeLast('.') ?: "Imported"))
            return themes
        }
        forEachZipEntry(pack) { name, bytes ->
            if (name.endsWith(".zip", ignoreCase = true)) {
                collect(readThemeZip(bytes, name.removeSuffix(".zip")))
            }
        }
        return themes
    }

    private fun ByteArray.rootHasMetadata(): Boolean =
        runCatching {
            ZipInputStream(ByteArrayInputStream(this)).use { zip ->
                generateSequence { zip.nextEntry }.any { it.name.substringAfterLast('/') == "metadata.json" }
            }
        }.getOrDefault(false)

    private fun uniqueId(
        id: String,
        taken: Set<String>,
    ): String {
        if (id !in taken) return id
        var suffix = 2
        while ("${id}_$suffix" in taken) suffix++
        return "${id}_$suffix"
    }

    /** Walks one zip, handing over each entry's name and bytes. */
    private fun forEachZipEntry(
        pack: ByteArray,
        onEntry: (String, ByteArray) -> Unit,
    ) {
        runCatching {
            ZipInputStream(ByteArrayInputStream(pack)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (!entry.isDirectory) onEntry(entry.name, zip.readBytes())
                    zip.closeEntry()
                }
            }
        }
    }

    /** One theme zip: `metadata.json` for identity and mode, `variables.css` for colour. */
    private fun readThemeZip(
        bytes: ByteArray,
        fallbackName: String,
    ): ThemeDefinition? {
        var metadata: String? = null
        var variables: String? = null
        forEachZipEntry(bytes) { name, content ->
            when (name.substringAfterLast('/')) {
                "metadata.json" -> metadata = content.decodeToString()
                "variables.css" -> variables = content.decodeToString()
            }
        }
        val raw = metadata ?: return null
        val isLight = raw.contains("\"is_light_theme\"") && !raw.contains("\"is_light_theme\": false")
        val base = if (isLight) ThemePresets.STOCK_LIGHT else ThemePresets.STOCK_DARK
        val id = Regex("\"id\"\\s*:\\s*\"([^\"]+)\"").find(raw)?.groupValues?.get(1)
            ?: fallbackName
        val colors = colorMap(variables.orEmpty())
        return base.copy(
            id = "rboard_$id",
            name = fallbackName.replace('_', ' '),
            isDark = !isLight,
            keyboardBackground = colors["web_color_bg"] ?: base.keyboardBackground,
            keyBackground = colors["web_color_key_bg"] ?: base.keyBackground,
            keyPressed = colors["web_color_key_bg_pressed"] ?: base.keyPressed,
            keyText = colors["web_color_label"] ?: base.keyText,
            accent = colors["web_color_accent"] ?: base.accent,
            stripBackground = colors["web_color_bg"] ?: base.stripBackground,
            stripText = colors["web_color_label"] ?: base.stripText,
            panelBackground = colors["web_color_secondary_key_bg"] ?: base.panelBackground,
            panelText = colors["web_color_label"] ?: base.panelText,
            divider = colors["web_color_secondary_key_bg"] ?: base.divider,
        )
    }

    private fun colorMap(variables: String): Map<String, Int> =
        COLOR_DEF.findAll(variables)
            .mapNotNull { match ->
                runCatching { match.groupValues[1] to ThemeParser.parseColor(match.groupValues[2]) }.getOrNull()
            }
            .toMap()
}
