package app.zenithboard.ime

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the saved-password chips (Android 11+ inline autofill suggestions): the
 * input-method XML must advertise inline support or the platform silently falls back
 * to the old dropdown, and the service must keep both callbacks plus the wipe path —
 * a chip that outlives its field would be a privacy regression.
 *
 * Source-level checks, like LauncherManifestTest: no device needed, CI fails the
 * moment any of the three disappears.
 */
class InlineAutofillSupportTest {

    private fun source(vararg candidates: String): String {
        return candidates
            .map { File(it) }
            .firstOrNull { it.exists() }
            ?.readText()
            ?: error("none of ${candidates.joinToString()} found from ${File(".").absolutePath}")
    }

    @Test
    fun theInputMethodXmlEnablesInlineSuggestions() {
        val xml =
            source(
                "src/main/res/xml/method.xml",
                "app/src/main/res/xml/method.xml",
            )
        assertTrue(xml.contains("android:supportsInlineSuggestions=\"true\""))
    }

    @Test
    fun theImeCreatesRequestsAndWipesTheStrip() {
        val service =
            source(
                "src/main/kotlin/app/zenithboard/ime/ZenithImeService.kt",
                "app/src/main/kotlin/app/zenithboard/ime/ZenithImeService.kt",
            )
        assertTrue(service.contains("onCreateInlineSuggestionsRequest"))
        assertTrue(service.contains("onInlineSuggestionsResponse"))
        // The wipe must stay wired to every exit path of the field.
        assertTrue(service.contains("clearInlineSuggestions()"))
        assertTrue(service.contains("override fun onFinishInput"))
    }
}
