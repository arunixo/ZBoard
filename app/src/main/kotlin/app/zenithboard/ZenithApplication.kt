package app.zenithboard

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.util.Log
import app.zenithboard.core.privacy.PrivacyGuard
import app.zenithboard.ui.LauncherIconPicker
import app.zenithboard.ui.media.MediaHttpClient
import coil.ImageLoader
import coil.ImageLoaderFactory
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltAndroidApp
class ZenithApplication : Application(), ImageLoaderFactory {
    /** Every image request is executed by the policy-checked client (see MediaModule). */
    @Inject
    @MediaHttpClient
    lateinit var imageHttpClient: OkHttpClient

    override fun onCreate() {
        super.onCreate()
        installCrashRecorder()
        // Logs exist only in debuggable builds, and even there only through the sanitizer,
        // which strips anything that looks like user content before it reaches the sink.
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            PrivacyGuard.sink = { tag, message -> Log.d(tag, message) }
        }
        healLauncherEntry()
    }

    /**
     * Writes every uncaught crash to [LAST_CRASH_FILE] so a device in the field can hand
     * the trace back: the setup screen offers the report for copying. The previous
     * handler still runs, so the system's own crash dialog behaves exactly as before.
     * This is the diagnostic path for "the keyboard never opens" — the IME runs in this
     * process, so its crashes land here too.
     */
    private fun installCrashRecorder() {
        recorderContext = applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            recordCrash("uncaught/${thread.name}", throwable)
            previous?.uncaughtException(thread, throwable)
        }
    }

    /**
     * Self-heal for the launcher entry. Activity-alias enabled states are persisted by
     * the package manager across installs and updates; if a previous version ever left
     * every alias disabled (an icon switch gone wrong, a restored backup), the app has
     * no resolvable MAIN/LAUNCHER and tapping the icon does nothing. Re-enable the
     * default alias whenever no launch intent can be resolved.
     */
    private fun healLauncherEntry() {
        runCatching {
            if (packageManager.getLaunchIntentForPackage(packageName) == null) {
                packageManager.setComponentEnabledSetting(
                    android.content.ComponentName(this, "$packageName${LauncherIconPicker.DEFAULT_ALIAS}"),
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    android.content.pm.PackageManager.DONT_KILL_APP,
                )
            }
        }
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient { imageHttpClient }
            .build()

    companion object {
        /** Where crash reports are left for the setup screen's copy dialog. */
        const val LAST_CRASH_FILE = "last_crash.log"

        /** Set by [installCrashRecorder]; the companion cannot see the instance. */
        private var recorderContext: Context? = null

        /**
         * Appends one failure (uncaught, or caught on a guarded IME path) to
         * [LAST_CRASH_FILE]. The keyboard calls this for faults it survived, so a
         * degradation that never killed the process still leaves a trace the field
         * can send back — the report keeps the newest few entries only.
         */
        fun recordCrash(tag: String, throwable: Throwable) {
            val context = recorderContext ?: return
            runCatching {
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val report =
                    buildString {
                        appendLine("time=$stamp")
                        appendLine(
                            "device=${Build.MANUFACTURER} ${Build.MODEL} " +
                                "android=${Build.VERSION.SDK_INT} abi=${Build.SUPPORTED_ABIS.firstOrNull()}",
                        )
                        appendLine("tag=$tag")
                        appendLine(throwable.toString())
                        throwable.stackTrace.forEach { appendLine("    at $it") }
                        var cause = throwable.cause
                        while (cause != null) {
                            appendLine("caused by: $cause")
                            cause.stackTrace.take(12).forEach { appendLine("    at $it") }
                            cause = cause.cause
                        }
                    }
                val file = File(context.filesDir, LAST_CRASH_FILE)
                val existing = file.takeIf { it.exists() }?.readText().orEmpty()
                val merged = report + "\n--------\n" + existing
                file.writeText(merged.lines().take(600).joinToString("\n"))
            }
        }
    }
}
