package app.zenithboard.core.privacy

/** What a feature needs the network for. */
enum class NetworkPurpose(val sendsUserContent: Boolean, val needsCredential: Boolean) {
    VOICE_TRANSCRIPTION(sendsUserContent = true, needsCredential = true),
    TRANSLATION(sendsUserContent = true, needsCredential = true),
    AI_WRITING(sendsUserContent = true, needsCredential = true),
    GIF_SEARCH(sendsUserContent = true, needsCredential = true),
    LANGUAGE_PACK_DOWNLOAD(sendsUserContent = false, needsCredential = false),
    UPDATE_CHECK(sendsUserContent = false, needsCredential = false),
    THEME_STORE(sendsUserContent = false, needsCredential = false),
}

/** Why a network request was refused. Fixed constants so the reason is safe to log. */
enum class DenialReason {
    /** Local-Only mode is on: nothing leaves the device, whatever the feature. */
    LOCAL_ONLY_MODE,

    /** The field is incognito and the user has not allowed cloud processing there. */
    INCOGNITO_CLOUD_DISABLED,

    /** The feature needs an API key and none has been configured. */
    NO_CREDENTIAL,
}

sealed interface NetworkDecision {
    data object Allowed : NetworkDecision
    data class Denied(val reason: DenialReason) : NetworkDecision
}

/**
 * The single place that decides whether a feature may use the network.
 *
 * All inputs are booleans supplied by the caller, so the policy is pure and unit tested
 * exhaustively. The order of the checks is the policy itself: Local-Only always wins,
 * then the incognito rule, then credential checks.
 */
class NetworkPolicy(
    private val localOnly: () -> Boolean,
    private val cloudAllowedInIncognito: () -> Boolean,
) {

    fun decide(purpose: NetworkPurpose, fieldIncognito: Boolean, credentialPresent: Boolean): NetworkDecision =
        when {
            localOnly() -> NetworkDecision.Denied(DenialReason.LOCAL_ONLY_MODE)
            fieldIncognito && purpose.sendsUserContent && !cloudAllowedInIncognito() ->
                NetworkDecision.Denied(DenialReason.INCOGNITO_CLOUD_DISABLED)

            purpose.needsCredential && !credentialPresent ->
                NetworkDecision.Denied(DenialReason.NO_CREDENTIAL)

            else -> NetworkDecision.Allowed
        }
}
