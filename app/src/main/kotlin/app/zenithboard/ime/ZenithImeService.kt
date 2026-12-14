package app.zenithboard.ime

import android.app.WallpaperManager
import android.content.Context
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import app.zenithboard.core.di.ApplicationScope
import app.zenithboard.engine.PredictiveEngine
import app.zenithboard.settings.SettingsRepository
import app.zenithboard.settings.UserSettings
import app.zenithboard.ui.icons.IconPacks
import app.zenithboard.ui.keyboard.KeyboardAction
import app.zenithboard.ui.keyboard.KeyboardUiState
import app.zenithboard.ui.keyboard.KeyboardView
import app.zenithboard.ui.media.MediaPanel
import app.zenithboard.ui.media.MediaRepository
import app.zenithboard.ui.theme.ThemeManager
import app.zenithboard.ui.theme.toColor
import app.zenithboard.voice.VoiceInputManager
import app.zenithboard.voice.VoiceOverlay
import app.zenithboard.voice.VoiceState
import app.zenithboard.voice.failureMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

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
class ZenithImeService : InputMethodService() {
    @Inject lateinit var controllerFactory: KeyboardControllerFactory

    @Inject lateinit var themeManager: ThemeManager

    @Inject lateinit var voice: VoiceInputManager

    @Inject lateinit var media: MediaRepository

    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var engine: PredictiveEngine

    @Inject @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    private var controller by mutableStateOf<KeyboardController?>(null)
    private var viewOwner: InputViewLifecycleOwner? = null

    override fun onCreate() {
        super.onCreate()
        // Load the dictionary before the first keystroke instead of during it.
        applicationScope.launch { engine.warmUp() }
    }

    override fun onCreateInputView(): View {
        // A fresh view means a fresh composition; the owner of a previous view must not outlive it.
        viewOwner?.destroy()
        val view = ComposeView(this)
        viewOwner = InputViewLifecycleOwner(view)
        view.setContent { KeyboardContent() }
        return view
    }

    override fun onStartInput(
        info: EditorInfo?,
        restarting: Boolean,
    ) {
        super.onStartInput(info, restarting)
        controller?.unbind()
        val privateField = info?.imeOptions?.and(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        val flags = info?.let { FieldFlags.from(it.inputType, privateField) } ?: FieldFlags(incognito = false, password = false)
        controller =
            controllerFactory.create(InputConnectionEditor(currentInputConnection, info), flags.toContext())
                .also { it.onVoiceToggle = { toggleVoice() } }
    }

    override fun onFinishInput() {
        controller?.unbind()
        controller = null
        voice.cancel()
        super.onFinishInput()
    }

    override fun onDestroy() {
        viewOwner?.destroy()
        viewOwner = null
        super.onDestroy()
    }

    /** The keyboard works inline; it never takes the whole screen in landscape. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (controller?.state?.value?.openPanel != null) {
                controller?.handle(KeyboardAction.ClosePanel)
                return true
            }
            if (voice.isActive) {
                voice.cancel()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun toggleVoice() {
        if (voice.isActive) voice.stop() else voice.start(controller?.fieldIncognito ?: false)
    }

    @Composable
    private fun KeyboardContent() {
        val current = controller
        val userSettings by settings.settings.collectAsState(initial = UserSettings())
        val accent by produceState<Long?>(initialValue = null) { value = WallpaperAccent.of(this@ZenithImeService) }
        val theme = themeManager.resolve(userSettings, accent)
        val keyboard = current?.state?.collectAsState()?.value ?: KeyboardUiState()
        val voiceState by voice.state.collectAsState()
        val level by voice.level.collectAsState()

        LaunchedEffect(voiceState, current) {
            current?.setVoiceListening(voiceState == VoiceState.Listening || voiceState == VoiceState.Processing)
        }

        Box(Modifier.fillMaxWidth()) {
            KeyboardView(
                theme = theme,
                state = keyboard,
                onAction = { action -> current?.handle(action) },
                mediaPanel = { kind ->
                    MediaPanel(
                        kind = kind,
                        repository = media,
                        fieldIncognito = current?.fieldIncognito ?: false,
                        colors = theme.colors,
                        iconPack = IconPacks.byId(theme.iconPackId),
                        onAction = { action -> current?.handle(action) },
                    )
                },
            )
            when (val outcome = voiceState) {
                VoiceState.Listening, VoiceState.Processing ->
                    VoiceOverlay(
                        state = outcome,
                        level = level,
                        onStop = { voice.stop() },
                        onDismiss = { voice.cancel() },
                        container = theme.colors.keyPressed.toColor(),
                        content = theme.colors.keyText.toColor(),
                        accent = theme.colors.accent.toColor(),
                    )

                is VoiceState.Finished ->
                    LaunchedEffect(outcome) {
                        current?.commitWholeText(outcome.text)
                        voice.acknowledge()
                    }

                is VoiceState.Failed -> {
                    Text(
                        text = failureMessage(outcome.failure),
                        color = theme.colors.panelText.toColor(),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier =
                            Modifier
                                .align(Alignment.BottomStart)
                                .background(theme.colors.panelBackground.toColor())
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
    }

    private companion object {
        const val FAILURE_DISPLAY_MILLIS = 2_500L
    }
}
