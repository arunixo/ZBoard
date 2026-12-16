package app.zenithboard.ime

import app.zenithboard.core.privacy.AnalyticsGate
import app.zenithboard.engine.FieldContext
import app.zenithboard.engine.Suggestion
import app.zenithboard.engine.SuggestionKind
import app.zenithboard.ui.keyboard.KeyboardAction
import app.zenithboard.ui.media.EmojiUsageTracker
import app.zenithboard.ui.media.MediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The strip's undo chip: a suggestion tap or a swipe delete can be taken back. */
class UndoEditTest {

    private class RecordingEditor : TextEditor {
        var before = ""

        override fun textBeforeCursor(maxChars: Int): String? = before.takeLast(maxChars)

        override fun commit(text: String) {
            before += text
        }

        override fun deleteBeforeCursor(count: Int): Boolean {
            if (count > before.length) return false
            before = before.dropLast(count)
            return true
        }

        override fun deleteWordBeforeCursor(): Boolean {
            val count = wordToDeleteLength(before)
            if (count == 0) return false
            before = before.dropLast(count)
            return true
        }

        override fun moveCursor(steps: Int) = Unit

        override fun performEditorAction() = Unit

        override fun sendKey(keyCode: Int, metaState: Int): Boolean = false

        override fun contextMenuAction(action: Int): Boolean = true

        override fun selectedText(): String? = null
    }

    private class FixedSuggestions(private val words: List<String>) : SuggestionSource {
        override suspend fun suggestions(
            typed: String,
            context: List<String>,
        ): List<Suggestion> = words.map { Suggestion(it, SuggestionKind.CORRECTION) }

        override fun onWordCommitted(
            previousWord: String?,
            word: String,
            field: FieldContext,
        ) = Unit

        override fun resetSession() = Unit
    }

    private fun TestScope.controller(editor: TextEditor): KeyboardController =
        KeyboardController(
            editor,
            FixedSuggestions(listOf("hello", "help")),
            object : GlideDecoder {
                override fun decode(
                    points: List<Pair<Float, Float>>,
                    keyCenters: Map<Char, Pair<Float, Float>>,
                ): List<String> = emptyList()
            },
            AnalyticsGate({ false }) { _, _ -> },
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        )

    @Before
    fun clearEmojiCounts() = EmojiUsageTracker.clear()

    private fun TestScope.type(
        controller: KeyboardController,
        text: String,
    ) {
        for (letter in text) controller.handle(KeyboardAction.Type(letter.toString()))
        runCurrent()
    }

    @Test
    fun aSuggestionTapOffersUndoAndUndoRestoresTheTypedWord() =
        runTest {
            val editor = RecordingEditor()
            val controller = controller(editor)
            controller.bind(FieldContext(incognito = false, password = false))

            type(controller, "helo")
            controller.handle(KeyboardAction.SelectSuggestion(0))
            runCurrent()

            assertEquals("hello ", editor.before)
            assertTrue(controller.state.value.undoAvailable)

            controller.handle(KeyboardAction.UndoLastEdit)
            runCurrent()

            assertEquals("helo", editor.before)
            assertFalse(controller.state.value.undoAvailable)
        }

    @Test
    fun theNextEditClearsTheUndoOffer() =
        runTest {
            val editor = RecordingEditor()
            val controller = controller(editor)
            controller.bind(FieldContext(incognito = false, password = false))

            type(controller, "helo")
            controller.handle(KeyboardAction.SelectSuggestion(0))
            runCurrent()
            assertTrue(controller.state.value.undoAvailable)

            type(controller, "x")

            assertFalse(controller.state.value.undoAvailable)
            assertEquals("hello x", editor.before)
        }

    @Test
    fun aSwipeDeleteCanBeUndone() =
        runTest {
            val editor = RecordingEditor()
            val controller = controller(editor)
            controller.bind(FieldContext(incognito = false, password = false))

            type(controller, "say hello")
            controller.handle(KeyboardAction.DeleteWord)
            runCurrent()

            val afterDelete = editor.before
            assertTrue(afterDelete.length < "say hello".length)
            assertTrue(controller.state.value.undoAvailable)

            controller.handle(KeyboardAction.UndoLastEdit)
            runCurrent()

            assertEquals("say hello", editor.before)
            assertFalse(controller.state.value.undoAvailable)
        }

    @Test
    fun undoWithoutAnOfferChangesNothing() =
        runTest {
            val editor = RecordingEditor()
            val controller = controller(editor)
            controller.bind(FieldContext(incognito = false, password = false))

            type(controller, "hi")
            controller.handle(KeyboardAction.UndoLastEdit)
            runCurrent()

            assertEquals("hi", editor.before)
            assertFalse(controller.state.value.undoAvailable)
        }

    @Test
    fun aNextWordSuggestionDoesNotOfferUndo() =
        runTest {
            val editor = RecordingEditor()
            val controller = controller(editor)
            controller.bind(FieldContext(incognito = false, password = false))

            type(controller, "hello ")
            controller.handle(KeyboardAction.SelectSuggestion(0))
            runCurrent()

            // Nothing was replaced — the suggestion was appended as the next word.
            assertFalse(controller.state.value.undoAvailable)
        }

    @Test
    fun anEmojiInsertIsCountedForThePanelOrdering() =
        runTest {
            val editor = RecordingEditor()
            val controller = controller(editor)
            controller.bind(FieldContext(incognito = false, password = false))

            controller.handle(KeyboardAction.InsertMedia(MediaItem.emoji("\uD83D\uDE00")))
            runCurrent()

            assertEquals("\uD83D\uDE00", editor.before)
            assertEquals(listOf("\uD83D\uDE00"), EmojiUsageTracker.recent())
        }
}
