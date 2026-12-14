package app.zenithboard.update

import android.content.Context
import android.os.StatFs
import android.speech.SpeechRecognizer
import app.zenithboard.core.di.IoDispatcher
import app.zenithboard.engine.PredictiveEngine
import app.zenithboard.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The Keyboard Health panel: five checks that answer "is this keyboard all right?"
 * without leaving the device — dictionary integrity, the voice service, private storage,
 * the settings store, and whether the system has ZenithBoard enabled and selected.
 */
@Singleton
class DiagnosticsManager
    @Inject
    constructor(
        private val engine: PredictiveEngine,
        private val settings: SettingsRepository,
        @ApplicationContext private val context: Context,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) {

        enum class Status { OK, WARNING, FAILED }

        data class Diagnostic(
            val id: String,
            val label: String,
            val status: Status,
            val detail: String,
        )

        suspend fun run(): List<Diagnostic> =
            withContext(io) {
                listOf(
                    dictionaryCheck(),
                    voiceCheck(),
                    storageCheck(),
                    settingsCheck(),
                    imeCheck(),
                )
            }

        private suspend fun dictionaryCheck(): Diagnostic {
            val size = runCatching { engine.dictionarySize() }.getOrDefault(0)
            val spotWords = runCatching { engine.knows("the") && engine.knows("and") }.getOrDefault(false)
            return when {
                size >= MIN_DICTIONARY_WORDS && spotWords ->
                    Diagnostic("dictionary", "Dictionary", Status.OK, "$size words loaded and spot-checked")

                size > 0 ->
                    Diagnostic("dictionary", "Dictionary", Status.WARNING, "$size words loaded; the bundled list may not have finished")

                else -> Diagnostic("dictionary", "Dictionary", Status.FAILED, "The dictionary did not load")
            }
        }

        private fun voiceCheck(): Diagnostic =
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                Diagnostic("voice", "Voice service", Status.OK, "This device offers a speech recognizer")
            } else {
                Diagnostic("voice", "Voice service", Status.WARNING, "No recognizer on this device; cloud voice needs a key and network")
            }

        private fun storageCheck(): Diagnostic =
            runCatching {
                val freeBytes = StatFs(context.filesDir.path).availableBytes
                if (freeBytes > MIN_FREE_BYTES) {
                    Diagnostic("storage", "Private storage", Status.OK, "${freeBytes / (1024 * 1024)} MB free")
                } else {
                    Diagnostic(
                        "storage",
                        "Private storage",
                        Status.WARNING,
                        "Only ${freeBytes / (1024 * 1024)} MB free; packs and updates may fail",
                    )
                }
            }.getOrDefault(Diagnostic("storage", "Private storage", Status.FAILED, "Storage could not be inspected"))

        private suspend fun settingsCheck(): Diagnostic =
            runCatching {
                settings.current()
                Diagnostic("settings", "Settings store", Status.OK, "Preferences read successfully")
            }.getOrDefault(Diagnostic("settings", "Settings store", Status.FAILED, "Preferences could not be read"))

        private fun imeCheck(): Diagnostic {
            val shortName = context.packageName
            val enabled =
                android.provider.Settings.Secure
                    .getString(context.contentResolver, android.provider.Settings.Secure.ENABLED_INPUT_METHODS)
                    .orEmpty().split(':').any { it.contains(shortName) }
            val selected =
                android.provider.Settings.Secure
                    .getString(context.contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)
                    .orEmpty().contains(shortName)
            return when {
                selected -> Diagnostic("ime", "Selected keyboard", Status.OK, "ZenithBoard is the active keyboard")
                enabled -> Diagnostic("ime", "Selected keyboard", Status.WARNING, "Enabled but not selected; switch in the system picker")
                else -> Diagnostic("ime", "Selected keyboard", Status.WARNING, "Not enabled yet; see the setup screen")
            }
        }

        private companion object {
            const val MIN_DICTIONARY_WORDS = 100_000
            const val MIN_FREE_BYTES = 10L * 1024 * 1024
        }
    }
