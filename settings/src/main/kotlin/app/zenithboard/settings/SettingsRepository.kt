package app.zenithboard.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.zenithboard.core.di.IoDispatcher
import app.zenithboard.core.layout.OneHandedSide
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

        suspend fun setTheme(
            presetId: String,
            customThemeJson: String?,
            dynamicColor: Boolean,
            overrides: Map<String, Long>,
        ) {
            store.edit { prefs ->
                prefs[Keys.THEME_PRESET] = presetId
                if (customThemeJson == null) prefs.remove(Keys.CUSTOM_THEME) else prefs[Keys.CUSTOM_THEME] = customThemeJson
                prefs[Keys.DYNAMIC_COLOR] = dynamicColor
                prefs[Keys.COLOR_OVERRIDES] = encodeOverrides(overrides)
            }
        }

        suspend fun setIconPack(iconPackId: String) {
            store.edit { it[Keys.ICON_PACK] = iconPackId }
        }

        suspend fun setLocalOnly(enabled: Boolean) {
            store.edit { it[Keys.LOCAL_ONLY] = enabled }
        }

        suspend fun setCloudInIncognito(enabled: Boolean) {
            store.edit { it[Keys.CLOUD_INCOGNITO] = enabled }
        }

        suspend fun setVoiceMode(mode: VoiceProcessingMode) {
            store.edit { it[Keys.VOICE_MODE] = mode.name }
        }

        suspend fun setProxyUrl(proxyUrl: String?) {
            store.edit { prefs ->
                if (proxyUrl.isNullOrBlank()) prefs.remove(Keys.PROXY_URL) else prefs[Keys.PROXY_URL] = proxyUrl.trim()
            }
        }

        suspend fun setApiKey(
            kind: ApiKeyKind,
            value: String?,
        ) {
            store.edit { prefs ->
                val key = when (kind) {
                    ApiKeyKind.VOICE -> Keys.VOICE_API_KEY
                    ApiKeyKind.TRANSLATION -> Keys.TRANSLATION_API_KEY
                    ApiKeyKind.GIF -> Keys.GIF_API_KEY
                }
                val sealed = secrets.seal(value?.takeIf { it.isNotBlank() })
                if (sealed == null) prefs.remove(key) else prefs[key] = sealed
            }
        }

        suspend fun setDeveloperMode(enabled: Boolean) {
            store.edit { it[Keys.DEVELOPER_MODE] = enabled }
        }

        suspend fun setOneHanded(side: OneHandedSide) {
            store.edit { it[Keys.ONE_HANDED] = side.name }
        }

        suspend fun setHapticsEnabled(enabled: Boolean) {
            store.edit { it[Keys.HAPTICS] = enabled }
        }

        suspend fun setLauncherIconVisible(visible: Boolean) {
            store.edit { it[Keys.LAUNCHER_ICON_VISIBLE] = visible }
        }

        suspend fun setNumberRow(enabled: Boolean) {
            store.edit { it[Keys.NUMBER_ROW] = enabled }
        }

        suspend fun setGlideEnabled(enabled: Boolean) {
            store.edit { it[Keys.GLIDE_ENABLED] = enabled }
        }

        suspend fun setKeyHeightScale(scale: Float) {
            store.edit { it[Keys.KEY_HEIGHT_SCALE] = scale }
        }

        suspend fun setTextScale(scale: Float) {
            store.edit { it[Keys.TEXT_SCALE] = scale }
        }

        suspend fun setSplitEnabled(enabled: Boolean) {
            store.edit { it[Keys.SPLIT_ENABLED] = enabled }
        }

        suspend fun setSplitFraction(fraction: Float) {
            store.edit { it[Keys.SPLIT_FRACTION] = fraction.coerceIn(0.3f, 0.7f) }
        }

        suspend fun setKeyGapScale(scale: Float) {
            store.edit { it[Keys.KEY_GAP_SCALE] = scale }
        }

        suspend fun setContactSuggestions(enabled: Boolean) {
            store.edit { it[Keys.CONTACT_SUGGESTIONS] = enabled }
        }

        suspend fun setAutoCapitalize(enabled: Boolean) {
            store.edit { it[Keys.AUTO_CAPITALIZE] = enabled }
        }

        suspend fun setSuggestionsEnabled(enabled: Boolean) {
            store.edit { it[Keys.SUGGESTIONS_ENABLED] = enabled }
        }

        suspend fun setNextWordSuggestions(enabled: Boolean) {
            store.edit { it[Keys.NEXT_WORD_SUGGESTIONS] = enabled }
        }

        suspend fun setTextToEmoji(enabled: Boolean) {
            store.edit { it[Keys.TEXT_TO_EMOJI] = enabled }
        }

        suspend fun setEmojiSize(size: Float) {
            store.edit { it[Keys.EMOJI_SIZE] = size.coerceIn(0.7f, 1.6f) }
        }

        suspend fun setLanguageSwitchKey(enabled: Boolean) {
            store.edit { it[Keys.LANGUAGE_SWITCH_KEY] = enabled }
        }

        suspend fun setClipboardSuggestions(enabled: Boolean) {
            store.edit { it[Keys.CLIPBOARD_SUGGESTIONS] = enabled }
        }

        suspend fun setEmojiFastRow(enabled: Boolean) {
            store.edit { it[Keys.EMOJI_FAST_ROW] = enabled }
        }

        suspend fun setEmojiInSymbols(enabled: Boolean) {
            store.edit { it[Keys.EMOJI_IN_SYMBOLS] = enabled }
        }

        suspend fun setGlideTrail(enabled: Boolean) {
            store.edit { it[Keys.GLIDE_TRAIL] = enabled }
        }

        suspend fun setGlideDelete(enabled: Boolean) {
            store.edit { it[Keys.GLIDE_DELETE] = enabled }
        }

        suspend fun setGlideCursor(enabled: Boolean) {
            store.edit { it[Keys.GLIDE_CURSOR] = enabled }
        }

        /** The whole configuration as portable JSON — the "Backup settings" file. */
        suspend fun exportSettings(): String = SettingsBackup.toJson(current())

        /**
         * Restores a backup file. Unknown fields are ignored, missing ones keep their
         * defaults, and API keys are never touched: they stay as they are on this
         * device (see [SettingsBackup]).
         */
        suspend fun importSettings(json: String) {
            val restored = SettingsBackup.fromJson(json)
            store.edit { prefs ->
                prefs[Keys.THEME_PRESET] = restored.themePresetId
                if (restored.customThemeJson == null) {
                    prefs.remove(Keys.CUSTOM_THEME)
                } else {
                    prefs[Keys.CUSTOM_THEME] = restored.customThemeJson
                }
                prefs[Keys.DYNAMIC_COLOR] = restored.dynamicColor
                prefs[Keys.ICON_PACK] = restored.iconPackId
                prefs[Keys.COLOR_OVERRIDES] = encodeOverrides(restored.colorOverrides)
                prefs[Keys.LOCAL_ONLY] = restored.localOnly
                prefs[Keys.CLOUD_INCOGNITO] = restored.cloudInIncognito
                prefs[Keys.VOICE_MODE] = restored.voiceMode.name
                if (restored.proxyUrl == null) {
                    prefs.remove(Keys.PROXY_URL)
                } else {
                    prefs[Keys.PROXY_URL] = restored.proxyUrl
                }
                prefs[Keys.DEVELOPER_MODE] = restored.developerMode
                prefs[Keys.ONE_HANDED] = restored.oneHanded.name
                prefs[Keys.TRANSLATION_ENABLED] = restored.translationEnabled
                prefs[Keys.TRANSLATION_TARGET] = restored.translationTargetLanguage
                prefs[Keys.ACTIVE_PACK] = restored.activeLanguagePackId
                if (restored.languagePackCdnUrl == null) {
                    prefs.remove(Keys.PACK_CDN)
                } else {
                    prefs[Keys.PACK_CDN] = restored.languagePackCdnUrl
                }
                if (restored.packageProfiles.isEmpty()) {
                    prefs.remove(Keys.PACKAGE_PROFILES)
                } else {
                    prefs[Keys.PACKAGE_PROFILES] = encodeProfiles(restored.packageProfiles)
                }
                prefs[Keys.HAPTICS] = restored.hapticsEnabled
                prefs[Keys.LAUNCHER_ICON_VISIBLE] = restored.launcherIconVisible
                prefs[Keys.NUMBER_ROW] = restored.numberRow
                prefs[Keys.GLIDE_ENABLED] = restored.glideEnabled
                prefs[Keys.KEY_HEIGHT_SCALE] = restored.keyHeightScale
                prefs[Keys.TEXT_SCALE] = restored.textScale
                prefs[Keys.SPLIT_ENABLED] = restored.splitEnabled
                prefs[Keys.SPLIT_FRACTION] = restored.splitFraction
                prefs[Keys.KEY_GAP_SCALE] = restored.keyGapScale
            }
        }

        suspend fun setTranslationEnabled(enabled: Boolean) {
            store.edit { it[Keys.TRANSLATION_ENABLED] = enabled }
        }

        suspend fun setTranslationTargetLanguage(language: String) {
            store.edit { it[Keys.TRANSLATION_TARGET] = language.trim().lowercase() }
        }

        suspend fun setActiveLanguagePack(packId: String) {
            store.edit { it[Keys.ACTIVE_PACK] = packId }
        }

        suspend fun setLanguagePackCdnUrl(url: String?) {
            store.edit { prefs ->
                if (url.isNullOrBlank()) prefs.remove(Keys.PACK_CDN) else prefs[Keys.PACK_CDN] = url.trim()
            }
        }

        /** Applies one app-by-app privacy override; a null profile clears it. */
        suspend fun setPackageProfile(
            packageName: String,
            profileId: String?,
        ) {
            store.edit { prefs ->
                val current = decodeProfiles(prefs[Keys.PACKAGE_PROFILES]).toMutableMap()
                if (profileId == null) current.remove(packageName) else current[packageName] = profileId
                if (current.isEmpty()) prefs.remove(Keys.PACKAGE_PROFILES) else prefs[Keys.PACKAGE_PROFILES] = encodeProfiles(current)
            }
        }

        private suspend fun Preferences.toSettings(): UserSettings =
            toCoreSettings().copy(
                autoCapitalize = this[Keys.AUTO_CAPITALIZE] ?: true,
                suggestionsEnabled = this[Keys.SUGGESTIONS_ENABLED] ?: true,
                nextWordSuggestions = this[Keys.NEXT_WORD_SUGGESTIONS] ?: true,
                textToEmoji = this[Keys.TEXT_TO_EMOJI] ?: true,
                emojiSize = this[Keys.EMOJI_SIZE] ?: 1f,
                languageSwitchKey = this[Keys.LANGUAGE_SWITCH_KEY] ?: true,
                clipboardSuggestions = this[Keys.CLIPBOARD_SUGGESTIONS] ?: true,
                emojiFastRow = this[Keys.EMOJI_FAST_ROW] ?: false,
                emojiInSymbols = this[Keys.EMOJI_IN_SYMBOLS] ?: true,
                glideTrail = this[Keys.GLIDE_TRAIL] ?: true,
                glideDelete = this[Keys.GLIDE_DELETE] ?: true,
                glideCursor = this[Keys.GLIDE_CURSOR] ?: true,
            )

        /** The bulk of the mapping; the six newest fields live in [toSettings]. */
        private suspend fun Preferences.toCoreSettings(): UserSettings {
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
                developerMode = this[Keys.DEVELOPER_MODE] ?: false,
                oneHanded = runCatching { OneHandedSide.valueOf(this[Keys.ONE_HANDED] ?: "") }
                    .getOrDefault(OneHandedSide.NONE),
                hapticsEnabled = this[Keys.HAPTICS] ?: true,
                launcherIconVisible = this[Keys.LAUNCHER_ICON_VISIBLE] ?: true,
                numberRow = this[Keys.NUMBER_ROW] ?: false,
                glideEnabled = this[Keys.GLIDE_ENABLED] ?: true,
                keyHeightScale = this[Keys.KEY_HEIGHT_SCALE] ?: 1f,
                textScale = this[Keys.TEXT_SCALE] ?: 1f,
                splitEnabled = this[Keys.SPLIT_ENABLED] ?: false,
                splitFraction = this[Keys.SPLIT_FRACTION] ?: 0.5f,
                keyGapScale = this[Keys.KEY_GAP_SCALE] ?: 1f,
                contactSuggestions = this[Keys.CONTACT_SUGGESTIONS] ?: false,
                translationEnabled = this[Keys.TRANSLATION_ENABLED] ?: false,
                translationTargetLanguage = this[Keys.TRANSLATION_TARGET] ?: "en",
                activeLanguagePackId = this[Keys.ACTIVE_PACK] ?: "en_US",
                languagePackCdnUrl = this[Keys.PACK_CDN],
                packageProfiles = decodeProfiles(this[Keys.PACKAGE_PROFILES]),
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

        /** Package name to PrivacyProfile id, persisted as "package=profile" pairs. */
        private fun encodeProfiles(profiles: Map<String, String>): String =
            profiles.entries.joinToString(",") { "${it.key}=${it.value}" }

        private fun decodeProfiles(raw: String?): Map<String, String> {
            if (raw.isNullOrBlank()) return emptyMap()
            return raw.split(',')
                .mapNotNull { entry ->
                    val separator = entry.indexOf('=')
                    if (separator <= 0) return@mapNotNull null
                    entry.substring(0, separator) to entry.substring(separator + 1)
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
            val DEVELOPER_MODE = booleanPreferencesKey("developer_mode")
            val ONE_HANDED = stringPreferencesKey("one_handed")
            val TRANSLATION_ENABLED = booleanPreferencesKey("translation_enabled")
            val TRANSLATION_TARGET = stringPreferencesKey("translation_target")
            val ACTIVE_PACK = stringPreferencesKey("active_language_pack")
            val PACK_CDN = stringPreferencesKey("language_pack_cdn")
            val PACKAGE_PROFILES = stringPreferencesKey("package_profiles")
            val HAPTICS = booleanPreferencesKey("haptics_enabled")
            val LAUNCHER_ICON_VISIBLE = booleanPreferencesKey("launcher_icon_visible")
            val NUMBER_ROW = booleanPreferencesKey("number_row")
            val GLIDE_ENABLED = booleanPreferencesKey("glide_enabled")
            val KEY_HEIGHT_SCALE = floatPreferencesKey("key_height_scale")
            val TEXT_SCALE = floatPreferencesKey("text_scale")
            val SPLIT_ENABLED = booleanPreferencesKey("split_enabled")
            val SPLIT_FRACTION = floatPreferencesKey("split_fraction")
            val KEY_GAP_SCALE = floatPreferencesKey("key_gap_scale")
            val CONTACT_SUGGESTIONS = booleanPreferencesKey("contact_suggestions")
            val AUTO_CAPITALIZE = booleanPreferencesKey("auto_capitalize")
            val SUGGESTIONS_ENABLED = booleanPreferencesKey("suggestions_enabled")
            val NEXT_WORD_SUGGESTIONS = booleanPreferencesKey("next_word_suggestions")
            val TEXT_TO_EMOJI = booleanPreferencesKey("text_to_emoji")
            val EMOJI_SIZE = floatPreferencesKey("emoji_size")
            val LANGUAGE_SWITCH_KEY = booleanPreferencesKey("language_switch_key")
            val CLIPBOARD_SUGGESTIONS = booleanPreferencesKey("clipboard_suggestions")
            val EMOJI_FAST_ROW = booleanPreferencesKey("emoji_fast_row")
            val EMOJI_IN_SYMBOLS = booleanPreferencesKey("emoji_in_symbols")
            val GLIDE_TRAIL = booleanPreferencesKey("glide_trail")
            val GLIDE_DELETE = booleanPreferencesKey("glide_delete")
            val GLIDE_CURSOR = booleanPreferencesKey("glide_cursor")
        }
    }

/** The three cloud services a user may bring a key for. */
enum class ApiKeyKind { VOICE, TRANSLATION, GIF }
