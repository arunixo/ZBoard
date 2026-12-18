# Feature parity and gap analysis

ZenithBoard v2.0 is an original, clean-room keyboard: behaviour that people expect from a
modern touch keyboard was used as the specification, and no proprietary code, strings or
assets were copied or inspected. This table records, feature by feature, where the project
stands against the publicly known feature set of mainstream keyboards (Gboard) and the
community mod PixelBoard. "v2.0" marks what this repository contains today.

Statuses: **Implemented** (built and covered by unit tests where testable), **Partial**
(core exists, an aspect is missing), **Not in v1.0** (planned, not built), **Omitted**
(deliberately left out by the privacy constitution in the README and `docs/architecture.md`).

## Typing, corrections and suggestions

| Feature | Status | Where / note |
| --- | --- | --- |
| Suggestion strip with three candidates | Implemented | `KeyboardView` strip, `PredictionEngine` returns up to 3 |
| Prefix completion from a dictionary | Implemented | `TrieDictionary` over the bundled 114,591-word list |
| Next-word prediction | Implemented | `NgramModel` bigram counts, in memory only |
| Spelling correction (edit distance 2) | Implemented | `PredictionEngine` merges the correction signal |
| Suggestions keep the typed capitalisation | Implemented | `TextRules.matchCapitalization` |
| Auto-capitalisation at sentence start | Implemented | `KeyboardController.refreshShift` |
| Double space becomes a period | Implemented | `KeyboardController.type` |
| Long-press symbol popups | Implemented | long-press lists on every key definition |
| Shift release returns to lowercase after one letter | Implemented | manual shift is one-shot |
| Undo for a suggestion tap or a swipe delete | Implemented | the strip shows an "↩ Undo" chip right after the edit; any other edit or a field change clears it (v2.3.0) |
| Dedicated number row | Partial | digits live on the symbols page; no always-on number row option |

## Gestures

| Feature | Status | Where / note |
| --- | --- | --- |
| Glide typing (trace → word) | Implemented | `SwipeGestureDetector` + `GestureDecoder` |
| Swipe left on backspace deletes a word | Implemented | own rule in `wordToDeleteLength` (see architecture.md) |
| Drag on the space bar moves the cursor | Implemented | `SpaceBarDrag`, one character per step |
| Swipe from shift to capitalise | Not in v1.0 | shift is currently tap-only |
| Swipe on space to switch languages | Not in v1.0 | needs the language switcher first |

## Panels and media

| Feature | Status | Where / note |
| --- | --- | --- |
| Emoji page | Implemented | `EmojiCatalog`, 150 curated emoji |
| Emoji suggestions while typing | Implemented | the context reaction bar offers emoji from local rules over the last words (v2.0) |
| Most-used emoji return first in the panel | Implemented | `EmojiUsageTracker` keeps in-memory counts only — nothing persisted, nothing sent, capped at the 64 most recent (v2.3.0) |
| Saved-password chips in the strip (inline autofill) | Implemented | Android 11+: opaque platform views in a row above the keyboard; their contents never enter the process, nothing is stored, and they are wiped the moment the field loses focus (v2.4.0) |
| Clipboard history panel | Implemented | strip key opens this session's copies, newest first; tap to paste raw, Clear wipes; in-memory only (50 × 4000 chars), destroyed with the service, and incognito/password fields record nothing (v2.5.0) |
| AI writing tools | Implemented | selection swaps the strip's suggestions for Rewrite / Formal / Casual / Fix grammar; the result lands in the review overlay and Commit replaces the selection. Sent only to the user's own OpenAI-compatible key, gated by Local-Only and incognito, never stored (v2.6.0) |
| Grammar chips / squiggly underlines | Implemented | strip corrections were already engine-driven (v2.0); v2.7.0 adds the system spell checker service — red underlines + the platform's suggestion popup in any standard text field, driven by the bundled dictionary on device, English-only, names/acronyms/other scripts never flagged, checked text stored nowhere |
| Camera OCR | Implemented | strip camera key → system camera (no permission) → ML Kit bundled Latin-script recognition **on device** → review overlay → insert. Photo deleted after reading; Bengali script pending its own engine (v2.8.0) |
| Rboard import | Implemented | Settings › Appearance → any community `.pack`/`.zip`/lone theme zip → palette mapped onto the keyboard's slots (dark/light stock base fills the gaps), multi-theme packs ask which to keep, applied through the store's save path so no other setting moves (v2.9.0) |
| 20+ languages | Implemented | Language Store lists 22 digest-verified packs (21 new in v2.10.0): layout + starter dictionary each, native scripts on standard arrangements, Latin accents on long-press, built reproducibly and re-checked in CI by `LanguagePackRepoTest` |
| GIF and sticker search in the keyboard | Implemented | `MediaPanel` + Giphy with the user's own key, lazy grid, debounced search |
| Rich media insert (`commitContent`) | Partial | GIFs and stickers are inserted as links; inline bitmap insert needs a FileProvider |
| Clipboard toolbar (cut/copy/paste) | Not in v1.0 | |

## Voice

