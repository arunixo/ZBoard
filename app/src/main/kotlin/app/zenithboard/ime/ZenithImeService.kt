package app.zenithboard.ime

import android.Manifest
import android.app.WallpaperManager
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.MediaStore
import android.text.InputType
import android.util.Size
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InlineSuggestionsRequest
import android.view.inputmethod.InlineSuggestionsResponse
import android.widget.LinearLayout
import android.widget.Toast
import android.widget.inline.InlinePresentationSpec
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.zenithboard.ZenithApplication
import app.zenithboard.clipboard.ClipboardHistory
import app.zenithboard.core.command.CommandRegistry
import app.zenithboard.core.command.HackerModeController
import app.zenithboard.core.di.ApplicationScope
import app.zenithboard.core.layout.LanguagePack
import app.zenithboard.core.privacy.PrivacyGuard
import app.zenithboard.core.privacy.PrivacyStateFlow
import app.zenithboard.core.translate.TranslationResult
import app.zenithboard.core.writing.AiWritingAction
import app.zenithboard.engine.FieldContext
import app.zenithboard.engine.PredictiveEngine
import app.zenithboard.settings.SettingsRepository
import app.zenithboard.settings.UserSettings
import app.zenithboard.settings.VoiceProcessingMode
import app.zenithboard.ui.icons.IconPacks
import app.zenithboard.ui.keyboard.BuiltinLayouts
import app.zenithboard.ui.keyboard.ClipboardPanel
import app.zenithboard.ui.keyboard.KeyboardAction
import app.zenithboard.ui.keyboard.KeyboardUiState
import app.zenithboard.ui.keyboard.KeyboardView
import app.zenithboard.ui.keyboard.MediaKind
import app.zenithboard.ui.media.MediaPanel
import app.zenithboard.ui.media.MediaRepository
import app.zenithboard.ui.theme.KeyboardColors
import app.zenithboard.ui.theme.ThemeManager
import app.zenithboard.ui.theme.toColor
import app.zenithboard.voice.ApiWritingEngine
import app.zenithboard.voice.VoiceInputManager
import app.zenithboard.voice.VoiceOverlay
import app.zenithboard.voice.VoiceState
import app.zenithboard.voice.VoiceTranslationCoordinator
import app.zenithboard.voice.VoiceTranslationPipeline
import app.zenithboard.voice.failureMessage
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.googlecode.tesseract.android.TessBaseAPI
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlin.coroutines.resume

/** The accent colour the system derived from the user's wallpaper, or null when it will not say. */
internal object WallpaperAccent {
    fun of(context: Context): Long? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return runCatching {
            WallpaperManager.getInstance(context)
                .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                ?.primaryColor?.toArgb()?.toLong()?.and(0xFFFFFFFFL)
        }.getOrNull()
    }
}

/**
 * A lifecycle for the Compose tree inside an input view.
 *
 * `InputMethodService` is not an `Activity` or a `Fragment`, so Compose finds no
 * lifecycle owner in its view tree. This supplies a minimal one so `collectAsState` and
 * friends work; the keyboard has no ViewModels and nothing to save, so those parts stay
 * empty.
 */
internal class InputViewLifecycleOwner(view: View) : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: LifecycleRegistry get() = registry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    init {
        // Attach and restore while the lifecycle is still INITIALIZED, as the registry requires.
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
        store.clear()
    }
}

/**
 * The input method itself: a Compose surface that shows the keyboard and forwards every
 * [KeyboardAction] to a session [KeyboardController].
 *
 * The service is intentionally thin. Decisions about text live in the controller (unit
 * tested on the JVM), decisions about speech in [VoiceInputManager], and the view only
 * emits actions. A new controller is created for every field that gains focus and
 * released with it, so nothing typed in one field carries over to the next.
 */
@AndroidEntryPoint
class ZenithImeService : ZenithCoreService() {
    @Inject lateinit var controllerFactory: KeyboardControllerFactory

    @Inject lateinit var themeManager: ThemeManager

    @Inject lateinit var voice: VoiceInputManager

    @Inject lateinit var pipeline: VoiceTranslationPipeline

    @Inject lateinit var media: MediaRepository

    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var engine: PredictiveEngine

    @Inject lateinit var detector: ContextDetector

    @Inject lateinit var coordinator: VoiceTranslationCoordinator

    @Inject lateinit var writing: ApiWritingEngine

    @Inject lateinit var packInstaller: PackInstaller

    @Inject lateinit var optimizer: PerformanceOptimizer

    @Inject lateinit var hackerMode: HackerModeController

    @Inject lateinit var privacyState: PrivacyStateFlow

    @Inject @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    private val commandRegistry = CommandRegistry()
    private var currentEditor: TextEditor? = null
    private var translateNextVoice = false
    private var controller by mutableStateOf<KeyboardController?>(null)

