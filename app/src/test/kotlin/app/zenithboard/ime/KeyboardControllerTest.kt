package app.zenithboard.ime

import android.text.InputType
import app.zenithboard.core.layout.OneHandedSide
import app.zenithboard.core.privacy.AnalyticsDimension
import app.zenithboard.core.privacy.AnalyticsEvent
import app.zenithboard.core.privacy.AnalyticsGate
import app.zenithboard.engine.FieldContext
import app.zenithboard.engine.Suggestion
import app.zenithboard.engine.SuggestionKind
import app.zenithboard.ui.keyboard.KeyboardAction
import app.zenithboard.ui.keyboard.KeyboardUiState
import app.zenithboard.ui.media.MediaItem
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardControllerTest {

    private val events = mutableListOf<Pair<AnalyticsEvent, Map<AnalyticsDimension, Long>>>()

    private fun gate(localOnly: Boolean = false) = AnalyticsGate({ localOnly }) { event, dimensions ->
        events += event to dimensions
    }

    @Test
    fun typingAWordAndASpaceTeachesItToTheEngine() = runTest {
        val (editor, source, _, controller) = newController()
        controller.bind(FieldContext(incognito = false, password = false))

        for (letter in "hello") controller.handle(KeyboardAction.Type(letter.toString()))
        controller.handle(KeyboardAction.Type(" "))
        runCurrent()

        assertEquals("hello ", editor.before)
        assertEquals(listOf(null to "hello"), source.learned.map { it.first to it.second })
        assertEquals(listOf("morning", "hello"), controller.state.value.suggestions)
    }

    @Test
    fun aPrivateFieldNeverTeachesTheEngine() = runTest {
        val (editor, source, _, controller) = newController()
        controller.bind(FieldContext(incognito = true, password = false))

        for (letter in "secret") controller.handle(KeyboardAction.Type(letter.toString()))
        controller.handle(KeyboardAction.Type(" "))

        assertEquals("secret ", editor.before)
        assertTrue(source.learned.isEmpty())
    }

    @Test
    fun aPasswordFieldNeverTeachesTheEngine() = runTest {
        val (editor, source, _, controller) = newController()
        controller.bind(FieldContext(incognito = false, password = true))

        for (letter in "hunter") controller.handle(KeyboardAction.Type(letter.toString()))
        controller.handle(KeyboardAction.Enter)

        assertEquals("hunter", editor.before)
        assertEquals(1, editor.actions)
        assertTrue(source.learned.isEmpty())
    }

    @Test
    fun aPasswordFieldIsOfferedNoSuggestions() = runTest {
        val (_, source, _, controller) = newController(before = "hun")
        controller.bind(FieldContext(incognito = false, password = true))

        for (letter in "ter") controller.handle(KeyboardAction.Type(letter.toString()))
        runCurrent()

        assertTrue(controller.state.value.suggestions.isEmpty())
        assertTrue(source.asked.isEmpty())
    }

    @Test
    fun aPrivateFieldSharesOnlyTheWordBeingTypedWithTheEngine() = runTest {
        val (_, source, _, controller) = newController(before = "top secret ")
        controller.bind(FieldContext(incognito = true, password = false))
        runCurrent()
        // Nothing is predicted while no word is being typed: that would read the field.
        assertTrue(source.asked.isEmpty())

        controller.handle(KeyboardAction.Type("w"))
        controller.handle(KeyboardAction.Type("o"))
        runCurrent()

        assertEquals(listOf("wo"), source.asked)
        assertEquals(listOf(emptyList<String>()), source.contexts)
        assertEquals(listOf("wos", "woing"), controller.state.value.suggestions)
    }

    @Test
    fun theSecondSpaceBecomesAFullStopAndTheNextLetterIsCapitalised() = runTest {
        val (editor, _, _, controller) = newController()
        controller.bind(FieldContext(incognito = false, password = false))

        for (letter in "hi") controller.handle(KeyboardAction.Type(letter.toString()))
        controller.handle(KeyboardAction.Type(" "))
        assertFalse(controller.state.value.shiftOn)
        controller.handle(KeyboardAction.Type(" "))

        assertEquals("hi. ", editor.before)
        assertTrue(controller.state.value.shiftOn)
    }

    @Test
    fun aCorrectionReplacesTheTypedWordAndKeepsItsCapitalisation() = runTest {
        val (editor, source, _, controller) = newController()
        controller.bind(FieldContext(incognito = false, password = false))

        controller.handle(KeyboardAction.Shift)
        // The view applies shift itself, so the first letter arrives already capitalised.
        controller.handle(KeyboardAction.Type("H"))
        for (letter in "elo") controller.handle(KeyboardAction.Type(letter.toString()))
        assertEquals("Helo", editor.before)
        runCurrent()
        assertEquals(listOf("Hello"), controller.state.value.suggestions)
        controller.handle(KeyboardAction.SelectSuggestion(0))

        assertEquals("Hello ", editor.before)
        // The engine learns words in lower case; the capital letter stays in the field.
        assertEquals(listOf(null to "hello"), source.learned.map { it.first to it.second })
        assertEquals(AnalyticsEvent.SUGGESTION_ACCEPTED, events.last().first)
    }

    @Test
    fun aNextWordSuggestionIsAppendedAfterASpace() = runTest {
        val (editor, source, _, controller) = newController()
        controller.bind(FieldContext(incognito = false, password = false))

        for (letter in "good") controller.handle(KeyboardAction.Type(letter.toString()))
        controller.handle(KeyboardAction.Type(" "))
        runCurrent()
        controller.handle(KeyboardAction.SelectSuggestion(0))

        assertEquals("good morning ", editor.before)
        assertEquals("morning", source.learned.last().second)
        assertEquals("good", source.learned.last().first)
    }

    @Test
    fun swipeToDeleteRemovesTheLastWord() = runTest {
        val (editor, _, _, controller) = newController(before = "hello world ")

        controller.bind(FieldContext(incognito = false, password = false))
        controller.handle(KeyboardAction.DeleteWord)

        assertEquals("hello ", editor.before)
    }

    @Test
    fun aGlideCommitsTheDecodedWordAndTeachesIt() = runTest {
        val (editor, source, glide, controller) = newController()
        controller.bind(FieldContext(incognito = false, password = false))
        val centres = mapOf('w' to (0f to 0f), 'o' to (1f to 0f))

        controller.handle(KeyboardAction.Glide(listOf(0f to 0f, 1f to 0f), centres, addSpace = true))

        assertEquals("world ", editor.before)
        assertEquals(1, glide.calls)
        assertEquals(listOf(null to "world"), source.learned.map { it.first to it.second })
        assertEquals(AnalyticsEvent.GLIDE_COMPLETED, events.last().first)
    }

    @Test
    fun voiceTextIsTypedAndItsWordsAreLearned() = runTest {
        val (editor, source, _, controller) = newController()
        controller.bind(FieldContext(incognito = false, password = false))

        controller.commitWholeText("see you tomorrow")

        assertEquals("see you tomorrow", editor.before)
        assertEquals(listOf(null to "see", "see" to "you", "you" to "tomorrow"), source.learned.map { it.first to it.second })
    }

    @Test
    fun dictationBehindAWordIsSeparatedFromItAndLearnedWithIt() = runTest {
        val (editor, source, _, controller) = newController(before = "good")
        controller.bind(FieldContext(incognito = false, password = false))

        controller.commitWholeText(" morning all ")

        assertEquals("good morning all", editor.before)
        assertEquals(listOf("good" to "morning", "morning" to "all"), source.learned.map { it.first to it.second })
    }

    @Test
    fun dictationInAPrivateFieldIsTypedButNotLearned() = runTest {
        val (editor, source, _, controller) = newController()
        controller.bind(FieldContext(incognito = true, password = false))

        controller.commitWholeText("see you tomorrow")

        assertEquals("see you tomorrow", editor.before)
        assertTrue(source.learned.isEmpty())
    }

    @Test
    fun shiftIsManualForOneLetterOnly() = runTest {
        val (editor, _, _, controller) = newController(before = "abc")
        controller.bind(FieldContext(incognito = false, password = false))
        assertFalse(controller.state.value.shiftOn)

        controller.handle(KeyboardAction.Shift)
        assertTrue(controller.state.value.shiftOn)
        controller.handle(KeyboardAction.Type("D"))

        assertEquals("abcD", editor.before)
        assertFalse(controller.state.value.shiftOn)
    }

    @Test
    fun backspaceTrimsTheWordBeingTyped() = runTest {
        val (editor, source, _, controller) = newController()
        controller.bind(FieldContext(incognito = false, password = false))

        for (letter in "ab") controller.handle(KeyboardAction.Type(letter.toString()))
        controller.handle(KeyboardAction.Backspace)
        controller.handle(KeyboardAction.Backspace)
        controller.handle(KeyboardAction.Type("c"))
        controller.handle(KeyboardAction.Type(" "))

        assertEquals("c ", editor.before)
        // A single letter is not a word worth remembering.
        assertTrue(source.learned.isEmpty())
    }

    @Test
    fun aGlideOverAnExistingFragmentReplacesIt() = runTest {
        val (editor, _, _, controller) = newController(before = "wo")
        controller.bind(FieldContext(incognito = false, password = false))

        controller.handle(KeyboardAction.Glide(listOf(0f to 0f), mapOf('w' to (0f to 0f)), addSpace = false))

        assertEquals("world", editor.before)
    }

    @Test
    fun leavingTheFieldForgetsTheSession() = runTest {
        val (_, source, _, controller) = newController()
        controller.bind(FieldContext(incognito = false, password = false))
        controller.handle(KeyboardAction.Type("a"))
        controller.handle(KeyboardAction.OpenPanel(app.zenithboard.ui.keyboard.MediaKind.GIF))

        controller.unbind()

        assertEquals(1, source.resets)
        assertEquals(KeyboardUiState(), controller.state.value)
    }

    @Test
    fun analyticsCarryCountsOnlyAndStopInLocalOnlyMode() = runTest {
        val (editor, _, _, controller) = newController(gate = gate())
        controller.bind(FieldContext(incognito = false, password = false))
        controller.handle(KeyboardAction.Type("a"))
        controller.handle(KeyboardAction.Type(" "))
        runCurrent()

        val shown = events.filter { it.first == AnalyticsEvent.SUGGESTION_SHOWN }
        assertTrue(shown.isNotEmpty())
        for (event in shown) assertEquals(mapOf(AnalyticsDimension.COUNT to 2L), event.second)
        assertTrue(events.all { it.second.values.all { value -> value is Long } })

        val before = events.size
        val (localEditor, _, _, local) = newController(gate = gate(localOnly = true))
        local.bind(FieldContext(incognito = false, password = false))
        for (letter in "xyz") local.handle(KeyboardAction.Type(letter.toString()))
        local.handle(KeyboardAction.Type(" "))
        runCurrent()

        assertEquals("xyz ", localEditor.before)
        assertEquals(before, events.size)
    }

    @Test
    fun emojiAreTypedAsCharacters() = runTest {
        val (editor, _, _, controller) = newController()
        controller.bind(FieldContext(incognito = false, password = false))

        controller.handle(KeyboardAction.InsertMedia(MediaItem.emoji("\uD83D\uDE00")))

        assertEquals("\uD83D\uDE00", editor.before)
    }

    @Test
    fun suggestionsAreRefreshedOnlyForTheLatestEdit() = runTest {
        val (_, _, _, controller) = newController()
        controller.bind(FieldContext(incognito = false, password = false))

        controller.handle(KeyboardAction.Type("h"))
        controller.handle(KeyboardAction.Type("e"))
        controller.handle(KeyboardAction.Type("l"))
        runCurrent()

        assertEquals(listOf("hello", "help"), controller.state.value.suggestions)
    }

    @Test
    fun safeModeDropsTheAdvancedSurfacesAndKeepsTypingWorking() = runTest {
        val (editor, _, _, controller) = newController()
        controller.bind(FieldContext(incognito = false, password = false))
        controller.setUiConfiguration(developerMode = true, oneHanded = OneHandedSide.NONE)
        controller.handle(KeyboardAction.TogglePalette)
        controller.handle(KeyboardAction.OpenPanel(app.zenithboard.ui.keyboard.MediaKind.EMOJI))
        assertTrue(controller.state.value.paletteOpen)
        assertEquals(app.zenithboard.ui.keyboard.MediaKind.EMOJI, controller.state.value.openPanel)
        assertTrue(controller.state.value.hackerMode)

        // A fault in an advanced surface calls this; the plain QWERTY page must remain.
        controller.enterSafeMode()

        assertFalse(controller.state.value.paletteOpen)
        assertEquals(null, controller.state.value.openPanel)
        assertFalse(controller.state.value.hackerMode)
        assertFalse(controller.state.value.voiceListening)

        controller.handle(KeyboardAction.Type("k"))
        assertEquals("k", editor.before)
    }

    private data class Harness(
        val editor: FakeEditor,
        val source: FakeSuggestions,
        val glide: FakeGlide,
        val controller: KeyboardController,
    )

    private fun kotlinx.coroutines.test.TestScope.newController(
        before: String = "",
        gate: AnalyticsGate = this@KeyboardControllerTest.gate(),
    ): Harness {
        val editor = FakeEditor(before)
        val source = FakeSuggestions()
        val glide = FakeGlide()
        val controller = KeyboardController(editor, source, glide, gate, backgroundScope)
        return Harness(editor, source, glide, controller)
    }
}

