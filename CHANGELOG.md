# Changelog

All notable changes to ZBoard are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions follow SemVer.

## [2.18.0] - 2026-12-22

The identity round: every piece of information the app carries now reads
ZBoard — including the package itself.

### Changed

- **Package / application id: `app.zenithboard` → `app.zboard`.** The Kotlin
  package, Gradle namespaces, proguard keeps, launcher-icon component names,
  DataStore file, CI artifacts and the emulator test script all moved with it.
  Because the application id changes, this is a fresh install: reinstall the
  new APK over the old app once (re-enable the keyboard and re-add language
  packs, restoring the settings backup if you have one).
- **In-app identity note** (Advanced): ZBoard is an independent open-source
  keyboard, not made by or affiliated with Google — Gboard inspired the
  settings structure, nothing more; the Z stands for Zenith.
- **README**: a new "What is ZBoard?" section states the same plainly and
  explains the name — Z for Zenith, continued from the project's earlier
  ZenithBoard.
- Release titles, repository description, dictionary header, the Giphy-key
  hint and every remaining string now say ZBoard.

## [2.17.0] - 2026-12-22

The last two rounds folded in: a real Bengali OCR engine and a glide decoder
that scores swipes the way the strong commercial keyboards do.

### Added

- **Bengali camera OCR.** ML Kit only ships a Latin text model, so a photo
  scanned while the Bengali pack is active now runs through on-device
  Tesseract with the bundled `ben` language data (836 KB, copied into
  internal storage once). The engine is vendored as an AAR with prebuilt
  libtesseract for every release ABI — no network, no cloud, and a Tesseract
  failure falls back to the Latin recognizer so the capture is never wasted.

### Changed

- **Glide classifier v2** (`GestureDecoder`): the glide must now begin at the
  word's first key (a hard start anchor — mid-word swipes can no longer
  match unrelated words), the opening third of the path weighs more because
  the first letters decide the word, the path is scored against the actual
  key centres it passed (not just the polyline between them), and every
  visited key far from the word costs a detour penalty. The dictionary
  snapshot is cached per trie revision instead of re-walking every gesture.

## [2.16.0] - 2026-12-21

The rebrand round: **the keyboard is now ZBoard** — a fresh identity matched
against the user's own Gboard 18.8.4 APK, with Gboard's remaining settings
imported as real, wired features.

### Changed

- **New name: ZBoard.** The launcher label, the IME name shown in the system
  keyboard list, the setup screens and every user-facing string now read
  ZBoard (the package id stays `app.zboard` so installs update in place
  and the IME keeps its identity).
- **New launcher icon**: a Google-blue diagonal gradient with a bold white Z
  over three key dots — drawn from scratch as an adaptive icon (background,
  foreground and themed-icon monochrome).

### Added — Gboard settings imported as real features

