package app.zenithboard.ime

import android.view.inputmethod.EditorInfo
import app.zenithboard.core.privacy.PrivacyDecision
import app.zenithboard.core.privacy.PrivacyProfile
import app.zenithboard.core.privacy.PrivacyProfileMatcher
import app.zenithboard.core.privacy.PrivacyStateFlow
import app.zenithboard.engine.FieldContext
import javax.inject.Inject

/** What [ContextDetector] concluded about the field that is about to receive input. */
data class DetectedField(
    val packageName: String,
    val profile: PrivacyProfile,
    val context: FieldContext,
    /** The full decision the field's hints and the app's profile merged into. */
    val decision: PrivacyDecision,
)

/**
 * Merges the two sources of privacy context before any text moves: the editor's own
 * hints (password variations, the no-personalised-learning flag) and the privacy
 * profile of the app that owns the field. The merged [PrivacyDecision] is published to
 * the session-wide [PrivacyStateFlow], so everything downstream — voice routing,
 * diagnostics, the status indicator — reads one flow instead of re-deriving the state.
 *
 * The keyboard deliberately does not watch window titles through an accessibility
 * service: [EditorInfo.packageName] already names the field's app, and granting a
 * keyboard accessibility access would be a bigger privacy step than the one it exists
 * to prevent.
 */
class ContextDetector
    @Inject
    constructor(
        private val profiles: PrivacyProfileMatcher,
        private val privacyState: PrivacyStateFlow,
    ) {
        fun detect(info: EditorInfo?): DetectedField {
            val packageName = info?.packageName?.trim()?.lowercase().orEmpty()
            val profile = profiles.match(packageName.ifEmpty { null })
            val noLearning = info?.imeOptions?.and(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
            val password = FieldFlags.from(info?.inputType ?: 0, noLearning).password
            // The cloud opt-in is consulted where cloud work actually starts (the voice
            // pipeline); the published decision stays conservative so a status display
            // can never promise more privacy than is guaranteed.
            val decision = PrivacyDecision.of(password, noLearning, profile)
            privacyState.publish(decision)
            // A profile can only add privacy: a password field stays a password field, and
            // a secret-chat app makes every field inside it behave like incognito.
            val context = FieldContext(incognito = noLearning || profile.forcesIncognito, password = password)
            return DetectedField(packageName, profile, context, decision)
        }
    }
