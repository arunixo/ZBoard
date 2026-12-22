package app.zenithboard.ime

import android.view.KeyEvent
import app.zenithboard.core.layout.OneHandedSide
import app.zenithboard.core.privacy.AnalyticsDimension
import app.zenithboard.core.privacy.AnalyticsEvent
import app.zenithboard.core.privacy.AnalyticsGate
import app.zenithboard.core.text.TextRules
import app.zenithboard.core.translate.TranslationResult
import app.zenithboard.core.writing.AiWritingAction
import app.zenithboard.engine.FieldContext
import app.zenithboard.engine.Suggestion
import app.zenithboard.engine.SuggestionKind
import app.zenithboard.ui.keyboard.FunctionKey
import app.zenithboard.ui.keyboard.KeyboardAction
import app.zenithboard.ui.keyboard.KeyboardUiState
import app.zenithboard.ui.media.EmojiSuggester
import app.zenithboard.ui.media.EmojiUsageTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The engine as the controller needs it; kept small so the controller can be tested with a fake. */
interface SuggestionSource {
    suspend fun suggestions(
        typed: String,
        context: List<String>,
    ): List<Suggestion>

    fun onWordCommitted(
        previousWord: String?,
        word: String,
        field: FieldContext,
    )

    fun resetSession()
}

/** Turns a glide trace into candidate words. */
interface GlideDecoder {
    fun decode(
        points: List<Pair<Float, Float>>,
        keyCenters: Map<Char, Pair<Float, Float>>,
    ): List<String>
}

/**
 * The keyboard's brain between the view and the field: one instance per input session.
 *
 * Every [KeyboardAction] from the view is translated into edits on a [TextEditor], and
 * every edit is followed by a suggestion refresh. A private field (incognito or a
 * password) is treated strictly here, before anything reaches the engine: no word typed
 * into it is handed to [SuggestionSource], the engine is never told the words that came
 * before the cursor, a password field gets no suggestions at all, and a private field
 * gets none while no word is being typed. The engine refuses to learn from such fields a
 * second time, so a mistake in one place does not become a leak. This class never keeps
 * typed text for longer than the current word, which it needs to know when a word has
 * ended. Analytics events carry counts only.
 *
 * [scope] must be a UI-thread scope; the suggestion source does its own threading.
 */