- **Clipboard section** (Gboard's serial position, after Voice typing): the
  latest copied text leads the strip while a field is empty, and a phone
  number or address parsed out of it joins as an extra chip — both gated by
  one switch. Screenshots-in-clipboard is deliberately not offered: our
  history stores text, and a switch that does nothing will not ship.
- **Emoji Layout** (Emojis, stickers and GIFs): "Emoji fast-access row" puts
  the most recently used emoji above the bottom row on the main page, and
  "Emoji in symbols keyboard" does the same on the symbols page — real keys
  that type, straight from the in-memory usage tracker.
- **Glide typing screen**: Glide trail (the finger's path is drawn behind the
  keys in the accent colour), Glide delete and Glide cursor control as
  individual switches over the gestures that already existed.
- Settings backup covers all six new fields.

## [2.15.0] - 2026-12-21

The Gboard-parity round: measured against the user's own Gboard 18.8.4 APK
(resource analysis:48dp keys,54dp on tall phones,48dp strip,8dp radius) and
his screenshots of Gboard's settings screens.

### Changed

- **Key geometry now matches Gboard's**: key height72dp → **54dp** (Gboard's
  h720dp value — the old keys made the board half again as tall as Gboard's),
  key gap6 → **5dp**, row gap7 → **5dp**, corner radius12 → **8dp**, suggestion
  strip44 → **48dp**. The Key height slider still scales from the new base.
- **Default theme = "System auto"** (Gboard's first tile): follows the system
  light/dark setting instead of always opening light; the dynamic wallpaper
  palette now also respects night mode. A new "System auto" tile appears first
  in the theme picker.

### Fixed

- **Language switch (the Bengali trap)**: with more than one pack installed the
  bottom row now carries a globe key between123 and the comma; one tap cycles
  to the next pack (bundled English first), so Bengali → English is one key
  away. Preferences has the Gboard "Language switch key" toggle; the key hides
  itself when only one pack exists.

### Added

- **"Corrections and suggestions"** section in Gboard's serial position with
  wired switches: Auto-capitalisation, Suggestion strip, Next-word suggestions,
  Suggest contacts (permission flow unchanged).
- **Dictionary section**: the personal dictionary read straight from the system
  provider, with a word-count entry and a list dialog.
- **Emojis, stickers and GIFs** gains Gboard's Emoji size slider (grid cells
  scale live) and the Text-to-emoji switch (gates the related-emoji strip).
- Settings backup covers all six new fields.

## [2.14.0] - 2026-12-21

### Added

- **Dial pad in phone and number fields**: focusing a phone or numeric field
  swaps the letters for a five-row dial pad — nine digits, a filler key
  ("*" for phone fields, "." for numbers), backspace, and a full-width enter
  bar at the bottom. The switch is automatic from the field's input type, like
  Gboard's; every other field keeps the normal layout.
- **Contact name suggestions** (opt-in, new "Text correction" section in
  Gboard's serial position between Glide typing and Voice typing): names from
  the device's contacts join the strip right after the best dictionary word
  while you type their prefix. Enabling the switch asks for contacts access
  first and only records the setting when access is granted; names are read
  once, on device, never leave it, and a denial simply keeps the feature off.
  Covered by the settings backup like every other switch.

### Verified

- **Emoji search** was audited end to end: the picker's search field re-filters
  the in-memory `EmojiSearchIndex` per keystroke (with recent-first ordering
  when the query is empty) and is covered by `EmojiSearchIndexTest` — no change
  was needed.

## [2.13.0] - 2026-12-21

### Added

- **Split keyboard** (Preferences): every row is cut into two halves with an
  empty channel between them — each half re-normalises its keys over the space
  it has, so touch targets stay rectangular and the gap lines up across all
  rows. Drag the centre bar to re-seat it anywhere from30% to70% of the width;
  the position persists. Layout geometry is unit tested (no key ever sits in
  the gap, both halves stay populated even at the extremes).
- **Key gap slider** (Preferences): the space between keys,50%–160% of the
  shipped6 dp, applied live like the other sizing sliders.
- **Backup / restore** (Advanced): every setting exports as one JSON document
  through the system document picker and imports back the same way. Unknown
  fields are ignored, missing ones keep defaults, and API keys are never
  written into or touched by a backup — they are sealed per device. Round-trip
  and validation covered by `SettingsBackupTest`.

## [2.12.2] - 2026-12-21

### Fixed

- **Keyboard crash on Xiaomi (Android 11), from the field trace:**
  `IllegalStateException: ViewTreeLifecycleOwner not found from
  LinearLayout{… parentPanel}` while the input view attaches. Some devices wrap
  our input view in an internal panel, and a view attached there looks for the
  lifecycle owner *upwards* from that panel — the tags we set on our own
  ComposeView sit below it and are never seen. The view-tree owners (lifecycle,
  view-model store, saved state) are now also set on the window decor and the
  input container before every show, so every subtree in the IME window finds
  them.
- **Guarded IME faults now leave a trace.** Caught failures (input-view
  creation, controller build) append to the same crash report the setup screen
  offers for copying, instead of vanishing into the debug-only log.

### Changed

- **CI covers the field configuration.** The emulator gate now runs on API 29
  *and* API 30, and installs the release APK downloaded from the build job
  (the previous run silently fell back to debug, because this job never had
  the release outputs on disk).

## [2.12.1] - 2026-12-20

### Fixed

- **Keyboard never opening on a device (field report: Redmi 10A).** The IME
  runs inside the app's process, so any fault while the input method starts
  takes the whole app down with it — the observed "tap the try-field, app
  closes" and "no keyboard anywhere". Three defences now stand in that path:
  the input view falls back to a visible notice instead of dying, a controller
  that fails twice becomes a null controller instead of a crash, and a language
  pack that will not parse falls back to the built-in layout.
- **Crash reports from the field.** Every uncaught crash (IME included) is
  written to `last_crash.log`; the setup screen offers it for copying when one
  exists, so a device that still fails can hand back the exact stack.

### Changed

- **CI now tests what users run.** The emulator gate installs the *release*
  (R8-minified) APK, enables and selects the IME, taps the setup screen's
  try-field and requires the keyboard to be actually shown with an empty crash
  buffer — previously only the launcher tap of the debug APK was tested, so an
  input-method crash could ship unnoticed.

## [2.12.0] - 2026-12-12

### Changed

- **Relicensed to GPL-3.0-or-later** (owner-approved) so mature open-source
  keyboard code can be incorporated directly; Apache-2.0 dependencies remain
  compatible. No third-party keyboard code ships in this release yet.

### Added

- **Number row** (Preferences): draws `1`-`0` above the letter rows on the
  main page; packs with native digits use those instead, and the symbol page
  is never given a second digit row.
- **Glide typing switch** (Glide typing section): turning it off stops swipe
  interpretation while taps, long-press accents and every other gesture keep
  working.
- **Key height** and **Key text size** sliders (Preferences): independent
  multipliers for row height (`85`–`130%`) and key label size (`75`–`150%`),
  applied live through the whole key area including one-handed mode.

## [2.11.0] - 2026-12-12

### Fixed

- **Setup step 1 could never show as done.** The activity compared its own
  component name against `Settings.Secure.ENABLED_INPUT_METHODS`, which always
  lists the IME *service* (`ZenithImeService`), so "Step 1 — Add ZBoard"
  stayed unchecked no matter how often the keyboard was enabled. It now
  compares the service component, so the step ticks on the first enable — the
  real cause of "keyboard doesn't turn on" reported on Redmi devices.
- All 23 supported locales are now declared as subtypes in `method.xml` (it
  listed only `en_US`), so system language switching and every pack's native
  name resolve correctly.

### Changed

- **Settings reordered to Gboard's layout**: Languages (with a "Manage
  languages" entry point that opens the pack store), Preferences
  (One-handed, Key vibration, Show in app list), Voice typing, Translation,
  Emojis/stickers & GIFs, Theme, Privacy, Advanced (proxy, keys, hacker mode).

### Added

- **Show in app list** (Preferences): hides the launcher icon while the
  keyboard keeps working — Gboard's "App icon" switch. Picking an icon while
  hidden remembers the choice; switching back on restores it.

## [2.10.1] - 2026-12-12

### Fixed

- Language-pack quality pass across all 22 packs: no long-press neighbour key
  lands on a different script (Arabic, Azerbaijani, Bosnian, Czech, French,
  German, Greek, Hebrew, Hindi, Hungarian, Italian, Polish, Portuguese,
  Romanian, Russian, Spanish, Swedish, Turkish, Ukrainian, Vietnamese), the
  Indonesian keymap's duplicated `dunia` entry, and Bengali packs rebuilt so
  the shipped archive matches the fix.

## [2.10.0] - 2026-12-12

### Added

- **Twenty-plus languages in the store.** The Language Store now offers 22
  packs — Arabic, Czech, French, German, Greek, Hebrew, Hindi, Hungarian,
  Indonesian, Italian, Dutch, Persian, Polish, Portuguese, Romanian, Russian,
  Spanish, Swedish, Turkish, Ukrainian, Vietnamese, plus the existing Bengali.
  Each pack ships a layout for its script (native arrangements for the
  non-Latin ones, accents and special letters on long-press for the Latin
  ones) and a starter dictionary of the language's core everyday words with
  rank-based frequencies. The packs are built reproducibly by
  `tools/build_language_packs.py`, which validates every layout and word list
  against the app's own parser rules before zipping; `LanguagePackRepoTest`
  (3) re-checks the shipped catalogue in CI — digests match the manifest,
  every archive extracts through the app's safety rules, every layout and
  word line parses, and the store really does list twenty-plus languages.
  Rebuilds of unchanged data are byte-identical, so digests stay stable.

### Notes

- Test suite: 403 tests (was 400).

## [2.9.0] - 2026-12-12

### Added

- **Rboard pack import.** Settings › Appearance › *Import Rboard pack…* opens
  any `.pack` / `.zip` from the community (or a lone theme zip) and turns it
  into this keyboard's colours: every theme's `metadata.json` identity and
  `variables.css` palette maps onto the keyboard's slots, dark/light picks the
  right stock base for anything the file leaves out, packs with several themes
  ask which one to keep, and saving moves no other setting (the online-store
  apply path, reused). Preview images and Gboard style sheets are ignored —
  they describe how Gboard paints, not which colours this keyboard uses.
  Verified against a real pack from the community repository. Guarded by
  `RboardPackParserTest` (5): pack and lone-zip inputs, light/dark base with
  partial palettes, non-zip tolerance, duplicate ids.

### Notes

- Test suite: 400 tests (was 395).

## [2.8.0] - 2026-12-12

### Added

- **Camera OCR.** A camera key in the strip opens the system camera (no
  permission needed — the camera app does the capturing, into a private
  FileProvider file); when the keyboard comes back up the photo is recognized
  **on device** with ML Kit's bundled Latin-script model, the recognized text
  lands in the review overlay, and Commit inserts it (or replaces the selection).
  The photo is deleted right after recognition, the capture directory is wiped
  on every new shot and on teardown, and nothing about the image or its text
  leaves the phone. Empty photos say so instead of failing silently. Known
  limit, stated honestly: ML Kit ships no Bengali script model — Bengali photo
  OCR is queued as a separate engine (Tesseract). Guarded by
  `CameraOcrWiringTest` (2).

### Notes

- Test suite: 395 tests (was 393).

## [2.7.0] - 2026-12-12

### Added

- **Squiggly underlines — the system spell checker.** ZBoard now offers
  itself as a spell checking service: enable it in *Settings → System → Languages
  & input → Spell checking* and standard text fields anywhere on the phone get
  red underlines under misspelled words, with the platform's own suggestion
  popup — driven by the keyboard's bundled 114k-word dictionary. It checks each
  word on the spot; the checked text never leaves the process, nothing is stored,
  and only English sessions are marked (the bundled word list is English).
  Capitalised names, acronyms, digits, apostrophes and other scripts are left
  alone by design — a squiggle on a name is worse than no squiggle. Word
  suggestions in the strip already covered corrections while typing; this closes
  the squiggle half of the gap. Guarded by `SpellCheckRulesTest` (6) and
  `SpellCheckerWiringTest` (2).

### Notes

- Test suite: 393 tests (was 385).

## [2.6.0] - 2026-12-12

### Added

- **AI writing tools over a selection.** Select text and the strip swaps its word
  suggestions for four tools — Rewrite, Formal, Casual, Fix grammar. Each one sends
  only the selected text to the user's own OpenAI-compatible key (the existing
  translation key, relabelled "OpenAI key (translation + AI writing)") and brings
  back a result in the review overlay: edit it, Commit replaces the selection,
  Discard leaves it untouched. Nothing is stored or learned from either side. The
  call passes the same privacy gate as translation — Local-Only mode and incognito
  fields refuse before anything leaves the device, with a toast saying why, and a
  missing key points at settings. `ApiWritingEngineTest` (5) and
  `AiWritingWiringTest` (2) lock the engine and every seam.

### Fixed

- **The voice translation overlay never appeared.** The coordinator held the
  finished translation for the overlay, but nothing ever copied it into the view's
  state, and the next keyboard update wiped it — so a translated transcript was
  silently dropped. The service now syncs the coordinator's pending result into the
  overlay (the same overlay the AI writing tools reuse), and the accept path is
  unchanged.

### Notes

- Test suite: 385 tests (was 378).

## [2.5.0] - 2026-12-12

### Added

- **Clipboard history panel.** A clipboard key in the tool strip opens a panel with
  everything copied while the keyboard was active — newest first, tap an entry to
  paste it exactly as copied (no auto-spacing, no learning from it), and a Clear
  button drops the lot. The history is in-memory and session-only: it lives in the
  IME service alone, is capped at 50 entries of 4000 characters each, is never
  written to disk or sent anywhere, and is destroyed with the service. Incognito
  and password fields record nothing and show nothing — the listener does not even
  read the clipboard while such a field is focused. The live clipboard joins the
  panel when it opens, so a copy made before the keyboard saw it still appears.
  Guarded by `ClipboardHistoryTest` and `ClipboardWiringTest`.

### Fixed

- Changelog release dates: every entry claimed a future day; they now all read the
  day the work actually shipped.

### Notes

- Test suite: 378 tests (was 369).

## [2.4.0] - 2026-12-12

### Added

- **Saved-password chips in the strip.** On Android 11+ the keyboard now participates
  in the platform's inline autofill: when the focused field matches an entry in the
  system password manager (Google Password Manager, Bitwarden, …), up to three chips
  appear in their own row above the keyboard and a tap fills the field. The keyboard
  never sees what the chips contain — the platform hands over opaque views to display
  — nothing is written to disk or sent anywhere, and the chips are wiped the moment
  the field loses focus, the input finishes or the service is destroyed. Falls back to
  the classic autofill dropdown on older Android or when the password manager does not
  support inline chips. Guarded by `InlineAutofillSupportTest`.

### Notes

- Test suite: 369 tests (was 367). No typing behaviour changed.

## [2.3.1] - 2026-12-12

### Fixed

- **The app now opens.** `MainActivity` built its `ComponentName` in a field
  initializer, which runs inside the constructor — before the activity's context is
  attached. `getPackageName()` then threw a `NullPointerException`, the activity failed
  to instantiate, and every launcher tap closed the app immediately. The value is now
  computed lazily on first use (from `onResume`), where the context exists. Found by
  the new emulator launch gate, which installs the APK on a clean Android 10 emulator,
  fires the launcher intent and fails on any crash — that gate now also blocks releases.

### Notes

- No behaviour changed beyond the launch fix; the gate is CI-only.

## [2.3.0] - 2026-12-12

### Added

- **Strip undo.** Replacing a word with a suggestion — or swiping a word away — now
  leaves an "↩ Undo" chip at the front of the suggestion strip. Tapping it restores
  exactly what was there (the typed prefix, or the deleted span), and the next edit or
  a field change retires the chip. Covered at controller level by `UndoEditTest`.
- **Filler sounds dropped from dictation.** `TranscriptPolisher` now removes standalone
  spoken fillers ("um", "uh", "erm", "hmm", …) and the punctuation they leave behind
  before a transcript is polished — "um, hello there" lands as "Hello there." — while
  filler-like words such as "uh-huh" and "ahoy" pass through untouched.
- **Most-used emoji first.** The emoji panel leads with the emoji you insert most,
  ordered by in-memory usage counts (never persisted, never sent) and capped at the
  64 most recent; unknown or duplicate characters are ignored when ordering.

### Notes

- Test suite: 367 tests (was 345) — new coverage for fillers, strip undo and emoji
  usage ordering. Nothing else about the keyboard changed.

## [2.2.1] - 2026-12-12

### Fixed

- **Launcher self-heal.** Activity-alias enabled states are persisted by the package
  manager across installs; if an older version ever left no alias enabled, the app had
  no resolvable launcher entry and tapping the icon did nothing. `ZenithApplication`
  now re-enables the default alias whenever no launch intent resolves.

### Added

- **Launch regression tests.** `LauncherManifestTest` parses the manifest source and
  fails the build if `MainActivity` is ever declared disabled again (the v2.0.1–v2.1.0
  launch crash), if it loses `exported`, or if the launcher alias wiring changes —
  the exact bug class that closed the app on icon tap, now guarded in CI.

### Changed

- `versionCode 6`, `versionName 2.2.1`.

## [2.2.0] - 2026-12-12

### Added

- **Online theme store.** Settings → Appearance → "Explore online themes →" opens an
  in-app store that fetches the published catalogue over HTTPS, previews every palette
  as a mini keyboard, and applies one in a single tap. A bundled copy of the same
  catalogue keeps the store usable offline and under Local-Only mode.
- **Six new launcher icons** (Comet, Aurora, Summit, Crown, Feather, Sunrise) drawn for
  this release, wired through the icon picker with full-bleed adaptive layers.
- `THEME_STORE` network purpose: the catalogue request is declared as
  credential-free and user-content-free in the privacy policy, and covered by tests.

### Fixed

- **Launch crash:** `MainActivity` was declared `enabled="false"` (its intent-filter had
  been moved to an activity-alias), so a direct launch could never start. The activity is
  enabled again; aliases keep their `MAIN`/`LAUNCHER` role.
- **Bengali emoji triggers never fired:** Java's default `\b` is ASCII-only, so every
  Bengali word-boundary pattern in `EmojiSuggester` failed to match. Patterns now carry
  the Unicode flag; English behaviour is unchanged.
- Theme catalogue key mismatch (`pressed` vs `keyPressed`) that made stored themes
  parse with the wrong key colour.

### Changed

- `versionCode 5`, `versionName 2.2.0`.
- README: screenshots section, theme-store feature note, refreshed status table.

## [2.1.0] - 2026-12-12

### Added

- **Hacker Mode as a state machine.** `HackerModeController` owns the layout mode —
  the hacker function row and the one-handed dock are now orthogonal switches with a
  typed state, and the Command Palette's grammar (optional slash, case-insensitive ids,
  arguments only where they mean something) lives beside it. Terminal-only commands
  (`/screenshot`, `/open`) stay hidden from the palette in Standard mode. Mode changes
  never restart the service.