| Feature | Status | Where / note |
| --- | --- | --- |
| On-device voice typing | Implemented | `SystemSpeechEngine` uses the system recognizer and prefers offline models (the service decides whether it honours that) |
| Cloud voice typing | Implemented | `CloudSpeechEngine`, OpenAI-compatible endpoint, user's own key, `Endpointer` silence stop, buffers wiped after use |
| Voice stays available in incognito fields | Implemented | device route always allowed; the cloud route only with an explicit opt-in |
| Spoken text committed as arranged text | Implemented | `commitWholeText` types the recognised sentence and feeds its words to the session model |
| Grammar polish of the transcript ("say it, it lands polished") | Implemented | `TranscriptPolisher` fixes punctuation, spacing and case deterministically; words are never rewritten (v2.0) |
| Spoken filler sounds ("um", "uh") dropped before anything lands | Implemented | `TranscriptPolisher` strips standalone fillers and the punctuation they leave behind; filler-like words such as "uh-huh" survive (v2.3.0) |
| Automatic punctuation after dictation | Not in v1.0 | depends on the recognizer's output |
| Live partial transcript in the strip | Not in v1.0 | the strip shows the listening state instead |

## Translation and languages

| Feature | Status | Where / note |
| --- | --- | --- |
| Meaning-first translation in the strip (Bn↔En) | Implemented | `VoiceTranslationCoordinator`: the offline engine first (it works in incognito and Local-Only), a user-keyed cloud engine as fallback, the overlay shows both texts and nothing lands without a tap (v2.0) |
| Downloadable language packs | Implemented | the Language Store downloads SHA-256-verified packs, extracts them zip-slip-safely and hot-loads the words into the live dictionary; a starter Bengali pack ships in the repository (v2.0) |
| Language name on the space bar | Not in v2.0 | |
| 11+ additional layouts (Bengali, Hindi, Spanish, …) | Partial | the Bengali starter pack ships with its own layout; the other nine are still to author |

## Privacy and security

| Feature | Status | Where / note |
| --- | --- | --- |
| Nothing typed or spoken is written to disk | Implemented | session dictionary lives in memory; no history file, database or content log exists |
| Password fields get no suggestions | Implemented | enforced in `KeyboardController` and again in the engine |
| Private fields share only the word being typed with the engine | Implemented | enforced in the controller; the engine refuses to learn a second time |
| Local-Only mode (no network at all) | Implemented | `NetworkPolicy` + `LocalOnlyInterceptor` in every HTTP client |
| HTTPS only, system CAs only | Implemented | `network_security_config` |
| `allowBackup="false"`, `FLAG_SECURE` on Settings | Implemented | manifest and `SettingsActivity` |
| Learned words, personal dictionary, contact suggestions, cloud sync | Omitted | privacy constitution: the keyboard learns nothing that survives the session |
| Content filtering or word blocking | Omitted | privacy constitution: nothing typed is filtered or replaced |
| Optional proxy for the keyboard's own traffic | Implemented | `ProxyConfig` / `ProxyTunnel` (the proxy operator can see the traffic) |
| Analytics with counts only, off by default in Local-Only | Implemented | `AnalyticsGate` |

## Appearance and settings

| Feature | Status | Where / note |
| --- | --- | --- |
| Theme presets | Implemented | seven presets including Sakura (anime) |
| Custom theme JSON import with reset | Implemented | `ThemeParser`, pure-Kotlin and unit tested |
| Wallpaper-derived palette | Implemented | Android 12+ dynamic colours |
| Icon packs | Implemented | outline and filled, original vectors |
| Material 3 settings screen | Implemented | `SettingsActivity`, `FLAG_SECURE` |
| One-handed mode | Implemented | docks to either side, tap the strip to swap sides (v2.0) |
| Check for updates from GitHub releases | Implemented | the releases API is compared with the running version; Local-Only stops it like every request (v2.0) |
| First-launch migration of another keyboard's settings | Implemented | export/import of the keyboard's own settings as JSON, a one-tap import of the system personal dictionary, and a mapping table of familiar behaviours (v2.0); there is no Gboard database to read, so nothing beyond that is claimed |
| Terminal-style keyboard (Esc/Tab/Ctrl/Alt/Fn) | Implemented | hacker mode's function row sends hardware keycodes; sticky modifiers apply to the next letter (v2.0) |
| Command palette | Implemented | `/date`, `/time`, `/copy`, `/paste`, `/selectall`, `/translate`, `/voice`, `/screenshot`, `/open <package>`, fuzzy-searched (v2.0) |
| Context-aware switching by owning app | Implemented | privacy profiles: encrypted messengers and banking apps act as incognito automatically (v2.0) |

## Why some things are missing

v2.0 keeps the keyboard small, private and verifiable: every implemented behaviour is
exercised by unit tests on the JVM (403 tests at the time of writing), and nothing sends
content anywhere without an explicit user key and an explicit network purpose. The largest
remaining gaps — the swipe-from-shift gesture, a floating keyboard and richer inline
media — are additive features that do not change this
foundation, and they are listed as the next work items rather than silently promised.
