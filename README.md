<div align="center">

# ZBoard

**A privacy-first keyboard for Android — built from scratch in Kotlin & Jetpack Compose.**

[![CI](https://github.com/arunixo/ZBoard/actions/workflows/build.yml/badge.svg)](https://github.com/arunixo/ZBoard/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/arunixo/ZBoard?style=flat-square&label=release)](https://github.com/arunixo/ZBoard/releases)
[![License](https://img.shields.io/badge/license-GPL--3.0-blue?style=flat-square)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Android](https://img.shields.io/badge/Android-API%2035-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Tests](https://img.shields.io/badge/tests-403%20passed-brightgreen?style=flat-square)](#build)

[Features](#what-it-does) · [Screenshots](#screenshots) · [Privacy](#privacy-model) · [Icon](#icon) · [Limitations](#known-limitations) · [Build](#build) · [License](#license)

</div>

---

ZBoard is a **clean-room project**: the behaviour people expect from a modern touch
keyboard served as the specification, and every line of code, string and icon in this
repository was written for this project. Nothing was taken from Gboard, PixelBoard or any
other keyboard — none of them was decompiled or inspected. *"Gboard" is a trademark of
Google LLC; this project is not affiliated with Google.*

## What is ZBoard?

**ZBoard is an independent, open-source keyboard — it is not made by Google and
it is not Gboard.** Every line is written from scratch in Kotlin and Jetpack
Compose under GPL-3.0: no Google code, no account, no telemetry, nothing leaving
the device unless the user switches a feature on. Gboard's *settings structure*
is mirrored on purpose — it is the layout people already know — and that
resemblance ends at the structure.

**Where the name comes from.** ZBoard continues this project's earlier name,
**ZenithBoard** — *zenith* is the point straight overhead, the highest place in
the sky. The **Z** keeps that promise: a keyboard built to reach the top of its
class while staying private, light and complete, with every feature under the
user's own control.

*"Gboard" is a trademark of Google LLC; Google does not endorse or sponsor this
project.*

## Table of contents

- [What is ZBoard?](#what-is-zboard)
- [Status](#status)
- [What it does](#what-it-does)
- [Screenshots](#screenshots)
- [Icon](#icon)
- [Known limitations](#known-limitations)
- [Privacy model](#privacy-model)
- [Repository layout](#repository-layout)
- [Build](#build)
- [Contributing](#contributing)
- [Changelog](#changelog)
- [License](#license)

## Status

Working prototype, **v2.10.0**.

| Check | Result |
|---|:---:|
| ktlint + Detekt | ✅ pass |
| Unit tests | ✅ 403 / 403 |
| Debug APK · R8 release APKs · AAB | ✅ build |
| On-device / emulator run | ⏳ pending |

Everything below is covered by JVM unit tests; the screens in
[Screenshots](#screenshots) are rendered from the shipped UI code — the first
hands-on device run is still on the list.
Full version history: **[CHANGELOG.md](CHANGELOG.md)**.

## What it does

**Typing and suggestions.** A bundled English dictionary of 114,591 words in a trie gives
completions and spelling corrections as you type. A bigram model predicts the next word
and learns from what you type during the current input session. Sentences start with a
capital; a second space becomes a full stop.

**Privacy profiles.** The app that owns the field decides how private the keyboard acts:
encrypted messengers and secure mail become incognito automatically, banking apps too,
and you can override any app yourself. A profile can only add privacy, never remove it.

**Gestures.** Swipe left on backspace to delete the last word (apostrophes and hyphens
stay with the word; bare spaces don't). Drag on the space bar to move the cursor.
Long-press a key for its extra characters. A glide over the letter keys decodes into a
word. Replacing a word with a suggestion — or deleting one with a swipe — leaves an
**Undo** chip in the strip until the next edit.

**Voice typing and translation.** On-device through the system speech recognizer
(offline preferred), or in the cloud through an OpenAI-compatible endpoint with your own
key. Dictation drops spoken fillers ("um", "uh") and is polished for punctuation and
case, and when you speak a different language than the keyboard's it is translated
before it lands — offline engine first, both texts shown in an overlay, nothing
committed without a tap.

**Saved-password chips.** When a password field comes up and your system password
manager (Google Password Manager, Bitwarden, …) has an entry for it, up to three fill
chips appear in their own row above the keyboard on Android 11+. The keyboard only
displays opaque platform views — it never sees what a chip contains, nothing is stored
or sent anywhere, and the chips disappear the moment you leave the field.

**22 languages in the store.** The Language Store ships layouts and starter
dictionaries for Arabic, Bengali, Czech, French, German, Greek, Hebrew,
Hindi, Hungarian, Indonesian, Italian, Dutch, Persian, Polish, Portuguese,
Romanian, Russian, Spanish, Swedish, Turkish, Ukrainian and Vietnamese —
native scripts on their usual arrangements, Latin accents on long-press,
each pack digest-verified before install and rebuilt reproducibly from
`tools/build_language_packs.py`.

**Rboard pack import.** Settings › Appearance › *Import Rboard pack…* reads
the community's `.pack` / `.zip` theme files (verified against a real pack
from the Rboard repository), maps each theme's palette onto the keyboard, and
applies the one you pick — previews and Gboard style sheets ignored, nothing
else in your settings touched.

**Camera OCR.** The camera key in the strip photographs a document or a sign,
recognizes its text on device (ML Kit's bundled model — nothing is uploaded),
and offers it in the review overlay for a one-tap insert. The photo is deleted
the moment the text is read. Latin scripts today; Bengali photo OCR is next.

**Squiggly underlines.** ZBoard doubles as the phone's spell checking
service: turn it on in *Settings → System → Languages & input → Spell checking*
and ordinary text fields get red underlines under misspelled English words with
the platform's suggestion popup — powered by the keyboard's own 114k-word
dictionary, checked on device, stored nowhere. Names, acronyms and other scripts
are deliberately never flagged.

**AI writing tools.** Select text and the strip offers Rewrite, Formal, Casual and
Fix grammar; the result comes back in a review overlay where you edit it and
Commit replaces the selection. Only the selected text is sent, only to your own
OpenAI-compatible key, and Local-Only mode or an incognito field refuses the call
outright.

**Clipboard history.** A clipboard key in the strip opens everything you copied
while the keyboard was active — newest first; tap to paste it exactly as copied,
Clear drops it. The history is memory-only and dies with the keyboard session:
nothing is written to disk, and incognito or password fields neither record nor
show anything.

**Language store.** Download verified language packs (SHA-256-checked, zip-slip-safe)
from a CDN; the words join the live dictionary without a restart. A starter Bengali pack
ships in the repository.

**Hacker mode.** A function row with Esc, Tab, sticky Ctrl/Alt and Fn for terminals, a
searchable command palette (`/date`, `/copy`, `/paste`, `/translate`, `/open`, …), and
one-handed docking to either side of the screen.

**Themes.** Seven presets, a custom theme as JSON, a colour override for each part of the
keyboard, and on Android 12+ a palette derived from your wallpaper. Two icon packs
(outline and filled) and six launcher icons, switchable in the app. A built-in
**online theme store** browses a published catalogue over HTTPS and applies any entry
in one tap — no files to download or copy.

**Emoji, GIFs and stickers.** 150 emoji ship inside the app and need no network, with
fuzzy search, skin tones, a context reaction bar, and the emoji you use most coming
back first in the panel. GIFs and stickers are searched through the Giphy API with your
own key.

**Care and keeping.** A one-tap health check (dictionary, voice service, storage,
settings, IME status), an update check against GitHub releases, and a migration wizard
that exports and imports your settings and imports the system personal dictionary.

## Screenshots

<p align="center">
<img src="docs/assets/screenshots/keyboard.png" alt="Keyboard with the Cyberpunk theme from the store" width="270"/>
&nbsp;<img src="docs/assets/screenshots/theme-store.png" alt="The in-app theme store" width="270"/>
</p>

<p align="center">
<img src="docs/assets/screenshots/settings.png" alt="ZBoard settings" width="270"/>
</p>

<p align="center"><sub>The keyboard in the Cyberpunk catalogue theme · the in-app theme store · settings with the “Explore online themes →” entry</sub></p>

## Icon

Six launcher icon variants are built in — pick one from the setup screen and it switches
through activity-aliases, no reinstall needed. None of the art contains lettering.

<p align="center">
<img src="docs/assets/icon/preview-comet.png" alt="Comet" width="92"/>
&nbsp;<img src="docs/assets/icon/preview-aurora.png" alt="Aurora" width="92"/>
&nbsp;<img src="docs/assets/icon/preview-summit.png" alt="Summit" width="92"/>
&nbsp;<img src="docs/assets/icon/preview-crown.png" alt="Crown" width="92"/>
&nbsp;<img src="docs/assets/icon/preview-feather.png" alt="Feather" width="92"/>
&nbsp;<img src="docs/assets/icon/preview-sunrise.png" alt="Sunrise" width="92"/>
</p>

<p align="center"><sub>Comet · Aurora · Summit · Crown · Feather · Sunrise</sub></p>

## Known limitations

Honest list — these are real, not marketing footnotes:

- Bengali ships as a starter pack (123 words) rather than a full dictionary; the store
  format is ready for heavier packs.
- The offline translator covers common Bengali–English phrases and words only. Text it
  can't cover needs the cloud engine (your own key) or stays untranslated, and the
  overlay makes that visible.
- A GIF or sticker is inserted as a link. Showing it inline in the target app needs a
  content provider, which isn't written yet.
- Learning lasts for one input session: words you type are forgotten when you leave the
  field. That's deliberate. An explicitly imported personal dictionary is the one
  exception, and deleting one file undoes it.
- Glide typing compares each stroke with the whole dictionary. It works, but it's slower
  than a keyboard with a trained spatial model.
- The Giphy client follows the response shape in Giphy's documentation; it hasn't been
  exercised against the live service from the build environment.
- On-device voice typing needs the device to offer a speech recognizer. Where none
  exists, automatic mode falls back to the cloud if the privacy rules allow it.

## Privacy model

| Data | On the device | Outside the device |
| --- | --- | --- |
| What you type | Kept in memory for the current input session only; never written to disk | Never sent |
| Words learned while typing | In memory; forgotten when the field changes | Never sent |
| Words typed in a private (incognito) or password field | Not learned at all; the engine is given only the word being typed, and a password field is offered no suggestions | Never sent |
| Settings | App-private DataStore; backup is disabled in the manifest | Never sent |
| API keys | Sealed with AES-GCM under a key in the Android Keystore | Sent only to the service they belong to |
| Voice audio, device mode | Never written to disk; handled by the system recognizer service | Not sent by ZBoard |
| Voice audio, cloud mode | Never written to disk | Sent only when you chose cloud mode (or automatic mode with no device recognizer available) **and** the field is not private, or you explicitly allowed cloud use in private fields |
| GIF and sticker search terms | Not stored | Sent to Giphy with your key when you search |
| Theme catalogue | A bundled copy ships in the app | The store fetches a public JSON catalogue over HTTPS when opened; never any identifiers, and never under Local-Only mode |
| Proxy settings | App-private DataStore | The proxy sees the traffic you route through it |
| Diagnostic logs | None in release builds; sanitized and debug-only otherwise | Never sent |
| Analytics | An enum-only event counter that in release builds has no destination | Never sent |

**Local-Only mode** switches off every network request in the app. It's enforced twice:
by the policy that decides each request, and by an interceptor inside every HTTP client.

## Repository layout

| Module | Contains |
| --- | --- |
| `core` | Pure Kotlin: prediction engine, trie, n-gram model, gesture rules, layout and theme models, JSON parser, privacy policy and sanitizer. No Android imports. |
| `engine` | Loads the bundled dictionary into the core engine and exposes it to Android. |
| `settings` | DataStore-backed settings, sealed storage for API keys, the network policy adapter, the optional proxy tunnel and the in-app theme store. |
| `voice` | Voice session management, the device and cloud speech engines, audio capture, and the voice wave animation. |
| `ui` | The Compose keyboard, layouts, themes, icon packs, and the emoji, GIF and sticker panel. |
| `app` | The input method service, the per-field controller that applies edits to the edited text, setup activity and dependency injection root. |

📄 [docs/architecture.md](docs/architecture.md) — how the modules fit together and how a
keystroke becomes a suggestion.
📄 [docs/parity.md](docs/parity.md) — feature-by-feature gap analysis: what is
implemented, what is planned, and what the privacy constitution deliberately leaves out.

## Build

**Requirements:** JDK 17 · Android SDK platform 35 · set `ANDROID_HOME` or create
`local.properties` as usual for an Android project.

```bash
./gradlew :app:assembleDebug            # debug APK → app/build/outputs/apk/debug/
./gradlew ktlintCheck detekt            # static analysis
./gradlew :core:test testDebugUnitTest  # all unit tests
./gradlew :app:assembleRelease :app:bundleRelease
```

The debug APK is signed with the debug key. The release build uses the signing values in
a git-ignored `keystore.properties` file or the `ZENITH_KEYSTORE_PATH`,
`ZENITH_KEYSTORE_PASSWORD`, `ZENITH_KEY_ALIAS` and `ZENITH_KEY_PASSWORD` environment
variables; when neither is present it falls back to the debug key so the APK can still be
installed for testing.

**CI** runs on GitHub Actions for every push and pull request: ktlint and Detekt, all
unit tests, and the debug APK, release APKs and AAB. Pushing a version tag publishes a
GitHub Release with the APKs, the AAB and notes generated from the merged pull requests.

**To try it:** install the APK and open the app — it walks through enabling the
keyboard, selecting it and, optionally, granting the microphone permission.

## Contributing

Contributions are welcome. Before opening a pull request:

1. Run `./gradlew ktlintCheck detekt` and the unit tests — CI must stay green.
2. Keep the privacy constitution intact: nothing typed or said may be persisted or
   sent anywhere the existing policy doesn't already allow.
3. No GPL, proprietary or decompiled code.

Report security issues privately — see [SECURITY.md](SECURITY.md).

## Changelog

All notable changes are documented in **[CHANGELOG.md](CHANGELOG.md)**
([Keep a Changelog](https://keepachangelog.com/en/1.1.0/) · SemVer).

## License

```
Copyright 2026 arunixo

ZBoard is free software: you can redistribute it and/or modify it under
the terms of the GNU General Public License as published by the Free Software
Foundation, either version 3 of the License, or (at your option) any later
version.

ZBoard is distributed in the hope that it will be useful, but WITHOUT ANY
WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR
A PARTICULAR PURPOSE. See the GNU General Public License for more details.
```

Full text: **[LICENSE](LICENSE)** (GPL-3.0-or-later) · The project was relicensed
from Apache-2.0 to GPL-3.0 with the owner's approval so that mature open-source
keyboard code (HeliBoard and other GPL-3.0 projects) can be incorporated directly;
Apache-2.0 dependencies remain compatible. No proprietary or decompiled code of
any keyboard is included.

Everything shipped in the APK is original ZBoard work except:

| Component | Use | License | In APK |
| --- | --- | --- |:---:|
| Kotlin stdlib & coroutines | language & concurrency | Apache-2.0 | ✅ |
| AndroidX · Jetpack Compose · DataStore · Lifecycle | framework & UI | Apache-2.0 | ✅ |
| Hilt / Dagger | dependency injection | Apache-2.0 | ✅ |
| OkHttp | HTTP client | Apache-2.0 | ✅ |
| Coil | GIF panel image loading | Apache-2.0 | ✅ |
| CMU Pronouncing Dictionary (word list) | dictionary source data | BSD-2-Clause | ✅ rescored |
| JUnit | unit tests only | EPL-1.0 | ❌ test classpath |
| ktlint · Detekt · Gradle · AGP | build & analysis tools | MIT / Apache-2.0 | ❌ |

Dictionary frequencies were counted from the CMU Pronouncing Dictionary Python source on
the build machine, so they lean towards technical vocabulary. Everything else is
original work under Apache-2.0.

---

<div align="center">
<sub>Made with Kotlin · No telemetry · No ads · <a href="LICENSE">GPL-3.0</a></sub>
</div>
