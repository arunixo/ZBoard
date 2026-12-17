package app.zenithboard.ime

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Locks the clipboard feature's wiring end to end: the panel kind and paste action
 * exist, the strip offers the key, the icon has a glyph, the service owns the
 * history with its privacy gate, and the controller pastes raw. Source-level checks
 * (like LauncherManifestTest): no device needed, and each seam breaks the build
 * the moment it is removed.
 */
class ClipboardWiringTest {

    private fun source(vararg candidates: String): String {
        return candidates
            .map { File(it) }
            .firstOrNull { it.exists() }
            ?.readText()
            ?: error("none of ${candidates.joinToString()} found from ${File(".").absolutePath}")
    }

    private fun uiSource(path: String): String =
        source(
            "../ui/src/main/kotlin/app/zenithboard/ui/$path",
            "ui/src/main/kotlin/app/zenithboard/ui/$path",
        )

    @Test
    fun theStripOffersTheClipboardPanel() {
        val action = uiSource("keyboard/KeyboardAction.kt")
        assertTrue(action.contains("CLIPBOARD("))
        assertTrue(action.contains("data class PasteClip"))
        val view = uiSource("keyboard/KeyboardView.kt")
        assertTrue(view.contains("MediaKind.CLIPBOARD"))
        val icons = uiSource("icons/IconPack.kt")
        assertTrue(icons.contains("KeyboardIcon.CLIPBOARD -> clipboard(tint)"))
    }

    @Test
    fun theServiceOwnsTheHistoryAndTheControllerPastesRaw() {
        val service =
            source(
                "src/main/kotlin/app/zenithboard/ime/ZenithImeService.kt",
                "app/src/main/kotlin/app/zenithboard/ime/ZenithImeService.kt",
            )
        assertTrue(service.contains("ClipboardPanel("))
        assertTrue(service.contains("registerClipboardListener()"))
        assertTrue(service.contains("field.incognito || field.password"))
        assertTrue(service.contains("clipboardHistory.clear()"))
        val controller =
            source(
                "src/main/kotlin/app/zenithboard/ime/KeyboardController.kt",
                "app/src/main/kotlin/app/zenithboard/ime/KeyboardController.kt",
            )
        assertTrue(controller.contains("is KeyboardAction.PasteClip -> pasteClip(action.text)"))
    }
}
