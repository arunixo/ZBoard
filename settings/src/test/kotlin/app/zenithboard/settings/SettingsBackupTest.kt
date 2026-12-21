package app.zenithboard.settings

import app.zenithboard.core.layout.OneHandedSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsBackupTest {

    @Test
    fun everyFieldSurvivesARoundTrip() {
        val original =
            UserSettings(
                themePresetId = "midnight",
                customThemeJson = """{"bg":"#101010"}""",
                dynamicColor = true,
                iconPackId = "filled",
                colorOverrides = mapOf("accent" to 0xFFAABBCC),
                localOnly = true,
                cloudInIncognito = true,
                voiceMode = VoiceProcessingMode.CLOUD,
                proxyUrl = "https://proxy.example",
                developerMode = true,
                oneHanded = OneHandedSide.RIGHT,
                translationEnabled = true,
                translationTargetLanguage = "bn",
                activeLanguagePackId = "bn_bd",
                languagePackCdnUrl = "https://cdn.example/packs",
                packageProfiles = mapOf("com.example.app" to "incognito"),
                hapticsEnabled = false,
                launcherIconVisible = false,
                numberRow = true,
                glideEnabled = false,
                keyHeightScale = 1.15f,
                textScale = 0.9f,
                splitEnabled = true,
                splitFraction = 0.42f,
                keyGapScale = 1.3f,
                contactSuggestions = true,
            )

        val restored = SettingsBackup.fromJson(SettingsBackup.toJson(original))

        assertEquals(original, restored)
    }

    @Test
    fun aMinimalBackupKeepsEveryDefault() {
        val restored = SettingsBackup.fromJson("""{"version":1}""")

        assertEquals(UserSettings(), restored)
    }

    @Test
    fun garbageAndUnknownFieldsDoNotThrowOrLeak() {
        val restored =
            SettingsBackup.fromJson(
                """{"version":1,"somethingNew":true,"keyHeightScale":"tall"}""",
            )

        assertEquals(1f, restored.keyHeightScale, 0f)
        assertNull(restored.proxyUrl)
    }

    @Test
    fun aBrokenDocumentIsReportedInsteadOfHalfApplied() {
        val failure = runCatching { SettingsBackup.fromJson("{not json") }

        assertEquals(true, failure.isFailure)
    }

    @Test
    fun apiKeysAreNeverWrittenIntoABackup() {
        val json = SettingsBackup.toJson(UserSettings(voiceApiKey = "sk-secret", translationApiKey = "sk-t", gifApiKey = "g"))
        val restored = SettingsBackup.fromJson(json)

        // The keys exist on the settings object, but a backup carries neither the
        // values nor their field names, and a restore starts them empty — the
        // repository's import path never writes them back either.
        assertNull(restored.voiceApiKey)
        assertEquals(false, json.contains("sk-secret"))
        assertEquals(false, json.contains("voiceApiKey"))
    }
}
