package app.zenithboard.ime

import android.content.ComponentCallbacks2
import android.inputmethodservice.InputMethodService
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.inputmethod.InputConnection

/**
 * The hardened base every ZenithBoard input service stands on.
 *
 * An IME runs inside the app that is being typed into, so an exception escaping any of
 * these entry points crashes *that* app. The base owns the three disciplines the whole
 * keyboard depends on:
 *
 *  - **Null-safe field access** — the framework hands out `null` connections and stale
 *    editors freely; every access goes through [currentConnection] and lands in a
 *    guard, never a stack trace.
 *  - **Safe Mode** — [onFeatureFault] is the single escalation point when an advanced
 *    surface throws; subclasses drop down to plain QWERTY there.
 *  - **Memory discipline** — [onTrimMemory]/[onLowMemory] forward into
 *    [onMemoryPressure], so caches shrink before the system starts killing things.
 *
 * The concrete service ([ZenithImeService]) adds composition, voice and the controller;
 * nothing here knows about them.
 */
abstract class ZenithCoreService : InputMethodService() {
    /** Severity of the last memory pressure event, for the optimizer to react to. */
    protected var lastMemoryTrimLevel: Int = 0
        private set

    /**
     * The live connection, or null. The framework can hand out a connection that is
     * already dead or simply absent (some editors do it on every input start); callers
     * treat null as "this edit is refused", never as a fault.
     */
    protected fun currentConnection(): InputConnection? =
        runCatching { currentInputConnection }.getOrNull()?.takeIf { it != null }

    /**
     * Runs one guarded step of keyboard work. A fault is logged through
     * [onFeatureFault] instead of escaping: the worst outcome of a bug in one surface is
     * that surface closing, not the host app dying.
     */
    protected fun <T> guarded(tag: String, block: () -> T): Result<T> =
        runCatching(block).onFailure { failure -> onFeatureFault(tag, failure) }

    /**
     * Keyboard-tap haptics for one key touch, on the key's view. Uses the framework's
     * [HapticFeedbackConstants.KEYBOARD_TAP] so the strength follows the system setting;
     * a device without a vibration motor simply ignores the call.
     */
    protected fun keyHaptic(view: View?) {
        if (view == null) return
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
    }

    /**
     * The escalation point for a fault in an advanced surface (the palette, a media
     * panel, a voice session, a translation pass). Subclasses enter Safe Mode here:
     * drop the advanced surfaces, keep the plain keyboard, and rebuild whatever broke
     * for the next field.
     */
    protected abstract fun onFeatureFault(tag: String, failure: Throwable)

    /** The system is asking everyone to release memory; remember how hard it asked. */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        lastMemoryTrimLevel = level
        onMemoryPressure(level)
    }

    /** The harsher variant; treated the same, the level tells the story. */
    override fun onLowMemory() {
        super.onLowMemory()
        lastMemoryTrimLevel = ComponentCallbacks2.TRIM_MEMORY_COMPLETE
        onMemoryPressure(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
    }

    /**
     * React to system memory pressure: drop caches, cancel prefetches, stop anything
     * that is not the keyboard itself. Called on the main thread; keep it quick.
     */
    protected open fun onMemoryPressure(level: Int) = Unit
}
