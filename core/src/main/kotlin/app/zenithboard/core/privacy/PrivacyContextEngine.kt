package app.zenithboard.core.privacy

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How private the keyboard must treat the field about to receive input. Tiers exist so
 * the UI can explain *why* a feature stepped aside ("password field" vs "encrypted
 * messenger"), while the decision booleans are what the engine actually consults.
 */
enum class PrivacyTier {
    /** The field raised no flags and the owning app is not profiled. */
    STANDARD,

    /** The field asked for no personalised learning (incognito composer). */
    FIELD_INCOGNITO,

    /** A password field: no learning, no suggestions, no reactions, nothing. */
    PASSWORD,

    /** The owning app is an end-to-end encrypted messenger or secure mail client. */
    SECURE_APP,

    /** The owning app is a banking or wallet package. */
    FINANCE,
}

/**
 * What the keyboard may do in the current field, derived once at field bind time and
 * published for the rest of the session.
 *
 * The rule the whole engine obeys: **a source can only add privacy, never remove it.**
 * The field's own hints and the app's profile are merged with min(), so a profile cannot
 * un-password a field and a password field cannot be talked into learning by a chat app.
 */
data class PrivacyDecision(
    val tier: PrivacyTier,
    /** New words may be learned from this field (the bigram model and user dictionary). */
    val learningAllowed: Boolean,
    /** Suggestions may be shown; password fields get none at all. */
    val suggestionsAllowed: Boolean,
    /** Words typed before the cursor may reach the prediction engine as context. */
    val contextWordsAllowed: Boolean,
    /** Cloud features (cloud speech, cloud translation) may run, given the user's opt-in. */
    val cloudAllowed: Boolean,
) {
    companion object {
        /**
         * Merges the field hints and the app profile. [userCloudOptIn] is the user's
         * explicit "cloud in incognito" switch; it can only ever *enable* a feature the
         * tier permits, never one the tier forbids — a password field stays closed.
         */
        fun of(
            password: Boolean,
            noPersonalizedLearning: Boolean,
            profile: PrivacyProfile,
            userCloudOptIn: Boolean = false,
        ): PrivacyDecision {
            val profileIncognito = profile.forcesIncognito
            val incognito = noPersonalizedLearning || profileIncognito
            return when {
                password ->
                    PrivacyDecision(
                        tier = PrivacyTier.PASSWORD,
                        learningAllowed = false,
                        suggestionsAllowed = false,
                        contextWordsAllowed = false,
                        cloudAllowed = false,
                    )

                profile == PrivacyProfile.FINANCE ->
                    PrivacyDecision(
                        tier = PrivacyTier.FINANCE,
                        learningAllowed = false,
                        suggestionsAllowed = true,
                        contextWordsAllowed = false,
                        cloudAllowed = false,
                    )

                profileIncognito ->
                    PrivacyDecision(
                        tier = PrivacyTier.SECURE_APP,
                        learningAllowed = false,
                        suggestionsAllowed = true,
                        contextWordsAllowed = false,
                        cloudAllowed = userCloudOptIn,
                    )

                incognito ->
                    PrivacyDecision(
                        tier = PrivacyTier.FIELD_INCOGNITO,
                        learningAllowed = false,
                        suggestionsAllowed = true,
                        contextWordsAllowed = false,
                        cloudAllowed = userCloudOptIn,
                    )

                else ->
                    PrivacyDecision(
                        tier = PrivacyTier.STANDARD,
                        learningAllowed = true,
                        suggestionsAllowed = true,
                        contextWordsAllowed = true,
                        cloudAllowed = true,
                    )
            }
        }
    }
}

/**
 * The live privacy state of the input session, one decision per bound field.
 *
 * Everything that needs to react to privacy — the service gating cloud features, the
 * status indicator, diagnostics — reads this one flow instead of re-deriving the state
 * from editor flags in four different places.
 */
class PrivacyStateFlow {
    private val _state = MutableStateFlow(PrivacyDecision.of(false, false, PrivacyProfile.STANDARD))

    /** The decision for the field currently bound; standard until the first bind. */
    val state: StateFlow<PrivacyDecision> = _state.asStateFlow()

    /** Publishes the decision for a freshly bound field. */
    fun publish(decision: PrivacyDecision) {
        _state.value = decision
    }

    /** Clears back to standard when no field is bound. */
    fun clear() {
        _state.value = PrivacyDecision.of(false, false, PrivacyProfile.STANDARD)
    }
}
