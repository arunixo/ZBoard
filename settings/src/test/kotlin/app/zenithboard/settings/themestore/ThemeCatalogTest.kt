package app.zenithboard.settings.themestore

import app.zenithboard.core.theme.ThemeParser
import app.zenithboard.core.theme.ThemePresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeCatalogTest {

    @Test
    fun parsesEveryWellFormedThemeInTheDocument() {
        val json =
            """
            {"version":1,"themes":[
              {"id":"one","name":"One","dark":true,"accent":"#FF0000"},
              {"id":"two","name":"Two","dark":false,"accent":"#00FF00"}
            ]}
            """.trimIndent()

        val themes = ThemeCatalog.parse(json)

        assertEquals(listOf("one", "two"), themes.map { it.id })
        assertTrue(themes[0].isDark)
        assertEquals(0xFFFF0000.toInt(), themes[0].accent)
    }

    @Test
    fun oneBrokenEntryNeverHidesTheRest() {
        val json =
            """
            {"version":1,"themes":[
              {"id":"good","name":"Good","accent":"#123456"},
              {"name":"no id at all"},
              "not even an object",
              {"id":"also_good","name":"Also good"}
            ]}
            """.trimIndent()

        val themes = ThemeCatalog.parse(json)

        assertEquals(listOf("good", "also_good"), themes.map { it.id })
    }

    @Test
    fun aStructurallyBrokenDocumentIsAnError() {
        val thrown = runCatching { ThemeCatalog.parse("[1,2,3]") }.exceptionOrNull()

        assertTrue(thrown is ThemeCatalog.CatalogException)
    }

    @Test
    fun writeRoundTripsThroughTheParserTheThemeManagerUses() {
        val original = ThemePresets.AURORA.copy(id = "roundtrip", name = "Round trip")

        val parsed = ThemeParser.parse(ThemeCatalog.write(original))

        assertEquals(original.id, parsed.id)
        assertEquals(original.name, parsed.name)
        assertEquals(original.isDark, parsed.isDark)
        assertEquals(original.keyboardBackground, parsed.keyboardBackground)
        assertEquals(original.keyBackground, parsed.keyBackground)
        assertEquals(original.keyPressed, parsed.keyPressed)
        assertEquals(original.keyText, parsed.keyText)
        assertEquals(original.accent, parsed.accent)
        assertEquals(original.stripBackground, parsed.stripBackground)
        assertEquals(original.stripText, parsed.stripText)
        assertEquals(original.panelBackground, parsed.panelBackground)
        assertEquals(original.panelText, parsed.panelText)
        assertEquals(original.divider, parsed.divider)
    }

    @Test
    fun theBundledCatalogueParsesAndIsNotEmpty() {
        // Unit tests see the repository copy (the APK-asset copy is byte-identical).
        val candidates = listOf("themes/catalog.json", "../themes/catalog.json")
        val text = candidates.firstNotNullOfOrNull { path ->
            runCatching { java.io.File(path).readText() }.getOrNull()
        } ?: error("catalogue file not found from ${java.io.File(".").absolutePath}")

        val themes = ThemeCatalog.parse(text)

        assertTrue("bundled catalogue must ship themes", themes.isNotEmpty())
        assertEquals(themes.size, themes.map { it.id }.distinct().size)
    }

    @Test
    fun appliedThemeIdReadsTheStoredCustomTheme() {
        val json = ThemeCatalog.write(ThemePresets.OCEAN.copy(id = "stored_ocean"))

        assertEquals("stored_ocean", ThemeCatalog.storedThemeId(json))
        assertTrue(ThemeCatalog.isApplied("stored_ocean", json))
        assertNull(ThemeCatalog.storedThemeId(null))
        assertEquals(false, ThemeCatalog.isApplied("stored_ocean", null))
    }
}
