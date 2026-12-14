# ZenithBoard

A privacy-first Android keyboard (IME) written from scratch in Kotlin and Jetpack Compose.

ZenithBoard is a clean-room implementation. The behaviour people expect from a modern touch
keyboard served as the specification; every line of code, every string and every icon in
this repository was written for this project. Nothing was taken from Gboard, PixelBoard or
any other keyboard, and none of them was decompiled, deobfuscated or inspected to build
ZenithBoard. ZenithBoard is not affiliated with Google; "Gboard" is a trademark of Google LLC.

## Status

Working prototype, v2.0.0. The sources compile, ktlint and Detekt pass, all 299 unit tests pass, and the debug APK, the release APKs (R8) and the AAB all build. The app has
**not yet been run on a device or an emulator**: everything below is covered by unit
tests on the JVM, not by hands-on testing.

## What it does

- **Typing and suggestions.** A bundled English dictionary of 114,591 words in a trie gives
  completions and spelling corrections while you type. A bigram model predicts the next
  word and learns from what you type during the current input session. Sentences start with
  a capital, and a second space turns into a full stop.
- **Privacy profiles.** The app that owns the field decides how private the keyboard acts:
  encrypted messengers and secure mail become incognito automatically, banking apps too,
  and you can override any app yourself. A profile can only add privacy, never remove it.
- **Gestures.** Swipe left on the backspace key to delete the last word (apostrophes and
  hyphens inside a word stay with it; two or more spaces go alone). Drag left or right on
  the space bar to move the cursor. Press a key longer to see its extra characters. A glide
  over the letter keys is decoded into a word.
- **Voice typing and translation.** On the device through the system speech recognizer
  (offline preferred), or in the cloud through an OpenAI-compatible endpoint with your own
  key. Dictation is polished (punctuation and case) and, when you speak a different
  language than the keyboard's, translated before it lands — the offline engine first, the
  overlay shows both texts, and nothing is committed without a tap.
- **Language store.** Download verified language packs (SHA-256-checked, zip-slip-safe)
  from a CDN; the words join the live dictionary without a restart. A starter Bengali
  pack ships in the repository.
- **Hacker mode.** A function row with Esc, Tab, sticky Ctrl/Alt and Fn for terminals, a
  searchable command palette (`/date`, `/copy`, `/paste`, `/translate`, `/open`, …) and
  one-handed docking to either side of the screen.
- **Themes.** Seven presets, a custom theme as JSON, a colour override for each part of the
  keyboard, and on Android 12 and newer a palette derived from your wallpaper. Two icon
  packs (outline and filled) and six launcher icon variants, switchable in the app.
- **Emoji, GIFs and stickers.** 150 emoji ship inside the app and need no network, with
  fuzzy search, skin tones and a context reaction bar. GIFs and stickers are searched
  through the Giphy API with your own key.
- **Care and keeping.** A one-tap health check (dictionary, voice service, storage,
  settings, IME status), an update check against GitHub releases, and a migration wizard
  that exports and imports your settings and imports the system personal dictionary.

## Icon

Six launcher icon variants (Comet, Aurora, Summit, Crown, Feather, Sunrise) are built in;
pick one from the setup screen — the switch happens through activity-aliases, no
reinstall needed. Original previews also live in [`docs/assets/icon/`](docs/assets/icon),
and none of the art contains lettering.

## What is not there yet

- Bengali ships as a starter pack (123 words) rather than a full dictionary; the store
  format is ready for heavier packs.
- The offline translator covers common Bengali-English phrases and words only; text it
  cannot cover needs the cloud engine (your own key) or stays untranslated, and the
  overlay makes that visible.
- A GIF or sticker is inserted as a link. Showing it inline in the target app needs a
  content provider, which is not written yet.
- Learning lasts for one input session: words you type are not remembered after you leave
  the field. That is deliberate, but it is less personal than a keyboard that keeps a
  profile. An explicitly imported personal dictionary is the one exception, and deleting
  one file undoes it.
- Glide typing compares each stroke with the whole dictionary. It works, but it is slower
  than a keyboard with a trained spatial model.
- The Giphy client follows the response shape in Giphy's documentation. That shape has not
  been exercised against the live service from the environment this was built in.
- On-device voice typing depends on the device offering a speech recognizer service. Where
  none exists, the automatic mode uses the cloud if the privacy rules allow it.

## Privacy model

