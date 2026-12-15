package app.zenithboard.ime

import android.app.ActivityManager
import android.content.Context
import android.view.Choreographer
import app.zenithboard.core.di.ApplicationScope
import app.zenithboard.core.di.IoDispatcher
import app.zenithboard.core.perf.JankSampler
import app.zenithboard.engine.PredictiveEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The keyboard's resource steward: it warms things before the first keystroke, watches
 * the frames the keyboard actually renders, and gives memory back when the system asks.
 *
 * Three jobs, none of them optional for a keyboard:
 *
 *  1. **Preload** — dictionaries, language packs and the emoji index are loaded in the
 *     background at service start, never during the first keystroke.
 *  2. **Jank watch** — a [Choreographer] loop feeds frame times into a [JankSampler];
 *     when a low-end device proves (twice in a row, over a one-second window) that it
 *     cannot afford animation, key transitions snap instead. Sticky for the session: a
 *     keyboard that flickers between modes feels broken.
 *  3. **Memory pressure** — the service forwards [onTrimMemory] here; preload jobs are
 *     dropped and the engine is told to release what it can, so the system never has to
 *     escalate to killing the IME process.
 */
@Singleton
class PerformanceOptimizer
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val engine: PredictiveEngine,
        private val packInstaller: PackInstaller,
        @ApplicationScope private val scope: CoroutineScope,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) {
        private val _animationsEnabled = MutableStateFlow(true)

        /** Whether key-press animations may run; false snaps transitions to their end state. */
        val animationsEnabled: StateFlow<Boolean> = _animationsEnabled.asStateFlow()

        private val sampler = JankSampler()
        private var frameCallback: Choreographer.FrameCallback? = null
        private var preloadJobs: List<Job> = emptyList()
        private var lowRamDevice: Boolean = detectLowRam()

        /** True on devices the OEM already flagged as low-memory. */
        private fun detectLowRam(): Boolean =
            runCatching {
                val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                activityManager?.isLowRamDevice == true
            }.getOrDefault(false)

        /**
         * Starts everything the keyboard will need, on background dispatchers. Called
         * once per service creation; repeated calls are safe but pointless.
         */
        fun warmUpAll() {
            if (preloadJobs.isNotEmpty()) return
            preloadJobs =
                listOf(
                    scope.launch { runCatching { engine.warmUp() } },
                    scope.launch { runCatching { packInstaller.warmUp() } },
                    // The emoji index is built lazily on first suggestion; building it
                    // during startup costs nothing the user can feel and keeps the first
                    // emoji panel open as fast as every later one.
                    scope.launch(io) { runCatching { EmojiIndexWarmer.warm() } },
                )
            // A device the OEM flagged as low-memory starts degraded: no animation until
            // it proves otherwise is the wrong default order — it never proves otherwise
            // during a keyboard's life, so start snapped on those devices.
            if (lowRamDevice) _animationsEnabled.value = false
        }

        /** Cancels warm-up work that has not finished; the dictionaries stay usable. */
        fun releasePendingWork() {
            preloadJobs.forEach { it.cancel() }
            preloadJobs = emptyList()
        }

        /**
         * Begins watching rendered frames. Call from the input view's creation; the loop
         * stops itself with [stopFrameWatch] when the view goes away, so no callback outlives
         * the surface it measures.
         */
        fun startFrameWatch() {
            if (frameCallback != null) return
            sampler.reset()
            val callback =
                object : Choreographer.FrameCallback {
                    private var lastNanos: Long = 0

                    override fun doFrame(frameTimeNanos: Long) {
                        if (lastNanos != 0L) {
                            val frameMillis = (frameTimeNanos - lastNanos) / 1_000_000L
                            // Frames far longer than any animation (the field was hidden,
                            // the process was frozen) are noise, not jank; ignore them.
                            if (frameMillis in 1..FRAME_NOISE_CEILING_MILLIS) {
                                sampler.add(frameMillis)
                                if (sampler.shouldDegrade()) _animationsEnabled.value = false
                            }
                        }
                        lastNanos = frameTimeNanos
                        Choreographer.getInstance().postFrameCallback(this)
                    }
                }
            frameCallback = callback
            Choreographer.getInstance().postFrameCallback(callback)
        }

        /** Stops the frame loop and drops the measured window. */
        fun stopFrameWatch() {
            frameCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }
            frameCallback = null
            sampler.reset()
        }

        /**
         * The service's [onTrimMemory] arrives here: warm-up work is cancelled (it will
         * rerun on the next service start), the measured window resets, and the engine
         * may release derived state on its own dispatcher.
         */
        fun onMemoryPressure() {
            releasePendingWork()
            sampler.reset()
            scope.launch(io) { runCatching { engine.resetSession() } }
        }

        private companion object {
            /** Gaps longer than this are the field hiding, not the keyboard stuttering. */
            const val FRAME_NOISE_CEILING_MILLIS = 1_000L
        }
    }

/** Warms the emoji search index without the UI module depending on the call site. */
internal object EmojiIndexWarmer {
    fun warm() {
        app.zenithboard.ui.media.EmojiSuggester.suggest("")
    }
}
