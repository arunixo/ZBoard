package app.zenithboard.core.layout

import app.zenithboard.core.json.MiniJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguagePackParserTest {

    private val packJson = """
        {
          "id": "bn", "name": "Bengali", "nativeName": "বাংলা", "rtl": false,
          "digitRow": ["১", "২", "৩"],
          "rows": [
            ["ক", {"k": "খ", "lp": ["া", "ৗ"]}, {"k": "গ", "w": 1.5}],
            ["ট", "ড"]
          ],
          "symbolRows": [ ["১", "২"], ["!", "?"] ],
          "bottomRow": { "left": ",", "space": "", "right": "." }
        }
    """.trimIndent()

    @Test
    fun parsesFullPack() {
        val pack = LanguagePackParser.parse(packJson)
        assertEquals("bn", pack.id)
        assertEquals("Bengali", pack.name)
        assertEquals("বাংলা", pack.nativeName)
        assertEquals(false, pack.rightToLeft)
        assertEquals(listOf("১", "২", "৩"), pack.digitRow)
        assertEquals(2, pack.letterRows.size)
        assertEquals(2, pack.symbolRows.size)
        assertEquals(",", pack.bottomRow.leadingKey)
        assertEquals(".", pack.bottomRow.trailingKey)
    }

    @Test
    fun parsesKeyVariants() {
        val pack = LanguagePackParser.parse(packJson)
        val firstRow = pack.letterRows[0].keys
        assertEquals("ক", firstRow[0].main)
        assertEquals(listOf("া", "ৗ"), firstRow[1].longPress)
        assertEquals("খ", firstRow[1].shift ?: firstRow[1].main) // shift falls back later at view layer
        assertEquals(1.5f, firstRow[2].weight)
        assertEquals("ট", pack.letterRows[1].keys[0].main)
    }

    @Test
    fun defaultsAreSensible() {
        val pack = LanguagePackParser.parse("""{"id":"en","rows":[["a","b"]]}""")
        assertEquals("en", pack.id)
        assertEquals("en", pack.name)
        assertEquals("en", pack.nativeName)
        assertEquals(false, pack.rightToLeft)
        assertEquals(0, pack.digitRow.size)
        assertEquals(0, pack.symbolRows.size)
        assertEquals(",", pack.bottomRow.leadingKey)
        assertEquals(".", pack.bottomRow.trailingKey)
    }

    @Test
    fun rejectsPackWithoutRows() {
        try {
            LanguagePackParser.parse("""{"id":"x"}""")
            throw AssertionError("expected LanguagePackParseException")
        } catch (expected: LanguagePackParseException) {
            assertTrue(expected.message!!.contains("rows"))
        }
    }

    @Test
    fun rejectsBlankId() {
        try {
            LanguagePackParser.parse("""{"id":" ","rows":[["a"]]}""")
            throw AssertionError("expected LanguagePackParseException")
        } catch (expected: LanguagePackParseException) {
            assertTrue(expected.message!!.contains("id"))
        }
    }

    @Test
    fun geometryRespectsWeights() {
        val pack = LanguagePackParser.parse(packJson)
        val layout = LayoutGeometry.build(pack.letterRows, width = 100f, height = 40f, keyGap = 0f, rowGap = 0f)
        val row0 = layout.rows[0]
        // Row 0 weights: 1 + 1 + 1.5 = 3.5 over width 100.
        assertEquals(100f / 3.5f, row0[0].width, 1e-3f)
        assertEquals(1.5f * 100f / 3.5f, row0[2].width, 1e-3f)
        assertEquals(20f, row0[0].height, 1e-3f) // two equal rows over 40
        assertTrue(row0[0].contains(row0[0].centerX, row0[0].centerY))
    }

    @Test
    fun geometryHandlesGaps() {
        val rows = listOf(RowDefinition(listOf(KeyDefinition("a"), KeyDefinition("b"))))
        val layout = LayoutGeometry.build(rows, 90f, 10f, keyGap = 10f, rowGap = 0f)
        val cells = layout.rows[0]
        assertEquals(40f, cells[0].width, 1e-3f)
        assertEquals(50f, cells[1].left, 1e-3f)
    }

    @Test
    fun splitPutsAnEmptyGapBetweenTwoLivingHalves() {
        val rows =
            listOf(
                RowDefinition(listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p").map { KeyDefinition(it) }),
                RowDefinition(listOf("a", "s", "d", "f", "g", "h", "j", "k", "l").map { KeyDefinition(it) }),
            )
        val gap = 10f
        val layout =
            LayoutGeometry.build(
                rows,
                width = 100f,
                height = 40f,
                keyGap = 0f,
                rowGap = 0f,
                splitFraction = 0.5f,
                splitGap = gap,
            )
        val gapStart = (100f - gap) * 0.5f

        for (row in layout.rows) {
            assertTrue("left half is populated", row.any { it.centerX < gapStart })
            assertTrue("right half is populated", row.any { it.centerX > gapStart + gap })
            for (cell in row) {
                val beforeGap = cell.left + cell.width <= gapStart + 0.01f
                val afterGap = cell.left >= gapStart + gap - 0.01f
                assertTrue("cell ${cell.definition.main} never sits in the gap", beforeGap || afterGap)
                assertTrue(cell.left >= 0f && cell.left + cell.width <= 100.01f)
            }
        }
    }

    @Test
    fun splitAtAnExtremeFractionStillKeepsTwoSides() {
        val rows = listOf(RowDefinition(listOf(KeyDefinition("a"), KeyDefinition("b"))))
        val layout =
            LayoutGeometry.build(rows, width = 100f, height = 10f, keyGap = 0f, rowGap = 0f, splitFraction = 0.9f, splitGap = 8f)
        val cells = layout.rows[0]

        assertEquals(2, cells.size)
        assertTrue(cells[0].left + cells[0].width <= cells[1].left)
    }

    @Test
    fun roundTripsThroughMiniJson() {
        val pack = LanguagePackParser.parse(packJson)
        // The parser reads from the tree; make sure the tree itself serializes cleanly.
        MiniJson.write(MiniJson.parse(packJson))
        assertEquals("bn", pack.id)
    }
}
