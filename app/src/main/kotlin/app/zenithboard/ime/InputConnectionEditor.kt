package app.zenithboard.ime

import android.os.SystemClock
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import app.zenithboard.core.gesture.GestureDecoder
import app.zenithboard.core.predict.TrieDictionary
import app.zenithboard.core.privacy.AnalyticsGate
import app.zenithboard.engine.FieldContext
import app.zenithboard.engine.PredictiveEngine
import app.zenithboard.engine.Suggestion
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import app.zenithboard.core.privacy.PrivacyGuard
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The live editor: everything goes through the [InputConnection] the framework handed
 * over when the field gained focus. The connection belongs to the field's process, so
 * each call is a small IPC; the keyboard reads at most [MAX_PEEK] characters behind the
 * cursor and only when it must (after an edit, to update shift and suggestions).
 *
 * Every call is wrapped: the connection can be null (the framework hands out no
 * connection for some input starts) and it can die between two calls (the host process
 * was killed, or the field moved on). Both cases surface as an exception from the
 * binder — an IME that lets that escape crashes the app being typed into, so instead
 * the editor reports a refused operation and the keyboard carries on.
 */
class InputConnectionEditor(
    private val connection: InputConnection?,
    private val info: EditorInfo?,
) : TextEditor {
    override fun textBeforeCursor(maxChars: Int): String? =
        runCatching { connection?.getTextBeforeCursor(maxChars, 0)?.toString() }.getOrNull()

    override fun commit(text: String) {
        if (text.isEmpty()) return
        runCatching { connection?.commitText(text, 1) }
    }

    override fun deleteBeforeCursor(count: Int): Boolean {
        if (count <= 0) return false
        return runCatching { connection?.deleteSurroundingText(count, 0) == true }.getOrDefault(false)
    }

    override fun deleteWordBeforeCursor(): Boolean {
        val before = textBeforeCursor() ?: return false
        val count = wordToDeleteLength(before)
        return count > 0 && deleteBeforeCursor(count)
    }

    /**
     * An empty commit with a cursor offset is the framework's way to move the cursor by
     * a known number of characters; it works in every editor that implements
     * [InputConnection.commitText] and needs no access to the field's full text.
     */
    override fun moveCursor(steps: Int) {
        if (steps == 0) return
        val open = connection ?: return
        val newCursorPosition = if (steps > 0) steps + 1 else steps
        runCatching { open.commitText("", newCursorPosition) }
    }

    override fun performEditorAction() {
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
        if (action != null && action != EditorInfo.IME_ACTION_UNSPECIFIED && action != EditorInfo.IME_ACTION_NONE) {
            runCatching { connection?.performEditorAction(action) }
            return
        }
        // No action declared: behave like a hardware Enter key.
        runCatching {
            connection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            connection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }

    override fun sendKey(keyCode: Int, metaState: Int): Boolean {
        val open = connection ?: return false
        val time = SystemClock.uptimeMillis()
        return runCatching {
            open.sendKeyEvent(KeyEvent(time, time, KeyEvent.ACTION_DOWN, keyCode, 0, metaState))
            open.sendKeyEvent(KeyEvent(time + 1, time + 1, KeyEvent.ACTION_UP, keyCode, 0, metaState))
            true
        }.getOrDefault(false)
    }

    override fun contextMenuAction(action: Int): Boolean =
        runCatching { connection?.performContextMenuAction(action) == true }.getOrDefault(false)

    override fun selectedText(): String? = runCatching { connection?.getSelectedText(0)?.toString() }.getOrNull()
}

/** Engine adapter: the controller speaks in words, the engine in its own suggestion types. */
@Singleton
class EngineSuggestions
    @Inject
    constructor(private val engine: PredictiveEngine) : SuggestionSource {
        override suspend fun suggestions(
            typed: String,
            context: List<String>,
        ): List<Suggestion> = engine.suggestions(typed, context)

        override fun onWordCommitted(
            previousWord: String?,
            word: String,
            field: FieldContext,
        ) = engine.onWordCommitted(previousWord, word, field)

        override fun resetSession() = engine.resetSession()
    }

/** Glide adapter: the trace arrives in keyboard pixels, the decoder wants points and key centres. */
@Singleton
class DictionaryGlideDecoder
    @Inject
    constructor(private val dictionary: TrieDictionary) : GlideDecoder {
        override fun decode(
            points: List<Pair<Float, Float>>,
            keyCenters: Map<Char, Pair<Float, Float>>,
        ): List<String> {
            if (points.size < 2 || keyCenters.isEmpty()) return emptyList()
            val xs = points.map { it.first }
            val ys = points.map { it.second }
            val bounds =
                GestureDecoder.Bounds(
                    left = xs.min(),
                    top = ys.min(),
                    right = xs.max(),
                    bottom = ys.max(),
                )
            val path = points.map { GestureDecoder.PathPoint(it.first, it.second) }
            val centers = keyCenters.mapValues { (letter, centre) -> GestureDecoder.KeyCenter(letter, centre.first, centre.second) }
            return GestureDecoder(dictionary).decode(path, centers, bounds).map { it.word }
        }
    }

/** Makes one controller per input session, each with its own scope so nothing outlives the field. */
@Singleton
class KeyboardControllerFactory
    @Inject
    constructor(
        private val suggestions: SuggestionSource,
        private val glide: GlideDecoder,
        private val analytics: AnalyticsGate,
    ) {
        fun create(
            editor: TextEditor,
            context: FieldContext,
        ): KeyboardController {
            // The handler keeps a fault inside one session from reaching the process
            // level; the service's Safe Mode logic handles the recovery.
            val handler = CoroutineExceptionHandler { _, failure ->
                PrivacyGuard.logThrowable("ZenithController", "unhandled controller fault", failure)
            }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + handler)
            return KeyboardController(editor, suggestions, glide, analytics, scope).also { it.bind(context) }
        }
    }
