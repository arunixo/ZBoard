package app.zenithboard.core.perf

import kotlin.math.max

/**
 * A rolling window of frame durations, kept tiny because it lives on the hot path of a
 * keyboard that must render in single-digit milliseconds.
 *
 * The sampler is pure Kotlin: the Android side feeds it frame times from a
 * [android.view.Choreographer] callback and reads the verdict; the tests feed it
 * synthetic frames and assert the same verdicts, which is what makes the auto-degrade
 * policy provable instead of vibes.
 */
class JankSampler(
    private val windowSize: Int = DEFAULT_WINDOW,
    private val jankThresholdMillis: Long = DEFAULT_JANK_MILLIS,
) {
    private val window = LongArray(windowSize)
    private var count = 0
    private var head = 0

    /** Consecutive evaluation windows that crossed the floor; two in a row decide. */
    private var degradedStreak = 0

    /** Frames observed since the last reset; used to skip verdicts on cold start. */
    var samplesTaken: Int = 0
        private set

    /** Adds one rendered frame's duration in milliseconds. */
    fun add(frameMillis: Long) {
        if (frameMillis <= 0) return
        window[head] = frameMillis
        head = (head + 1) % windowSize
        count = minOf(count + 1, windowSize)
        samplesTaken++
    }

    /** The p95 frame time over the window, or null before the window is half full. */
    fun percentile95(): Long? {
        if (count < windowSize / 2) return null
        val sorted = window.copyOfRange(0, count).sortedArray()
        val index = max(0, (sorted.size * 95 + 99) / 100 - 1)
        return sorted[index]
    }

    /**
     * The auto-degrade verdict: true when the device just proved it cannot keep up —
     * the p95 frame time crossed the floor for [DEGRADE_STREAK] consecutive checks.
     * Sticky by design: a keyboard that flickers between animated and snapped feels
     * broken, so once degraded it stays degraded for the session.
     */
    fun shouldDegrade(): Boolean {
        val p95 = percentile95() ?: return false
        return if (p95 > jankThresholdMillis) {
            degradedStreak++
            degradedStreak >= DEGRADE_STREAK
        } else {
            degradedStreak = 0
            false
        }
    }

    /** Drops the accumulated window (memory pressure, or a new input view). */
    fun reset() {
        count = 0
        head = 0
        degradedStreak = 0
        samplesTaken = 0
    }

    companion object {
        /** 60 frames is one second of typing; long enough to smooth a single stutter. */
        const val DEFAULT_WINDOW = 60

        /** A 16 ms budget missed by half is the floor where animation stops earning its cost. */
        const val DEFAULT_JANK_MILLIS = 24L

        /** Two consecutive bad windows: one glitchy scroll must not degrade the keyboard. */
        const val DEGRADE_STREAK = 2
    }
}
