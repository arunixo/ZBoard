package app.zenithboard.settings.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zenithboard.core.layout.OneHandedSide
import app.zenithboard.core.theme.ThemeDefinition
import app.zenithboard.core.theme.ThemePresets
import app.zenithboard.settings.ApiKeyKind
import app.zenithboard.settings.IconPackIds
import app.zenithboard.settings.SettingsRepository
import app.zenithboard.settings.UserSettings
import app.zenithboard.settings.VoiceProcessingMode
import app.zenithboard.settings.themestore.ThemeCatalog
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

        /** Applies an imported pack theme exactly like the online store does — no other setting moves. */
        fun applyCustomTheme(theme: ThemeDefinition) = viewModelScope.launch {
            val current = repository.current()
            repository.setTheme(
                CUSTOM_THEME_ID,
                ThemeCatalog.write(theme),
                current.dynamicColor,
                current.colorOverrides,
            )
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

        fun setDeveloperMode(enabled: Boolean) = viewModelScope.launch { repository.setDeveloperMode(enabled) }
        fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch { repository.setHapticsEnabled(enabled) }

        fun setLauncherIconVisible(visible: Boolean) = viewModelScope.launch {
            repository.setLauncherIconVisible(visible)
        }

        fun setNumberRow(enabled: Boolean) = viewModelScope.launch { repository.setNumberRow(enabled) }

        fun setGlideEnabled(enabled: Boolean) = viewModelScope.launch { repository.setGlideEnabled(enabled) }

        fun setKeyHeightScale(scale: Float) = viewModelScope.launch { repository.setKeyHeightScale(scale) }

        fun setTextScale(scale: Float) = viewModelScope.launch { repository.setTextScale(scale) }

        fun setSplitEnabled(enabled: Boolean) = viewModelScope.launch { repository.setSplitEnabled(enabled) }

        fun setSplitFraction(fraction: Float) = viewModelScope.launch { repository.setSplitFraction(fraction) }

        fun setKeyGapScale(scale: Float) = viewModelScope.launch { repository.setKeyGapScale(scale) }

        fun setContactSuggestions(enabled: Boolean) = viewModelScope.launch { repository.setContactSuggestions(enabled) }

        fun setAutoCapitalize(enabled: Boolean) = viewModelScope.launch { repository.setAutoCapitalize(enabled) }

        fun setSuggestionsEnabled(enabled: Boolean) = viewModelScope.launch { repository.setSuggestionsEnabled(enabled) }

        fun setNextWordSuggestions(enabled: Boolean) = viewModelScope.launch { repository.setNextWordSuggestions(enabled) }

        fun setTextToEmoji(enabled: Boolean) = viewModelScope.launch { repository.setTextToEmoji(enabled) }

        fun setEmojiSize(size: Float) = viewModelScope.launch { repository.setEmojiSize(size) }

        fun setLanguageSwitchKey(enabled: Boolean) = viewModelScope.launch { repository.setLanguageSwitchKey(enabled) }

        fun setClipboardSuggestions(enabled: Boolean) = viewModelScope.launch { repository.setClipboardSuggestions(enabled) }

        fun setEmojiFastRow(enabled: Boolean) = viewModelScope.launch { repository.setEmojiFastRow(enabled) }

        fun setEmojiInSymbols(enabled: Boolean) = viewModelScope.launch { repository.setEmojiInSymbols(enabled) }

        fun setGlideTrail(enabled: Boolean) = viewModelScope.launch { repository.setGlideTrail(enabled) }

        fun setGlideDelete(enabled: Boolean) = viewModelScope.launch { repository.setGlideDelete(enabled) }

        fun setGlideCursor(enabled: Boolean) = viewModelScope.launch { repository.setGlideCursor(enabled) }

        /** The backup file body; run from a settings-screen coroutine. */
        suspend fun exportSettings(): String = repository.exportSettings()

        /** Restores a picked backup file; false means the document was not valid JSON. */
        suspend fun importSettings(json: String): Boolean =
            runCatching { repository.importSettings(json) }.isSuccess

        fun setOneHanded(side: OneHandedSide) = viewModelScope.launch { repository.setOneHanded(side) }

        fun setTranslationEnabled(enabled: Boolean) = viewModelScope.launch { repository.setTranslationEnabled(enabled) }

        fun setTranslationTargetLanguage(language: String) = viewModelScope.launch {
            repository.setTranslationTargetLanguage(language)
        }

        fun setActiveLanguagePack(packId: String) = viewModelScope.launch { repository.setActiveLanguagePack(packId) }

        suspend fun setLanguagePackCdn(url: String) = repository.setLanguagePackCdnUrl(url)

        companion object {
            const val CUSTOM_THEME_ID = "custom"
            val THEME_CHOICES: List<Pair<String, String>> =
                listOf("system_auto" to "System auto", CUSTOM_THEME_ID to "Custom") +
                    ThemePresets.ALL.map { it.id to it.name }
            val ICON_PACK_CHOICES: List<Pair<String, String>> =
                listOf(IconPackIds.DEFAULT to "Outline", IconPackIds.FILLED to "Filled")
            val ONE_HANDED_CHOICES: List<Pair<String, OneHandedSide>> =
                listOf("Off" to OneHandedSide.NONE, "Left" to OneHandedSide.LEFT, "Right" to OneHandedSide.RIGHT)
            val LANGUAGE_CHOICES: List<Pair<String, String>> =
                listOf("English" to "en", "Bengali" to "bn")
        }
    }
