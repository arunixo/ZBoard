package app.zenithboard.ui.keyboard

import app.zenithboard.core.layout.KeyDefinition
import app.zenithboard.core.layout.RowDefinition

/**
 * The hacker-mode additions on top of the standard layout: one function row above the
 * letters. The row is plain data, so the layout rebuilds through the same geometry code
 * as every other page and the view needs no special cases beyond the labels.
 */
object HackerLayoutProvider {

    /** Esc, Tab, sticky Ctrl and Alt, Fn (long-press for F1-F4) and the palette key. */
    val functionRow: RowDefinition =
        RowDefinition(
            listOf(
                KeyDefinition(CommandKeys.ESC, weight = 1.15f),
                KeyDefinition(CommandKeys.TAB, weight = 1.15f),
                KeyDefinition(CommandKeys.CTRL, weight = 1.15f),
                KeyDefinition(CommandKeys.ALT, weight = 1.15f),
                KeyDefinition(CommandKeys.FN, weight = 1.15f, longPress = listOf("F1", "F2", "F3", "F4")),
                KeyDefinition(CommandKeys.PALETTE, weight = 1.5f),
            ),
        )

    /** The hacker page: the function row over the standard page's rows. */
    fun rowsForPage(symbolsPage: Boolean): List<RowDefinition> = listOf(functionRow) + rowsForPage(BuiltinLayouts.english, symbolsPage)
}
