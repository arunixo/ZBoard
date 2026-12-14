package app.zenithboard.core.privacy

/**
 * How the keyboard treats a whole app, independent of what its editor fields claim.
 *
 * The editor's own hints (password flags, the no-learning flag) always stay authoritative
 * for a given field. A profile can only make the keyboard *more* private than the field
 * asks for — never less — so a profile is applied before the editor hints are merged.
 */
enum class PrivacyProfile(val id: String, val forcesIncognito: Boolean) {
    /** Everything behaves normally: learning and suggestions follow the field's hints. */
    STANDARD("standard", false),

    /**
     * End-to-end encrypted messengers and secure mail clients. Their editors often do not
     * raise Android's privacy flags, so the keyboard raises them itself: no learning, and
     * cloud features need the usual explicit opt-in.
     */
    SECRET_CHAT("secret_chat", true),

    /** Banking and wallet apps: treated like incognito fields everywhere. */
    FINANCE("finance", true),
    ;

    companion object {
        /** Restores a profile from its persisted id; unknown ids fall back to null. */
        fun byId(id: String): PrivacyProfile? = entries.firstOrNull { it.id == id }
    }
}

/**
 * Maps an installed app's package name to the [PrivacyProfile] the keyboard applies there.
 *
 * Resolution order: the user's explicit override, then the curated table of encrypted
 * messengers and secure mail, then a sub-package prefix match on the curated entries, then
 * shape heuristics for banking and wallet packages, then [PrivacyProfile.STANDARD].
 *
 * The keyboard deliberately does not watch window titles through an accessibility service:
 * [android.view.inputmethod.EditorInfo.packageName] already names the app the field belongs
 * to, and granting a keyboard accessibility access would be a larger privacy step than the
 * one it exists to prevent.
 */
class PrivacyProfileMatcher(overrides: Map<String, PrivacyProfile> = emptyMap()) {

    private val userOverrides = overrides.entries.associate { it.key.lowercase() to it.value }.toMutableMap()

    /** Applies or replaces the user's choice for one app; `null` clears the override. */
    fun setOverride(
        packageName: String,
        profile: PrivacyProfile?,
    ) {
        val id = packageName.trim().lowercase()
        if (profile == null) userOverrides.remove(id) else userOverrides[id] = profile
    }

    /** Replaces the whole user override table; used when imported settings arrive. */
    fun setOverrides(overrides: Map<String, PrivacyProfile>) {
        userOverrides.clear()
        userOverrides.putAll(overrides.entries.associate { it.key.lowercase() to it.value })
    }

    /** The user's overrides, for display and for export. */
    fun overrides(): Map<String, PrivacyProfile> = userOverrides.toMap()

    /** The profile for [packageName]; null, blank or unknown packages stay standard. */
    fun match(packageName: String?): PrivacyProfile {
        if (packageName.isNullOrBlank()) return PrivacyProfile.STANDARD
        val id = packageName.trim().lowercase()
        userOverrides[id]?.let { return it }
        CURATED[id]?.let { return it }
        CURATED.entries
            .firstOrNull { (known, profile) -> id.startsWith("$known.") }?.value
            ?.let { return it }
        return heuristic(id)
    }

    /**
     * Shape heuristics: banking and wallet packages usually carry a marker in their id.
     * Everything else stays standard; the keyboard never widens its own access.
     */
    private fun heuristic(id: String): PrivacyProfile =
        if (FINANCE_MARKERS.any { id.contains(it) }) PrivacyProfile.FINANCE else PrivacyProfile.STANDARD

    private companion object {
        // Package ids of end-to-end encrypted messengers and secure mail clients.
        private val CURATED: Map<String, PrivacyProfile> =
            mapOf(
                "org.thoughtcrime.securesms" to PrivacyProfile.SECRET_CHAT,
                "com.whatsapp" to PrivacyProfile.SECRET_CHAT,
                "org.briarproject.briar.android" to PrivacyProfile.SECRET_CHAT,
                "network.loki.messenger" to PrivacyProfile.SECRET_CHAT,
                "chat.simplex.app" to PrivacyProfile.SECRET_CHAT,
                "ch.threema.app" to PrivacyProfile.SECRET_CHAT,
                "com.fsck.k9" to PrivacyProfile.SECRET_CHAT,
                "ch.protonmail.android" to PrivacyProfile.SECRET_CHAT,
                "de.tutao.tutanota" to PrivacyProfile.SECRET_CHAT,
            )

        // Package-name markers that reliably mean money is being moved.
        private val FINANCE_MARKERS =
            listOf("bank", "wallet", "paypal", "coinbase", "binance", "payment", "bkash", "nagad", "upi")
    }
}