- **A typed privacy decision.** `PrivacyContextEngine` publishes the merged field+app
  privacy (`PrivacyDecision`: tier, learning, suggestions, context words, cloud) to a
  session `PrivacyStateFlow` at every field bind; consumers read one flow instead of
  re-deriving the state. The merge keeps its min-semantics: a source can only add
  privacy, never remove it.
- **Haptics.** Key presses tick the vibration motor with the system's keyboard-tap
  feedback, on touch-down, behind a new "Key vibration" setting (on by default).
- **Low-end device degradation.** `PerformanceOptimizer` watches rendered frames
  through a Choreographer loop (`JankSampler`, pure and unit-tested): when a device
  proves a p95 frame time over 24 ms for two consecutive windows, key animations snap
  to their end state for the rest of the session. OEM-flagged low-RAM devices start
  snapped.
- **Memory pressure handling.** `ZenithCoreService` (the new hardened service base)
  forwards `onTrimMemory`/`onLowMemory` into the optimizer, which cancels pending
  warm-up work and resets derived session state before the system escalates.
- **A dictation pipeline facade.** `VoiceTranslationPipeline` is the single door for
  voice sessions: session policy decided once per session (`resolveSessionPolicy` —
  local-first, cloud only with a key and an open field or the explicit opt-in),
  guarded lifecycle, `pauseForHost()` releasing capture when the input view goes away.

