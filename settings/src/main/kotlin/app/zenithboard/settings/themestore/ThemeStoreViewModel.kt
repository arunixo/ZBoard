package app.zenithboard.settings.themestore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zenithboard.core.theme.ThemeDefinition
import app.zenithboard.settings.SettingsRepository
import app.zenithboard.settings.UserSettings
import app.zenithboard.settings.ui.SettingsViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Loads the theme catalogue and applies a chosen theme as the user's custom theme. */
@HiltViewModel
class ThemeStoreViewModel
    @Inject
    constructor(
        private val client: ThemeStoreClient,
        private val repository: SettingsRepository,
    ) : ViewModel() {

        val settings: StateFlow<UserSettings?> = repository.settings
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

        private val _state = MutableStateFlow<State>(State.Loading)
        val state: StateFlow<State> = _state

        init {
            refresh()
        }

        fun refresh() = viewModelScope.launch {
            _state.value = State.Loading
            _state.value = State.Ready(client.load())
        }

        /**
         * Saves the store theme as the custom theme, exactly as ThemeManager reads it
         * back: preset id "custom" plus the theme JSON. Dynamic colour and per-slot
         * overrides the user already chose stay untouched, so applying a store theme
         * never silently discards another setting.
         */
        fun apply(theme: ThemeDefinition) = viewModelScope.launch {
            val current = repository.current()
            repository.setTheme(
                SettingsViewModel.CUSTOM_THEME_ID,
                ThemeCatalog.write(theme),
                current.dynamicColor,
                current.colorOverrides,
            )
        }

        /** The store theme currently in effect, if any. */
        fun appliedId(settings: UserSettings?): String? = ThemeCatalog.storedThemeId(settings?.customThemeJson)

        sealed interface State {
            data object Loading : State

            data class Ready(val result: ThemeStoreClient.Result) : State
        }
    }
