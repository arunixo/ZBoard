package app.zenithboard.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The pack format as the community actually ships it (verified against a real
 * pack from GboardThemes/PackRepoBeta): a zip of theme zips, each theme a
 * `metadata.json` plus a `variables.css` of `@def web_color_* #hex` lines —
 * and a lone theme zip opened directly, which has no wrapper.
 */
class RboardPackParserTest {

    private fun zip(entries: List<Pair<String, Any>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(if (content is ByteArray) content else content.toString().toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private val metadata =
        """
        {
          "format_version": 3,
          "id": "web_1660585579850",
          "name": "Rboard Web Theme Creator",
          "is_light_theme": false,
          "style_sheets": ["variables.css"]
        }
        """.trimIndent()

    private val variables =
        """
        @def web_color_bg #51423e;
        @def web_color_label #95cadc;
        @def web_color_accent #4f7da1;
        @def web_color_accent_pressed #5283a9;
        @def web_color_key_bg #928776;
        @def web_color_key_bg_pressed #132938;
        @def web_color_secondary_key_bg #132938;
        @def web_color_secondary_key_bg_pressed #132b3a;
        """.trimIndent()

    @Test
    fun aPackOfThemeZipsMapsEveryColourOntoTheKeyboardSlots() {
        val pack =
            zip(
                listOf(
                    "pack.meta" to "name=Amogus",
                    "Amogus_Tan" to "not really an image in this test",
                    "Amogus_Tan.zip" to zip(listOf("metadata.json" to metadata, "variables.css" to variables)),
                ),
            )
        val themes = RboardPackParser.parse(pack)
        assertEquals(1, themes.size)
        val theme = themes.single()
        assertEquals("rboard_web_1660585579850", theme.id)
        assertEquals("Amogus Tan", theme.name)
        assertTrue(theme.isDark)
        assertEquals(0xFF51423E.toInt(), theme.keyboardBackground)
        assertEquals(0xFF95CADc.toInt(), theme.keyText)
        assertEquals(0xFF4F7DA1.toInt(), theme.accent)
        assertEquals(0xFF928776.toInt(), theme.keyBackground)
        assertEquals(0xFF132938.toInt(), theme.keyPressed)
        assertEquals(theme.keyboardBackground, theme.stripBackground)
        assertEquals(0xFF132938.toInt(), theme.panelBackground)
    }

    @Test
    fun aLoneThemeZipOpensDirectlyWithoutAPackWrapper() {
        val lone = zip(listOf("metadata.json" to metadata, "variables.css" to variables))
        val themes = RboardPackParser.parse(lone)
        assertEquals(1, themes.size)
        assertTrue(themes.single().isDark)
    }

    @Test
    fun lightThemeSelectsTheLightStockBaseAndMissingColoursFallBackToIt() {
        val lightMetadata = metadata.replace("\"is_light_theme\": false", "\"is_light_theme\": true")
        val partialVariables = "@def web_color_bg #ffffff;\n@def web_color_label #222222;"
        val pack = zip(listOf("Soft.zip" to zip(listOf("metadata.json" to lightMetadata, "variables.css" to partialVariables))))
        val theme = RboardPackParser.parse(pack).single()
        assertEquals(false, theme.isDark)
        assertEquals(0xFFFFFFFF.toInt(), theme.keyboardBackground)
        assertEquals(0xFF222222.toInt(), theme.keyText)
        // The slots the file never mentioned come from the light stock preset.
        assertEquals(ThemePresets.STOCK_LIGHT.keyBackground, theme.keyBackground)
        assertEquals(ThemePresets.STOCK_LIGHT.accent, theme.accent)
    }

    @Test
    fun notAZipAndAZipWithNoThemesAreWorthNothingRatherThanAnError() {
        assertTrue(RboardPackParser.parse("definitely not a zip".toByteArray()).isEmpty())
        assertTrue(RboardPackParser.parse(zip(listOf("readme.txt" to "hello"))).isEmpty())
    }

    @Test
    fun duplicateThemeIdsInsideOnePackStayDistinct() {
        val themeZip = zip(listOf("metadata.json" to metadata, "variables.css" to variables))
        val pack = zip(listOf("One.zip" to themeZip, "Two.zip" to themeZip))
        val themes = RboardPackParser.parse(pack)
        assertEquals(2, themes.size)
        assertEquals(2, themes.map { it.id }.toSet().size)
    }
}
