package app.zenithboard.ui.keyboard

import app.zenithboard.core.layout.KeyDefinition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HackerLayoutProviderTest {

    @Test
    fun theFunctionRowSitsAboveTheLetterRows() {
        val rows = HackerLayoutProvider.rowsForPage(symbolsPage = false)
        assertEquals(5, rows.size) // function row + three letter rows + bottom row
        assertTrue(rows.first().keys.any { it.kind() == KeyKind.PALETTE })
        assertTrue(rows.first().keys.any { it.kind() == KeyKind.CTRL })
    }

    @Test
    fun theFunctionRowAlsoCapsTheSymbolPage() {
        val rows = HackerLayoutProvider.rowsForPage(symbolsPage = true)
        assertEquals(5, rows.size)
        assertTrue(rows.first().keys.any { it.kind() == KeyKind.ESC })
    }

    @Test
    fun theFunctionKeysMapToTheirActions() {
        assertEquals(KeyboardAction.Function(FunctionKey.ESC), keyTapAction(KeyDefinition(CommandKeys.ESC), shiftOn = false))
        assertEquals(KeyboardAction.Function(FunctionKey.TAB), keyTapAction(KeyDefinition(CommandKeys.TAB), shiftOn = false))
        assertEquals(KeyboardAction.Function(FunctionKey.CTRL), keyTapAction(KeyDefinition(CommandKeys.CTRL), shiftOn = false))
        assertEquals(KeyboardAction.TogglePalette, keyTapAction(KeyDefinition(CommandKeys.PALETTE), shiftOn = false))
    }

    @Test
    fun functionKeysAreStickyOnlyForTheModifiers() {
        assertTrue(FunctionKey.CTRL.sticky)
        assertTrue(FunctionKey.ALT.sticky)
        assertEquals(false, FunctionKey.ESC.sticky)
        assertEquals(false, FunctionKey.FN2.sticky)
    }

    @Test
    fun longPressLabelsMapBackToFunctionKeys() {
        assertEquals(FunctionKey.FN3, FunctionKey.fromLabel("F3"))
        assertEquals(null, FunctionKey.fromLabel("Zed"))
    }

    @Test
    fun aCharacterKeyStillTypes() {
        assertEquals(KeyboardAction.Type("a"), keyTapAction(KeyDefinition("a"), shiftOn = false))
    }
}
