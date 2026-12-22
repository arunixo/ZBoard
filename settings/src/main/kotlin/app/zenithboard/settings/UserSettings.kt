package app.zenithboard.settings

import app.zenithboard.core.layout.OneHandedSide

/** Where speech is turned into text. AUTO prefers the device and only then the cloud. */
enum class VoiceProcessingMode { AUTO, ON_DEVICE, CLOUD }

/**
 * Everything the user can configure. Values are immutable snapshots; the repository is the
 * only component allowed to write them, and every write goes through a suspend setter.
 *
 * API keys never appear here in plain text: [voiceApiKey] and friends are sealed by
 * [SecretStore] and only opened for the moment a request is built.
 */
data class UserSettings(
    val themePresetId: String = ThemePresets.DEFAULT_ID,
    val customThemeJson: String? = null,
    val dynamicColor: Boolean = false,
    val iconPackId: String = IconPackIds.DEFAULT,
    /** Slot name to ARGB colour; a slot present here wins over the chosen theme. */
    val colorOverrides: Map<String, Long> = emptyMap(),
    /** Local-Only: no network at all, for any feature. */
    val localOnly: Boolean = false,
    /** Lets cloud processing run even when the edited field is incognito. */
    val cloudInIncognito: Boolean = false,
    val voiceMode: VoiceProcessingMode = VoiceProcessingMode.AUTO,
    val proxyUrl: String? = null,
    val voiceApiKey: String? = null,
    val translationApiKey: String? = null,
    val gifApiKey: String? = null,
    /** Hacker mode: function-key row, sticky modifiers and the Command Palette. */
    val developerMode: Boolean = false,
    /** Docks the keyboard to one side of the screen so a thumb can reach every key. */
    val oneHanded: OneHandedSide = OneHandedSide.NONE,
    /** Translates dictation before it is committed (offline first, cloud with a key). */
    val translationEnabled: Boolean = false,
    /** Language dictation is translated into; the source is detected per transcript. */
    val translationTargetLanguage: String = "en",
    /** The active layout pack: the bundled English one or an installed language pack. */
    val activeLanguagePackId: String = "en_US",
    /** Where the Language Store downloads packs from; null uses the built-in default. */
    val languagePackCdnUrl: String? = null,
    /** Package name to PrivacyProfile id; the user's app-by-app privacy overrides. */
    val packageProfiles: Map<String, String> = emptyMap(),
    /** Ticks the vibration motor on key touch-down; the system keyboard-tap feedback. */
    val hapticsEnabled: Boolean = true,
    /** Whether the launcher icon shows in the app list (Gboard's "Show in app list"). */
    val launcherIconVisible: Boolean = true,
    /** Draws the digit row above the letters on the main page (Gboard's "Number row"). */
    val numberRow: Boolean = false,
    /** Interprets long finger swipes across the keys as word input. */
    val glideEnabled: Boolean = true,
    /** Key height multiplier; 1.0 is the shipped72 dp row. */
    val keyHeightScale: Float = 1f,
    /** Key label text size multiplier; 1.0 is the shipped22 sp. */
    val textScale: Float = 1f,
    /** Splits the keys into two halves with a draggable centre gap. */
    val splitEnabled: Boolean = false,
    /** Where the split gap sits,0.3–0.7 of the keyboard width. */
    val splitFraction: Float = 0.5f,
    /** Gap between keys multiplier;1.0 is the shipped6 dp. */
    val keyGapScale: Float = 1f,
    /** Offer contact names in the suggestion strip (needs READ_CONTACTS). */
    val contactSuggestions: Boolean = false,
    /** Capitalise the first word of each sentence. */
    val autoCapitalize: Boolean = true,
    /** Show the word-suggestion strip at all. */
    val suggestionsEnabled: Boolean = true,
    /** Use the previous words as context for next-word suggestions. */
    val nextWordSuggestions: Boolean = true,
    /** Offer related emoji in the strip while typing (text-to-emoji). */
    val textToEmoji: Boolean = true,
    /** Emoji grid cell size multiplier;1.0 is the shipped44 dp. */
    val emojiSize: Float = 1f,
    /** Show the globe key that cycles installed languages (needs >1 pack). */
    val languageSwitchKey: Boolean = true,
    /** Show the latest clipboard entry (and its phone/e-mail) in the strip. */
    val clipboardSuggestions: Boolean = true,
    /** A row of recently used emoji above the bottom row on the main page. */
    val emojiFastRow: Boolean = false,
    /** A row of recently used emoji on the symbols page. */
    val emojiInSymbols: Boolean = true,
    /** Draw the finger's glide path across the letters. */
    val glideTrail: Boolean = true,
    /** Swiping left from Delete deletes the previous word. */
    val glideDelete: Boolean = true,
    /** Dragging across the space bar moves the cursor. */
    val glideCursor: Boolean = true,
) {
    val isProxyConfigured: Boolean
        get() = !proxyUrl.isNullOrBlank()
}

/** Identifiers of the bundled theme presets; the definitions themselves live in :core. */
object ThemePresets {
    /** Follows the system light/dark setting — Gboard's "System auto". */
    const val DEFAULT_ID = "system_auto"
    const val SYSTEM_AUTO_ID = "system_auto"
}

/** Identifiers of the bundled icon packs (implemented in :ui). */
object IconPackIds {
    const val DEFAULT = "outline"
    const val FILLED = "filled"
}
