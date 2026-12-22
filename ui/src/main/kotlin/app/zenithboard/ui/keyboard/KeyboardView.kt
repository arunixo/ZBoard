package app.zenithboard.ui.keyboard

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenithboard.core.gesture.GestureConfig
import app.zenithboard.core.gesture.GestureEvent
import app.zenithboard.core.gesture.GestureZone
import app.zenithboard.core.gesture.PointerSample
import app.zenithboard.core.gesture.SwipeGestureDetector
import app.zenithboard.core.layout.BuiltLayout
import app.zenithboard.core.layout.KeyCell
import app.zenithboard.core.layout.KeyDefinition
import app.zenithboard.core.layout.LanguagePack
import app.zenithboard.core.layout.LayoutGeometry
import app.zenithboard.core.layout.OneHandedSide
import app.zenithboard.core.layout.RowDefinition
import app.zenithboard.core.writing.AiWritingAction
import app.zenithboard.ui.icons.IconPack
import app.zenithboard.ui.icons.IconPacks
import app.zenithboard.ui.icons.KeyIcon
import app.zenithboard.ui.icons.KeyboardIcon
import app.zenithboard.ui.media.EmojiUsageTracker
import app.zenithboard.ui.theme.KeyboardColors
import app.zenithboard.ui.theme.ResolvedTheme
import app.zenithboard.ui.theme.toColor
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.hypot
import kotlin.math.roundToInt

// Gboard's measured geometry (18.8.4, h720dp bucket):48dp keys,54dp on tall
// phones — our old72dp keys made the board half again as tall as Gboard's.
private val StripHeight = 48.dp
private val KeyHeight = 54.dp
private val KeyGap = 5.dp
private val RowGap = 5.dp
private val SidePadding = 4.dp
private val KeyCornerRadius = 8.dp

/** The rows for the current mode: dial pad, hacker page, or the pack with optionals. */
private fun buildRows(
    state: KeyboardUiState,
    pack: LanguagePack,
    numberRow: Boolean,
    numericMode: Boolean,
    numericPhone: Boolean,
    languageSwitchKey: Boolean,
    emojiFastRow: Boolean,
    emojiInSymbols: Boolean,
): List<RowDefinition> =
    when {
        numericMode -> dialpadRows(numericPhone)
        state.hackerMode -> HackerLayoutProvider.rowsForPage(state.symbolsPage)
        else -> {
            val base =
                withDigitRow(
                    rowsForPage(pack, state.symbolsPage, languageSwitchKey),
                    pack,
                    numberRow && !state.symbolsPage,
                )
            val wantsEmojiRow = (state.symbolsPage && emojiInSymbols) || (!state.symbolsPage && emojiFastRow)
            val emojiRow =
                if (wantsEmojiRow) {
                    EmojiUsageTracker
                        .recent()
                        .take(8)
                        .map { KeyDefinition(it) }
                        .takeIf { it.isNotEmpty() }
                        ?.let { RowDefinition(it) }
                } else {
                    null
                }
            // The emoji row sits directly above the bottom row, thumb-reachable.
            if (emojiRow != null) base.dropLast(1) + emojiRow + base.takeLast(1) else base
        }
    }

/** The split-aware geometry for the current rows and size. */
private fun splitLayout(
    rows: List<RowDefinition>,
    areaWidth: Float,
    rowHeight: Float,
    keyGap: Float,
    rowGap: Float,
    splitEnabled: Boolean,
    fraction: Float,
    splitGap: Float,
): BuiltLayout =
    LayoutGeometry.build(
        rows,
        areaWidth,
        rowHeight * rows.size,
        keyGap,
        rowGap,
        splitFraction = if (splitEnabled) fraction else null,
        splitGap = splitGap,
    )

/**
 * Adds the point to the trail once the finger has travelled a glide's worth of
 * distance over the letters; the path is drawn behind the keys.
 */
private fun recordTrailPoint(
    trail: MutableState<List<Pair<Float, Float>>>,
    trailOn: Boolean,
    config: GestureConfig,
    down: Offset,
    position: Offset,
    zone: GestureZone,
) {
    val travelled = hypot(position.x - down.x, position.y - down.y)
    if (trailOn && zone == GestureZone.LETTERS && travelled >= config.minGlideDistance) {
        trail.value = (trail.value + (position.x to position.y)).takeLast(90)
    }
}

