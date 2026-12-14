package app.zenithboard.core.gesture

import kotlin.math.abs
import kotlin.math.sqrt

/** One pointer observation, translated from a MotionEvent into keyboard-local pixels. */
data class PointerSample(val x: Float, val y: Float, val timeMillis: Long)

/** The part of the keyboard a pointer event landed on. */
enum class GestureZone { LETTERS, SPACE_BAR, BACKSPACE, OTHER }

/** Tuning for the gesture rules, in pixels; the view layer converts dp once per layout. */
data class GestureConfig(
    /** Movement below this distance is still a tap. */
    val touchSlop: Float = 8f,
    /** Shortest leftward flick on the backspace key that deletes a word. */
    val minSwipeDistance: Float = 28f,
    /** A slower drag on the backspace key is a key press, not a word deletion. */
    val maxSwipeDurationMillis: Long = 450,
    /** Share of the movement that must be horizontal for a flick to count, 0..1. */
    val horizontalDominance: Float = 0.65f,
    /** Shortest trace that counts as a glide rather than a slide onto a neighbouring key. */
    val minGlideDistance: Float = 24f,
    /** Minimum samples in a glide trace. */
    val minGlideSamples: Int = 6,
    /** Distance a pointer must travel before another sample is recorded. */
    val traceResolution: Float = 4f,
)

/** What the detector made of a pointer sequence. */
sealed interface GestureEvent {

    /** A plain tap; the zone is where the pointer lifted, so sliding onto a key selects it. */
    data class Tap(val zone: GestureZone) : GestureEvent

    /** Leftward flick on the backspace key: delete the word before the cursor. */
    data object SwipeToDelete : GestureEvent

    /** A glide that crossed the space bar: decode [trace] as a word and add a space after it. */
    data class SwipeToSpace(val trace: List<PointerSample>) : GestureEvent

    /** A glide that ended on the letter rows: decode [trace] as a word. */
    data class GlideCompleted(val trace: List<PointerSample>) : GestureEvent

    /** The pointer moved [deltaX] pixels across the space bar since the gesture began. */
    data class SpaceBarDrag(val deltaX: Float) : GestureEvent
}

/**
 * Turns a pointer sequence into [GestureEvent]s.
 *
 * The detector is fed one [PointerSample] per MotionEvent plus the zone that event
 * landed in; it never touches Android types, so every rule below is unit tested on the
 * JVM with synthetic strokes.
 *
 * Rules, in the order they apply:
 *
 *  - pointer down on the letter rows: a trace long enough to be a glide that then
 *    crosses the space bar emits [GestureEvent.SwipeToSpace] immediately and starts a
 *    fresh trace, so a single stroke can spell several words ("swipe to space");
 *  - pointer down on the backspace key: a quick, mostly horizontal leftward flick emits
 *    [GestureEvent.SwipeToDelete] ("swipe to delete"); anything slower or more vertical
 *    is a plain tap;
 *  - pointer down on the space bar: horizontal movement is reported as
 *    [GestureEvent.SpaceBarDrag] for cursor movement; a press without movement is a tap.
 */
class SwipeGestureDetector(private val config: GestureConfig = GestureConfig()) {

    private enum class Phase { IDLE, TRACKING }

    private var phase = Phase.IDLE
    private lateinit var down: PointerSample
    private var startZone = GestureZone.OTHER
    private val trace = ArrayList<PointerSample>()
    private var spaceEmitted = false
    private var onSpaceBar = false
    private var dragReported = false

    fun onDown(sample: PointerSample, zone: GestureZone) {
        reset()
        down = sample
        startZone = zone
        phase = Phase.TRACKING
        trace.add(sample)
    }

    /** May deliver [GestureEvent.SwipeToSpace] or [GestureEvent.SpaceBarDrag] mid-stroke. */
    fun onMove(sample: PointerSample, zone: GestureZone): GestureEvent? {
        if (phase != Phase.TRACKING) return null
        when (startZone) {
            GestureZone.LETTERS -> {
                if (zone == GestureZone.SPACE_BAR) {
                    onSpaceBar = true
                    if (spaceEmitted || !isGlide(trace)) return null
                    spaceEmitted = true
                    val event = GestureEvent.SwipeToSpace(trace.toList())
                    trace.clear()
                    return event
                }
                onSpaceBar = false
                if (trace.isEmpty() || distance(trace.last(), sample) >= config.traceResolution) {
                    trace.add(sample)
                }
            }

            GestureZone.SPACE_BAR -> {
                val deltaX = sample.x - down.x
                if (abs(deltaX) >= config.touchSlop) {
                    dragReported = true
                    return GestureEvent.SpaceBarDrag(deltaX)
                }
            }

            GestureZone.BACKSPACE, GestureZone.OTHER -> Unit
        }
        return null
    }

    /** Decides the gesture when the pointer lifts. */
    fun onUp(sample: PointerSample, zone: GestureZone): List<GestureEvent> {
        if (phase != Phase.TRACKING) return emptyList()
        val deltaX = sample.x - down.x
        val deltaY = sample.y - down.y
        val duration = sample.timeMillis - down.timeMillis
        val events = ArrayList<GestureEvent>(1)

        when (startZone) {
            GestureZone.LETTERS -> when {
                // Slid from a letter onto the space bar without really gliding: type a space.
                onSpaceBar && !spaceEmitted -> events += GestureEvent.Tap(GestureZone.SPACE_BAR)
                // Lifted on the bar right after a swipe-to-space: the space was the gesture.
                onSpaceBar -> Unit
                isGlide(trace) -> events += GestureEvent.GlideCompleted(trace.toList())
                // A short leftover after a swipe-to-space is noise, not a key press.
                spaceEmitted -> Unit
                else -> events += GestureEvent.Tap(zone)
            }

            GestureZone.SPACE_BAR -> if (!dragReported) events += GestureEvent.Tap(GestureZone.SPACE_BAR)

            GestureZone.BACKSPACE -> {
                val horizontalShare = abs(deltaX) / (abs(deltaX) + abs(deltaY) + EPSILON)
                val isFlick = deltaX <= -config.minSwipeDistance &&
                    horizontalShare >= config.horizontalDominance &&
                    duration <= config.maxSwipeDurationMillis
                events += if (isFlick) GestureEvent.SwipeToDelete else GestureEvent.Tap(GestureZone.BACKSPACE)
            }

            GestureZone.OTHER -> {
                if (distance(down, sample) < config.touchSlop) events += GestureEvent.Tap(startZone)
            }
        }

        reset()
        return events
    }

    /** Cancels the gesture in progress without emitting anything (pointer cancelled). */
    fun reset() {
        phase = Phase.IDLE
        startZone = GestureZone.OTHER
        trace.clear()
        spaceEmitted = false
        onSpaceBar = false
        dragReported = false
    }

    private fun isGlide(points: List<PointerSample>): Boolean =
        points.size >= config.minGlideSamples && pathLength(points) >= config.minGlideDistance

    private fun pathLength(points: List<PointerSample>): Float {
        var length = 0f
        for (i in 1 until points.size) length += distance(points[i - 1], points[i])
        return length
    }

    private fun distance(a: PointerSample, b: PointerSample): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return sqrt(dx * dx + dy * dy)
    }

    private companion object {
        const val EPSILON = 1e-6f
    }
}
