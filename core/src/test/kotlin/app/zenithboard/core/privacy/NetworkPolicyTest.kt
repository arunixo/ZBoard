package app.zenithboard.core.privacy

import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkPolicyTest {

    private fun policy(localOnly: Boolean, cloudInIncognito: Boolean) =
        NetworkPolicy(localOnly = { localOnly }, cloudAllowedInIncognito = { cloudInIncognito })

    @Test
    fun localOnlyModeRefusesEverything() {
        val policy = policy(localOnly = true, cloudInIncognito = true)

        for (purpose in NetworkPurpose.entries) {
            assertEquals(
                NetworkDecision.Denied(DenialReason.LOCAL_ONLY_MODE),
                policy.decide(purpose, fieldIncognito = false, credentialPresent = true),
            )
        }
    }

    @Test
    fun incognitoFieldRefusesContentBearingRequestsUnlessTheUserAllowedThem() {
        val strict = policy(localOnly = false, cloudInIncognito = false)
        val permissive = policy(localOnly = false, cloudInIncognito = true)

        assertEquals(
            NetworkDecision.Denied(DenialReason.INCOGNITO_CLOUD_DISABLED),
            strict.decide(NetworkPurpose.VOICE_TRANSCRIPTION, fieldIncognito = true, credentialPresent = true),
        )
        assertEquals(
            NetworkDecision.Denied(DenialReason.INCOGNITO_CLOUD_DISABLED),
            strict.decide(NetworkPurpose.TRANSLATION, fieldIncognito = true, credentialPresent = true),
        )
        assertEquals(
            NetworkDecision.Allowed,
            permissive.decide(NetworkPurpose.VOICE_TRANSCRIPTION, fieldIncognito = true, credentialPresent = true),
        )
    }

    @Test
    fun requestsWithoutUserContentIgnoreTheIncognitoFlag() {
        val strict = policy(localOnly = false, cloudInIncognito = false)

        assertEquals(
            NetworkDecision.Allowed,
            strict.decide(NetworkPurpose.UPDATE_CHECK, fieldIncognito = true, credentialPresent = false),
        )
        assertEquals(
            NetworkDecision.Allowed,
            strict.decide(NetworkPurpose.LANGUAGE_PACK_DOWNLOAD, fieldIncognito = true, credentialPresent = false),
        )
        // The theme store fetches a public catalogue: no user content, no credential.
        assertEquals(
            NetworkDecision.Allowed,
            strict.decide(NetworkPurpose.THEME_STORE, fieldIncognito = true, credentialPresent = false),
        )
    }

    @Test
    fun contentRequestsNeedACredential() {
        val policy = policy(localOnly = false, cloudInIncognito = true)

        assertEquals(
            NetworkDecision.Denied(DenialReason.NO_CREDENTIAL),
            policy.decide(NetworkPurpose.GIF_SEARCH, fieldIncognito = false, credentialPresent = false),
        )
        assertEquals(
            NetworkDecision.Allowed,
            policy.decide(NetworkPurpose.GIF_SEARCH, fieldIncognito = false, credentialPresent = true),
        )
    }

    @Test
    fun localOnlyWinsOverEveryOtherRule() {
        val policy = policy(localOnly = true, cloudInIncognito = true)

        assertEquals(
            NetworkDecision.Denied(DenialReason.LOCAL_ONLY_MODE),
            policy.decide(NetworkPurpose.TRANSLATION, fieldIncognito = true, credentialPresent = false),
        )
    }
}