### Changed

- **R8 is back on** with a codebase-specific keep-rule set; the release users install
  is shrunk and resource-trimmed again while every feature stays intact.
- `versionCode 4`, `versionName 2.1.0`.

## [2.0.1] - 2026-12-12

### Fixed

- **The crash-response release.** The v2.0.0 assets shipped before the stability pass:
  after enabling the keyboard, the app being typed into crashed. Every `InputConnection`
  call is now guarded, faults on advanced surfaces land in Safe Mode (plain QWERTY stays
  usable), the speech recognizer's teardown can no longer throw on vendor builds, voice
  resources are released when the service dies, a second tap while a transcript is
  processing barges in instead of wedging the microphone, and translation passes are
  serialised so the overlay never races itself.
- **Release-build crash risk (R8).** The minifier is off for this build; the release
  users install is now byte-for-byte the code that passed the tests.
- **Stable release signatures.** A dedicated upload keystore is committed, so CI signs
  every release with the same key and updates install over previous versions without
  uninstalling (the per-run debug key of v2.0.0 made that impossible).
- **The setup app can no longer crash on fault paths.** The update check, the keyboard
  health diagnostics, migration export/import and the dictionary import all run guarded;
  a failure surfaces as a message. Switching the launcher icon is guarded the same way.

### Changed

