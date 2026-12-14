package app.zenithboard.ime

import app.zenithboard.engine.FieldContext

/**
 * What the keyboard may do to the field that has focus.
 *
 * Deliberately small: the controller is tested against an in-memory implementation, and
 * the only real implementation, [InputConnectionEditor], is a thin adapter over Android's
 * [android.view.inputmethod.InputConnection]. Nothing here reads or stores text beyond
 * what the current edit needs.
 */
interface TextEditor {
    /** Up to [maxChars] characters before the cursor, or null when the editor will not say. */
    fun textBeforeCursor(maxChars: Int = MAX_PEEK): String?

    /** Inserts [text] at the cursor and leaves the cursor after it. */
    fun commit(text: String)

    /** Removes [count] characters before the cursor; false when the editor refused. */
    fun deleteBeforeCursor(count: Int): Boolean

    /** Removes the word (and trailing space) before the cursor; false when nothing was removed. */
    fun deleteWordBeforeCursor(): Boolean

    /** Moves the cursor [steps] characters (negative to the left). */
    fun moveCursor(steps: Int)

    /** Triggers the editor's action for the Enter key (send, search, new line, ...). */
    fun performEditorAction()

    /** Sends a hardware key event through the connection; terminals honour these. */
    fun sendKey(keyCode: Int, metaState: Int): Boolean

    /** Performs one of the field's context-menu actions (copy, paste, select all). */
    fun contextMenuAction(action: Int): Boolean

    /** The field's current selection, or null when nothing is selected. */
    fun selectedText(): String?
}

/** What the keyboard must know about the field it is typing into. */
data class FieldFlags(val incognito: Boolean, val password: Boolean) {
    fun toContext(): FieldContext = FieldContext(incognito = incognito, password = password)

    companion object {
        /**
         * Reads the flags from the editor's input type.
         *
         * `IME_FLAG_NO_PERSONALIZED_LEARNING` is how an app marks a field as private (an
         * incognito tab, a hidden-chat composer); a password variation is recognised by
         * its input type. Either one switches learning off for the whole field.
         */
        fun from(
            inputType: Int,
            noPersonalizedLearning: Boolean,
        ): FieldFlags {
            val variation = inputType and android.text.InputType.TYPE_MASK_VARIATION
            val password = variation in PASSWORD_VARIATIONS
            return FieldFlags(incognito = noPersonalizedLearning, password = password)
        }

        private val PASSWORD_VARIATIONS =
            setOf(
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD,
                android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD,
            )
    }
}

/**
 * How many characters a swipe-to-delete removes from [text].
 *
 * The unit is the trailing word together with one trailing space: `"hello world "` gives 6
 * (`"world "`), `"hello world"` gives 5 and `"don't "` gives 6, because an apostrophe,
 * hyphen or underscore between word characters belongs to the word. When the cursor follows
 * punctuation or a symbol instead (`"hi there!!!"`), that run goes alone. Two or more spaces
 * in a row are a spacing mistake rather than the end of a word, so `"hello   "` gives 3.
 *
 * This rule is ZenithBoard's own definition and is not claimed to match another keyboard's
 * exactly.
 */
fun wordToDeleteLength(text: String): Int {
    val end = text.length
    var start = end
    while (start > 0 && text[start - 1].isWhitespace()) start--
    val trailingWhitespace = end - start
    if (trailingWhitespace > 1) return trailingWhitespace
    when {
        start > 0 && text[start - 1].isLetterOrDigit() ->
            while (start > 0 && text[start - 1].joinsWordBefore(text, start)) start--

        else ->
            // No word ends here (the cursor follows punctuation or a symbol): that run goes alone.
            while (start > 0 && text[start - 1].isSymbol()) start--
    }
    return end - start
}

/** Not whitespace and not a word character: punctuation, emoji and other symbols. */
private fun Char.isSymbol(): Boolean = !isWhitespace() && !isLetterOrDigit()

/** A word character, or an apostrophe, hyphen or underscore with a word character before it. */
private fun Char.joinsWordBefore(
    text: String,
    index: Int,
): Boolean = isLetterOrDigit() || (this in WORD_JOINERS && index >= 2 && text[index - 2].isLetterOrDigit())

private const val WORD_JOINERS = "'’-_"

/** Most characters the keyboard looks at behind the cursor; enough for a sentence of context. */
internal const val MAX_PEEK = 200
