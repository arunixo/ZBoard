package app.zenithboard.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModelTest {

    @Test
    fun parsesSixDigitHex() {
        assertEquals(0xFF1A73E8.toInt(), ThemeParser.parseColor("#1A73E8"))
    }

    @Test
    fun parsesEightDigitHexWithAlpha() {
        assertEquals(0x801A73E8.toInt(), ThemeParser.parseColor("#801A73E8"))
    }

    @Test
    fun parsesCustomThemeJson() {
        val json = """
            {"id":"custom","name":"My Theme","dark":true,
             "keyboardBackground":"#111111","keyBackground":"#222222",
             "keyText":"#EEEEEE","accent":"#00FF00"}
        """.trimIndent()
        val theme = ThemeParser.parse(json, ThemePresets.STOCK_DARK)
        assertEquals("custom", theme.id)
        assertEquals(true, theme.isDark)
        assertEquals(0xFF111111.toInt(), theme.keyboardBackground)
        assertEquals(0xFF222222.toInt(), theme.keyBackground)
        assertEquals(0xFF00FF00.toInt(), theme.accent)
        // Unspecified fields keep the colours of the base theme.
        assertEquals(ThemePresets.STOCK_DARK.keyPressed, theme.keyPressed)
        assertEquals(ThemePresets.STOCK_DARK.divider, theme.divider)
    }

    @Test
    fun aThemeThatOnlySetsAnAccentStaysAReadableStockTheme() {
        val theme = ThemeParser.parse("""{"id":"mine","name":"Mine","accent":"#FF00FF"}""")

        assertEquals(false, theme.isDark)
        assertEquals(0xFFFF00FF.toInt(), theme.accent)
        assertEquals(ThemePresets.STOCK_LIGHT.keyBackground, theme.keyBackground)
        assertEquals(ThemePresets.STOCK_LIGHT.keyText, theme.keyText)
        assertEquals(ThemePresets.STOCK_LIGHT.keyboardBackground, theme.keyboardBackground)
    }

    @Test
    fun stockPresetsKeepTheirDefinedColours() {
        assertEquals(0xFFF1F3F4.toInt(), ThemePresets.STOCK_LIGHT.keyboardBackground)
        assertEquals(0xFFFFFFFF.toInt(), ThemePresets.STOCK_LIGHT.keyBackground)
        assertEquals(0xFF1A73E8.toInt(), ThemePresets.STOCK_LIGHT.accent)
        assertEquals(0xFF1F2021.toInt(), ThemePresets.STOCK_DARK.keyboardBackground)
        assertEquals(0xFF3C4043.toInt(), ThemePresets.STOCK_DARK.keyBackground)
        assertEquals(0xFF8AB4F8.toInt(), ThemePresets.STOCK_DARK.accent)
    }

    @Test
    fun allPresetsAreUniqueAndLookupWorks() {
        assertEquals(ThemePresets.ALL.size, ThemePresets.ALL.map { it.id }.toSet().size)
        assertTrue(ThemePresets.ALL.any { it.id == "sakura" })
        assertEquals(ThemePresets.SAKURA, ThemePresets.byId("sakura"))
        assertTrue(ThemePresets.byId("missing") == null)
    }

    @Test(expected = ThemeParser.ThemeParseException::class)
    fun invalidColorThrows() {
        ThemeParser.parseColor("#12345")
    }
}