class KeyboardController(
    private val editor: TextEditor,
    private val suggestions: SuggestionSource,
    private val glide: GlideDecoder,
    private val analytics: AnalyticsGate,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(KeyboardUiState())
    val state: StateFlow<KeyboardUiState> = _state.asStateFlow()

    private var fieldContext: FieldContext = FieldContext(incognito = false, password = false)

    /**
     * Contact-name matches the service contributes to the strip when the opt-in
     * setting is on; empty while the setting is off or the names are not loaded.
     */
    var contactSuggest: (String) -> List<String> = { emptyList() }

    /** Settings mirrored from the repository whenever the field binds. */
    var autoCapitalizeEnabled = true
    var suggestionsEnabled = true
    var nextWordContext = true
    var textToEmoji = true
    var glideDeleteEnabled = true
    var glideCursorEnabled = true

    /**
     * Clipboard chips for the strip while the field is empty: the latest copy
     * plus any phone number or address pulled out of it (Gboard's clipboard
     * suggestions). Returns an empty list while the setting is off.
     */
    var clipSuggest: () -> List<String> = { emptyList() }
    private var manualShift = false
    private var autoShift = false

    /** Layout-affecting settings, kept so a fresh field binds with them intact. */
    private var developerMode = false
    private var oneHandedSide = OneHandedSide.NONE
    private var hapticsEnabled = true

    /** Hacker mode's sticky modifiers, waiting for the next letter. */
    private var ctrlArmed = false
    private var altArmed = false

    /** Letters typed since the last word boundary; empty once a space or punctuation was typed. */
    private var pendingWord = StringBuilder()
    private var previousWord: String? = null
    private var suggestionsJob: Job? = null

    /** The edit the strip currently offers to reverse; cleared by the next edit or a field change. */
    private var undoable: UndoableEdit? = null

    /** One reversible edit: [replacement] is what the edit put in place, [original] what was there. */
    private data class UndoableEdit(
        val original: String,
        val replacement: String,
    )

    /** Set by the input method so the controller can start and stop a voice session. */
    var onVoiceToggle: (() -> Unit)? = null

    /** The globe key: cycles to the next installed language pack. */
    var onLanguageSwitch: (() -> Unit)? = null

    /** Runs a palette command; false keeps the palette open (the device refused). */
    var onCommand: ((id: String, argument: String) -> Boolean)? = null

    /** Persists a one-handed change made from the dock strip. */
    var onOneHandedChange: ((OneHandedSide) -> Unit)? = null

    /** Runs an AI writing tool over the current selection; set by the input method. */
    var onAiWriting: ((AiWritingAction) -> Unit)? = null

    /** Launches the camera OCR flow; set by the input method. */
    var onCameraOcr: (() -> Unit)? = null

    /**
     * Applies the layout-affecting settings; safe to call whenever settings change. The
     * Hacker Mode controller decides the mode; the controller only carries it onto the
     * state the view draws.
     */
    fun setUiConfiguration(
        developerMode: Boolean,
        oneHanded: OneHandedSide,
        hapticsEnabled: Boolean = true,
    ) {
        this.developerMode = developerMode
        this.oneHandedSide = oneHanded
        this.hapticsEnabled = hapticsEnabled
        _state.update { it.copy(hackerMode = developerMode, oneHanded = oneHanded, hapticsEnabled = hapticsEnabled) }
    }

    /**
     * Safe Mode: the advanced surfaces (hacker mode's function row, the command palette,
     * the media panels, a pending translation) are dropped and the keyboard falls back to
     * the plain QWERTY page. Called when one of them threw, so the user keeps a working
     * keyboard even after a fault instead of a dead one.
     */
    fun enterSafeMode() {
        ctrlArmed = false
        altArmed = false
        pendingWord.setLength(0)
        _state.update {
            it.copy(
                hackerMode = false,
                openPanel = null,
                paletteOpen = false,
                pendingTranslation = null,
                pendingWriting = null,
                pendingScan = null,
                aiActions = emptyList(),
                voiceListening = false,
                ctrlArmed = false,
                altArmed = false,
            )
        }
    }

    /** Offers a transcript translation to the overlay (or clears it). */
    fun setPendingTranslation(result: TranslationResult?) {
        _state.update { if (it.pendingTranslation == result) it else it.copy(pendingTranslation = result) }
    }

    /** Offers an AI writing result to the overlay (or clears it). */
    fun setPendingWriting(result: TranslationResult?) {
        _state.update { if (it.pendingWriting == result) it else it.copy(pendingWriting = result) }
    }

    /** Offers recognized photo text to the overlay (or clears it). */
    fun setPendingScan(result: TranslationResult?) {
        _state.update { if (it.pendingScan == result) it else it.copy(pendingScan = result) }
    }

    /**
     * The field's selection changed: with text selected the strip offers the writing
     * tools instead of word suggestions, and with no selection it offers them not.
     */
    fun onSelectionChanged(hasSelection: Boolean) {
        val actions = if (hasSelection) AiWritingAction.entries else emptyList()
        _state.update { if (it.aiActions == actions) it else it.copy(aiActions = actions) }
    }

    /** Landed the AI writing result: [edited] replaces the selection, or nothing happens. */
    fun resolveWriting(
        accepted: Boolean,
        edited: String,
    ) {
        if (accepted && edited.isNotBlank()) {
            clearUndo()
            // A commit while the field still has a selection replaces it — the tool's
            // whole point is to swap the selected text, never to insert beside it.
            editor.commit(edited)
        }
        _state.update { it.copy(pendingWriting = null, pendingScan = null) }
    }

    /** Prepares the controller for a new field. [context] comes from the editor's flags. */
    fun bind(context: FieldContext) {
        fieldContext = context
        manualShift = false
        undoable = null
        pendingWord.setLength(0)
        previousWord = wordBeforeCursor()
        refreshShift()
        _state.value =
            KeyboardUiState(shiftOn = autoShift, hackerMode = developerMode, oneHanded = oneHandedSide, hapticsEnabled = hapticsEnabled)
        refreshSuggestions()
    }

    /** Leaves the field: pending suggestions are dropped and everything learned in the session is forgotten. */
    fun unbind() {
        suggestionsJob?.cancel()
        suggestionsJob = null
        suggestions.resetSession()
        undoable = null
        pendingWord.setLength(0)
        previousWord = null
        onVoiceToggle = null
        onLanguageSwitch = null
        clipSuggest = { emptyList() }
        onCommand = null
        onOneHandedChange = null
        onAiWriting = null
        onCameraOcr = null
        ctrlArmed = false
        altArmed = false
        _state.value = KeyboardUiState(hackerMode = developerMode, oneHanded = oneHandedSide, hapticsEnabled = hapticsEnabled)
    }

    /** The word before the cursor, the left half of the next pair the engine could learn. Not read in a private field. */
    private fun wordBeforeCursor(): String? =
        if (fieldContext.learningAllowed) {
            TextRules.previousWords(
                editor.textBeforeCursor().orEmpty(),
                1,
            ).firstOrNull()?.lowercase()
        } else {
            null
        }

    /** True while the field forbids learning (incognito or a password). */
    val learningAllowed: Boolean get() = fieldContext.learningAllowed

    /** True while the edited field is marked private; cloud features need the user's explicit opt-in there. */
    val fieldIncognito: Boolean get() = fieldContext.incognito

    /** The flags the controller bound with; the service reads them to rebuild a broken controller. */
    val currentFieldContext: FieldContext get() = fieldContext

    fun handle(action: KeyboardAction) {
        when (action) {
            is KeyboardAction.Type -> type(action.text)
            KeyboardAction.Backspace -> backspace()
            KeyboardAction.DeleteWord -> deleteWord()
            KeyboardAction.Shift -> {
                manualShift = !manualShift
                publishShift()
            }

            KeyboardAction.ToggleSymbols -> _state.update { it.copy(symbolsPage = !it.symbolsPage) }
            KeyboardAction.Enter -> enter()
            is KeyboardAction.MoveCursor -> moveCursor(action.steps)
            is KeyboardAction.SelectSuggestion -> selectSuggestion(action.index)
            KeyboardAction.UndoLastEdit -> undoLastEdit()
            is KeyboardAction.Glide -> glideTyping(action.points, action.keyCenters, action.addSpace)
            KeyboardAction.ToggleVoice -> onVoiceToggle?.invoke()
            KeyboardAction.SwitchLanguage -> onLanguageSwitch?.invoke()
            is KeyboardAction.OpenPanel -> _state.update { it.copy(openPanel = action.kind) }
            KeyboardAction.ClosePanel -> _state.update { it.copy(openPanel = null) }
            is KeyboardAction.InsertMedia -> insertMedia(action.item.title, action.item.fullUrl)
            is KeyboardAction.PasteClip -> pasteClip(action.text)
            is KeyboardAction.Function -> handleFunction(action.key)
            is KeyboardAction.SetOneHanded -> {
                onOneHandedChange?.invoke(action.side)
                _state.update { it.copy(oneHanded = action.side) }
            }

            KeyboardAction.TogglePalette -> _state.update { it.copy(paletteOpen = !it.paletteOpen) }
            is KeyboardAction.RunCommand -> {
                clearUndo()
                if (onCommand?.invoke(action.id, action.argument) == true) {
                    _state.update { it.copy(paletteOpen = false) }
                }
            }

            is KeyboardAction.ResolveTranslation -> resolveTranslation(action.accepted, action.edited)
            is KeyboardAction.RunAiWriting, is KeyboardAction.ResolveWriting, KeyboardAction.CameraOcr ->
                handleToolAction(action)
        }
    }

    /**
     * The strip's tool actions (AI writing, camera OCR): their own little state
     * machine (one overlay at a time), kept out of [handle]'s big `when` so its
     * complexity stays readable.
     */
    private fun handleToolAction(action: KeyboardAction) {
        when (action) {
            is KeyboardAction.RunAiWriting ->
                // One overlay at a time: a second tap waits until the first result lands.
                if (state.value.pendingWriting == null && state.value.pendingTranslation == null) {
                    onAiWriting?.invoke(action.action)
                }

            is KeyboardAction.ResolveWriting -> resolveWriting(action.accepted, action.edited)
            KeyboardAction.CameraOcr ->
                if (state.value.pendingWriting == null && state.value.pendingTranslation == null && state.value.pendingScan == null) {
                    onCameraOcr?.invoke()
                }

            else -> Unit
        }
    }

    /** Types text that arrived as a whole (voice typing). */
    fun commitWholeText(text: String) {
        val spoken = text.trim()
        if (spoken.isEmpty()) return
        clearUndo()
        // Dictation that lands right behind a word is separated from it, as if it had been typed.
        if (editor.textBeforeCursor(1).orEmpty().lastOrNull()?.isLetterOrDigit() == true) editor.commit(" ")
        editor.commit(spoken)
        val words = TextRules.previousWords(spoken, MAX_VOICE_WORDS_LEARNED)
        var previous = previousWord
        for (word in words) {
            learn(previous, word)
            previous = word.lowercase()
        }
        previousWord = previous
        pendingWord.setLength(0)
        refreshShift()
        refreshSuggestions()
    }

    /**
     * Lands a clipboard entry exactly as it was copied: no auto-spaced boundary, no
     * learning from it, and the panel closes so the user sees where it went.
     */
    private fun pasteClip(text: String) {
        if (text.isEmpty()) return
        clearUndo()
        editor.commit(text)
        pendingWord.setLength(0)
        refreshShift()
        refreshSuggestions()
        _state.update { it.copy(openPanel = null) }
    }

    /** Mirrors the voice session so the microphone key can show that it is live. */
    fun setVoiceListening(active: Boolean) {
        _state.update { it.copy(voiceListening = active) }
    }

    /** Lands the accepted translation (or just closes the overlay) and ends the flow. */
    private fun resolveTranslation(
        accepted: Boolean,
        edited: String,
    ) {
        if (accepted && edited.isNotBlank()) commitWholeText(edited)
        setPendingTranslation(null)
    }

    /** Hacker mode: sticky Ctrl/Alt arm themselves; the rest send hardware keycodes. */
    private fun handleFunction(key: FunctionKey) {
        if (key.sticky) {
            when (key) {
                FunctionKey.CTRL -> ctrlArmed = !ctrlArmed
                FunctionKey.ALT -> altArmed = !altArmed
                else -> Unit
            }
            publishModifiers()
            return
        }
        editor.sendKey(key.keyCode, metaState())
        disarmModifiers()
    }

    private fun metaState(): Int =
        (if (ctrlArmed) KeyEvent.META_CTRL_ON else 0) or (if (altArmed) KeyEvent.META_ALT_ON else 0)

    private fun disarmModifiers() {
        if (!ctrlArmed && !altArmed) return
        ctrlArmed = false
        altArmed = false
        publishModifiers()
    }

    private fun publishModifiers() {
        _state.update {
            if (it.ctrlArmed == ctrlArmed && it.altArmed == altArmed) it else it.copy(ctrlArmed = ctrlArmed, altArmed = altArmed)
        }
    }

    private fun type(text: String) {
        clearUndo()
        when {
            text == " " -> {
                val before = editor.textBeforeCursor(2).orEmpty()
                if (TextRules.endsWithSingleSpace(before)) {
                    // The second space in a row becomes a full stop, as on the reference keyboard.
                    editor.deleteBeforeCursor(1)
                    editor.commit(". ")
                } else {
                    editor.commit(" ")
                }
                endWord()
            }

            text.length == 1 && text[0].isLetter() -> {
                if (ctrlArmed || altArmed) {
                    // A sticky modifier is armed: the letter becomes a hardware key combo
                    // (terminals and editors that handle Ctrl+C etc.), not typed text.
                    KeycodeMap.forCharacter(text[0])?.let { editor.sendKey(it, metaState()) }
                    disarmModifiers()
                } else {
                    editor.commit(text)
                    pendingWord.append(text)
                    manualShift = false
                }
            }

            else -> {
                editor.commit(text)
                // Punctuation ends a word; emoji and other symbols simply sit between words.
                if (text.isNotEmpty() && !text[0].isLetterOrDigit()) endWord() else pendingWord.setLength(0)
            }
        }
        refreshShift()
        refreshSuggestions()
    }

    private fun backspace() {
        clearUndo()
        editor.deleteBeforeCursor(1)
        if (pendingWord.isNotEmpty()) pendingWord.setLength(pendingWord.length - 1)
        refreshShift()
        refreshSuggestions()
    }

    private fun deleteWord() {
        // Only the swipe-from-Delete gesture reaches this; the setting turns the
        // gesture off without touching the Backspace key's own long-press delete.
        if (!glideDeleteEnabled) return
        val before = editor.textBeforeCursor(UNDO_CAPTURE_CHARS).orEmpty()
        val deleted =
            if (editor.deleteWordBeforeCursor() && before.length < UNDO_CAPTURE_CHARS) {
                val after = editor.textBeforeCursor(UNDO_CAPTURE_CHARS).orEmpty()
                // The deletion sits right before the cursor, so the old prefix still
                // starts with the new one and the difference is exactly what went away.
                if (before.startsWith(after)) before.substring(after.length) else ""
            } else {
                ""
            }
        if (deleted.isEmpty()) {
            clearUndo()
        } else {
            undoable = UndoableEdit(original = deleted, replacement = "")
            publishUndo(true)
        }
        pendingWord.setLength(0)
        previousWord = wordBeforeCursor()
        refreshShift()
        refreshSuggestions()
    }

    private fun enter() {
        clearUndo()
        editor.performEditorAction()
        endWord()
        manualShift = false
        refreshShift()
        refreshSuggestions()
    }

    private fun moveCursor(steps: Int) {
        if (steps == 0) return
        // Every MoveCursor comes from gliding across the space bar, so the
        // setting turns that gesture off without touching arrow keys.
        if (!glideCursorEnabled) return
        clearUndo()
        editor.moveCursor(steps)
        // The cursor left the word being typed, so its letters are no longer known.
        pendingWord.setLength(0)
        manualShift = false
        refreshShift()
        refreshSuggestions()
    }

    private fun selectSuggestion(index: Int) {
        val suggestion = _state.value.suggestions.getOrNull(index) ?: return
        val before = editor.textBeforeCursor().orEmpty()
        val typed = TextRules.currentWordPrefix(before)
        if (typed.isNotBlank()) {
            // Replaces the word under the cursor; otherwise the suggestion is the next word.
            if (!editor.deleteBeforeCursor(typed.length)) return
        }
        val word = TextRules.matchCapitalization(suggestion, typed)
        editor.commit("$word ")
        if (typed.isNotBlank()) {
            // The strip can take this back: the tap replaced what the user had typed.
            undoable = UndoableEdit(original = typed, replacement = "$word ")
            publishUndo(true)
        } else {
            clearUndo()
        }
        learn(previousWord, word)
        previousWord = word.lowercase()
        pendingWord.setLength(0)
        manualShift = false
        analytics.track(AnalyticsEvent.SUGGESTION_ACCEPTED, mapOf(AnalyticsDimension.COUNT to 1L))
        refreshShift()
        refreshSuggestions()
    }

    private fun glideTyping(
        points: List<Pair<Float, Float>>,
        keyCenters: Map<Char, Pair<Float, Float>>,
        addSpace: Boolean,
    ) {
        val word =
            runCatching { glide.decode(points, keyCenters).firstOrNull() }
                .getOrDefault(null) ?: return
        val typed = TextRules.currentWordPrefix(editor.textBeforeCursor().orEmpty())
        if (typed.isNotBlank() && !editor.deleteBeforeCursor(typed.length)) return
        clearUndo()
        val matched = if (typed.isBlank()) word else TextRules.matchCapitalization(word, typed)
        editor.commit(if (addSpace) "$matched " else matched)
        learn(previousWord, matched)
        previousWord = matched.lowercase()
        pendingWord.setLength(0)
        manualShift = false
        analytics.track(AnalyticsEvent.GLIDE_COMPLETED, mapOf(AnalyticsDimension.COUNT to 1L))
        refreshShift()
        refreshSuggestions()
    }

    private fun insertMedia(
        character: String,
        url: String,
    ) {
        clearUndo()
        if (url.isEmpty()) {
            // An emoji insert from the panel feeds the most-used-first ordering.
            EmojiUsageTracker.record(character)
            editor.commit(character)
        } else {
            // Rich content (an inline GIF) needs a content provider owned by the keyboard;
            // until that exists the link is typed so nothing is silently dropped.
            editor.commit("$url ")
            endWord()
        }
        refreshShift()
        refreshSuggestions()
    }

    /** Forgets the word being typed once it is complete, and hands it to the engine for learning. */
    private fun endWord() {
        val word = pendingWord.toString()
        if (word.length >= MIN_LEARNED_WORD_LENGTH) learn(previousWord, word)
        if (word.isNotEmpty()) previousWord = word.lowercase()
        pendingWord.setLength(0)
    }

    private fun learn(
        previous: String?,
        word: String,
    ) {
        // Nothing typed into a private field is passed on, even to be refused.
        if (!fieldContext.learningAllowed) return
        suggestions.onWordCommitted(previous?.lowercase(), word.lowercase(), fieldContext)
    }

    private fun refreshShift() {
        val before = editor.textBeforeCursor(2).orEmpty()
        val last = before.lastOrNull()
        // A fresh field, or a full stop followed by a space, starts a new sentence.
        val afterSentenceEnd = last == ' ' && before.length >= 2 && TextRules.isSentenceTerminator(before[before.length - 2])
        autoShift = autoCapitalizeEnabled && (TextRules.shouldCapitalizeAfter(last) || afterSentenceEnd)
        publishShift()
    }

    private fun publishShift() {
        val on = manualShift || autoShift
        _state.update { if (it.shiftOn == on) it else it.copy(shiftOn = on) }
    }

    private fun refreshSuggestions() {
        suggestionsJob?.cancel()
        val learning = fieldContext.learningAllowed
        if (fieldContext.password) {
            // A password is never completed, corrected, predicted or reacted to.
            suggestionsJob = null
            publishTypingState(emptyList(), emptyList())
            return
        }
        suggestionsJob =
            scope.launch {
                // A fault in the suggestion engine must never take the keyboard down:
                // the worst outcome is an empty bar, which is exactly what this publishes.
                runCatching {
                    val before = editor.textBeforeCursor().orEmpty()
                    val typed = TextRules.currentWordPrefix(before)
                    // A private field gives the engine the word being typed and nothing that came before it,
                    // so it can complete that word but cannot predict a next word from the field's text.
                    val context =
                        if (learning && nextWordContext) TextRules.previousWords(before, CONTEXT_WORDS) else emptyList()
                    val shown =
                        if (!suggestionsEnabled || (!learning && typed.isBlank())) {
                            emptyList()
                        } else {
                            suggestions.suggestions(typed, context).map { candidate ->
                                when {
                                    typed.isBlank() || candidate.kind == SuggestionKind.NEXT_WORD -> candidate.text
                                    else -> TextRules.matchCapitalization(candidate.text, typed)
                                }
                            }
                        }
                    // Opt-in contact names join the strip after the best dictionary
                    // word, so a matching person is visible even when the engine
                    // already filled all three slots.
                    val withContacts =
                        if (typed.isNotBlank() && contactSuggest(typed).isNotEmpty()) {
                            (shown.take(1) + contactSuggest(typed)).distinct().take(3)
                        } else {
                            shown
                        }
                    // With nothing being typed the strip leads with the clipboard —
                    // the latest copy and any phone/address parsed out of it.
                    val strip =
                        if (typed.isBlank()) {
                            (clipSuggest() + withContacts).distinct().take(3)
                        } else {
                            withContacts
                        }
                    publishTypingState(strip, if (textToEmoji) EmojiSuggester.suggest(before) else emptyList())
                    if (strip.isNotEmpty()) {
                        analytics.track(AnalyticsEvent.SUGGESTION_SHOWN, mapOf(AnalyticsDimension.COUNT to strip.size.toLong()))
                    }
                }.onFailure {
                    publishTypingState(emptyList(), emptyList())
                }
            }
    }

    private fun publishTypingState(
        shown: List<String>,
        reactions: List<String>,
    ) {
        _state.update {
            if (it.suggestions == shown && it.reactions == reactions) it else it.copy(suggestions = shown, reactions = reactions)
        }
    }

    /** Reverses the edit the strip is offering to undo, but only while its text is still under the cursor. */
    private fun undoLastEdit() {
        val edit = undoable ?: return
        undoable = null
        if (edit.replacement.isNotEmpty()) {
            val stillThere = editor.textBeforeCursor(edit.replacement.length).orEmpty() == edit.replacement
            if (!stillThere || !editor.deleteBeforeCursor(edit.replacement.length)) {
                publishUndo(false)
                return
            }
        }
        if (edit.original.isNotEmpty()) {
            editor.commit(edit.original)
            // A restored fragment may be the word still in progress (deletion undo);
            // a suggestion undo restores exactly the prefix the user had typed.
            pendingWord.setLength(0)
            pendingWord.append(edit.original.takeLastWhile { it.isLetter() || it == '\'' || it == '-' })
        }
        publishUndo(false)
        refreshShift()
        refreshSuggestions()
    }

    /** Drops the undo offer; every edit except the undo itself starts with this. */
    private fun clearUndo() {
        undoable = null
        publishUndo(false)
    }

    /** Shows or hides the strip's undo chip, only touching the state when it changes. */
    private fun publishUndo(available: Boolean) {
        _state.update { if (it.undoAvailable == available) it else it.copy(undoAvailable = available) }
    }

    private companion object {
        /** Shorter fragments ("a", "I") are not worth learning. */
        const val MIN_LEARNED_WORD_LENGTH = 2

        /**
         * The text-before-cursor window an undo capture may span; a field longer than this
         * keeps no undo offer rather than storing a truncated prefix.
         */
        const val UNDO_CAPTURE_CHARS = 4096

        /** Words of context handed to the engine; the model is a bigram model. */
        const val CONTEXT_WORDS = 2
        const val MAX_VOICE_WORDS_LEARNED = 32
    }
}