| Data | On the device | Outside the device |
| --- | --- | --- |
| What you type | Kept in memory for the current input session only; never written to disk | Never sent |
| Words learned while typing | In memory; forgotten when the field changes | Never sent |
| Words typed in a private (incognito) or password field | Not learned at all; the engine is given only the word being typed, and a password field is offered no suggestions | Never sent |
| Settings | App-private DataStore; backup is disabled in the manifest | Never sent |
| API keys | Sealed with AES-GCM under a key in the Android Keystore | Sent only to the service they belong to |
| Voice audio, device mode | Never written to disk; handled by the system recognizer service | Not sent by ZenithBoard |
| Voice audio, cloud mode | Never written to disk | Sent only when you chose cloud mode (or automatic mode with no device recognizer available) **and** the field is not private, or you explicitly allowed cloud use in private fields |
| GIF and sticker search terms | Not stored | Sent to Giphy with your key when you search |
| Proxy settings | App-private DataStore | The proxy sees the traffic you route through it |
| Diagnostic logs | None in release builds; sanitized and debug-only otherwise | Never sent |
| Analytics | An enum-only event counter that in release builds has no destination | Never sent |

Local-Only mode switches off every network request in the app. It is enforced twice: by the
policy that decides each request, and by an interceptor inside every HTTP client.

## Repository layout

| Module | Contains |
| --- | --- |
| `core` | Pure Kotlin: prediction engine, trie, n-gram model, gesture rules, layout and theme models, JSON parser, privacy policy and sanitizer. No Android imports. |
| `engine` | Loads the bundled dictionary into the core engine and exposes it to Android. |
| `settings` | DataStore-backed settings, sealed storage for API keys, the network policy adapter and the optional proxy tunnel. |
| `voice` | Voice session management, the device and cloud speech engines, audio capture, and the voice wave animation. |
| `ui` | The Compose keyboard, layouts, themes, icon packs, and the emoji, GIF and sticker panel. |
| `app` | The input method service, the per-field controller that applies edits to the edited text, setup activity and dependency injection root. |

`docs/architecture.md` explains how the modules fit together and how a keystroke becomes a
suggestion. `docs/parity.md` is the feature-by-feature gap analysis: what is implemented,
what is planned, and what the privacy constitution deliberately leaves out.

## Build

Requirements: JDK 17 and an Android SDK with platform 35 (set `ANDROID_HOME`, or create
`local.properties` as usual for an Android project).

```bash
./gradlew :app:assembleDebug          # app/build/outputs/apk/debug/
./gradlew ktlintCheck detekt          # static analysis
./gradlew :core:test testDebugUnitTest  # all unit tests
./gradlew :app:assembleRelease :app:bundleRelease
```

The debug APK is signed with the debug key. The release build uses the signing values in a
git-ignored `keystore.properties` file or the `ZENITH_KEYSTORE_PATH`,
`ZENITH_KEYSTORE_PASSWORD`, `ZENITH_KEY_ALIAS` and `ZENITH_KEY_PASSWORD` environment
variables; when neither is present it is signed with the debug key so that it can be
installed for testing.

Continuous integration runs on GitHub Actions for every push and pull request: ktlint and
Detekt, all unit tests, and the debug APK, release APKs and AAB. Pushing a tag such as
`v1.0.0` publishes a GitHub Release with the APKs, the AAB and notes generated from the
merged pull requests.

To try the keyboard, install the APK and open the app: it walks through enabling the
keyboard, selecting it and, optionally, granting the microphone permission.

## License

ZenithBoard is released under [Apache-2.0](LICENSE). Apache-2.0 was chosen over MIT because
it carries an explicit patent grant and a trademark notice — both matter for a keyboard, a
product category where defensive patents exist — while remaining permissive. No GPL code is
used anywhere, so the project stays freely reusable in permissive products, and no
proprietary or decompiled code of any keyboard is included.

Everything shipped in the APK is original ZenithBoard work except the components below:

| Component | Use | License | Shipped in the APK |
| --- | --- | --- | --- |
| Kotlin standard library and coroutines | language and concurrency | Apache-2.0 | yes |
| AndroidX, Jetpack Compose, DataStore, Lifecycle | framework and UI | Apache-2.0 | yes |
| Hilt / Dagger | dependency injection | Apache-2.0 | yes |
| OkHttp | HTTP client | Apache-2.0 | yes |
| Coil | image loading for the GIF panel | Apache-2.0 | yes |
| CMU Pronouncing Dictionary word list | dictionary source data | BSD-2-Clause | yes (word list, rescored) |
| JUnit | unit tests only | EPL-1.0 | no, test classpath only |
| ktlint, Detekt, Gradle, AGP | build and analysis tools | MIT / Apache-2.0 | no |

## Third-party components

The dictionary word list comes from the CMU Pronouncing Dictionary (BSD-2-Clause). Its
frequency values were counted from the Python source code available on the build machine,
so they lean towards technical vocabulary. Everything else is original work under the
Apache-2.0 license (see [LICENSE](LICENSE)).
