package app.zenithboard.voice

import app.zenithboard.core.privacy.DenialReason
import app.zenithboard.core.privacy.NetworkDecision
import app.zenithboard.settings.VoiceProcessingMode

/** Decides which engine a session uses. Pure, so every rule below is unit tested. */
object VoiceRouter {

    sealed interface Selection {
        data class Routed(val route: VoiceRoute) : Selection
        data class Refused(val failure: VoiceFailure, val reason: DenialReason?) : Selection
    }

    /**
     * Chooses the engine for one session.
     *
     * ON_DEVICE never falls back to the cloud, even when the user allows it: choosing that
     * mode is a promise that no recording leaves the device through this app. CLOUD never
     * falls back to the device either, so a refusal is always visible to the user. AUTO
     * prefers the device and only uses the cloud when the policy allows it.
     */
    fun select(mode: VoiceProcessingMode, onDeviceAvailable: Boolean, cloudDecision: NetworkDecision): Selection =
        when (mode) {
            VoiceProcessingMode.ON_DEVICE ->
                if (onDeviceAvailable) {
                    Selection.Routed(VoiceRoute.ON_DEVICE)
                } else {
                    Selection.Refused(VoiceFailure.UNAVAILABLE, null)
                }

            VoiceProcessingMode.CLOUD ->
                when (cloudDecision) {
                    NetworkDecision.Allowed -> Selection.Routed(VoiceRoute.CLOUD)
                    is NetworkDecision.Denied -> Selection.Refused(VoiceFailure.NETWORK_BLOCKED, cloudDecision.reason)
                }

            VoiceProcessingMode.AUTO ->
                when {
                    onDeviceAvailable -> Selection.Routed(VoiceRoute.ON_DEVICE)
                    cloudDecision == NetworkDecision.Allowed -> Selection.Routed(VoiceRoute.CLOUD)
                    else -> {
                        val denied = cloudDecision as? NetworkDecision.Denied
                        Selection.Refused(VoiceFailure.NETWORK_BLOCKED, denied?.reason)
                    }
                }
        }
}

/** The two places speech can be turned into text. */
enum class VoiceRoute { ON_DEVICE, CLOUD }
