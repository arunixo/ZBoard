package app.zenithboard.ui.theme

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import app.zenithboard.core.theme.ThemePresets
import app.zenithboard.settings.SecretCipher
import app.zenithboard.settings.SecretStore
import app.zenithboard.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeManagerTest {

    private val repository = SettingsRepository(MemoryStore(), SecretStore(PlainCipher, Dispatchers.Unconfined), Dispatchers.Unconfined)
    private val manager = ThemeManager(repository)

    @Test
    fun defaultSettingsResolveToTheStockLightPreset() {
        val resolved = manager.resolve(app.zenithboard.settings.UserSettings())

        assertEquals(ThemeSource.PRESET, resolved.source)
        assertEquals(ThemePresets.STOCK_LIGHT.keyboardBackground.toArgbLong(), resolved.colors.background)
        assertEquals("outline", resolved.iconPackId)
    }

    @Test
    fun anUnknownPresetIdFallsBackToTheStockTheme() {
        val resolved = manager.resolve(app.zenithboard.settings.UserSettings(themePresetId = "does-not-exist"))

        assertEquals(ThemeSource.STOCK, resolved.source)
        assertEquals(ThemePresets.STOCK_LIGHT.accent.toArgbLong(), resolved.colors.accent)
    }

    @Test
    fun aCustomThemeWinsOverThePreset() {
        val json = """{"id":"mine","name":"Mine","accent":"#FF00FF","keyText":"#010203"}"""

        val resolved = manager.resolve(app.zenithboard.settings.UserSettings(customThemeJson = json))

        assertEquals(ThemeSource.CUSTOM_THEME, resolved.source)
        assertEquals(0xFFFF00FFL, resolved.colors.accent)
        assertEquals(0xFF010203L, resolved.colors.keyText)
        // Slots the custom theme left out still come from the stock palette.
        assertEquals(ThemePresets.STOCK_LIGHT.keyboardBackground.toArgbLong(), resolved.colors.background)
    }

    @Test
    fun aBrokenCustomThemeFallsBackToThePresetInsteadOfCrashing() {
        val resolved = manager.resolve(app.zenithboard.settings.UserSettings(customThemeJson = "{\"accent\": "))

        assertEquals(ThemeSource.PRESET, resolved.source)
        assertEquals(ThemePresets.STOCK_LIGHT.accent.toArgbLong(), resolved.colors.accent)
    }

    @Test
    fun dynamicColourIsBuiltFromTheWallpaperAccentWhenEnabled() {
        val accent = 0xFF336699L

        val off = manager.resolve(app.zenithboard.settings.UserSettings(dynamicColor = false), wallpaperAccent = accent)
        val on = manager.resolve(app.zenithboard.settings.UserSettings(dynamicColor = true), wallpaperAccent = accent)

        assertEquals(ThemeSource.PRESET, off.source)
        assertEquals(ThemeSource.DYNAMIC_COLOR, on.source)
        assertEquals(accent, on.colors.accent)
        assertNotEquals(off.colors.background, on.colors.background)
    }

    @Test
    fun dynamicColourStaysOffWithoutAWallpaperAccent() {
        val resolved = manager.resolve(app.zenithboard.settings.UserSettings(dynamicColor = true), wallpaperAccent = null)

        assertEquals(ThemeSource.PRESET, resolved.source)
    }

    @Test
    fun colourOverridesBeatEveryOtherSource() {
        val json = """{"id":"mine","accent":"#FF00FF"}"""

        val resolved = manager.resolve(
            app.zenithboard.settings.UserSettings(
                customThemeJson = json,
                colorOverrides = mapOf(ColorSlots.ACCENT to 0xFF00FF00L),
            ),
        )

        assertEquals(ThemeSource.COLOR_OVERRIDE, resolved.source)
        assertEquals(0xFF00FF00L, resolved.colors.accent)
    }

    @Test
    fun overridesTouchOnlyTheSlotsNamed() {
        val overrides = mapOf(
            ColorSlots.KEY_BACKGROUND to 0xFF123456L,
            ColorSlots.KEY_TEXT to 0xFFFEDCBAL,
            "not-a-slot" to 0xFF000000L,
        )

        val theme = manager.applyOverrides(ThemePresets.STOCK_DARK, overrides)

        assertEquals(0xFF123456.toInt(), theme.keyBackground)
        assertEquals(0xFFFEDCBA.toInt(), theme.keyText)
        assertEquals(ThemePresets.STOCK_DARK.accent, theme.accent)
        assertEquals(ThemePresets.STOCK_DARK.keyboardBackground, theme.keyboardBackground)
    }

    @Test
    fun aPaletteDerivedFromAnAccentKeepsItsTextReadable() {
        val light = manager.themeFromAccent(accent = 0xFF1A73E8L, dark = false)
        val dark = manager.themeFromAccent(accent = 0xFF1A73E8L, dark = true)

        assertEquals(INK_DARK, light.keyText.toArgbLong())
        assertEquals(INK_LIGHT, dark.keyText.toArgbLong())
        assertTrue(luminance(light.keyBackground.toArgbLong()) > luminance(dark.keyBackground.toArgbLong()))
    }

    @Test
    fun blendingMovesEachChannelTowardTheTarget() {
        assertEquals(0xFF000000L, blend(0xFF000000L, 0xFFFFFFFFL, 0f))
        assertEquals(0xFFFFFFFFL, blend(0xFF000000L, 0xFFFFFFFFL, 1f))
        val half = blend(0xFF000000L, 0xFFFF8080L, 0.5f)
        assertEquals(0x80L, half shr 16 and 0xFF)
        assertEquals(0x40L, half shr 8 and 0xFF)
        assertEquals(0x40L, half and 0xFF)
    }

    @Test
    fun theSettingsFlowProducesThemesThatFollowEveryChange() = runBlocking {
        val themes = manager.themes
        assertEquals("outline", themes.first().iconPackId)

        repository.setTheme(ThemePresets.STOCK_DARK.id, null, false, emptyMap())

        assertEquals(ThemePresets.STOCK_DARK.accent.toArgbLong(), themes.first().colors.accent)
        repository.setIconPack("filled")
        assertEquals("filled", themes.first().iconPackId)
    }
}

/** A DataStore that never touches disk; only what the repository reads and writes matters here. */
private class MemoryStore : DataStore<Preferences> {
    private val state = MutableStateFlow<Preferences>(emptyPreferences())

    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        val next = transform(state.value)
        state.value = next
        return next
    }
}

private object PlainCipher : SecretCipher {
    override fun encrypt(plain: ByteArray): ByteArray = plain
    override fun decrypt(cipherText: ByteArray): ByteArray = cipherText
}