/** The accent-coloured line the finger leaves while gliding. */
@Composable
private fun BoxScope.GlideTrailOverlay(trail: List<Pair<Float, Float>>, colors: KeyboardColors) {
    if (trail.size <= 1) return
    Canvas(Modifier.fillMaxSize()) {
        val path = Path()
        trail.first().let { start -> path.moveTo(start.first, start.second) }
        trail.drop(1).forEach { point -> path.lineTo(point.first, point.second) }
        drawPath(
            path,
            color = colors.accent.toColor(),
            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** The empty channel between the two halves of a split keyboard. */
private val SplitGap = 30.dp

/**
 * The dial pad shown while a phone or number field is focused: nine digits, a
 * filler key ("*" for phone, "." for numbers), backspace, and a full-width
 * enter bar — five rows, the same height as the letter layout with a number row.
 */
private fun dialpadRows(phone: Boolean): List<RowDefinition> {
    fun rowOf(vararg labels: String) = RowDefinition(labels.map { KeyDefinition(it) })
    val filler = if (phone) "*" else "."
    return listOf(
        rowOf("1", "2", "3"),
        rowOf("4", "5", "6"),
        rowOf("7", "8", "9"),
        rowOf(filler, "0", CommandKeys.BACKSPACE),
        RowDefinition(listOf(KeyDefinition(CommandKeys.ENTER, weight = 3f))),
    )
}
private val PopupCell = 40.dp
private val PopupHeight = 54.dp
private const val SUGGESTION_SLOTS = 3

/** The strip chip that reverses the last edit while it is offered. */
private const val UNDO_CHIP = "↩ Undo"
private const val LONG_PRESS_MILLIS = 380L
private const val PRESS_ANIMATION_MILLIS = 70
private const val CURSOR_STEP_DIVISOR = 9f
private const val ONE_HANDED_FRACTION = 0.86f

/** Key-label text size multiplier, provided by [KeyboardView] from the text-size setting. */
private val LocalKeyTextScale = staticCompositionLocalOf { 1f }

/** Gesture thresholds in dp, converted to px once per layout (see GestureConfig). */
private const val GESTURE_TOUCH_SLOP = 8
private const val GESTURE_MIN_SWIPE = 24
private const val GESTURE_MIN_GLIDE = 20

/**
 * The whole keyboard: a tool and suggestion strip over four rows of keys.
 *
 * Drawing and hit testing share one [BuiltLayout], so what the user sees is exactly what
 * the gesture rules are applied to. One pointer handler covers the whole key area because
 * swipes travel across keys: taps, long-press accents, glide typing, swipe-to-space,
 * swipe-to-delete and dragging the space bar to move the cursor are all resolved there.
 *
 * The view never edits text itself; everything it decides leaves as a [KeyboardAction].
 * [mediaPanel], when given, is drawn in place of the keys while a panel is open.
 */
@Composable
fun KeyboardView(
    theme: ResolvedTheme,
    state: KeyboardUiState,
    onAction: (KeyboardAction) -> Unit,
    modifier: Modifier = Modifier,
    mediaPanel: (@Composable (MediaKind) -> Unit)? = null,
    pack: LanguagePack = BuiltinLayouts.english,
    // The performance optimizer's verdict: false snaps key transitions instead of
    // animating them, on devices that measured as unable to afford the frames.
    animationsEnabled: Boolean = true,
    // Preferences: number row above the letters, glide interpretation, and the
    // key height / label size multipliers.
    numberRow: Boolean = false,
    glideEnabled: Boolean = true,
    keyHeightScale: Float = 1f,
    textScale: Float = 1f,
    splitEnabled: Boolean = false,
    splitFraction: Float = 0.5f,
    keyGapScale: Float = 1f,
    onSplitFractionChange: (Float) -> Unit = {},
    // Phone / number fields: the letter keys become a dial pad (see [dialpadRows]).
    numericMode: Boolean = false,
    numericPhone: Boolean = false,
    // The globe key (only meaningful with more than one pack installed).
    languageSwitchKey: Boolean = false,
    // Gboard's strip extras: recent-emoji rows and the glide trail.
    emojiFastRow: Boolean = false,
    emojiInSymbols: Boolean = true,
    glideTrail: Boolean = true,
) {
    val colors = theme.colors
    val iconPack = remember(theme.iconPackId) { IconPacks.byId(theme.iconPackId) }
    Column(modifier.fillMaxWidth().background(colors.background.toColor())) {
        ToolStrip(colors, iconPack, state, onAction)
        val panel = state.openPanel
        val pending = state.pendingTranslation
        val writing = state.pendingWriting
        val scan = state.pendingScan
        when {
            state.paletteOpen ->
                CommandPalette(
                    colors = colors,
                    onRun = { command, argument -> onAction(KeyboardAction.RunCommand(command.id, argument)) },
                    onClose = { onAction(KeyboardAction.TogglePalette) },
                )

            writing != null ->
                TranslationOverlay(
                    colors = colors,
                    pending = writing,
                    onResolve = { accepted, edited -> onAction(KeyboardAction.ResolveWriting(accepted, edited)) },
                    originalLabel = "Text: ",
                    engineLine = "AI writing",
                    editPlaceholder = "Rewritten text",
                )

            scan != null ->
                TranslationOverlay(
                    colors = colors,
                    pending = scan,
                    onResolve = { accepted, edited -> onAction(KeyboardAction.ResolveWriting(accepted, edited)) },
                    originalLabel = "Scanned photo",
                    engineLine = null,
                    editPlaceholder = "Recognized text",
                    showSwap = false,
                )

            pending != null ->
                TranslationOverlay(
                    colors = colors,
                    pending = pending,
                    onResolve = { accepted, edited -> onAction(KeyboardAction.ResolveTranslation(accepted, edited)) },
                )

            panel != null && mediaPanel != null -> mediaPanel(panel)
            else ->
                KeyAreaDock(
                    colors,
                    iconPack,
                    state,
                    pack,
                    onAction,
                    animationsEnabled,
                    numberRow,
                    glideEnabled,
                    keyHeightScale,
                    textScale,
                    splitEnabled,
                    splitFraction,
                    keyGapScale,
                    onSplitFractionChange,
                    numericMode,
                    numericPhone,
                    languageSwitchKey,
                    emojiFastRow,
                    emojiInSymbols,
                    glideTrail,
                )
        }
    }
}

/** The key area, shrunk and slid to one side while one-handed mode is active. */
@Composable
private fun KeyAreaDock(
    colors: KeyboardColors,
    iconPack: IconPack,
    state: KeyboardUiState,
    pack: LanguagePack,
    onAction: (KeyboardAction) -> Unit,
    animationsEnabled: Boolean,
    numberRow: Boolean,
    glideEnabled: Boolean,
    keyHeightScale: Float,
    textScale: Float,
    splitEnabled: Boolean,
    splitFraction: Float,
    keyGapScale: Float,
    onSplitFractionChange: (Float) -> Unit,
    numericMode: Boolean,
    numericPhone: Boolean,
    languageSwitchKey: Boolean,
    emojiFastRow: Boolean,
    emojiInSymbols: Boolean,
    glideTrail: Boolean,
) {
    if (state.oneHanded == OneHandedSide.NONE) {
        CompositionLocalProvider(LocalKeyTextScale provides textScale) {
            KeyArea(
                colors, iconPack, state, pack, onAction, animationsEnabled,
                numberRow, glideEnabled, keyHeightScale, splitEnabled, splitFraction, keyGapScale, onSplitFractionChange,
                numericMode, numericPhone, languageSwitchKey, emojiFastRow, emojiInSymbols, glideTrail,
            )
        }
        return
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        if (state.oneHanded == OneHandedSide.RIGHT) DockStrip(colors, state, onAction, Modifier.weight(1f))
        Box(Modifier.weight(ONE_HANDED_FRACTION)) {
            CompositionLocalProvider(LocalKeyTextScale provides textScale) {
                KeyArea(
                    colors, iconPack, state, pack, onAction, animationsEnabled,
                    numberRow, glideEnabled, keyHeightScale, splitEnabled, splitFraction, keyGapScale, onSplitFractionChange,
                    numericMode, numericPhone, languageSwitchKey, emojiFastRow, emojiInSymbols, glideTrail,
                )
            }
        }
        if (state.oneHanded == OneHandedSide.LEFT) DockStrip(colors, state, onAction, Modifier.weight(1f))
    }
}

/** The strip beside a docked keyboard: a tap swaps the docking side. */
@Composable
private fun DockStrip(
    colors: KeyboardColors,
    state: KeyboardUiState,
    onAction: (KeyboardAction) -> Unit,
    modifier: Modifier,
) {
    Box(
        modifier =
            modifier
                .fillMaxHeight()
                .clickable {
                    val next =
                        if (state.oneHanded == OneHandedSide.LEFT) OneHandedSide.RIGHT else OneHandedSide.LEFT
                    onAction(KeyboardAction.SetOneHanded(next))
                },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (state.oneHanded == OneHandedSide.LEFT) ">" else "<",
            color = colors.stripText.toColor(),
            fontSize = 20.sp,
        )
    }
}

private fun togglePanel(kind: MediaKind, open: MediaKind?) =
    if (open == kind) KeyboardAction.ClosePanel else KeyboardAction.OpenPanel(kind)

/** Microphone, emoji and GIF keys on the left, then the suggestions in a scrollable strip. */
@Composable
private fun ToolStrip(colors: KeyboardColors, iconPack: IconPack, state: KeyboardUiState, onAction: (KeyboardAction) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(StripHeight).background(colors.stripBackground.toColor()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolKey(KeyboardIcon.MICROPHONE, if (state.voiceListening) colors.accent else colors.stripText, iconPack) {
            onAction(KeyboardAction.ToggleVoice)
        }
        ToolKey(KeyboardIcon.EMOJI, if (state.openPanel == MediaKind.EMOJI) colors.accent else colors.stripText, iconPack) {
            onAction(togglePanel(MediaKind.EMOJI, state.openPanel))
        }
        ToolKey(KeyboardIcon.GIF, if (state.openPanel == MediaKind.GIF) colors.accent else colors.stripText, iconPack) {
            onAction(togglePanel(MediaKind.GIF, state.openPanel))
        }
        ToolKey(KeyboardIcon.CLIPBOARD, if (state.openPanel == MediaKind.CLIPBOARD) colors.accent else colors.stripText, iconPack) {
            onAction(togglePanel(MediaKind.CLIPBOARD, state.openPanel))
        }
        ToolKey(KeyboardIcon.CAMERA, colors.stripText, iconPack) {
            onAction(KeyboardAction.CameraOcr)
        }
        Box(Modifier.width(1.dp).height(22.dp).background(colors.divider.toColor()))
        // Context reactions replace the word suggestions while the text calls for them.
        // An available undo sits in front of either and disappears with the next edit.
        val entries =
            remember(state.reactions, state.suggestions, state.undoAvailable, state.aiActions) {
                buildList {
                    if (state.undoAvailable) add(SuggestionEntry(UNDO_CHIP, isReaction = false, isUndo = true))
                    if (state.aiActions.isNotEmpty()) {
                        // A live selection swaps the suggestions for the writing tools.
                        for (action in state.aiActions) {
                            add(SuggestionEntry(aiLabel(action), isReaction = false, aiAction = action))
                        }
                    } else if (state.reactions.isNotEmpty()) {
                        addAll(state.reactions.take(SUGGESTION_SLOTS).map { SuggestionEntry(it, isReaction = true) })
                    } else {
                        addAll(state.suggestions.take(SUGGESTION_SLOTS).map { SuggestionEntry(it, isReaction = false) })
                    }
                }
            }
        val currentOnAction by rememberUpdatedState(onAction)
        // A LazyRow: long words can overflow the strip and scroll; keys are the entry
        // texts, so a refresh that changes one suggestion does not recompose the others.
        LazyRow(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = PaddingValues(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(entries, key = { _, entry -> entry.text + entry.isReaction + entry.isUndo }) { index, entry ->
                Box(
                    modifier = Modifier
                        .widthIn(min = 96.dp, max = 150.dp)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = entry.text.isNotEmpty(),
                        ) {
                            when {
                                entry.aiAction != null -> currentOnAction(KeyboardAction.RunAiWriting(entry.aiAction))
                                entry.isUndo -> currentOnAction(KeyboardAction.UndoLastEdit)
                                entry.isReaction -> currentOnAction(KeyboardAction.Type(entry.text))
                                else -> {
                                    val offset = if (state.undoAvailable) 1 else 0
                                    currentOnAction(KeyboardAction.SelectSuggestion(index - offset))
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = entry.text,
                        color = colors.stripText.toColor(),
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Short strip labels for the writing tools; localized with the rest of the UI later. */
private fun aiLabel(action: AiWritingAction): String =
    when (action) {
        AiWritingAction.REWRITE -> "Rewrite"
        AiWritingAction.FORMAL -> "Formal"
        AiWritingAction.CASUAL -> "Casual"
        AiWritingAction.FIX -> "Fix grammar"
    }

/** One tappable entry of the suggestion strip: a word suggestion, a context reaction, the undo chip or a writing tool. */
private data class SuggestionEntry(
    val text: String,
    val isReaction: Boolean,
    val isUndo: Boolean = false,
    val aiAction: AiWritingAction? = null,
)

@Composable
private fun RowScope.ToolKey(icon: KeyboardIcon, tint: Long, iconPack: IconPack, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(StripHeight)
            .fillMaxHeight()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        KeyIcon(icon, tint.toColor(), iconPack)
    }
}

/** A long-press popup that is waiting for the finger to pick one of its candidates. */
private data class LongPressPopup(val cell: KeyCell, val highlight: Int) {

    /** Index of the candidate under the finger, or -1 when it is outside the popup's reach. */
    fun candidateAt(x: Float, y: Float, cellWidth: Float, popupHeight: Float): Int {
        val count = cell.definition.longPress.size
        if (y < cell.top - popupHeight || y > cell.top + cell.height) return -1
        val first = cell.centerX - (count - 1) * cellWidth / 2f
        val index = ((x - first + cellWidth / 2f) / cellWidth).toInt()
        return if (index in 0 until count) index else -1
    }
}

/** What the pointer tracker concluded about one stroke. */
private sealed interface TrackedEvent {
    /** Gestures classified by [SwipeGestureDetector]; [x] and [y] are where the finger lifted. */
    data class Gestures(val events: List<GestureEvent>, val x: Float, val y: Float) : TrackedEvent

    /** The space bar was dragged by this many character positions since the last report. */
    data class Cursor(val steps: Int) : TrackedEvent

    /** The user picked a long-press candidate; [fromKey] is the key the press began on. */
    data class Pick(val text: String, val fromKey: String) : TrackedEvent
}

@Composable
private fun KeyArea(
    colors: KeyboardColors,
    iconPack: IconPack,
    state: KeyboardUiState,
    pack: LanguagePack,
    onAction: (KeyboardAction) -> Unit,
    animationsEnabled: Boolean,
    numberRow: Boolean,
    glideEnabled: Boolean,
    keyHeightScale: Float,
    splitEnabled: Boolean,
    splitFraction: Float,
    keyGapScale: Float,
    onSplitFractionChange: (Float) -> Unit,
    numericMode: Boolean,
    numericPhone: Boolean,
    languageSwitchKey: Boolean,
    emojiFastRow: Boolean,
    emojiInSymbols: Boolean,
    glideTrail: Boolean,
) {
    val rows =
        remember(
            state.hackerMode,
            state.symbolsPage,
            pack,
            numberRow,
            numericMode,
            numericPhone,
            languageSwitchKey,
            emojiFastRow,
            emojiInSymbols,
        ) {
            buildRows(state, pack, numberRow, numericMode, numericPhone, languageSwitchKey, emojiFastRow, emojiInSymbols)
        }
    val keyHeight = KeyHeight * keyHeightScale
    // The live split seat: seeded from the setting, moved by the centre-bar drag,
    // and written back to the repository when the finger lifts.
    var fraction by remember(splitFraction) { mutableStateOf(splitFraction) }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SidePadding)
            .height(keyHeight * rows.size + RowGap * (rows.size - 1)),
    ) {
        val density = LocalDensity.current
        val keyView = LocalView.current
        val rowHeight = with(density) { keyHeight.toPx() }
        val keyGap = with(density) { (KeyGap * keyGapScale).toPx() }
        val rowGap = with(density) { RowGap.toPx() }
        val splitGapPx = with(density) { SplitGap.toPx() }
        val areaWidth = constraints.maxWidth.toFloat()
        val layout = remember(rows, areaWidth, rowHeight, keyGap, splitEnabled, fraction) {
            splitLayout(rows, areaWidth, rowHeight, keyGap, rowGap, splitEnabled, fraction, splitGapPx)
        }
        val keyCenters = remember(layout) { letterCenters(layout) }
        val pressed = remember { mutableStateOf<String?>(null) }
        val popup = remember { mutableStateOf<LongPressPopup?>(null) }
        val trail = remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
        val currentShiftOn by rememberUpdatedState(state.shiftOn)
        val currentOnAction by rememberUpdatedState(onAction)
        val popupCell = with(density) { PopupCell.toPx() }
        val popupHeight = with(density) { PopupHeight.toPx() }
        val gestureConfig = remember(density) { gestureConfigFor(density) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(layout) {
                    awaitEachGesture {
                        trackGesture(
                            layout,
                            gestureConfig,
                            popupCell,
                            popupHeight,
                            pressed,
                            popup,
                            trail,
                            glideTrail,
                            onKeyDownHaptic = {
                                // A tick on key touch-down, the system keyboard-tap
                                // feedback; gated by the user's vibration setting. The
                                // view is captured once in composition, the call itself
                                // is plain.
                                if (state.hapticsEnabled) keyView?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            },
                        ) { tracked ->
                            for (action in tracked.toActions(layout, keyCenters, currentShiftOn)) {
                                // Glide typing off: swipes across the letters do nothing;
                                // taps, long-presses and every other gesture still run.
                                if (action is KeyboardAction.Glide && !glideEnabled) continue
                                currentOnAction(action)
                            }
                        }
                    }
                },
        )

        KeyGrid(layout, pressed.value, state, pack, colors, iconPack, animationsEnabled)
        if (glideTrail) GlideTrailOverlay(trail.value, colors)
        KeyOverlays(
            popup.value,
            popupCell,
            popupHeight,
            areaWidth,
            colors,
            splitEnabled,
            fraction,
            splitGapPx,
            onSplitDrag = { dx -> fraction = (fraction + dx / areaWidth).coerceIn(0.3f, 0.7f) },
            onSplitDragEnd = { onSplitFractionChange(fraction) },
        )
    }
}

/**
 * Gesture thresholds are authored in dp and converted per density, so the same
 * flick counts as a word deletion on every screen.
 */
private fun gestureConfigFor(density: Density): GestureConfig =
    GestureConfig(
        touchSlop = with(density) { GESTURE_TOUCH_SLOP.dp.toPx() },
        minSwipeDistance = with(density) { GESTURE_MIN_SWIPE.dp.toPx() },
        minGlideDistance = with(density) { GESTURE_MIN_GLIDE.dp.toPx() },
    )

/** Draws every key of the built layout at its cell. */
@Composable
private fun KeyGrid(
    layout: BuiltLayout,
    pressed: String?,
    state: KeyboardUiState,
    pack: LanguagePack,
    colors: KeyboardColors,
    iconPack: IconPack,
    animationsEnabled: Boolean,
) {
    val density = LocalDensity.current
    for (row in layout.rows) {
        for (cell in row) {
            KeyCap(
                cell = cell,
                isPressed = pressed == cell.definition.main,
                shiftOn = state.shiftOn,
                symbolsPage = state.symbolsPage,
                spaceLabel = pack.bottomRow.spaceLabel,
                ctrlArmed = state.ctrlArmed,
                altArmed = state.altArmed,
                colors = colors,
                iconPack = iconPack,
                animationsEnabled = animationsEnabled,
                modifier = Modifier
                    .offset { IntOffset(cell.left.roundToInt(), cell.top.roundToInt()) }
                    .size(with(density) { cell.width.toDp() }, with(density) { cell.height.toDp() }),
            )
        }
    }
}

/** The long-press popup and the split bar — everything drawn above the keys. */
@Composable
private fun BoxScope.KeyOverlays(
    popup: LongPressPopup?,
    popupCell: Float,
    popupHeight: Float,
    areaWidth: Float,
    colors: KeyboardColors,
    splitEnabled: Boolean,
    fraction: Float,
    splitGapPx: Float,
    onSplitDrag: (Float) -> Unit,
    onSplitDragEnd: () -> Unit,
) {
    popup?.let { LongPressPopupView(it, colors, popupCell, popupHeight, areaWidth) }
    if (splitEnabled) {
        SplitDragHandle(colors, fraction, areaWidth, splitGapPx, onSplitDrag, onSplitDragEnd)
    }
}

/**
 * The bar sitting in the split gap. Dragging it re-seats the two halves
 * (0.3–0.7 of the width); lifting writes the position back through the caller.
 */
@Composable
private fun BoxScope.SplitDragHandle(
    colors: KeyboardColors,
    fraction: Float,
    areaWidth: Float,
    splitGapPx: Float,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    Box(
        Modifier
            .offset { IntOffset(((areaWidth - splitGapPx) * fraction).roundToInt(), 0) }
            .width(with(LocalDensity.current) { splitGapPx.toDp() })
            .fillMaxHeight()
            .pointerInput(areaWidth, splitGapPx) {
                detectDragGestures(
                    onDragEnd = { onDragEnd() },
                ) { change, drag ->
                    change.consume()
                    onDrag(drag.x)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(4.dp)
                .fillMaxHeight(0.3f)
                .background(colors.divider.toColor(), RoundedCornerShape(2.dp)),
        )
    }
}

/** Maps what the tracker reported onto the actions the input method understands. */
private fun TrackedEvent.toActions(
    layout: BuiltLayout,
    keyCenters: Map<Char, Pair<Float, Float>>,
    shiftOn: Boolean,
): List<KeyboardAction> = when (this) {
    is TrackedEvent.Cursor -> listOf(KeyboardAction.MoveCursor(steps))
    is TrackedEvent.Pick -> listOf(pickAction(fromKey, text))
    is TrackedEvent.Gestures -> events.mapNotNull { it.toAction(layout, keyCenters, x, y, shiftOn) }
}

/** Long-pressing the Fn key picks an F-key; everywhere else a pick types the candidate. */
private fun pickAction(
    fromKey: String,
    text: String,
): KeyboardAction =
    if (fromKey == CommandKeys.FN) {
        FunctionKey.fromLabel(text)?.let { KeyboardAction.Function(it) } ?: KeyboardAction.Type(text)
    } else {
        KeyboardAction.Type(text)
    }

private fun GestureEvent.toAction(
    layout: BuiltLayout,
    keyCenters: Map<Char, Pair<Float, Float>>,
    x: Float,
    y: Float,
    shiftOn: Boolean,
): KeyboardAction? = when (this) {
    is GestureEvent.Tap -> when (zone) {
        GestureZone.SPACE_BAR -> KeyboardAction.Type(" ")
        GestureZone.BACKSPACE -> KeyboardAction.Backspace
        // Sliding onto a key and lifting there presses that key, so the lift point decides.
        else -> keyAt(layout, x, y)?.let { keyTapAction(it.definition, shiftOn) }
    }

    GestureEvent.SwipeToDelete -> KeyboardAction.DeleteWord
    is GestureEvent.SwipeToSpace -> glideAction(trace, keyCenters, addSpace = true)
    is GestureEvent.GlideCompleted -> glideAction(trace, keyCenters, addSpace = false)

    // Cursor movement is reported by the tracker in character steps, not as raw pixels.
    is GestureEvent.SpaceBarDrag -> null
}

internal fun keyTapAction(key: KeyDefinition, shiftOn: Boolean): KeyboardAction = when (key.kind()) {
    KeyKind.CHARACTER -> KeyboardAction.Type(if (shiftOn) key.shift ?: key.main.uppercase() else key.main)
    KeyKind.SHIFT -> KeyboardAction.Shift
    KeyKind.BACKSPACE -> KeyboardAction.Backspace
    KeyKind.LANGUAGE -> KeyboardAction.SwitchLanguage
    KeyKind.SYMBOLS -> KeyboardAction.ToggleSymbols
    KeyKind.ENTER -> KeyboardAction.Enter
    KeyKind.SPACE -> KeyboardAction.Type(" ")
    KeyKind.ESC -> KeyboardAction.Function(FunctionKey.ESC)
    KeyKind.TAB -> KeyboardAction.Function(FunctionKey.TAB)
    KeyKind.CTRL -> KeyboardAction.Function(FunctionKey.CTRL)
    KeyKind.ALT -> KeyboardAction.Function(FunctionKey.ALT)
    // Tap sends F1; the long-press popup offers F1-F4.
    KeyKind.FN -> KeyboardAction.Function(FunctionKey.FN1)
    KeyKind.PALETTE -> KeyboardAction.TogglePalette
}

private fun glideAction(trace: List<PointerSample>, keyCenters: Map<Char, Pair<Float, Float>>, addSpace: Boolean) =
    KeyboardAction.Glide(trace.map { it.x to it.y }, keyCenters, addSpace)

/**
 * Follows one finger from press to release and reports what it did through [onTracked].
 *
 * The stroke itself is classified by [SwipeGestureDetector], which knows nothing about
 * Compose. This function turns pointer changes into samples and owns the two things that
 * are view concerns: the long-press timer with its candidate popup, and turning the raw
 * space-bar drag into whole character steps.
 *
 * The gesture state machine nests pointer events, the long-press timer and the space-bar
 * drag inside one loop on purpose: the three share the same live finger state.
 */
@Suppress("NestedBlockDepth")
private suspend fun AwaitPointerEventScope.trackGesture(
    layout: BuiltLayout,
    config: GestureConfig,
    popupCell: Float,
    popupHeight: Float,
    pressed: MutableState<String?>,
    popup: MutableState<LongPressPopup?>,
    trail: MutableState<List<Pair<Float, Float>>>,
    trailOn: Boolean,
    onKeyDownHaptic: () -> Unit,
    onTracked: (TrackedEvent) -> Unit,
) {
    val down = awaitFirstDown(requireUnconsumed = false)
    val detector = SwipeGestureDetector(config)
    var position = down.position
    var eventTime = down.uptimeMillis
    trail.value = emptyList()
    detector.onDown(PointerSample(position.x, position.y, eventTime), zoneOf(layout, position.x, position.y))
    val downKey = keyAt(layout, position.x, position.y)
    pressed.value = downKey?.definition?.main
    // The finger landed on a real key: that is the moment a keyboard ticks.
    if (downKey != null) onKeyDownHaptic()
    // A key only arms the long-press popup while the finger stays inside it.
    var armedKey = downKey?.takeIf { it.definition.longPress.isNotEmpty() }
    var dragStepsSent = 0
    val cursorStep = layout.width / CURSOR_STEP_DIVISOR
    var lifted = false
    down.consume()

    while (true) {
        val event = if (armedKey != null && popup.value == null) {
            withTimeoutOrNull(LONG_PRESS_MILLIS) { awaitPointerEvent() }
        } else {
            awaitPointerEvent()
        }
        if (event == null) {
            // The finger rested on a key with accents: show them and wait for a pick.
            armedKey?.let { popup.value = LongPressPopup(it, highlight = -1) }
            armedKey = null
            continue
        }
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        position = change.position
        eventTime = change.uptimeMillis
        if (!change.pressed) {
            lifted = true
            break
        }
        val open = popup.value
        if (open != null) {
            val index = open.candidateAt(position.x, position.y, popupCell, popupHeight)
            if (index != open.highlight) popup.value = open.copy(highlight = index)
        } else {
            if (armedKey != null && !armedKey.contains(position.x, position.y)) armedKey = null
            pressed.value = keyAt(layout, position.x, position.y)?.definition?.main
            val zone = zoneOf(layout, position.x, position.y)
            recordTrailPoint(trail, trailOn, config, down.position, position, zone)
            when (val midway = detector.onMove(PointerSample(position.x, position.y, eventTime), zone)) {
                // Sent the moment the glide reaches the space bar, so the word appears
                // while the finger is still moving.
                is GestureEvent.SwipeToSpace -> onTracked(TrackedEvent.Gestures(listOf(midway), position.x, position.y))

                is GestureEvent.SpaceBarDrag -> {
                    val totalSteps = (midway.deltaX / cursorStep).toInt()
                    val steps = totalSteps - dragStepsSent
                    if (steps != 0) {
                        dragStepsSent = totalSteps
                        onTracked(TrackedEvent.Cursor(steps))
                    }
                }

                else -> Unit
            }
        }
        change.consume()
    }

    trail.value = emptyList()
    pressed.value = null
    val open = popup.value
    if (open != null) {
        popup.value = null
        val text = open.cell.definition.longPress.getOrNull(open.highlight) ?: open.cell.definition.main
        onTracked(TrackedEvent.Pick(text, open.cell.definition.main))
    } else if (lifted) {
        val events = detector.onUp(PointerSample(position.x, position.y, eventTime), zoneOf(layout, position.x, position.y))
        onTracked(TrackedEvent.Gestures(events, position.x, position.y))
    } else {
        detector.reset()
    }
}

@Composable
private fun KeyCap(
    cell: KeyCell,
    isPressed: Boolean,
    shiftOn: Boolean,
    symbolsPage: Boolean,
    spaceLabel: String,
    ctrlArmed: Boolean,
    altArmed: Boolean,
    colors: KeyboardColors,
    iconPack: IconPack,
    animationsEnabled: Boolean,
    modifier: Modifier,
) {
    val kind = cell.definition.kind()
    val fill = when {
        isPressed -> colors.keyPressed
        kind == KeyKind.CTRL && ctrlArmed -> colors.accent
        kind == KeyKind.ALT && altArmed -> colors.accent
        kind == KeyKind.CHARACTER -> colors.key
        else -> colors.functionKey
    }
    // A degraded device gets an instant snap: the same visual end-state, no frames spent.
    val scale by animateFloatAsState(
        targetValue = if (isPressed) PRESSED_SCALE else 1f,
        animationSpec = if (animationsEnabled) tween(PRESS_ANIMATION_MILLIS) else snap(),
        label = "keyPress",
    )
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(KeyCornerRadius))
            .background(fill.toColor()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        KeyCapContent(cell, kind, shiftOn, symbolsPage, spaceLabel, ctrlArmed, altArmed, colors, iconPack)
    }
}

/** The ink of one key, by kind. */
@Composable
private fun KeyCapContent(
    cell: KeyCell,
    kind: KeyKind,
    shiftOn: Boolean,
    symbolsPage: Boolean,
    spaceLabel: String,
    ctrlArmed: Boolean,
    altArmed: Boolean,
    colors: KeyboardColors,
    iconPack: IconPack,
) {
    val ink = colors.keyText.toColor()
    when (kind) {
        KeyKind.CHARACTER -> Text(
            text = if (shiftOn) cell.definition.shift ?: cell.definition.main.uppercase() else cell.definition.main,
            color = ink,
            fontSize = 22.sp * LocalKeyTextScale.current,
        )

        KeyKind.SHIFT -> KeyIcon(
            icon = if (shiftOn) KeyboardIcon.SHIFT_ON else KeyboardIcon.SHIFT,
            tint = if (shiftOn) colors.accent.toColor() else ink,
            iconPack = iconPack,
        )

        KeyKind.LANGUAGE -> KeyIcon(KeyboardIcon.LANGUAGE, ink, iconPack)
        KeyKind.BACKSPACE -> KeyIcon(KeyboardIcon.BACKSPACE, ink, iconPack)
        KeyKind.ENTER -> KeyIcon(KeyboardIcon.ENTER, ink, iconPack)
        KeyKind.SYMBOLS -> Text(if (symbolsPage) "ABC" else "?123", color = ink, fontSize = 15.sp * LocalKeyTextScale.current)
        KeyKind.SPACE -> Text(spaceLabel, color = ink, fontSize = 14.sp * LocalKeyTextScale.current)
        KeyKind.ESC -> FunctionLabel("Esc", ink)
        KeyKind.TAB -> FunctionLabel("Tab", ink)
        KeyKind.CTRL -> FunctionLabel("Ctrl", if (ctrlArmed) colors.accentInk.toColor() else ink)
        KeyKind.ALT -> FunctionLabel("Alt", if (altArmed) colors.accentInk.toColor() else ink)
        KeyKind.FN -> FunctionLabel("Fn", ink)
        KeyKind.PALETTE -> FunctionLabel(">_", ink)
    }
}

@Composable
private fun FunctionLabel(text: String, ink: Color) {
    Text(text = text, color = ink, fontSize = 14.sp * LocalKeyTextScale.current)
}

private const val PRESSED_SCALE = 0.96f

/** The accent candidates of the key under the finger, drawn just above that key. */
@Composable
private fun LongPressPopupView(popup: LongPressPopup, colors: KeyboardColors, cellWidth: Float, cellHeight: Float, areaWidth: Float) {
    val candidates = popup.cell.definition.longPress
    val totalWidth = cellWidth * candidates.size
    val left = (popup.cell.centerX - totalWidth / 2f).coerceIn(0f, (areaWidth - totalWidth).coerceAtLeast(0f))
    val top = (popup.cell.top - cellHeight + popup.cell.height * 0.3f).coerceAtLeast(0f)
    val density = LocalDensity.current
    Row(
        modifier = Modifier
            .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
            .width(with(density) { totalWidth.toDp() })
            .height(with(density) { cellHeight.toDp() }),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (index in candidates.indices) {
            val selected = index == popup.highlight
            Box(
                modifier = Modifier
                    .width(with(density) { (cellWidth - 2.dp.toPx()).toDp() })
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background((if (selected) colors.accent else colors.keyPressed).toColor()),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = candidates[index],
                    color = (if (selected) colors.accentInk else colors.keyText).toColor(),
                    fontSize = 20.sp,
                )
            }
        }
    }
}
