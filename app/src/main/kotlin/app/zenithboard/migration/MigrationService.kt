package app.zenithboard.migration

import android.content.Context
import android.provider.UserDictionary
import app.zenithboard.core.di.IoDispatcher
import app.zenithboard.core.json.JsonValue
import app.zenithboard.core.json.MiniJson
import app.zenithboard.core.json.asObjectOrNull
import app.zenithboard.core.layout.OneHandedSide
import app.zenithboard.core.privacy.PrivacyProfile
import app.zenithboard.core.privacy.PrivacyProfileMatcher
import app.zenithboard.packs.LanguagePackManager
import app.zenithboard.settings.SettingsRepository
import app.zenithboard.settings.VoiceProcessingMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Moving in and out of ZenithBoard.
 *
 * Export writes everything the user configured — minus the API keys, which never leave
 * the keystore — as one JSON document, and import applies such a document back. There is
 * no Gboard database to read: the wizard instead imports the Android system personal
 * dictionary (where Gboard's learned words live) after an explicit user tap — the words
 * go to a private file, are loaded into the in-memory dictionary only, and undoing the
 * import is deleting one file — and shows a static table that maps well-known Gboard
 * behaviours to their ZenithBoard places.
 */
@Singleton
class MigrationService
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val matcher: PrivacyProfileMatcher,
        private val packManager: LanguagePackManager,
        @ApplicationContext private val context: Context,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) {

        /** The exported document, version 1. */
        suspend fun export(): String {
            val current = settings.current()
            return MiniJson.write(
                JsonValue.Obj(
                    mapOf(
                        "version" to JsonValue.Num("1"),
                        "theme" to
                            JsonValue.Obj(
                                mapOf(
                                    "presetId" to JsonValue.Str(current.themePresetId),
                                    "customThemeJson" to (current.customThemeJson?.let { JsonValue.Str(it) } ?: JsonValue.Null),
                                    "dynamicColor" to JsonValue.Bool(current.dynamicColor),
                                    "overrides" to JsonValue.Obj(current.colorOverrides.mapValues { JsonValue.Num(it.value.toString()) }),
                                ),
                            ),
                        "privacy" to
                            JsonValue.Obj(
                                mapOf(
                                    "localOnly" to JsonValue.Bool(current.localOnly),
                                    "cloudInIncognito" to JsonValue.Bool(current.cloudInIncognito),
                                    "packages" to
                                        JsonValue.Arr(
                                            current.packageProfiles.map { (pkg, profile) ->
                                                JsonValue.Obj(mapOf("package" to JsonValue.Str(pkg), "profile" to JsonValue.Str(profile)))
                                            },
                                        ),
                                ),
                            ),
                        "typing" to
                            JsonValue.Obj(
                                mapOf(
                                    "voiceMode" to JsonValue.Str(current.voiceMode.name),
                                    "developerMode" to JsonValue.Bool(current.developerMode),
                                    "oneHanded" to JsonValue.Str(current.oneHanded.name),
                                    "translationEnabled" to JsonValue.Bool(current.translationEnabled),
                                    "translationTargetLanguage" to JsonValue.Str(current.translationTargetLanguage),
                                    "activeLanguagePackId" to JsonValue.Str(current.activeLanguagePackId),
                                ),
                            ),
                        "packs" to JsonValue.Arr(packManager.installedPacks().map { JsonValue.Str(it.id) }),
                    ),
                ),
            )
        }

        /** Applies an exported document; secrets are never part of one. @return groups applied. */
        suspend fun import(json: String): Int {
            val root = runCatching { MiniJson.parse(json).asObjectOrNull() }.getOrNull() ?: return 0
            var applied = 0
            root["theme"]?.asObjectOrNull()?.let { theme ->
                val preset = theme.text("presetId")
                if (preset != null) {
                    settings.setTheme(
                        preset,
                        theme.text("customThemeJson"),
                        theme.boolOr("dynamicColor"),
                        (theme["overrides"]?.asObjectOrNull().orEmpty())
                            .mapNotNull { (slot, value) -> (value as? JsonValue.Num)?.toLong()?.let { slot to it } }
                            .toMap(),
                    )
                    applied++
                }
            }
            root["privacy"]?.asObjectOrNull()?.let { privacy ->
                settings.setLocalOnly(privacy.boolOr("localOnly"))
                settings.setCloudInIncognito(privacy.boolOr("cloudInIncognito"))
                (privacy["packages"] as? JsonValue.Arr)?.items?.forEach { entry ->
                    val fields = entry.asObjectOrNull() ?: return@forEach
                    val pkg = fields.text("package") ?: return@forEach
                    val profile = PrivacyProfile.byId(fields.text("profile").orEmpty()) ?: return@forEach
                    matcher.setOverride(pkg, profile)
                    settings.setPackageProfile(pkg, profile.id)
                }
                applied++
            }
            root["typing"]?.asObjectOrNull()?.let { typing ->
                settings.setDeveloperMode(typing.boolOr("developerMode"))
                typing.text("oneHanded")?.let {
                        name ->
                    OneHandedSide.entries.firstOrNull { it.name == name }
                }?.let { settings.setOneHanded(it) }
                settings.setTranslationEnabled(typing.boolOr("translationEnabled"))
                typing.text("translationTargetLanguage")?.let { settings.setTranslationTargetLanguage(it) }
                typing.text("activeLanguagePackId")?.let { settings.setActiveLanguagePack(it) }
                typing.text("voiceMode")?.let {
                        name ->
                    runCatching { VoiceProcessingMode.valueOf(name) }.getOrNull()
                }?.let { settings.setVoiceMode(it) }
                applied++
            }
            return applied
        }

        /**
         * Copies the Android system personal dictionary into the keyboard's private
         * storage; @return the number of words imported.
         */
        suspend fun importSystemDictionary(): Int =
            withContext(io) {
                val cursor =
                    context.contentResolver.query(
                        UserDictionary.Words.CONTENT_URI,
                        arrayOf(UserDictionary.Words.WORD),
                        null,
                        null,
                        null,
                    )
                val words = HashSet<String>()
                cursor?.use { reader ->
                    while (reader.moveToNext()) {
                        reader
                            .getString(0)
                            ?.trim()
                            ?.lowercase()
                            ?.takeIf { word -> word.length >= 2 && word.all { c -> c.isLetterOrDigit() } }
                            ?.let(words::add)
                    }
                }
                if (words.isEmpty()) return@withContext 0
                File(context.filesDir, "imported-dictionary.txt").writeText(words.joinToString("\n") { "$it 30" })
                words.size
            }

        /** Gboard behaviour → where it lives in ZenithBoard; shown in the wizard. */
        val shortcutTable: List<Pair<String, String>> =
            listOf(
                "One-handed mode (dock left/right)" to "Settings > Layout > One-handed, or tap the dock strip",
                "Theme presets and custom colours" to "Settings > Appearance",
                "Clipboard suggestions" to "Not built: ZenithBoard never stores clipboard content",
                "Personal dictionary (learned words)" to "Import here; session learning stays in memory",
                "Translation (Bengali-English)" to "Settings > Translation, or /translate in the palette",
                "Voice typing" to "The microphone key; incognito fields use the offline engine first",
                "Emoji search and skin tones" to "The emoji panel's search field",
                "Terminal key combinations" to "Settings > Developer (hacker mode): Ctrl/Alt/Esc/Tab",
                "Floating keyboard" to "Not built",
            )
    }

/** Small typed readers over the JSON fields of an export document. */
private fun Map<String, JsonValue>.text(key: String): String? = (this[key] as? JsonValue.Str)?.value

private fun Map<String, JsonValue>.boolOr(key: String, default: Boolean = false): Boolean =
    (this[key] as? JsonValue.Bool)?.value ?: default
