package app.zenithboard.settings

import app.zenithboard.core.json.JsonValue
import app.zenithboard.core.json.MiniJson
import app.zenithboard.core.json.opt
import app.zenithboard.core.json.optBool
import app.zenithboard.core.json.optString
import app.zenithboard.core.json.optStringOr

/**
 * A portable JSON snapshot of [UserSettings]: what "Backup settings" writes and
 * "Restore settings" reads. API keys are deliberately absent — they are sealed with
 * device-bound key material by [SecretStore] and would mean nothing anywhere else;
 * a restore never touches the stored keys. Unknown fields are ignored and missing
 * ones keep their defaults, so a backup from a newer version still restores.
 */
object SettingsBackup {
    private const val VERSION = 1

    fun toJson(settings: UserSettings): String {
        val fields =
            buildMap {
                put("version", JsonValue.Num(VERSION.toString()))
                put("themePresetId", JsonValue.Str(settings.themePresetId))
                put("customThemeJson", settings.customThemeJson?.let { JsonValue.Str(it) } ?: JsonValue.Null)
                put("dynamicColor", JsonValue.Bool(settings.dynamicColor))
                put("iconPackId", JsonValue.Str(settings.iconPackId))
                put(
                    "colorOverrides",
                    JsonValue.Obj(settings.colorOverrides.mapValues { JsonValue.Num(it.value.toString()) }),
                )
                put("localOnly", JsonValue.Bool(settings.localOnly))
                put("cloudInIncognito", JsonValue.Bool(settings.cloudInIncognito))
                put("voiceMode", JsonValue.Str(settings.voiceMode.name))
                put("proxyUrl", settings.proxyUrl?.let { JsonValue.Str(it) } ?: JsonValue.Null)
                put("developerMode", JsonValue.Bool(settings.developerMode))
                put("oneHanded", JsonValue.Str(settings.oneHanded.name))
                put("translationEnabled", JsonValue.Bool(settings.translationEnabled))
                put("translationTargetLanguage", JsonValue.Str(settings.translationTargetLanguage))
                put("activeLanguagePackId", JsonValue.Str(settings.activeLanguagePackId))
                put("languagePackCdnUrl", settings.languagePackCdnUrl?.let { JsonValue.Str(it) } ?: JsonValue.Null)
                put("packageProfiles", JsonValue.Obj(settings.packageProfiles.mapValues { JsonValue.Str(it.value) }))
                put("hapticsEnabled", JsonValue.Bool(settings.hapticsEnabled))
                put("launcherIconVisible", JsonValue.Bool(settings.launcherIconVisible))
                put("numberRow", JsonValue.Bool(settings.numberRow))
                put("glideEnabled", JsonValue.Bool(settings.glideEnabled))
                put("keyHeightScale", JsonValue.Num(settings.keyHeightScale.toString()))
                put("textScale", JsonValue.Num(settings.textScale.toString()))
                put("splitEnabled", JsonValue.Bool(settings.splitEnabled))
                put("splitFraction", JsonValue.Num(settings.splitFraction.toString()))
                put("keyGapScale", JsonValue.Num(settings.keyGapScale.toString()))
                put("contactSuggestions", JsonValue.Bool(settings.contactSuggestions))
                put("autoCapitalize", JsonValue.Bool(settings.autoCapitalize))
                put("suggestionsEnabled", JsonValue.Bool(settings.suggestionsEnabled))
                put("nextWordSuggestions", JsonValue.Bool(settings.nextWordSuggestions))
                put("textToEmoji", JsonValue.Bool(settings.textToEmoji))
                put("emojiSize", JsonValue.Num(settings.emojiSize.toString()))
                put("languageSwitchKey", JsonValue.Bool(settings.languageSwitchKey))
                put("clipboardSuggestions", JsonValue.Bool(settings.clipboardSuggestions))
                put("emojiFastRow", JsonValue.Bool(settings.emojiFastRow))
                put("emojiInSymbols", JsonValue.Bool(settings.emojiInSymbols))
                put("glideTrail", JsonValue.Bool(settings.glideTrail))
                put("glideDelete", JsonValue.Bool(settings.glideDelete))
                put("glideCursor", JsonValue.Bool(settings.glideCursor))
            }
        return MiniJson.write(JsonValue.Obj(fields))
    }