- Main keys are 72 dp with a 12 dp corner radius, the suggestion strip is a keyed
  LazyRow that scrolls instead of clipping, and gesture thresholds are authored in
  density-independent units.
- Language-pack downloads run through a WorkManager worker: they survive the store
  screen, wait for a network on their own, retry with backoff and hot-load the words
  into the live dictionary when they land.

## [2.0.0] - 2026-12-12

### Added

- **Context-aware privacy engine.** The owning app's package name is matched against
  privacy profiles (`PrivacyProfileMatcher`): end-to-end encrypted messengers and secure
  mail make every field inside them behave as incognito, banking and wallet packages are
  caught by shape heuristics, and the user can override any app. A profile can only make
  the keyboard more private than the editor's own hints, never less.
- **Hacker mode** (Settings > Developer). A function row with Esc, Tab, sticky Ctrl and
  Alt and an Fn key (long-press for F1-F4); hardware keycodes go to the editor, which is
  what terminals honour. Includes one-handed docking (left/right, tap the strip to swap)
  and the Command Palette (`/date`, `/time`, `/copy`, `/paste`, `/selectall`, `/translate`,
  `/voice`, `/screenshot`, `/open <package>`), searchable by a hand-written fuzzy matcher.
- **Voice-to-translation pipeline.** Dictation is polished (deterministic punctuation and
  case), the script is detected, and when the transcript is not in the target language it
  is translated before it lands: the offline engine always runs first (it works in
  incognito fields and in Local-Only mode), the user-keyed cloud engine is only a fallback
  and consults the same network policy as every other feature. The translation overlay
  shows both texts; nothing is committed without a tap.
