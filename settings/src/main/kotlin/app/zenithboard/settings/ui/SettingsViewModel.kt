package app.zenithboard.settings.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zenithboard.core.theme.ThemePresets
import app.zenithboard.settings.ApiKeyKind
import app.zenithboard.settings.IconPackIds
import app.zenithboard.settings.SettingsRepository
import app.zenithboard.settings.UserSettings
import app.zenithboard.settings.VoiceProcessingMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Bridges the settings screen and [SettingsRepository]; every change is applied immediately. */
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val repository: SettingsRepository,
    ) : ViewModel() {

        val settings: StateFlow<UserSettings?> = repository.settings
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

        fun setLocalOnly(enabled: Boolean) = viewModelScope.launch { repository.setLocalOnly(enabled) }

        fun setCloudInIncognito(enabled: Boolean) = viewModelScope.launch { repository.setCloudInIncognito(enabled) }

        fun setVoiceMode(mode: VoiceProcessingMode) = viewModelScope.launch { repository.setVoiceMode(mode) }

        fun setIconPack(iconPackId: String) = viewModelScope.launch { repository.setIconPack(iconPackId) }

        fun setThemePreset(presetId: String) = viewModelScope.launch {
            val current = repository.current()
            repository.setTheme(presetId, current.customThemeJson, current.dynamicColor, current.colorOverrides)
        }

        fun setDynamicColor(enabled: Boolean) = viewModelScope.launch {
            val current = repository.current()
            repository.setTheme(current.themePresetId, current.customThemeJson, enabled, current.colorOverrides)
        }

        /** @return true when the address was accepted and saved. */
        suspend fun setProxyUrl(proxyUrl: String): Boolean = try {
            repository.setProxyUrl(proxyUrl)
            true
        } catch (rejected: IllegalArgumentException) {
            false
        }

        suspend fun setApiKey(kind: ApiKeyKind, value: String) = repository.setApiKey(kind, value)

        companion object {
            const val CUSTOM_THEME_ID = "custom"
            val THEME_CHOICES: List<Pair<String, String>> =
                listOf(CUSTOM_THEME_ID to "Custom") + ThemePresets.ALL.map { it.id to it.name }
            val ICON_PACK_CHOICES: List<Pair<String, String>> =
                listOf(IconPackIds.DEFAULT to "Outline", IconPackIds.FILLED to "Filled")
        }
    }