    fun fromJson(text: String): UserSettings {
        val root = MiniJson.parse(text)
        val defaults = UserSettings()

        fun floatOf(key: String, default: Float): Float =
            (root.opt(key) as? JsonValue.Num)?.raw?.toFloatOrNull() ?: default

        fun <T : Enum<T>> enumOf(key: String, type: Class<T>, default: T): T =
            root.optString(key)?.let { name -> enumValueOfOrNull(type, name) } ?: default

        return defaults.copy(
            themePresetId = root.optStringOr("themePresetId", defaults.themePresetId),
            customThemeJson =
                if (root.opt("customThemeJson") == null) {
                    defaults.customThemeJson
                } else {
                    root.optString("customThemeJson")
                },
            dynamicColor = root.optBool("dynamicColor", defaults.dynamicColor),
            iconPackId = root.optStringOr("iconPackId", defaults.iconPackId),
            colorOverrides =
                (root.opt("colorOverrides") as? JsonValue.Obj)?.fields
                    ?.mapNotNull { (name, value) -> (value as? JsonValue.Num)?.raw?.toLongOrNull()?.let { name to it } }
                    ?.toMap()
                    ?: defaults.colorOverrides,
            localOnly = root.optBool("localOnly", defaults.localOnly),
            cloudInIncognito = root.optBool("cloudInIncognito", defaults.cloudInIncognito),
            voiceMode = enumOf("voiceMode", VoiceProcessingMode::class.java, defaults.voiceMode),
            proxyUrl =
                if (root.opt("proxyUrl") == null) {
                    defaults.proxyUrl
                } else {
                    root.optString("proxyUrl")
                },
            developerMode = root.optBool("developerMode", defaults.developerMode),
            oneHanded = enumOf("oneHanded", app.zenithboard.core.layout.OneHandedSide::class.java, defaults.oneHanded),
            translationEnabled = root.optBool("translationEnabled", defaults.translationEnabled),
            translationTargetLanguage = root.optStringOr("translationTargetLanguage", defaults.translationTargetLanguage),
            activeLanguagePackId = root.optStringOr("activeLanguagePackId", defaults.activeLanguagePackId),
            languagePackCdnUrl =
                if (root.opt("languagePackCdnUrl") == null) {
                    defaults.languagePackCdnUrl
                } else {
                    root.optString("languagePackCdnUrl")
                },
            packageProfiles =
                (root.opt("packageProfiles") as? JsonValue.Obj)?.fields
                    ?.mapNotNull { (name, value) -> (value as? JsonValue.Str)?.value?.let { name to it } }
                    ?.toMap()
                    ?: defaults.packageProfiles,
            hapticsEnabled = root.optBool("hapticsEnabled", defaults.hapticsEnabled),
            launcherIconVisible = root.optBool("launcherIconVisible", defaults.launcherIconVisible),
            numberRow = root.optBool("numberRow", defaults.numberRow),
            glideEnabled = root.optBool("glideEnabled", defaults.glideEnabled),
            keyHeightScale = floatOf("keyHeightScale", defaults.keyHeightScale),
            textScale = floatOf("textScale", defaults.textScale),
            splitEnabled = root.optBool("splitEnabled", defaults.splitEnabled),
            splitFraction = floatOf("splitFraction", defaults.splitFraction).coerceIn(0.3f, 0.7f),
            keyGapScale = floatOf("keyGapScale", defaults.keyGapScale),
            contactSuggestions = root.optBool("contactSuggestions", defaults.contactSuggestions),
            autoCapitalize = root.optBool("autoCapitalize", defaults.autoCapitalize),
            suggestionsEnabled = root.optBool("suggestionsEnabled", defaults.suggestionsEnabled),
            nextWordSuggestions = root.optBool("nextWordSuggestions", defaults.nextWordSuggestions),
            textToEmoji = root.optBool("textToEmoji", defaults.textToEmoji),
            emojiSize = floatOf("emojiSize", defaults.emojiSize),
            languageSwitchKey = root.optBool("languageSwitchKey", defaults.languageSwitchKey),
            clipboardSuggestions = root.optBool("clipboardSuggestions", defaults.clipboardSuggestions),
            emojiFastRow = root.optBool("emojiFastRow", defaults.emojiFastRow),
            emojiInSymbols = root.optBool("emojiInSymbols", defaults.emojiInSymbols),
            glideTrail = root.optBool("glideTrail", defaults.glideTrail),
            glideDelete = root.optBool("glideDelete", defaults.glideDelete),
            glideCursor = root.optBool("glideCursor", defaults.glideCursor),
        )
    }

    private fun <T : Enum<T>> enumValueOfOrNull(type: Class<T>, name: String): T? =
        runCatching { java.lang.Enum.valueOf(type, name) }.getOrNull()
}