    /** Phone/number fields swap the letters for a dial pad. */
    private val numericMode = mutableStateOf(false)
    private val numericPhone = mutableStateOf(false)

    /** Contact names for the opt-in suggestions; null until first loaded. */
    private var contactNames: List<String>? = null

    private var viewOwner: InputViewLifecycleOwner? = null

    /**
     * The row above the keyboard that holds inline autofill chips (saved passwords).
     * The chips are opaque platform views: their contents never enter this process,
     * they exist only while the field is focused, and every path that leaves the field
     * wipes them.
     */
    private var inlineStrip: LinearLayout? = null

    /** Bumped whenever the strip is cleared or a newer response arrives; stale inflations drop out. */
    private var inlineRenderSeq = 0

    /** One background thread for inflating chip views; shut down with the service. */
    private var inlineInflateExecutor: ExecutorService? = null

    // --- Clipboard history (v2.5.0): session-only, in-memory, never written anywhere. ---
    private val clipboardHistory = ClipboardHistory()
    private val clipboardPanelEntries = mutableStateOf<List<String>>(emptyList())
    private var clipboardManager: ClipboardManager? = null
    private var clipListener: ClipboardManager.OnPrimaryClipChangedListener? = null

    // --- Camera OCR (v2.8.0): one photo at a time, recognized on device, deleted after. ---
    private var pendingOcrImage: File? = null
    private val ocrRecognizer: TextRecognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /** The latest settings snapshot, kept so voice routing never blocks on a collect. */
    private var latestSettings by mutableStateOf(UserSettings())