- **Language Store** (`:packs` module + Languages screen). Packs are downloaded from the
  CDN (default: this repository's `language-packs/` folder), SHA-256-verified against the
  manifest, and extracted zip-slip-safely into app-private storage; the words hot-load
  into the live dictionary with no restart. A starter Bengali pack (123 words + layout)
  ships in the repository.
- **Migration wizard.** Export/import of the keyboard's own settings as JSON (API keys are
  never exported), a one-tap import of the Android system personal dictionary (where
  Gboard keeps learned words — the import goes to a private file, loads into memory only,
  and is undoable by deleting one file), and a mapping table of familiar Gboard behaviours
  to their ZBoard places.
- **Update check and Keyboard health.** The release API is asked for the newest tag and
  compared with the running version; five on-device diagnostics (dictionary integrity,
  voice service, storage, settings store, IME selection) are shown on the setup screen.
- **Emoji and GIF upgrades.** Fuzzy emoji search and a skin-tone picker in the panel, and
  a context reaction bar in the strip (a question offers thinking faces, thanks offers
  folded hands — pure local rules, empty in password fields).
- **Six launcher icon variants** (Comet, Aurora, Summit, Crown, Feather, Sunrise),
  switchable in-app through activity-aliases without reinstalling.

### Changed

- Version 2.0.0 (versionCode 2). ktlint and Detekt are clean across all seven modules;
  the test suite grew from 195 to 299 unit tests.

### Security

- The network policy gained no new holes: pack downloads carry no user content (so they
  work in incognito fields), Local-Only mode still stops every request, and translation
  through the cloud requires the user's own key plus the incognito opt-in.

## [1.0.0] - 2026-12-12

Initial release: a privacy-first Android keyboard written from scratch in Kotlin —
predictions and corrections over a bundled dictionary, glide typing, swipe gestures,
voice typing (on-device and user-keyed cloud), emoji and GIF panels, themes, a proxy
tunnel and Local-Only mode, with no code, strings or assets from any other keyboard.
