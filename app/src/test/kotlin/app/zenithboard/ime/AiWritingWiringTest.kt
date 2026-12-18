package app.zenithboard.ime

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Locks the AI writing tools' wiring end to end: the network purpose and its
 * credential gate, the engine provider, the selection hook, the strip actions and
 * the overlay result path — plus the coordinator-to-overlay sync that resurrected
 * the voice translation overlay. Source-level checks: each seam breaks the build
 * the moment it is removed.
 */
class AiWritingWiringTest {

    private fun source(vararg candidates: String): String {
        return candidates
            .map { File(it) }
            .firstOrNull { it.exists() }
            ?.readText()
            ?: error("none of ${candidates.joinToString()} found from ${File(".").absolutePath}")
    }

    /** A module file, reachable whether the test runs from the repo root or from :app. */
    private fun moduleSource(module: String, path: String): String =
        source(
            "$module/src/main/$path",
            "../$module/src/main/$path",
        )

    @Test
    fun theNetworkGateExistsForAiWriting() {
        val policy = moduleSource("core", "kotlin/app/zenithboard/core/privacy/NetworkPolicy.kt")
        assertTrue(policy.contains("AI_WRITING(sendsUserContent = true, needsCredential = true)"))
        val tunnel = moduleSource("settings", "kotlin/app/zenithboard/settings/ProxyTunnel.kt")
        assertTrue(tunnel.contains("NetworkPurpose.AI_WRITING -> !settings.translationApiKey.isNullOrBlank()"))
        val voiceModule = moduleSource("voice", "kotlin/app/zenithboard/voice/di/VoiceModule.kt")
        assertTrue(voiceModule.contains("fun provideWritingEngine"))
    }

    @Test
    fun theServiceTracksSelectionAndShowsTheOverlay() {
        val service =
            source(
                "src/main/kotlin/app/zenithboard/ime/ZenithImeService.kt",
                "app/src/main/kotlin/app/zenithboard/ime/ZenithImeService.kt",
            )
        assertTrue(service.contains("override fun onUpdateSelection"))
        assertTrue(service.contains("runAiWriting(action)"))
        // The voice translation overlay only appears because this sync exists.
        assertTrue(service.contains("coordinator.pending.collect"))
        assertTrue(service.contains("target.setPendingWriting("))
        val controller =
            source(
                "src/main/kotlin/app/zenithboard/ime/KeyboardController.kt",
                "app/src/main/kotlin/app/zenithboard/ime/KeyboardController.kt",
            )
        assertTrue(controller.contains("is KeyboardAction.RunAiWriting"))
        assertTrue(controller.contains("fun resolveWriting"))
        assertTrue(controller.contains("fun onSelectionChanged"))
        val view = moduleSource("ui", "kotlin/app/zenithboard/ui/keyboard/KeyboardView.kt")
        assertTrue(view.contains("state.aiActions"))
        assertTrue(view.contains("KeyboardAction.RunAiWriting(entry.aiAction)"))
        assertTrue(view.contains("KeyboardAction.ResolveWriting(accepted, edited)"))
    }
}
