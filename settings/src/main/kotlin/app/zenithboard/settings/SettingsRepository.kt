package app.zenithboard.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.zenithboard.core.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The only writer of user settings. Preferences live in DataStore (app-private storage,
 * backup disabled in the manifest); API keys pass through [SecretStore] first.
 */
@Singleton
class SettingsRepository
    @Inject
    constructor(
        private val store: DataStore<Preferences>,
        private val secrets: SecretStore,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) {

        val settings: Flow<UserSettings> = store.data
            .map { it.toSettings() }
            .flowOn(io)

        suspend fun current(): UserSettings = settings.first()

        suspend fun setTheme(presetId: String, customThemeJson: String?, dynamicColor: Boolean, overrides: Map<String, Long>) =
            store.edit { prefs ->
                prefs[Keys.THEME_PRESET] = presetId
                if (customThemeJson == null) prefs.remove(Keys.CUSTOM_THEME) else prefs[Keys.CUSTOM_THEME] = customThemeJson
                prefs[Keys.DYNAMIC_COLOR] = dynamicColor
                prefs[Keys.COLOR_OVERRIDES] = encodeOverrides(overrides)
            }

        suspend fun setIconPack(iconPackId: String) = store.edit { it[Keys.ICON_PACK] = iconPackId }

        suspend fun setLocalOnly(enabled: Boolean) = store.edit { it[Keys.LOCAL_ONLY] = enabled }

        suspend fun setCloudInIncognito(enabled: Boolean) = store.edit { it[Keys.CLOUD_INCOGNITO] = enabled }

        suspend fun setVoiceMode(mode: VoiceProcessingMode) = store.edit { it[Keys.VOICE_MODE] = mode.name }

        suspend fun setProxyUrl(proxyUrl: String?) = store.edit { prefs ->
            if (proxyUrl.isNullOrBlank()) prefs.remove(Keys.PROXY_URL) else prefs[Keys.PROXY_URL] = proxyUrl.trim()
        }

        suspend fun setApiKey(kind: ApiKeyKind, value: String?) = store.edit { prefs ->
            val key = when (kind) {
                ApiKeyKind.VOICE -> Keys.VOICE_API_KEY
                ApiKeyKind.TRANSLATION -> Keys.TRANSLATION_API_KEY
                ApiKeyKind.GIF -> Keys.GIF_API_KEY
            }
            val sealed = secrets.seal(value?.takeIf { it.isNotBlank() })
            if (sealed == null) prefs.remove(key) else prefs[key] = sealed
        }

        private suspend fun Preferences.toSettings(): UserSettings {
            val proxy = this[Keys.PROXY_URL]
            return UserSettings(
                themePresetId = this[Keys.THEME_PRESET] ?: ThemePresets.DEFAULT_ID,
                customThemeJson = this[Keys.CUSTOM_THEME],
                dynamicColor = this[Keys.DYNAMIC_COLOR] ?: false,
                iconPackId = this[Keys.ICON_PACK] ?: IconPackIds.DEFAULT,
                colorOverrides = decodeOverrides(this[Keys.COLOR_OVERRIDES]),
                localOnly = this[Keys.LOCAL_ONLY] ?: false,
                cloudInIncognito = this[Keys.CLOUD_INCOGNITO] ?: false,
                voiceMode = runCatching { VoiceProcessingMode.valueOf(this[Keys.VOICE_MODE] ?: "") }
                    .getOrDefault(VoiceProcessingMode.AUTO),
                proxyUrl = proxy,
                voiceApiKey = secrets.unseal(this[Keys.VOICE_API_KEY]),
                translationApiKey = secrets.unseal(this[Keys.TRANSLATION_API_KEY]),
                gifApiKey = secrets.unseal(this[Keys.GIF_API_KEY]),
            )
        }

        private fun encodeOverrides(overrides: Map<String, Long>): String =
            overrides.entries.joinToString(",") { "${it.key}=${java.lang.Long.toHexString(it.value)}" }

        private fun decodeOverrides(raw: String?): Map<String, Long> {
            if (raw.isNullOrBlank()) return emptyMap()
            return raw.split(',')
                .mapNotNull { entry ->
                    val separator = entry.indexOf('=')
                    if (separator <= 0) return@mapNotNull null
                    val slot = entry.substring(0, separator)
                    val color = entry.substring(separator + 1).toLongOrNull(16) ?: return@mapNotNull null
                    slot to color
                }
                .toMap()
        }

        private object Keys {
            val THEME_PRESET = stringPreferencesKey("theme_preset")
            val CUSTOM_THEME = stringPreferencesKey("custom_theme_json")
            val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
            val ICON_PACK = stringPreferencesKey("icon_pack")
            val COLOR_OVERRIDES = stringPreferencesKey("color_overrides")
            val LOCAL_ONLY = booleanPreferencesKey("local_only")
            val CLOUD_INCOGNITO = booleanPreferencesKey("cloud_in_incognito")
            val VOICE_MODE = stringPreferencesKey("voice_mode")
            val PROXY_URL = stringPreferencesKey("proxy_url")
            val VOICE_API_KEY = stringPreferencesKey("voice_api_key")
            val TRANSLATION_API_KEY = stringPreferencesKey("translation_api_key")
            val GIF_API_KEY = stringPreferencesKey("gif_api_key")
        }
    }

/** The three cloud services a user may bring a key for. */
enum class ApiKeyKind { VOICE, TRANSLATION, GIF }
