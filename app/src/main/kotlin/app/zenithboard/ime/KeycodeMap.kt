package app.zenithboard.ime

import android.view.KeyEvent

/** Letters and digits as hardware keycodes, for hacker mode's sticky-modifier combos. */
object KeycodeMap {

    fun forCharacter(c: Char): Int? =
        when (c) {
            in 'a'..'z' -> KeyEvent.KEYCODE_A + (c - 'a')
            in 'A'..'Z' -> KeyEvent.KEYCODE_A + (c.lowercaseChar() - 'a')
            in '0'..'9' -> KeyEvent.KEYCODE_0 + (c - '0')
            ' ' -> KeyEvent.KEYCODE_SPACE
            else -> null
        }
}
