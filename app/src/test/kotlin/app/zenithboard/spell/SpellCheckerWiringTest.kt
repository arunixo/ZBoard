package app.zenithboard.spell

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Locks the squiggly-underline feature end to end: the manifest must offer the
 * service to the platform under the exact spell-checker contract, the metadata
 * must describe it, and the service must gate on locale, warm the dictionary up
 * and flag with the typo attribute. Source-level checks — the platform binds by
 * string, so a renamed action would silently disable the whole feature.
 */
class SpellCheckerWiringTest {

    private fun source(vararg candidates: String): String {
        return candidates
            .map { File(it) }
            .firstOrNull { it.exists() }
            ?.readText()
            ?: error("none of ${candidates.joinToString()} found from ${File(".").absolutePath}")
    }

    @Test
    fun theManifestOffersTheSpellCheckerToThePlatform() {
        val manifest =
            source(
                "src/main/AndroidManifest.xml",
                "app/src/main/AndroidManifest.xml",
            )
        assertTrue(manifest.contains("android.permission.BIND_SPELL_CHECKER"))
        assertTrue(manifest.contains("android:name=\"android.service.textservice.SpellCheckerService\""))
        assertTrue(manifest.contains(".spell.ZenithSpellCheckService"))
        assertTrue(manifest.contains("@xml/spellcheck_metadata"))
        val metadata =
            source(
                "src/main/res/xml/spellcheck_metadata.xml",
                "app/src/main/res/xml/spellcheck_metadata.xml",
            )
        assertTrue(metadata.contains("<SpellChecker"))
        assertTrue(metadata.contains("android:settingsActivity"))
    }

    @Test
    fun theSessionGatesOnLocaleAndFlagsWithTheTypoAttribute() {
        val service =
            source(
                "src/main/kotlin/app/zenithboard/spell/ZenithSpellCheckService.kt",
                "app/src/main/kotlin/app/zenithboard/spell/ZenithSpellCheckService.kt",
            )
        assertTrue(service.contains("override fun createSession()"))
        assertTrue(service.contains("getLocale().startsWith(\"en\")"))
        assertTrue(service.contains("RESULT_ATTR_LOOKS_LIKE_TYPO"))
        assertTrue(service.contains("predictive.warmUp()"))
        assertTrue(service.contains("SpellCheckRules.firstWord"))
        assertTrue(service.contains("SpellCheckRules.isCheckable"))
    }
}
