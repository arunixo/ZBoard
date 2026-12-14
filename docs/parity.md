# Feature parity and gap analysis

ZenithBoard v1.0 is an original, clean-room keyboard: behaviour that people expect from a
modern touch keyboard was used as the specification, and no proprietary code, strings or
assets were copied or inspected. This table records, feature by feature, where the project
stands against the publicly known feature set of mainstream keyboards (Gboard) and the
community mod PixelBoard. "v1.0" marks what this repository contains today.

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
| Undo autocorrect on backspace | Not in v1.0 | corrections are committed on selection; a restore-the-typed-word step is planned |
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
| Emoji suggestions while typing | Not in v1.0 | |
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
| Grammar polish of the transcript ("say it, it lands polished") | Not in v1.0 | the recognised text is committed as recognised |
| Automatic punctuation after dictation | Not in v1.0 | depends on the recognizer's output |
| Live partial transcript in the strip | Not in v1.0 | the strip shows the listening state instead |

## Translation and languages

| Feature | Status | Where / note |
| --- | --- | --- |
| Meaning-first translation in the strip (Bn↔En) | Not in v1.0 | `NetworkPolicy` reserves the TRANSLATION purpose and the settings hold a `translationApiKey` slot; the engine is not built |
| Downloadable language packs | Partial | the `LanguagePack` layout model (rows, long-press, digits) exists and English is built in; the pack download, storage and the language switcher are not built |
| Language name on the space bar | Not in v1.0 | |
| 11+ additional layouts (Bengali, Hindi, Spanish, …) | Not in v1.0 | the layout JSON format is ready to receive them |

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
| One-handed mode | Not in v1.0 | |
| Check for updates from GitHub releases | Not in v1.0 | |
| First-launch migration of another keyboard's settings | Not in v1.0 | |

## Why some things are missing

v1.0 keeps the keyboard small, private and verifiable: every implemented behaviour is
exercised by unit tests on the JVM (195 tests at the time of writing), and nothing sends
content anywhere without an explicit user key and an explicit network purpose. The largest
gaps — translation, the language download system, the functional keyboard and one-handed
mode — are additive features that do not change this foundation, and they are listed as the
next work items rather than silently promised.
