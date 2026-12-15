package app.zenithboard.languages

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import app.zenithboard.ime.PackInstaller
import app.zenithboard.packs.InstalledPack
import app.zenithboard.packs.LanguagePackManager
import app.zenithboard.packs.PackDownloadWorker
import app.zenithboard.packs.PackEntry
import app.zenithboard.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Bridges the Language Store screen with the pack pipeline and the live dictionary. */
@HiltViewModel
class LanguagesViewModel
    @Inject
    constructor(
        private val manager: LanguagePackManager,
        private val settings: SettingsRepository,
        @ApplicationContext private val context: Context,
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

        private val workManager = WorkManager.getInstance(context)

        init {
            refresh()
            observePackWork()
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

        /**
         * Queues the download with WorkManager: it survives the screen, waits for a
         * network on its own and retries with backoff; the worker also hot-loads the
         * words into the live dictionary when the install lands.
         */
        fun install(entry: PackEntry) {
            PackDownloadWorker.enqueue(context, entry)
            _state.update { it?.copy(busy = true, message = null) }
        }

        /** Tracks the queued downloads so the store reflects them without polling. */
        private fun observePackWork() {
            viewModelScope.launch {
                workManager.getWorkInfosByTagFlow(PackDownloadWorker.TAG).collect { infos ->
                    val running = infos.any { !it.state.isFinished }
                    val failure = infos.lastOrNull { it.state == WorkInfo.State.FAILED }
                    _state.update {
                        it?.copy(
                            busy = running,
                            message = failure?.outputData?.getString(PackDownloadWorker.KEY_ERROR),
                        )
                    }
                    if (infos.isNotEmpty() && !running) refresh()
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
