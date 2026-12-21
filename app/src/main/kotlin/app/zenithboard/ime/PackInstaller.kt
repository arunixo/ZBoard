package app.zenithboard.ime

import android.content.Context
import app.zenithboard.core.layout.LanguagePack
import app.zenithboard.core.layout.LanguagePackParser
import app.zenithboard.engine.FileDictionarySource
import app.zenithboard.engine.PredictiveEngine
import app.zenithboard.packs.LanguagePackManager
import app.zenithboard.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Loads the words of installed language packs — and of an imported personal dictionary —
 * into the live engine, and resolves the layout pack the view should draw. Both happen
 * without any restart: the trie takes new words while the keyboard is running.
 */
@Singleton
class PackInstaller
    @Inject
    constructor(
        private val engine: PredictiveEngine,
        private val manager: LanguagePackManager,
        private val settings: SettingsRepository,
        @ApplicationContext context: Context,
    ) {

        private val importedDictionary = File(context.filesDir, "imported-dictionary.txt")

        /** Idempotent: safe to call at service start-up and again before every check. */
        suspend fun warmUp() {
            for (pack in manager.installedPacks()) {
                runCatching { engine.installDictionary(FileDictionarySource(pack.dictionaryFile())) }
            }
            runCatching { engine.installDictionary(FileDictionarySource(importedDictionary)) }
        }

        /** Every pack the globe key can cycle through, bundled English first. */
        suspend fun installedPackIds(): List<String> =
            listOf(BUILTIN_ID) + manager.installedPacks().map { it.id }

        /** The active pack's layout, or null for the bundled English layout. */
        suspend fun activePack(): LanguagePack? {
            val id = settings.current().activeLanguagePackId
            if (id == BUILTIN_ID) return null
            val pack = manager.installedPacks().firstOrNull { it.id == id } ?: return null
            val layout = pack.layoutFile() ?: return null
            return runCatching { LanguagePackParser.parse(layout.readText()) }.getOrNull()
        }

        companion object {
            /** The bundled English layout's id; anything else resolves through [LanguagePackManager]. */
            const val BUILTIN_ID = "en_US"
        }
    }
