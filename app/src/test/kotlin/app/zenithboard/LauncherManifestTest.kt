package app.zenithboard

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Regression guard for the launch crash shipped in v2.0.1–v2.1.0: the launcher icon
 * resolves to an activity-alias whose target activity must be enabled. When MainActivity
 * carried `android:enabled="false"`, tapping the icon on many devices (MIUI in
 * particular) started the alias, failed to instantiate the disabled target and closed
 * the app immediately.
 *
 * The test reads the manifest source directly — no device needed — so CI fails the
 * moment anyone reintroduces a disabled launch target.
 */
class LauncherManifestTest {

    private fun manifest(): String {
        val candidates =
            listOf(
                File("src/main/AndroidManifest.xml"),
                File("app/src/main/AndroidManifest.xml"),
            )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("AndroidManifest.xml not found from ${File(".").absolutePath}")
    }

    /** The `<activity …>` element for MainActivity, opening tag through `</activity>` or self-close. */
    private fun mainActivityElement(): String {
        val text = manifest()
        val start = text.indexOf("<activity")
        var index = start
        while (index != -1) {
            val window = text.substring(index, minOf(text.length, index + 600))
            // Match only the activity's own android:name — targetActivity=".MainActivity"
            // on an alias must not be mistaken for the activity element.
            if (window.contains("android:name=\".MainActivity\"")) {
                val endTag = window.indexOf("</activity>")
                val selfClose = window.indexOf("/>")
                return when {
                    endTag != -1 -> window.substring(0, endTag + "</activity>".length)
                    selfClose != -1 -> window.substring(0, selfClose + 2)
                    else -> window
                }
            }
            index = text.indexOf("<activity", index + 1)
        }
        error("MainActivity element not found in manifest")
    }

    @Test
    fun mainActivityIsEnabled() {
        val element = mainActivityElement()
        assertTrue(
            "MainActivity must not ship android:enabled=\"false\" — the launcher alias " +
                "target becomes unlaunchable and the app closes on icon tap",
            !element.contains("android:enabled=\"false\""),
        )
    }

    @Test
    fun mainActivityIsExported() {
        assertTrue(
            "MainActivity must be exported so activity-aliases can resolve it",
            mainActivityElement().contains("android:exported=\"true\""),
        )
    }

    @Test
    fun aLauncherAliasTargetsMainActivity() {
        val text = manifest()
        val aliasBlocks = text.split("<activity-alias").drop(1)
        val launcherAliases =
            aliasBlocks.filter { block ->
                val end = block.indexOf("</activity-alias>")
                val element = if (end != -1) block.substring(0, end) else block
                element.contains("android.intent.category.LAUNCHER") &&
                    element.contains("targetActivity=\".MainActivity\"")
            }
        assertTrue(
            "At least one MAIN/LAUNCHER activity-alias must target .MainActivity",
            launcherAliases.isNotEmpty(),
        )
        assertTrue(
            "Exactly one launcher alias must be enabled in the manifest by default",
            launcherAliases.count { it.contains("android:enabled=\"true\"") } == 1,
        )
    }

    @Test
    fun applicationClassIsDeclared() {
        assertTrue(
            "ZenithApplication must be the application class (Hilt entry point)",
            manifest().contains("android:name=\".ZenithApplication\""),
        )
    }
}
