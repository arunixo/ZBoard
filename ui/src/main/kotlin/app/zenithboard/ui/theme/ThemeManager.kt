package app.zenithboard.ui.theme

import app.zenithboard.core.theme.ThemeDefinition
import app.zenithboard.core.theme.ThemeParser
import app.zenithboard.core.theme.ThemePresets
import app.zenithboard.settings.SettingsRepository
import app.zenithboard.settings.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns the user's settings into the palette the keyboard is painted with.
 *
 * Precedence, lowest to highest: the stock theme, the chosen preset, a custom theme saved as
 * JSON, wallpaper (dynamic) colour, and finally the per-slot colour overrides. A broken custom
 * theme never blocks the keyboard: it falls back to the preset and reports that through
 * [ResolvedTheme.source].
 */
@Singleton
class ThemeManager
    @Inject
    constructor(private val settings: SettingsRepository) {

        /** Theme for the stored settings, without wallpaper colour. */
        val themes: Flow<ResolvedTheme> = settings.settings.map { resolve(it) }

        /**
         * Resolves a theme. [wallpaperAccent] is the accent the system derived from the user's
         * wallpaper (null below Android 12 or when dynamic colour is off); [dark] selects the
         * light or dark variant of a derived palette.
         */
        fun resolve(settings: UserSettings, wallpaperAccent: Long? = null, dark: Boolean = false): ResolvedTheme {
            // "System auto" (the default) picks the stock variant that matches the
            // system's night mode, exactly like Gboard's first theme tile.
            val effectiveId =
                if (settings.themePresetId == app.zenithboard.settings.ThemePresets.SYSTEM_AUTO_ID) {
                    if (dark) "stock_dark" else "stock_light"
                } else {
                    settings.themePresetId
                }
            val preset = ThemePresets.byId(effectiveId) ?: ThemePresets.STOCK_LIGHT
            val custom = settings.customThemeJson?.let { runCatching { ThemeParser.parse(it, preset) }.getOrNull() }
            var theme = custom ?: preset
            var source = when {
                custom != null -> ThemeSource.CUSTOM_THEME
                ThemePresets.byId(effectiveId) == null -> ThemeSource.STOCK
                else -> ThemeSource.PRESET
            }

            if (settings.dynamicColor && wallpaperAccent != null) {
                theme = theme.deriveFromAccent(wallpaperAccent, dark)
                source = ThemeSource.DYNAMIC_COLOR
            }
            if (settings.colorOverrides.isNotEmpty()) {
                theme = applyOverrides(theme, settings.colorOverrides)
                source = ThemeSource.COLOR_OVERRIDE
            }
            return ResolvedTheme(KeyboardColors.of(theme), iconPackId = settings.iconPackId, source = source)
        }

        /** Replaces every slot named in [overrides]; unknown slot names are ignored. */
        fun applyOverrides(theme: ThemeDefinition, overrides: Map<String, Long>): ThemeDefinition {
            fun slot(name: String, current: Int): Int = overrides[name]?.toArgbInt() ?: current
            return theme.copy(
                keyboardBackground = slot(ColorSlots.KEYBOARD_BACKGROUND, theme.keyboardBackground),
                keyBackground = slot(ColorSlots.KEY_BACKGROUND, theme.keyBackground),
                keyPressed = slot(ColorSlots.KEY_PRESSED, theme.keyPressed),
                keyText = slot(ColorSlots.KEY_TEXT, theme.keyText),
                accent = slot(ColorSlots.ACCENT, theme.accent),
                stripBackground = slot(ColorSlots.STRIP_BACKGROUND, theme.stripBackground),
                stripText = slot(ColorSlots.STRIP_TEXT, theme.stripText),
                panelBackground = slot(ColorSlots.PANEL_BACKGROUND, theme.panelBackground),
                panelText = slot(ColorSlots.PANEL_TEXT, theme.panelText),
                divider = slot(ColorSlots.DIVIDER, theme.divider),
            )
        }

        /**
         * Builds a full palette from one accent colour. The accent itself is kept; every surface
         * is the accent blended a long way toward white or black, which is what keeps text
         * readable while the keyboard still visibly belongs to the wallpaper's colour family.
         */
        fun themeFromAccent(accent: Long, dark: Boolean): ThemeDefinition = ThemePresets.STOCK_LIGHT.deriveFromAccent(accent, dark)
    }

/** Stock theme tinted by [accent]. */
private fun ThemeDefinition.deriveFromAccent(accent: Long, dark: Boolean): ThemeDefinition {
    val base = if (dark) 0xFF141218L else 0xFFFFFFFFL
    val surface = blend(base, accent, if (dark) 0.16f else 0.10f)
    val key = blend(base, accent, if (dark) 0.30f else 0.16f)
    val keyText = contrastInk(key)
    return copy(
        id = "dynamic",
        name = "Wallpaper",
        isDark = dark,
        keyboardBackground = surface.toArgbInt(),
        keyBackground = key.toArgbInt(),
        keyPressed = blend(base, accent, 0.48f).toArgbInt(),
        keyText = keyText.toArgbInt(),
        accent = accent.toArgbInt(),
        stripBackground = surface.toArgbInt(),
        stripText = keyText.toArgbInt(),
        panelBackground = blend(base, accent, 0.08f).toArgbInt(),
        panelText = keyText.toArgbInt(),
        divider = blend(surface, keyText, 0.14f).toArgbInt(),
    )
}