    /**
     * Puts the view-tree owners where *any* view in the IME window finds them.
     *
     * On some devices (seen on a Xiaomi, Android 11) the framework wraps the input
     * view in an internal panel — its view id shows up as `parentPanel` — and a view
     * attached there asks for the lifecycle owner starting from that panel, walking
     * only *upwards*. A tag that lives only on our ComposeView is below it and never
     * seen, and the attach dies with "ViewTreeLifecycleOwner not found". Tagging the
     * window decor (and the container) covers every subtree in the window.
     */
    private fun ensureViewTreeOwners() {
        val owner = viewOwner ?: return
        // InputMethodService.getWindow() is the IME's Dialog, so the decor is two hops away.
        val targets = listOfNotNull(window?.window?.decorView, inlineStrip)
        for (target in targets) {
            runCatching {
                target.setViewTreeLifecycleOwner(owner)
                target.setViewTreeViewModelStoreOwner(owner)
                target.setViewTreeSavedStateRegistryOwner(owner)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Dictionaries (bundled, packs, imported), the emoji index and the frame watch
        // all come up through the optimizer, before the first keystroke instead of
        // during it. A warm-up fault degrades speed, never the keyboard: it is logged
        // by the optimizer and must not take the service down with it.
        runCatching { optimizer.warmUpAll() }
        applicationScope.launch {
            settings.settings.collect { latestSettings = it }
        }
    }

    override fun onCreateInputView(): View {
        // A fresh view means a fresh composition; the owner of a previous view must not outlive it.
        viewOwner?.destroy()
        // The input view is the keyboard's one chance to come up: if anything in it
        // throws on this device, the host app must keep running with a visible notice
        // instead of dying with this process — and the trace lands in the crash report.
        return runCatching {
            optimizer.startFrameWatch()
            val view = ComposeView(this)
            viewOwner = InputViewLifecycleOwner(view)
            view.setContent { KeyboardContent() }
            // Inline autofill chips ride above the keyboard as platform views; everything
            // else the keyboard draws stays in the Compose tree below them.
            val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val strip =
                LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    visibility = View.GONE
                    val pad = (8 * resources.displayMetrics.density).toInt()
                    val padY = (4 * resources.displayMetrics.density).toInt()
                    setPadding(pad, padY, pad, padY)
                }
            inlineStrip = strip
            container.addView(strip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            container.addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            ensureViewTreeOwners()
            container
        }.getOrElse { failure ->
            PrivacyGuard.logThrowable(TAG, "input view creation failed", failure)
            ZenithApplication.recordCrash("input-view-creation", failure)
            val fallback =
                ComposeView(this).apply {
                    viewOwner = InputViewLifecycleOwner(this)
                    setContent {
                        Text(
                            text = "ZBoard could not open the keyboard on this device. " +
                                "Open the app to copy the crash report.",
                            color = androidx.compose.ui.graphics.Color(0xFFB00020),
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        )
                    }
                }
            ensureViewTreeOwners()
            fallback
        }
    }

    /**
     * Saved-password chips (Android 11+ inline autofill): when the focused field is one
     * the system password manager can fill, the platform asks how the chips should look.
     * The keyboard only ever receives opaque views to display — never the suggestion
     * contents — so a saved credential cannot leak through this path, and nothing is
     * stored: the chips live exactly as long as the field does.
     */
    override fun onCreateInlineSuggestionsRequest(uiExtras: Bundle): InlineSuggestionsRequest? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val density = resources.displayMetrics.density
        fun px(dp: Int): Int = (dp * density).toInt()
        val chip =
            InlinePresentationSpec
                .Builder(Size(px(80), px(32)), Size(px(400), px(48)))
                .build()
        return InlineSuggestionsRequest
            .Builder(listOf(chip))
            .setMaxSuggestionCount(3)
            .setExtras(uiExtras)
            .build()
    }

    /** Hands the inflated chip views to the strip; runs for every autofill response. */
    override fun onInlineSuggestionsResponse(response: InlineSuggestionsResponse): Boolean {
        val strip = inlineStrip ?: return false
        val suggestions = response.inlineSuggestions
        if (suggestions.isEmpty()) {
            clearInlineSuggestions()
            return true
        }
        val seq = ++inlineRenderSeq
        val executor =
            inlineInflateExecutor ?: Executors.newSingleThreadExecutor().also { inlineInflateExecutor = it }
        val remaining = AtomicInteger(suggestions.size)
        val inflated = arrayOfNulls<View>(suggestions.size)
        for ((index, suggestion) in suggestions.withIndex()) {
            val size = Size(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            suggestion.inflate(this, size, executor) { view ->
                inflated[index] = view
                if (remaining.decrementAndGet() == 0) {
                    mainExecutor.execute {
                        // The field may have moved on while the chips inflated: only the
                        // newest response for the still-focused field gets to render.
                        if (seq != inlineRenderSeq || inlineStrip !== strip) return@execute
                        strip.removeAllViews()
                        var shown = 0
                        for (chipView in inflated) {
                            if (chipView != null) {
                                strip.addView(chipView)
                                shown++
                            }
                        }
                        strip.visibility = if (shown > 0) View.VISIBLE else View.GONE
                    }
                }
            }
        }
        return true
    }

    /** Drops every chip at once — used whenever the field, the input or the service ends. */
    private fun clearInlineSuggestions() {
        inlineRenderSeq++
        inlineStrip?.let { strip ->
            strip.removeAllViews()
            strip.visibility = View.GONE
        }
    }

    /**
     * Watches the clipboard while a field is focused so the panel can offer recent
     * copies. The listener only lives between input start and finish, and recording
     * stops the moment the field turns private — an incognito or password field
     * contributes nothing to the history.
     */
    private fun registerClipboardListener() {
        if (clipListener != null) return
        val manager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboardManager = manager
        val listener = ClipboardManager.OnPrimaryClipChangedListener { onPrimaryClipChanged() }
        clipListener = listener
        manager.addPrimaryClipChangedListener(listener)
    }

    private fun unregisterClipboardListener() {
        val listener = clipListener ?: return
        clipboardManager?.removePrimaryClipChangedListener(listener)
        clipListener = null
        clipboardManager = null
    }

    /** True while the focused field forbids us from keeping anything around. */
    private fun clipboardPrivate(): Boolean {
        val field = controller?.currentFieldContext ?: return false
        return field.incognito || field.password
    }

    private fun onPrimaryClipChanged() {
        if (clipboardPrivate()) return
        val text = currentClipboardText() ?: return
        clipboardHistory.record(text)
        refreshClipboardPanel()
    }

    /** The clipboard's current plain text, capped like a stored entry; null when there is none. */
    private fun currentClipboardText(): String? {
        val clip = clipboardManager?.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).text?.toString()?.take(ClipboardHistory.MAX_ENTRY_CHARS)
    }

    /**
     * Rebuilds the panel's list: the live clipboard first (so a copy made before
     * this keyboard saw it still shows up), then this session's history. A private
     * field shows nothing at all.
     */
    private fun refreshClipboardPanel() {
        if (clipboardPrivate()) {
            clipboardPanelEntries.value = emptyList()
            return
        }
        val live = currentClipboardText()?.takeIf { it.isNotBlank() }
        clipboardPanelEntries.value =
            buildList {
                if (live != null) add(live)
                for (entry in clipboardHistory.snapshot()) if (entry != live) add(entry)
            }
    }

    private fun clearClipboardHistory() {
        clipboardHistory.clear()
        refreshClipboardPanel()
    }

    override fun onStartInput(
        info: EditorInfo?,
        restarting: Boolean,
    ) {
        super.onStartInput(info, restarting)
        clearInlineSuggestions()
        controller?.unbind()
        currentEditor = null
        // The editor's hints and the owning app's privacy profile merge here, once,
        // before anything can be typed into the field. The connection can be null for
        // some input starts; the editor tolerates it and every edit is simply refused.
        val field = detector.detect(info)
        val editor = InputConnectionEditor(currentInputConnection, info)
        currentEditor = editor
        controller =
            runCatching {
                controllerFactory.create(editor, field.context).also { created ->
                    created.onVoiceToggle = { toggleVoice() }
                    created.onCommand = { id, argument -> runCommand(id, argument) }
                    created.onOneHandedChange = { side -> applicationScope.launch { settings.setOneHanded(side) } }
                    created.onAiWriting = { action -> runAiWriting(action) }
                    created.onCameraOcr = { runCameraOcr() }
                    created.contactSuggest = { typed -> contactMatches(typed) }
                    created.onLanguageSwitch = { switchLanguagePack() }
                    created.clipSuggest = { stripClipboard() }
                }
            }.getOrElse {
                PrivacyGuard.logThrowable(TAG, "controller creation failed; rebuilding", it)
                ZenithApplication.recordCrash("controller-creation", it)
                // The rebuild gets the same guard: a device where creation fails twice
                // gets a null controller (plain service, no typing) instead of a crash.
                runCatching {
                    controllerFactory.create(editor, field.context).also { created ->
                        created.onVoiceToggle = { toggleVoice() }
                        created.onCommand = { id, argument -> runCommand(id, argument) }
                        created.onAiWriting = { action -> runAiWriting(action) }
                        created.onCameraOcr = { runCameraOcr() }
                        created.contactSuggest = { typed -> contactMatches(typed) }
                        created.onLanguageSwitch = { switchLanguagePack() }
                        created.clipSuggest = { stripClipboard() }
                    }
                }.getOrElse { second ->
                    PrivacyGuard.logThrowable(TAG, "controller rebuild failed", second)
                    ZenithApplication.recordCrash("controller-rebuild", second)
                    null
                }
            }
        registerClipboardListener()
    }

    /** Every keyboard show is a chance to land a photo taken since the last one. */
    override fun onStartInputView(
        info: EditorInfo?,
        restarting: Boolean,
    ) {
        super.onStartInputView(info, restarting)
        // The window may have been rebuilt since the input view was created; put the
        // owners back on the current decor right before the keyboard is shown.
        ensureViewTreeOwners()
        processPendingOcr()
        // Phone and number fields get the dial pad instead of the letters.
        val fieldClass = (info?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
        numericPhone.value = fieldClass == InputType.TYPE_CLASS_PHONE
        numericMode.value = fieldClass == InputType.TYPE_CLASS_PHONE || fieldClass == InputType.TYPE_CLASS_NUMBER
        // Contact suggestions are opt-in; the names are read once, on device, and
        // only while the setting is on (the query itself re-checks the permission).
        if (latestSettings.contactSuggestions && contactNames == null) {
            applicationScope.launch { contactNames = loadContactNames() }
        }
    }

    /** True while the system is in night mode ("System auto" theme follows it). */
    private fun isSystemDark(): Boolean =
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    /**
     * Mirrors the correction switches onto the bound controller, so Preferences
     * changes take effect on the next keystroke without rebinding the field.
     */
    @Composable
    private fun SyncCorrectionSettings(current: KeyboardController?, userSettings: UserSettings) {
        LaunchedEffect(
            current,
            userSettings.autoCapitalize,
            userSettings.suggestionsEnabled,
            userSettings.nextWordSuggestions,
            userSettings.textToEmoji,
            userSettings.glideDelete,
            userSettings.glideCursor,
        ) {
            current?.let { bound ->
                bound.autoCapitalizeEnabled = userSettings.autoCapitalize
                bound.suggestionsEnabled = userSettings.suggestionsEnabled
                bound.nextWordContext = userSettings.nextWordSuggestions
                bound.textToEmoji = userSettings.textToEmoji
                bound.glideDeleteEnabled = userSettings.glideDelete
                bound.glideCursorEnabled = userSettings.glideCursor
            }
        }
    }

    /**
     * Clipboard chips for the empty field: the latest copied text (trimmed to one
     * line) plus any phone number or e-mail address parsed out of it — Gboard's
     * "Show recently copied text… and other items pulled from recently copied text".
     */
    private fun stripClipboard(): List<String> {
        if (!latestSettings.clipboardSuggestions) return emptyList()
        val text = clipboardHistory.snapshot().firstOrNull()?.trim().orEmpty()
        if (text.isEmpty()) return emptyList()
        val chips = mutableListOf(text.replace('\n', ' ').take(40))
        Regex("""\+?\d[\d\s()-]{7,}\d""").find(text)?.value?.trim()?.let { chips.add(it) }
        Regex("""[\w.+-]+@[\w-]+\.[\w.]+""").find(text)?.let { chips.add(it.value) }
        return chips.distinct().take(2)
    }

    /**
     * The globe key: steps to the next installed pack (bundled English first), so a
     * Bengali user is one tap back from English — Gboard's language-switch behaviour.
     */
    private fun switchLanguagePack() {
        applicationScope.launch {
            runCatching {
                val ids = packInstaller.installedPackIds()
                if (ids.size < 2) return@runCatching
                val current = settings.current().activeLanguagePackId
                val next = ids[(ids.indexOf(current).coerceAtLeast(0) + 1) % ids.size]
                settings.setActiveLanguagePack(next)
            }.onFailure {
                PrivacyGuard.logThrowable(TAG, "language switch failed", it)
            }
        }
    }

    /** Opt-in contact suggestions: names starting with the word being typed. */
    private fun contactMatches(typed: String): List<String> {
        if (!latestSettings.contactSuggestions || typed.isBlank()) return emptyList()
        val names = contactNames ?: return emptyList()
        return names
            .asSequence()
            .filter { it.startsWith(typed, ignoreCase = true) }
            .take(2)
            .toList()
    }

    private fun loadContactNames(): List<String> {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        return runCatching {
            val names = mutableListOf<String>()
            contentResolver
                .query(
                    ContactsContract.Contacts.CONTENT_URI,
                    arrayOf(ContactsContract.Contacts.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        cursor.getString(0)?.takeIf { it.isNotBlank() }?.let(names::add)
                    }
                }
            names.distinct().sorted()
        }.getOrDefault(emptyList())
    }

    /** Selection changes drive the strip: with text selected the writing tools appear. */
    override fun onUpdateSelection(
        selStart: Int,
        selEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
        composingStart: Int,
        composingEnd: Int,
    ) {
        super.onUpdateSelection(selStart, selEnd, candidatesStart, candidatesEnd, composingStart, composingEnd)
        controller?.onSelectionChanged(selStart != selEnd)
    }

    override fun onFinishInput() {
        clearInlineSuggestions()
        unregisterClipboardListener()
        controller?.unbind()
        controller = null
        currentEditor = null
        privacyState.clear()
        pipeline.pauseForHost()
        super.onFinishInput()
    }

    override fun onDestroy() {
        clearInlineSuggestions()
        unregisterClipboardListener()
        clipboardHistory.clear()
        clipboardPanelEntries.value = emptyList()
        pendingOcrImage?.delete()
        pendingOcrImage = null
        inlineInflateExecutor?.shutdown()
        inlineInflateExecutor = null
        optimizer.stopFrameWatch()
        pipeline.release()
        controller?.unbind()
        controller = null
        currentEditor = null
        viewOwner?.destroy()
        viewOwner = null
        super.onDestroy()
    }

    /**
     * One guarded entry point for everything the view can do. An IME runs inside the
     * app being typed into: an exception that escapes here crashes that app. Any fault
     * in an advanced surface therefore puts the controller into Safe Mode — plain
     * QWERTY, no panels — and the user keeps typing.
     */
    internal fun dispatchAction(controller: KeyboardController?, action: KeyboardAction) {
        if (controller == null) return
        guarded(TAG_ACTION) { controller.handle(action) }
    }

    /** The base class's escalation point: an advanced surface threw; fall back to QWERTY. */
    override fun onFeatureFault(
        tag: String,
        failure: Throwable,
    ) {
        PrivacyGuard.logThrowable(TAG, "$tag failed; entering safe mode", failure)
        enterSafeMode(controller)
    }

    private fun enterSafeMode(faulted: KeyboardController?) {
        // First chance: drop the advanced surfaces in place.
        val recovered =
            runCatching {
                faulted?.enterSafeMode()
                faulted != null
            }.getOrDefault(false)
        if (recovered) return
        // Second chance: the controller itself is broken; rebuild it for the same field.
        runCatching {
            val context = faulted?.currentFieldContext ?: FieldContext(incognito = false, password = false)
            faulted?.unbind()
            controller =
                controllerFactory.create(currentEditor ?: InputConnectionEditor(null, null), context).also { created ->
                    created.onVoiceToggle = { toggleVoice() }
                    created.onCommand = { id, argument -> runCommand(id, argument) }
                    created.onAiWriting = { action -> runAiWriting(action) }
                    created.onCameraOcr = { runCameraOcr() }
                }
        }
    }

    /** The keyboard works inline; it never takes the whole screen in landscape. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (controller?.state?.value?.openPanel != null) {
                dispatchAction(controller, KeyboardAction.ClosePanel)
                return true
            }
            if (pipeline.isActive) {
                pipeline.cancel()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun toggleVoice() {
        if (pipeline.isActive) {
            pipeline.stop()
        } else {
            val current = latestSettings
            pipeline.start(
                fieldIncognito = controller?.fieldIncognito ?: false,
                localOnlyMode = current.localOnly || current.voiceMode == VoiceProcessingMode.ON_DEVICE,
                cloudInIncognito = current.cloudInIncognito,
                hasCloudKey = current.voiceApiKey != null,
            )
        }
    }

    /** Runs a palette command against the live field; false keeps the palette open. */
    private fun runCommand(
        id: String,
        argument: String,
    ): Boolean =
        runCatching {
            // The palette grammar is the Hacker Mode controller's: one parse, one gate.
            val parsed = hackerMode.parse("/$id" + if (argument.isEmpty()) "" else " $argument")
            val command = parsed?.let { commandRegistry.command(it.id) } ?: return@runCatching false
            if (!hackerMode.mode.value.hacker && command.id in HACKER_ONLY_COMMANDS) return@runCatching false
            val editor = currentEditor ?: return@runCatching false
            val executor =
                CommandExecutor(
                    editor,
                    this,
                    object : CommandExecutor.Hooks {
                        override fun openTranslation() {
                            // Dictation follows, and its transcript goes through translation.
                            translateNextVoice = true
                            toggleVoice()
                        }

                        override fun toggleVoice() {
                            this@ZenithImeService.toggleVoice()
                        }
                    },
                )
            executor.run(command, argument)
        }.getOrElse { failure ->
            PrivacyGuard.logThrowable(TAG, "command '$id' failed", failure)
            false
        }

    /**
     * Runs an AI writing tool over the current selection with the user's own key.
     * Only the selected text leaves the device, only after the network policy has
     * allowed it, and the result waits in the overlay for the user's decision —
     * nothing is committed, stored or learned without their tap.
     */
    private fun runAiWriting(action: AiWritingAction) {
        val target = controller ?: return
        val fieldIncognito = target.fieldIncognito
        val text = currentEditor?.selectedText()?.trim().orEmpty()
        if (text.isEmpty()) return
        applicationScope.launch {
            val outcome =
                runCatching { writing.rewrite(text, action, fieldIncognito) }
                    .getOrElse { failure ->
                        PrivacyGuard.logThrowable(TAG, "ai writing failed", failure)
                        ApiWritingEngine.Outcome.Failed
                    }
            when (outcome) {
                is ApiWritingEngine.Outcome.Done ->
                    target.setPendingWriting(TranslationResult(text, outcome.text, "", "", usedLocal = false))

                ApiWritingEngine.Outcome.NoKey ->
                    imeToast("Add an OpenAI key in ZBoard settings to use AI writing tools.")

                ApiWritingEngine.Outcome.Blocked ->
                    imeToast("AI writing is off in Local-Only mode or this incognito field.")

                ApiWritingEngine.Outcome.Failed ->
                    imeToast("AI writing could not reach the service.")
            }
        }
    }

    /** A message the user sees instead of a silent no-op; toasts must be raised on the main thread. */
    private fun imeToast(message: String) {
        mainExecutor.execute { Toast.makeText(this@ZenithImeService, message, Toast.LENGTH_SHORT).show() }
    }

    /**
     * Photograph something: the system camera writes the full-resolution shot into
     * our cache through a FileProvider URI (no camera permission needed — the
     * camera app does the capturing), and the text is offered for insertion when
     * the keyboard comes back up. The photo is recognized on device and deleted
     * right after; nothing about it is stored or sent.
     */
    private fun runCameraOcr() {
        val directory = File(cacheDir, "ocr").apply {
            deleteRecursively()
            mkdirs()
        }
        val image = File(directory, "capture.jpg")
        val uri = FileProvider.getUriForFile(this, "$packageName.ocrprovider", image)
        val capture =
            Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                .putExtra(MediaStore.EXTRA_OUTPUT, uri)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        runCatching { startActivity(capture) }
            .onSuccess { pendingOcrImage = image }
            .onFailure {
                pendingOcrImage = null
                imeToast("No camera app is available to take the photo.")
            }
    }

    /** Turns a finished capture into the overlay; runs every time the keyboard comes up. */
    private fun processPendingOcr() {
        val image = pendingOcrImage ?: return
        pendingOcrImage = null
        if (!image.exists()) return // the camera never wrote it — the user backed out
        val target = controller ?: return
        applicationScope.launch {
            val text =
                runCatching { recognizeText(image) }.getOrElse { failure ->
                    PrivacyGuard.logThrowable(TAG, "ocr failed", failure)
                    ""
                }
            image.delete()
            if (text.isBlank()) {
                imeToast("No text was found in the photo.")
                return@launch
            }
            target.setPendingScan(TranslationResult("", text, "", "", usedLocal = false))
        }
    }

    /**
     * Recognizes the photo's text on device. ML Kit only ships a Latin model, so a
     * Bengali pack switches the engine to Tesseract with the bundled `ben` data —
     * every path stays on device, and a Tesseract failure falls back to ML Kit so
     * the capture is never wasted.
     */
    private suspend fun recognizeText(image: File): String {
        val tesseract = if (bengaliPackActive()) recognizeWithTesseract(image) else ""
        if (tesseract.isNotBlank()) return cleanLines(tesseract)
        val input = InputImage.fromFilePath(this, Uri.fromFile(image))
        return cleanLines(awaitRecognize(ocrRecognizer, input))
    }

    private fun cleanLines(raw: String): String =
        raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")

    /** True while the active language pack is Bengali — the trigger for the Bengali engine. */
    private suspend fun bengaliPackActive(): Boolean =
        withContext(Dispatchers.IO) {
            runCatching { packInstaller.activePack()?.id == PACK_BENGALI }.getOrDefault(false)
        }

    /**
     * Copies the bundled `ben.traineddata` into internal storage once, then runs
     * Tesseract over the capture. Returns an empty string on any failure so the
     * caller falls back to the Latin recognizer.
     */
    private fun recognizeWithTesseract(image: File): String {
        val dataParent = File(filesDir, "tessdata-root").apply { mkdirs() }
        val model = File(File(dataParent, "tessdata"), "$PACK_BENGALI.traineddata").apply { parentFile?.mkdirs() }
        if (model.length() == 0L) {
            val copied =
                runCatching {
                    assets.open("tessdata/$PACK_BENGALI.traineddata").use { input ->
                        model.outputStream().use { output -> input.copyTo(output) }
                    }
                }.isSuccess
            if (!copied || model.length() == 0L) return ""
        }
        val bitmap = BitmapFactory.decodeFile(image.absolutePath) ?: return ""
        val api = TessBaseAPI()
        return try {
            if (!api.init(dataParent.absolutePath, PACK_BENGALI)) return ""
            api.setImage(bitmap)
            api.getUTF8Text().orEmpty()
        } catch (failure: Throwable) {
            PrivacyGuard.logThrowable(TAG, "tesseract failed", failure)
            ""
        } finally {
            // 4.8.0 exposes clear() as the release call — there is no end().
            runCatching { api.clear() }
        }
    }

    private suspend fun awaitRecognize(
        recognizer: TextRecognizer,
        image: InputImage,
    ): String =
        suspendCancellableCoroutine { continuation ->
            recognizer
                .process(image)
                .addOnSuccessListener { result -> continuation.resume(result.text.orEmpty()) }
                .addOnFailureListener { continuation.resume("") }
        }

    @Composable
    private fun KeyboardContent() {
        val current = controller
        val userSettings by settings.settings.collectAsState(initial = UserSettings())
        val accent by produceState<Long?>(initialValue = null) { value = WallpaperAccent.of(this@ZenithImeService) }
        val theme = themeManager.resolve(userSettings, accent, isSystemDark())
        val keyboard = current?.state?.collectAsState()?.value ?: KeyboardUiState()
        val voiceState by pipeline.state.collectAsState()
        val level by pipeline.level.collectAsState()
        val animationsOn by optimizer.animationsEnabled.collectAsState()
        // The globe key only appears when there is somewhere to go.
        val multiPack by produceState(false) {
            value = runCatching { packInstaller.installedPackIds().size > 1 }.getOrDefault(false)
        }
        val pack by produceState<LanguagePack?>(initialValue = null, userSettings.activeLanguagePackId) {
            // A pack that will not parse must fall back to the built-in layout, never
            // take the whole keyboard down on the first frame.
            value = runCatching { packInstaller.activePack() }.getOrNull()
        }

        SyncCorrectionSettings(current, userSettings)
        LaunchedEffect(current, userSettings.developerMode, userSettings.oneHanded, userSettings.hapticsEnabled) {
            // The mode state machine owns the switches; the controller only draws them.
            hackerMode.restore(userSettings.developerMode, userSettings.oneHanded)
            val mode = hackerMode.mode.value
            current?.setUiConfiguration(mode.hacker, mode.oneHanded, userSettings.hapticsEnabled)
        }

        // A finished translation becomes the overlay the user sees. Without this leg
        // the coordinator's result waits where nothing ever looks, and the next state
        // emission wipes it — the overlay would never appear.
        LaunchedEffect(current) {
            coordinator.pending.collect { result -> current?.setPendingTranslation(result) }
        }

        // The overlay's lifecycle lives here: when the controller drops the pending
        // translation (committed or dismissed), the coordinator is told to forget it too.
        LaunchedEffect(current) {
            current?.state?.collect { if (it.pendingTranslation == null) coordinator.resolve() }
        }

        LaunchedEffect(voiceState, current) {
            current?.setVoiceListening(voiceState == VoiceState.Listening || voiceState == VoiceState.Processing)
        }

        // The clipboard panel rebuilds the moment it opens: the live clip joins the
        // session history, and a private field resolves to an empty list.
        LaunchedEffect(keyboard.openPanel) {
            if (keyboard.openPanel == MediaKind.CLIPBOARD) refreshClipboardPanel()
        }

        Box(Modifier.fillMaxWidth()) {
            KeyboardView(
                theme = theme,
                state = keyboard,
                onAction = { action -> dispatchAction(current, action) },
                mediaPanel = { kind ->
                    if (kind == MediaKind.CLIPBOARD) {
                        ClipboardPanel(
                            entries = clipboardPanelEntries.value,
                            colors = theme.colors,
                            iconPack = IconPacks.byId(theme.iconPackId),
                            onAction = { action -> dispatchAction(current, action) },
                            onClear = { clearClipboardHistory() },
                        )
                    } else {
                        MediaPanel(
                            kind = kind,
                            repository = media,
                            fieldIncognito = current?.fieldIncognito ?: false,
                            colors = theme.colors,
                            iconPack = IconPacks.byId(theme.iconPackId),
                            onAction = { action -> dispatchAction(current, action) },
                            emojiCellDp = 44f * userSettings.emojiSize,
                        )
                    }
                },
                pack = pack ?: BuiltinLayouts.english,
                animationsEnabled = animationsOn,
                numberRow = userSettings.numberRow,
                glideEnabled = userSettings.glideEnabled,
                keyHeightScale = userSettings.keyHeightScale,
                textScale = userSettings.textScale,
                splitEnabled = userSettings.splitEnabled,
                splitFraction = userSettings.splitFraction,
                keyGapScale = userSettings.keyGapScale,
                onSplitFractionChange = { fraction ->
                    applicationScope.launch { settings.setSplitFraction(fraction) }
                },
                numericMode = numericMode.value,
                numericPhone = numericPhone.value,
                languageSwitchKey = multiPack && userSettings.languageSwitchKey,
                emojiFastRow = userSettings.emojiFastRow,
                emojiInSymbols = userSettings.emojiInSymbols,
                glideTrail = userSettings.glideTrail,
            )
            VoiceLayer(
                outcome = voiceState,
                level = level,
                current = current,
                translationEnabled = userSettings.translationEnabled,
                targetLanguage = userSettings.translationTargetLanguage,
                colors = theme.colors,
            )
        }
    }

    /**
     * The voice layer drawn over the keys: the recording overlay while a session is
     * live, the translation overlay while a result waits for the user, and the brief
     * failure line when dictation refused. Everything fault-prone here is guarded — a
     * translation fault still commits the raw transcript.
     */
    @Composable
    private fun BoxScope.VoiceLayer(
        outcome: VoiceState,
        level: Float,
        current: KeyboardController?,
        translationEnabled: Boolean,
        targetLanguage: String,
        colors: KeyboardColors,
    ) {
        when (outcome) {
            VoiceState.Listening, VoiceState.Processing ->
                VoiceOverlay(
                    state = outcome,
                    level = level,
                    onStop = { voice.stop() },
                    onDismiss = { voice.cancel() },
                    container = colors.keyPressed.toColor(),
                    content = colors.keyText.toColor(),
                    accent = colors.accent.toColor(),
                )

            is VoiceState.Finished ->
                LaunchedEffect(outcome, translationEnabled) {
                    if (!translationEnabled && !translateNextVoice) {
                        current?.commitWholeText(outcome.text)
                    } else {
                        // Null means the overlay now holds the result until the user resolves it.
                        val direct =
                            runCatching {
                                coordinator.process(
                                    outcome.text,
                                    targetLanguage,
                                    translationEnabled = true,
                                    fieldIncognito = current?.fieldIncognito ?: false,
                                )
                            }.getOrElse { failure ->
                                // Translation is an add-on: on any fault the user still
                                // gets the raw transcript committed.
                                PrivacyGuard.logThrowable(TAG, "translation failed", failure)
                                outcome.text
                            }
                        if (direct != null) current?.commitWholeText(direct)
                    }
                    translateNextVoice = false
                    voice.acknowledge()
                }

            is VoiceState.Failed -> {
                Text(
                    text = failureMessage(outcome.failure),
                    color = colors.panelText.toColor(),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .background(colors.panelBackground.toColor())
                            .padding(8.dp),
                )
                LaunchedEffect(outcome) {
                    delay(FAILURE_DISPLAY_MILLIS)
                    voice.acknowledge()
                }
            }

            VoiceState.Idle -> Unit
        }
    }

    private companion object {
        const val FAILURE_DISPLAY_MILLIS = 2_500L
        const val TAG = "ZenithIme"
        const val TAG_ACTION = "keyboard-action"

        /** Pack id that routes camera OCR through the bundled Tesseract model. */
        const val PACK_BENGALI = "bn"

        /** Palette commands that only mean something with the function row present. */
        val HACKER_ONLY_COMMANDS = setOf("screenshot", "open")
    }
}
