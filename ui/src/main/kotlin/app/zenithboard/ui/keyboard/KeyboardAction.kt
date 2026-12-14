package app.zenithboard.ui.keyboard

import app.zenithboard.ui.media.MediaItem

/** What the keyboard asks its host (the input method) to do. */
sealed interface KeyboardAction {
    /** Insert [text] at the cursor. */
    data class Type(val text: String) : KeyboardAction

    /** Delete one character before the cursor. */
    data object Backspace : KeyboardAction

    /** Delete the word before the cursor (swipe-to-delete). */
    data object DeleteWord : KeyboardAction

    /** Toggle shift for the next character. */
    data object Shift : KeyboardAction

    /** Switch between the letter page and the symbol page. */
    data object ToggleSymbols : KeyboardAction

    data object Enter : KeyboardAction

    /** Move the cursor by [steps] characters (negative to the left) while dragging on the space bar. */
    data class MoveCursor(val steps: Int) : KeyboardAction

    data class SelectSuggestion(val index: Int) : KeyboardAction

    /**
     * A glide over the letters. [points] are the traced positions in keyboard pixels,
     * [keyCenters] maps each letter to its key centre in the same coordinates, and
     * [addSpace] is set for swipe-to-space (the glide ended on the space bar).
     */
    data class Glide(
        val points: List<Pair<Float, Float>>,
        val keyCenters: Map<Char, Pair<Float, Float>>,
        val addSpace: Boolean,
    ) : KeyboardAction

    /** Start listening, or stop and transcribe when already listening. */
    data object ToggleVoice : KeyboardAction

    data class OpenPanel(val kind: MediaKind) : KeyboardAction
    data object ClosePanel : KeyboardAction
    data class InsertMedia(val item: MediaItem) : KeyboardAction
}

/** The panels that replace the keys while they are open. */
enum class MediaKind(val path: String) {
    EMOJI(""),
    GIF("gifs"),
    STICKERS("stickers"),
}

/** Everything the keyboard needs to draw one frame. */
data class KeyboardUiState(
    val suggestions: List<String> = emptyList(),
    val shiftOn: Boolean = false,
    val symbolsPage: Boolean = false,
    val voiceListening: Boolean = false,
    val openPanel: MediaKind? = null,
)