/** A field that holds its whole text in memory, cursor always at the end. */
private class FakeEditor(before: String = "") : TextEditor {
    var before: String = before
    var actions = 0
    var cursorMoves = 0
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

    override fun moveCursor(steps: Int) {
        cursorMoves += steps
    }

    override fun performEditorAction() {
        actions++
    }

    override fun sendKey(keyCode: Int, metaState: Int): Boolean {
        sentKeys += keyCode to metaState
        return true
    }

    override fun contextMenuAction(action: Int): Boolean = true

    override fun selectedText(): String? = null
}

private class FakeSuggestions : SuggestionSource {
    val learned = mutableListOf<Triple<String?, String, FieldContext>>()
    /** The word being typed, for every request the controller made. */
    val asked = mutableListOf<String>()
    /** The words before it, for the same requests. */
    val contexts = mutableListOf<List<String>>()
    var resets = 0

    override suspend fun suggestions(typed: String, context: List<String>): List<Suggestion> {
        asked += typed
        contexts += context
        return when {
            typed.isBlank() -> listOf(Suggestion("morning", SuggestionKind.NEXT_WORD), Suggestion("hello", SuggestionKind.NEXT_WORD))
            typed.lowercase().startsWith("helo") -> listOf(Suggestion("hello", SuggestionKind.CORRECTION))
            typed.lowercase().startsWith("hel") -> {
                listOf(
                    Suggestion("hello", SuggestionKind.COMPLETION),
                    Suggestion("help", SuggestionKind.COMPLETION),
                )
            }
            else -> listOf(Suggestion("${typed}s", SuggestionKind.COMPLETION), Suggestion("${typed}ing", SuggestionKind.COMPLETION))
        }
    }

