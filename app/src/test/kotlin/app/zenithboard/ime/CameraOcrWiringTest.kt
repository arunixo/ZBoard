package app.zenithboard.ime

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Locks the camera OCR flow end to end: the manifest must expose a FileProvider
 * for the camera to write into, the service must launch the capture, recognize
 * on device and land the text in the review overlay, and the strip must own the
 * key that starts it all. Source-level checks — each seam silently disables the
 * feature when removed.
 */
class CameraOcrWiringTest {

    private fun source(vararg candidates: String): String {
        return candidates
            .map { File(it) }
            .firstOrNull { it.exists() }
            ?.readText()
            ?: error("none of ${candidates.joinToString()} found from ${File(".").absolutePath}")
    }

    @Test
    fun theManifestExposesACameraTarget() {
        val manifest =
            source(
                "src/main/AndroidManifest.xml",
                "app/src/main/AndroidManifest.xml",
            )
        assertTrue(manifest.contains("androidx.core.content.FileProvider"))
        assertTrue(manifest.contains("\${applicationId}.ocrprovider"))
        assertTrue(manifest.contains("@xml/ocr_paths"))
        val paths =
            source(
                "src/main/res/xml/ocr_paths.xml",
                "app/src/main/res/xml/ocr_paths.xml",
            )
        assertTrue(paths.contains("cache-path"))
        assertTrue(paths.contains("path=\"ocr/\""))
    }

    @Test
    fun theServiceCapturesRecognizesAndOffersTheText() {
        val service =
            source(
                "src/main/kotlin/app/zenithboard/ime/ZenithImeService.kt",
                "app/src/main/kotlin/app/zenithboard/ime/ZenithImeService.kt",
            )
        assertTrue(service.contains("MediaStore.ACTION_IMAGE_CAPTURE"))
        assertTrue(service.contains("FileProvider.getUriForFile"))
        assertTrue(service.contains("override fun onStartInputView"))
        assertTrue(service.contains("processPendingOcr()"))
        assertTrue(service.contains("InputImage.fromFilePath"))
        assertTrue(service.contains("target.setPendingScan("))
        assertTrue(service.contains("image.delete()"))
        val deps =
            source(
                "app/build.gradle.kts",
                "../app/build.gradle.kts",
            )
        assertTrue(deps.contains("libs.mlkit.text.recognition"))
        val view =
            source(
                "ui/src/main/kotlin/app/zenithboard/ui/keyboard/KeyboardView.kt",
                "../ui/src/main/kotlin/app/zenithboard/ui/keyboard/KeyboardView.kt",
            )
        assertTrue(view.contains("KeyboardAction.CameraOcr"))
        assertTrue(view.contains("pendingScan"))
    }
}
