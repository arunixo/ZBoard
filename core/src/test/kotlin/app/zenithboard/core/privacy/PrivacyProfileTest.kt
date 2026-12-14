package app.zenithboard.core.privacy

import org.junit.Assert.assertEquals
import org.junit.Test

class PrivacyProfileTest {

    private val matcher = PrivacyProfileMatcher()

    @Test
    fun knownEncryptedMessengersAreMatchedExactly() {
        assertEquals(PrivacyProfile.SECRET_CHAT, matcher.match("org.thoughtcrime.securesms"))
        assertEquals(PrivacyProfile.SECRET_CHAT, matcher.match("com.whatsapp"))
        assertEquals(PrivacyProfile.SECRET_CHAT, matcher.match("com.fsck.k9"))
    }

    @Test
    fun packageNamesAreMatchedCaseInsensitively() {
        assertEquals(PrivacyProfile.SECRET_CHAT, matcher.match("ORG.THOUGHTCRIME.SECURESMS"))
    }

    @Test
    fun subpackagesOfACuratedAppInheritItsProfile() {
        assertEquals(PrivacyProfile.SECRET_CHAT, matcher.match("com.whatsapp.w4b"))
        assertEquals(PrivacyProfile.SECRET_CHAT, matcher.match("org.thoughtcrime.securesms.debug"))
    }

    @Test
    fun bankingPackageNamesAreCaughtByTheShapeHeuristic() {
        assertEquals(PrivacyProfile.FINANCE, matcher.match("com.example.mybank"))
        assertEquals(PrivacyProfile.FINANCE, matcher.match("com.example.bkashwallet"))
    }

    @Test
    fun ordinaryAppsStayStandard() {
        assertEquals(PrivacyProfile.STANDARD, matcher.match("com.android.chrome"))
        assertEquals(PrivacyProfile.STANDARD, matcher.match(null))
        assertEquals(PrivacyProfile.STANDARD, matcher.match("  "))
    }

    @Test
    fun theUsersChoiceWinsOverTheBuiltInTable() {
        val custom = PrivacyProfileMatcher(mapOf("com.whatsapp" to PrivacyProfile.STANDARD))
        assertEquals(PrivacyProfile.STANDARD, custom.match("com.whatsapp"))
        assertEquals(PrivacyProfile.SECRET_CHAT, matcher.match("com.whatsapp"))
    }

    @Test
    fun overridesCanBeAppliedAndCleared() {
        matcher.setOverride("com.example.app", PrivacyProfile.FINANCE)
        assertEquals(PrivacyProfile.FINANCE, matcher.match("com.example.app"))
        matcher.setOverride("com.example.app", null)
        assertEquals(PrivacyProfile.STANDARD, matcher.match("com.example.app"))
        assertEquals(emptyMap<String, PrivacyProfile>(), matcher.overrides())
    }

    @Test
    fun profilesRoundTripThroughTheirIds() {
        assertEquals(PrivacyProfile.SECRET_CHAT, PrivacyProfile.byId("secret_chat"))
        assertEquals(PrivacyProfile.FINANCE, PrivacyProfile.byId("finance"))
        assertEquals(null, PrivacyProfile.byId("nope"))
    }
}