    override fun onWordCommitted(previousWord: String?, word: String, field: FieldContext) {
        learned += Triple(previousWord, word, field)
    }

    override fun resetSession() {
        resets++
    }
}

private class FakeGlide : GlideDecoder {
    var calls = 0

    override fun decode(points: List<Pair<Float, Float>>, keyCenters: Map<Char, Pair<Float, Float>>): List<String> {
        calls++
        return listOf("world")
    }
}

class FieldFlagsTest {

    @Test
    fun passwordVariationsAreRecognised() {
        val variations = listOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_NUMBER_VARIATION_PASSWORD,
        )
        for (variation in variations) {
            val flags = FieldFlags.from(InputType.TYPE_CLASS_TEXT or variation, noPersonalizedLearning = false)
            assertTrue("variation $variation", flags.password)
            assertFalse(flags.incognito)
            assertFalse(flags.toContext().learningAllowed)
        }
    }

    @Test
    fun anOrdinaryFieldAllowsLearning() {
        val flags = FieldFlags.from(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_NORMAL, noPersonalizedLearning = false)

        assertFalse(flags.password)
        assertTrue(flags.toContext().learningAllowed)
    }

    @Test
    fun theNoPersonalizedLearningFlagMarksTheFieldPrivate() {
        val flags = FieldFlags.from(InputType.TYPE_CLASS_TEXT, noPersonalizedLearning = true)

        assertTrue(flags.incognito)
        assertFalse(flags.toContext().learningAllowed)
    }
}

class WordDeletionTest {

    @Test
    fun theTrailingWordAndItsSpaceAreRemoved() {
        assertEquals(6, wordToDeleteLength("hello world "))
        assertEquals(5, wordToDeleteLength("hello world"))
        assertEquals(3, wordToDeleteLength("hi there!!!"))
    }

    @Test
    fun aWordKeepsItsInnerPunctuation() {
        assertEquals(6, wordToDeleteLength("don't "))
        assertEquals(5, wordToDeleteLength("don't"))
        assertEquals(11, wordToDeleteLength("well-known "))
        assertEquals(10, wordToDeleteLength("snake_case"))
    }

    @Test
    fun punctuationBehindASpaceGoesWithThatSpace() {
        assertEquals(3, wordToDeleteLength("hi there!! "))
        assertEquals(2, wordToDeleteLength("hi there! "))
    }

    @Test
    fun deletingFromWhitespaceOnlyRemovesThatWhitespace() {
        assertEquals(3, wordToDeleteLength("hello   "))
        assertEquals(2, wordToDeleteLength("hello world  "))
        assertEquals(1, wordToDeleteLength(" "))
        assertEquals(0, wordToDeleteLength(""))
    }
}
