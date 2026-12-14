package app.zenithboard.settings

/** Where speech is turned into text. AUTO prefers the device and only then the cloud. */
enum class VoiceProcessingMode { AUTO, ON_DEVICE, CLOUD }

/**
 * Everything the user can configure. Values are immutable snapshots; the repository is the
 * only component allowed to write them, and every write goes through a suspend setter.
 *
 * API keys never appear here in plain text: [voiceApiKey] and friends are sealed by
 * [SecretStore] and only opened for the moment a request is built.
 */
data class UserSettings(
    val themePresetId: String = ThemePresets.DEFAULT_ID,
    val customThemeJson: String? = null,
    val dynamicColor: Boolean = false,
    val iconPackId: String = IconPackIds.DEFAULT,
    /** Slot name to ARGB colour; a slot present here wins over the chosen theme. */
    val colorOverrides: Map<String, Long> = emptyMap(),
    /** Local-Only: no network at all, for any feature. */
    val localOnly: Boolean = false,
    /** Lets cloud processing run even when the edited field is incognito. */
    val cloudInIncognito: Boolean = false,
    val voiceMode: VoiceProcessingMode = VoiceProcessingMode.AUTO,
    val proxyUrl: String? = null,
    val voiceApiKey: String? = null,
    val translationApiKey: String? = null,
    val gifApiKey: String? = null,
) {
    val isProxyConfigured: Boolean
        get() = !proxyUrl.isNullOrBlank()
}

/** Identifiers of the bundled theme presets; the definitions themselves live in :core. */
object ThemePresets {
    const val DEFAULT_ID = "stock_light"
}

/** Identifiers of the bundled icon packs (implemented in :ui). */
object IconPackIds {
    const val DEFAULT = "outline"
    const val FILLED = "filled"
}
