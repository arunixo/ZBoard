package app.zenithboard.ime

import android.view.KeyEvent
import app.zenithboard.core.layout.OneHandedSide
import app.zenithboard.core.privacy.AnalyticsGate
import app.zenithboard.core.translate.TranslationResult
import app.zenithboard.engine.FieldContext
import app.zenithboard.engine.Suggestion
import app.zenithboard.ui.keyboard.FunctionKey
import app.zenithboard.ui.keyboard.KeyboardAction
import app.zenithboard.ui.keyboard.KeyboardUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hacker mode, the command palette and the translation overlay, at controller level. */
class HackerModeControllerTest {

    private class RecordingEditor : TextEditor {
        var before = ""
        val sentKeys = mutableListOf<Pair<Int, Int>>()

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

        override fun sendKey(keyCode: Int, metaState: Int): Boolean {
            sentKeys += keyCode to metaState
            return true
        }

        override fun contextMenuAction(action: Int): Boolean = true

        override fun selectedText(): String? = null
    }

    private class NoSuggestions : SuggestionSource {
        val learned = mutableListOf<String>()

        override suspend fun suggestions(typed: String, context: List<String>): List<Suggestion> = emptyList()

        override fun onWordCommitted(previousWord: String?, word: String, field: FieldContext) {
            learned += word
        }

        override fun resetSession() = Unit
    }

    private class NoGlide : GlideDecoder {
        override fun decode(points: List<Pair<Float, Float>>, keyCenters: Map<Char, Pair<Float, Float>>): List<String> = emptyList()
    }

    private fun TestScope.controller(editor: TextEditor): KeyboardController =
        KeyboardController(
            editor,
            NoSuggestions(),
            NoGlide(),
            AnalyticsGate({ false }) { _, _ -> },
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        )

    @Test
    fun stickyCtrlTurnsTheNextLetterIntoAKeyCombo() = runTest {
        val editor = RecordingEditor()
        val controller = controller(editor)
        controller.setUiConfiguration(developerMode = true, oneHanded = OneHandedSide.NONE)
        controller.bind(FieldContext(incognito = false, password = false))

        controller.handle(KeyboardAction.Function(FunctionKey.CTRL))
        assertTrue(controller.state.value.ctrlArmed)
        controller.handle(KeyboardAction.Type("c"))
        runCurrent()

        assertEquals("", editor.before)
        assertEquals(listOf(KeyEvent.KEYCODE_C to KeyEvent.META_CTRL_ON), editor.sentKeys)
        assertFalse(controller.state.value.ctrlArmed)
    }

    @Test
    fun escSendsItsHardwareKeycodeWithoutTypingAnything() = runTest {
        val editor = RecordingEditor()
        val controller = controller(editor)
        controller.setUiConfiguration(developerMode = true, oneHanded = OneHandedSide.NONE)
        controller.bind(FieldContext(incognito = false, password = false))

        controller.handle(KeyboardAction.Function(FunctionKey.ESC))

        assertEquals("", editor.before)
        assertEquals(listOf(KeyEvent.KEYCODE_ESCAPE to 0), editor.sentKeys)
    }

    @Test
    fun aFailedCommandKeepsThePaletteOpen() = runTest {
        val editor = RecordingEditor()
        val controller = controller(editor)
        controller.bind(FieldContext(incognito = false, password = false))
        controller.handle(KeyboardAction.TogglePalette)
        controller.onCommand = { _, _ -> false }

        controller.handle(KeyboardAction.RunCommand("open", "com.example.app"))
        assertTrue(controller.state.value.paletteOpen)

        controller.onCommand = { _, _ -> true }
        controller.handle(KeyboardAction.RunCommand("date", ""))
        assertFalse(controller.state.value.paletteOpen)
    }

    @Test
    fun theOverlayCommitLandsTheEditedTranslation() = runTest {
        val editor = RecordingEditor()
        val controller = controller(editor)
        controller.bind(FieldContext(incognito = false, password = false))
        controller.setPendingTranslation(TranslationResult("x", "thank you", "bn", "en", usedLocal = true))

        controller.handle(KeyboardAction.ResolveTranslation(accepted = true, edited = "thank you"))

        assertEquals("thank you", editor.before)
        assertNull(controller.state.value.pendingTranslation)
    }

    @Test
    fun theOverlayDismissLeavesTheFieldUntouched() = runTest {
        val editor = RecordingEditor()
        val controller = controller(editor)
        controller.bind(FieldContext(incognito = false, password = false))
        controller.setPendingTranslation(TranslationResult("x", "thanks", "bn", "en", usedLocal = true))

        controller.handle(KeyboardAction.ResolveTranslation(accepted = false, edited = ""))

        assertEquals("", editor.before)
        assertNull(controller.state.value.pendingTranslation)
    }

    @Test
    fun dockingNotifiesTheHostAndUpdatesTheState() = runTest {
        val editor = RecordingEditor()
        val controller = controller(editor)
        controller.bind(FieldContext(incognito = false, password = false))
        var persisted: OneHandedSide? = null
        controller.onOneHandedChange = { persisted = it }

        controller.handle(KeyboardAction.SetOneHanded(OneHandedSide.LEFT))

        assertEquals(OneHandedSide.LEFT, controller.state.value.oneHanded)
        assertEquals(OneHandedSide.LEFT, persisted)
    }

    @Test
    fun theConfigurationSurvivesAFieldChange() = runTest {
        val editor = RecordingEditor()
        val controller = controller(editor)
        controller.setUiConfiguration(developerMode = true, oneHanded = OneHandedSide.RIGHT)
        controller.bind(FieldContext(incognito = false, password = false))
        controller.unbind()
        controller.bind(FieldContext(incognito = false, password = false))

        val state: KeyboardUiState = controller.state.value
        assertTrue(state.hackerMode)
        assertEquals(OneHandedSide.RIGHT, state.oneHanded)
    }

    @Test
    fun thanksInTheFieldShowsTheReactionChipsUnlessItIsAPassword() = runTest {
        val editor = RecordingEditor()
        val controller = controller(editor)
        controller.bind(FieldContext(incognito = false, password = false))
        for (letter in "thank you") controller.handle(KeyboardAction.Type(letter.toString()))
        runCurrent()
        assertTrue(controller.state.value.reactions.contains("\uD83D\uDE4F"))

        val passwordField = controller(RecordingEditor())
        passwordField.bind(FieldContext(incognito = false, password = true))
        for (letter in "thank you") passwordField.handle(KeyboardAction.Type(letter.toString()))
        runCurrent()
        assertTrue(passwordField.state.value.reactions.isEmpty())
    }
}
