package app.zenithboard.ui.keyboard

import app.zenithboard.core.gesture.GestureZone
import app.zenithboard.core.layout.KeyDefinition
import app.zenithboard.core.layout.LayoutGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardLayoutTest {

    private val letters = rowsForPage(BuiltinLayouts.english, symbolsPage = false)
    private val layout = LayoutGeometry.build(letters, width = 720f, height = 220f, keyGap = 6f, rowGap = 8f)

    @Test
    fun theLetterPageHasThreeLetterRowsAndABottomRow() {
        assertEquals(4, letters.size)
        assertEquals(listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"), letters[0].keys.map { it.main })
        // Shift and backspace frame the last letter row; the middle row stays centred by its weights.
        assertEquals(CommandKeys.SHIFT, letters[2].keys.first().main)
        assertEquals(CommandKeys.BACKSPACE, letters[2].keys.last().main)
        // The home row holds the nine letters a to l.
        assertEquals(9, letters[1].keys.size)
        assertEquals(
            listOf(CommandKeys.SYMBOLS, ",", CommandKeys.SPACE, ".", CommandKeys.ENTER),
            letters[3].keys.map { it.main },
        )
    }

    @Test
    fun theSymbolPageKeepsBackspaceButDropsShift() {
        val symbols = rowsForPage(BuiltinLayouts.english, symbolsPage = true)

        assertEquals(4, symbols.size)
        assertEquals("1", symbols[0].keys.first().main)
        assertTrue(symbols[2].keys.none { it.main == CommandKeys.SHIFT })
        assertEquals(CommandKeys.BACKSPACE, symbols[2].keys.last().main)
        assertEquals(letters[3], symbols[3])
    }

    @Test
    fun everyKeyLandsInsideTheAreaWithoutOverlappingItsNeighbour() {
        for (row in layout.rows) {
            var rightEdge = 0f
            for (cell in row) {
                assertTrue("key ${cell.definition.main} starts where the previous one ends", cell.left >= rightEdge)
                assertTrue(cell.left + cell.width <= layout.width + 0.01f)
                rightEdge = cell.left + cell.width
            }
        }
        val bottom = layout.rows.last().last()
        assertTrue(bottom.top + bottom.height <= layout.height + 0.01f)
    }

    @Test
    fun keyAtFindsTheKeyUnderAPointAndNothingInGaps() {
        val q = layout.rows[0].first()
        val space = layout.rows.last()[2]
        val gapX = layout.rows[0][0].left + layout.rows[0][0].width + 1f

        assertEquals("q", keyAt(layout, q.centerX, q.centerY)?.definition?.main)
        assertEquals(CommandKeys.SPACE, keyAt(layout, space.centerX, space.centerY)?.definition?.main)
        assertNull(keyAt(layout, gapX, q.centerY))
        assertNull(keyAt(layout, -5f, q.centerY))
    }

    @Test
    fun zonesSeparateLettersSpaceBackspaceAndEverythingElse() {
        val e = layout.rows[0][2]
        val backspace = layout.rows[2].last()
        val space = layout.rows.last()[2]
        val comma = layout.rows.last()[1]

        assertEquals(GestureZone.LETTERS, zoneOf(layout, e.centerX, e.centerY))
        assertEquals(GestureZone.LETTERS, zoneOf(layout, layout.rows[0][0].left + layout.rows[0][0].width + 1f, e.centerY))
        assertEquals(GestureZone.BACKSPACE, zoneOf(layout, backspace.centerX, backspace.centerY))
        assertEquals(GestureZone.SPACE_BAR, zoneOf(layout, space.centerX, space.centerY))
        assertEquals(GestureZone.OTHER, zoneOf(layout, comma.centerX, comma.centerY))
    }

    @Test
    fun letterCentersCoverTheTwentySixLettersAndNothingElse() {
        val centers = letterCenters(layout)

        assertEquals(('a'..'z').toSet(), centers.keys)
        assertEquals(layout.rows[1][0].centerX, centers.getValue('a').first)
    }

    @Test
    fun aTapOnALetterTypesItRespectingShift() {
        val e = KeyDefinition("e", longPress = listOf("é"))

        assertEquals(KeyboardAction.Type("e"), keyTapAction(e, shiftOn = false))
        assertEquals(KeyboardAction.Type("E"), keyTapAction(e, shiftOn = true))
        // An explicit shift label wins over the automatic uppercase.
        assertEquals(KeyboardAction.Type("3"), keyTapAction(KeyDefinition("2", shift = "3"), shiftOn = true))
    }

    @Test
    fun commandKeysMapToTheirActions() {
        assertEquals(KeyboardAction.Shift, keyTapAction(KeyDefinition(CommandKeys.SHIFT), shiftOn = false))
        assertEquals(KeyboardAction.Backspace, keyTapAction(KeyDefinition(CommandKeys.BACKSPACE), shiftOn = false))
        assertEquals(KeyboardAction.ToggleSymbols, keyTapAction(KeyDefinition(CommandKeys.SYMBOLS), shiftOn = false))
        assertEquals(KeyboardAction.Enter, keyTapAction(KeyDefinition(CommandKeys.ENTER), shiftOn = false))
        assertEquals(KeyboardAction.Type(" "), keyTapAction(KeyDefinition(CommandKeys.SPACE), shiftOn = false))
    }

    @Test
    fun theNumberRowPrependsDefaultDigitsOnlyWhenItIsOn() {
        val withRow = withDigitRow(letters, BuiltinLayouts.english, enabled = true)

        assertEquals(letters.size + 1, withRow.size)
        assertEquals((0..9).map { it.toString() }, withRow.first().keys.map { it.main })
        // Off: the very same rows, nothing added.
        assertSame(letters, withDigitRow(letters, BuiltinLayouts.english, enabled = false))
    }

    @Test
    fun aPackNativeDigitRowWinsOverTheDefaultOne() {
        val pack = BuiltinLayouts.english.copy(digitRow = listOf("১", "২"))
        val rows = withDigitRow(letters, pack, enabled = true)

        assertEquals(listOf("১", "২"), rows.first().keys.map { it.main })
    }

    @Test
    fun theBuiltInPackIsConsistent() {
        val pack = BuiltinLayouts.english

        assertEquals(1, BuiltinLayouts.all.size)
        assertEquals("en_US", pack.id)
        assertEquals(3, pack.letterRows.size)
        assertEquals(3, pack.symbolRows.size)
        assertTrue(pack.letterRows.flatMap { it.keys }.all { it.main.length == 1 })
    }
}
