package app.zenithboard.core.privacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyContextEngineTest {
    @Test
    fun `a plain field in a plain app allows everything`() {
        val decision = PrivacyDecision.of(password = false, noPersonalizedLearning = false, PrivacyProfile.STANDARD)
        assertEquals(PrivacyTier.STANDARD, decision.tier)
        assertTrue(decision.learningAllowed)
        assertTrue(decision.suggestionsAllowed)
        assertTrue(decision.contextWordsAllowed)
        assertTrue(decision.cloudAllowed)
    }

    @Test
    fun `a password field closes everything - no opt-in can open it`() {
        val decision = PrivacyDecision.of(password = true, noPersonalizedLearning = false, PrivacyProfile.STANDARD, userCloudOptIn = true)
        assertEquals(PrivacyTier.PASSWORD, decision.tier)
        assertFalse(decision.learningAllowed)
        assertFalse(decision.suggestionsAllowed)
        assertFalse(decision.contextWordsAllowed)
        assertFalse(decision.cloudAllowed)
    }

    @Test
    fun `an incognito field keeps completions but loses learning, context and cloud`() {
        val decision = PrivacyDecision.of(password = false, noPersonalizedLearning = true, PrivacyProfile.STANDARD)
        assertEquals(PrivacyTier.FIELD_INCOGNITO, decision.tier)
        assertFalse(decision.learningAllowed)
        assertTrue(decision.suggestionsAllowed)
        assertFalse(decision.contextWordsAllowed)
        assertFalse(decision.cloudAllowed)
    }

    @Test
    fun `the cloud-in-incognito opt-in unlocks cloud for incognito fields only`() {
        val opted = PrivacyDecision.of(password = false, noPersonalizedLearning = true, PrivacyProfile.STANDARD, userCloudOptIn = true)
        assertTrue(opted.cloudAllowed)
        assertFalse(opted.learningAllowed)
    }

    @Test
    fun `a secure messenger forces incognito without the field asking`() {
        val decision = PrivacyDecision.of(password = false, noPersonalizedLearning = false, PrivacyProfile.SECRET_CHAT)
        assertEquals(PrivacyTier.SECURE_APP, decision.tier)
        assertFalse(decision.learningAllowed)
        assertFalse(decision.contextWordsAllowed)
        assertTrue(decision.suggestionsAllowed)
    }

    @Test
    fun `a finance app is treated like incognito everywhere - even with the opt-in`() {
        val decision = PrivacyDecision.of(password = false, noPersonalizedLearning = false, PrivacyProfile.FINANCE, userCloudOptIn = true)
        assertEquals(PrivacyTier.FINANCE, decision.tier)
        assertFalse(decision.learningAllowed)
        // Finance stays closed to the cloud even when incognito fields opted in:
        // the profile can only add privacy, never remove it.
        assertFalse(decision.cloudAllowed)
    }

    @Test
    fun `a password inside a secure messenger is still a password field`() {
        val decision = PrivacyDecision.of(
            password = true,
            noPersonalizedLearning = false,
            PrivacyProfile.SECRET_CHAT,
            userCloudOptIn = true,
        )
        assertEquals(PrivacyTier.PASSWORD, decision.tier)
        assertFalse(decision.suggestionsAllowed)
    }

    @Test
    fun `the state flow publishes per field and clears on unbind`() {
        val flow = PrivacyStateFlow()
        assertEquals(PrivacyTier.STANDARD, flow.state.value.tier)
        flow.publish(PrivacyDecision.of(true, false, PrivacyProfile.STANDARD))
        assertEquals(PrivacyTier.PASSWORD, flow.state.value.tier)
        flow.clear()
        assertEquals(PrivacyTier.STANDARD, flow.state.value.tier)
    }
}
