package app.zenithboard.languages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zenithboard.engine.FileDictionarySource
import app.zenithboard.engine.PredictiveEngine
import app.zenithboard.ime.PackInstaller
import app.zenithboard.packs.InstalledPack
import app.zenithboard.packs.LanguagePackManager
import app.zenithboard.packs.PackEntry
import app.zenithboard.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Bridges the Language Store screen with the pack manager and the live dictionary. */
@HiltViewModel
class LanguagesViewModel
    @Inject
    constructor(
        private val manager: LanguagePackManager,
        private val settings: SettingsRepository,
        private val engine: PredictiveEngine,
    ) : ViewModel() {

        data class StoreState(
            val available: List<PackEntry> = emptyList(),
            val installed: List<InstalledPack> = emptyList(),
            val activeId: String = PackInstaller.BUILTIN_ID,
            val busy: Boolean = false,
            val message: String? = null,
        )

        private val _state = MutableStateFlow<StoreState?>(null)
        val state: StateFlow<StoreState?> = _state.asStateFlow()

        init {
            refresh()
        }

        fun refresh() {
            viewModelScope.launch {
                val current = settings.current()
                _state.value =
                    StoreState(
                        available = manager.availablePacks(),
                        installed = manager.installedPacks(),
                        activeId = current.activeLanguagePackId,
                    )
            }
        }

        fun install(entry: PackEntry) {
            viewModelScope.launch {
                _state.update { it?.copy(busy = true, message = null) }
                val result =
                    runCatching {
                        val installed = manager.install(entry)
                        // Hot-load: the words join the live trie without any restart.
                        engine.installDictionary(FileDictionarySource(installed.dictionaryFile()))
                        installed
                    }
                _state.update {
                    result.fold(
                        onSuccess = {
                                pack ->
                            it?.copy(busy = false, installed = manager.installedPacks().let { _ -> it.installed + pack })
                        },
                        onFailure = { failure -> it?.copy(busy = false, message = failure.message ?: "The download failed") },
                    )
                }
            }
        }

        fun activate(packId: String) {
            viewModelScope.launch {
                settings.setActiveLanguagePack(packId)
                refresh()
            }
        }

        fun uninstall(packId: String) {
            viewModelScope.launch {
                manager.uninstall(packId)
                if (settings.current().activeLanguagePackId == packId) settings.setActiveLanguagePack(PackInstaller.BUILTIN_ID)
                refresh()
            }
        }
    }
