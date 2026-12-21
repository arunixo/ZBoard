package app.zenithboard.ui.keyboard

import android.view.KeyEvent
import app.zenithboard.core.layout.OneHandedSide
import app.zenithboard.core.translate.TranslationResult
import app.zenithboard.core.writing.AiWritingAction
import app.zenithboard.ui.media.MediaItem

/**
 * The function keys of hacker mode. Most send a hardware keycode through the input
 * connection (terminals honour those); Ctrl and Alt are sticky modifiers that arm
 * themselves and apply to the next letter pressed.
 */
enum class FunctionKey(val keyCode: Int, val label: String, val sticky: Boolean = false) {
    ESC(KeyEvent.KEYCODE_ESCAPE, "Esc"),
    TAB(KeyEvent.KEYCODE_TAB, "Tab"),
    CTRL(0, "Ctrl", sticky = true),
    ALT(0, "Alt", sticky = true),
    FN1(KeyEvent.KEYCODE_F1, "F1"),
    FN2(KeyEvent.KEYCODE_F2, "F2"),
    FN3(KeyEvent.KEYCODE_F3, "F3"),
    FN4(KeyEvent.KEYCODE_F4, "F4"),
    ;

    companion object {
        /** The function key whose long-press label is [label], or null. */
        fun fromLabel(label: String): FunctionKey? = entries.firstOrNull { it.label == label }
    }
}

/** What the keyboard asks its host (the input method) to do. */
sealed interface KeyboardAction {
    /** Insert [text] at the cursor. */
    data class Type(val text: String) : KeyboardAction

    /** Delete one character before the cursor. */
    data object Backspace : KeyboardAction

    /** Delete the word before the cursor (swipe-to-delete). */
    data object DeleteWord : KeyboardAction

    /** Reverse the edit the strip is offering to undo (a suggestion tap or a swipe delete). */
    data object UndoLastEdit : KeyboardAction

    /** Toggle shift for the next character. */
    data object Shift : KeyboardAction

    /** Switch between the letter page and the symbol page. */
    data object ToggleSymbols : KeyboardAction

    /** Cycle to the next installed language pack (the globe key). */
    data object SwitchLanguage : KeyboardAction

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

    /** Paste a clipboard-history entry exactly as it was copied. */
    data class PasteClip(val text: String) : KeyboardAction

    /** Press a function key: sticky Ctrl/Alt arm themselves, the rest send a keycode. */
    data class Function(val key: FunctionKey) : KeyboardAction

    /** Dock the keyboard to one side of the screen (one-handed mode). */
    data class SetOneHanded(val side: OneHandedSide) : KeyboardAction

    /** Open or close the Command Palette. */
    data object TogglePalette : KeyboardAction

    /** Run a palette command; [argument] is whatever followed the command word. */
    data class RunCommand(
        val id: String,
        val argument: String,
    ) : KeyboardAction

    /** The user accepted or dismissed a pending translation; [edited] is what lands. */
    data class ResolveTranslation(
        val accepted: Boolean,
        val edited: String,
    ) : KeyboardAction

    /** Run an AI writing tool over the current selection. */
    data class RunAiWriting(val action: AiWritingAction) : KeyboardAction

    /** The user accepted or dismissed the AI writing result; [edited] replaces the selection. */
    data class ResolveWriting(
        val accepted: Boolean,
        val edited: String,
    ) : KeyboardAction

    /** Photograph something and offer its text for insertion (camera OCR). */
    data object CameraOcr : KeyboardAction
}

/** The panels that replace the keys while they are open. */
enum class MediaKind(val path: String) {
    EMOJI(""),
    GIF("gifs"),
    STICKERS("stickers"),

    /** The session's clipboard history; not a media kind, but it replaces the keys the same way. */
    CLIPBOARD(""),
}

/** Everything the keyboard needs to draw one frame. */
data class KeyboardUiState(
    val suggestions: List<String> = emptyList(),
    val shiftOn: Boolean = false,
    val symbolsPage: Boolean = false,
    val voiceListening: Boolean = false,
    val openPanel: MediaKind? = null,
    /** Hacker mode: a function row above the letters and sticky modifiers. */
    val hackerMode: Boolean = false,
    /** One-handed docking; the view shrinks and slides to that side. */
    val oneHanded: OneHandedSide = OneHandedSide.NONE,
    /** Sticky modifiers waiting for the next letter (hacker mode). */
    val ctrlArmed: Boolean = false,
    val altArmed: Boolean = false,
    /** The Command Palette replaces the keys while it is open. */
    val paletteOpen: Boolean = false,
    /** Context emoji shown in the strip instead of word suggestions. */
    val reactions: List<String> = emptyList(),
    /** The strip offers to reverse the last edit (a suggestion tap or a swipe delete). */
    val undoAvailable: Boolean = false,
    /** A transcript awaiting accept/edit (the translation overlay); null shows the keys. */
    val pendingTranslation: TranslationResult? = null,
    /** The writing tools offered over the current selection; empty while nothing is selected. */
    val aiActions: List<AiWritingAction> = emptyList(),
    /** An AI writing result awaiting accept/edit; null when no request is pending. */
    val pendingWriting: TranslationResult? = null,
    /** Recognized photo text awaiting accept/edit; null when no scan is pending. */
    val pendingScan: TranslationResult? = null,
    /** Whether key presses tick the vibration motor (the user's setting, per session). */
    val hapticsEnabled: Boolean = true,
)
