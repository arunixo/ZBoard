# Architecture

ZenithBoard is split into six Gradle modules. The rule behind the split is one sentence:
**anything that decides what the keyboard does lives in pure Kotlin and is unit tested on
the JVM; only the modules that must touch Android do so.**

```mermaid
graph TD
    app[app<br/>IME service, controller, setup] --> ui[ui<br/>Compose keyboard, themes, media panel]
    app --> voice[voice<br/>voice sessions, speech engines]
    app --> settings[settings<br/>DataStore, secrets, proxy tunnel]
    app --> engine[engine<br/>dictionary loading]
    ui --> settings
    ui --> core[core<br/>engine rules, gestures, layouts, privacy]
    voice --> settings
    voice --> core
    settings --> core
    engine --> core
```

`core` imports nothing from Android. No module depends on another feature module sideways
except through `settings`, which is the shared owner of user preferences and of the HTTP
client. `app` is the only module that knows about every other module, and it stays thin.

| Module | Android? | Role |
| --- | --- | --- |
| `core` | no | `PredictionEngine`, `TrieDictionary`, `NgramModel`, `SwipeGestureDetector`, `GestureDecoder`, layout and theme models, `MiniJson`, `NetworkPolicy`, `DataSanitizer`, `PrivacyGuard` |
| `engine` | yes | loads the bundled dictionary on a background dispatcher and exposes `PredictiveEngine` |
| `settings` | yes | `SettingsRepository` (DataStore), `SecretStore` (keys sealed by the Keystore), `ProxyTunnel` (the only source of HTTP clients) |
| `voice` | yes | `VoiceInputManager`, `VoiceRouter`, the device and cloud `SpeechEngine`s, audio capture, `VoiceWave` |
| `ui` | yes | `KeyboardView`, layouts, `ThemeManager`, icon packs, emoji, GIF and sticker panel |
| `app` | yes | `ZenithImeService`, `KeyboardController`, `InputConnectionEditor`, setup activity, dependency injection root |

## From a touch to a suggestion

A keystroke passes through five objects, each with one job:

1. **`KeyboardView` (`:ui`)** turns pointer input into a `KeyboardAction`. A tap becomes
   `Type`, `Backspace`, `Shift` and so on. Gestures are classified by
   `SwipeGestureDetector` (`:core`), which is fed one `PointerSample` per pointer event.
2. **`KeyboardController` (`:app`)** applies the action to the text field through the
   `TextEditor` interface: commit text, delete characters, delete a word, move the cursor.
   It also owns the small pieces of behaviour that need history: double space becomes a
   full stop, shift is switched on at the start of a sentence, and the word being typed is
   remembered until it is finished. It is the first privacy gate: in a private field it
   hands no word to the engine and gives it only the word being typed as context, and in a
   password field it asks the engine for nothing.
3. **`TextEditor`** is implemented by `InputConnectionEditor`, which forwards to the
   `InputConnection` Android hands over for the field. The keyboard reads at most 200
   characters before the cursor, and only after an edit.
4. **`PredictiveEngine` (`:engine`)** asks the core `PredictionEngine` for candidates,
   running on the default dispatcher. It also refuses to learn from a field when
   `FieldContext.learningAllowed` is false.
5. **`PredictionEngine` (`:core`)** merges four signals: prefix completion from the trie,
   next-word association from the bigram model, spelling correction within edit distance 2,
   and optionally a neural model. The result is returned to the controller, which publishes
   it as `KeyboardUiState.suggestions`.

Nothing typed is written to disk. Learning during a session lives in memory and is erased
when the field changes (`resetSession`).

### Gestures

`SwipeGestureDetector` receives the same information a `MotionEvent` carries (position and
time), translated into keyboard-local pixels, plus the zone the pointer is over. The rules
it applies:

| Pointer starts on | Movement | Result |
| --- | --- | --- |
| Letter keys | A trace of at least 6 samples and 24 px that reaches the space bar | `SwipeToSpace`: the trace so far is decoded as a word and a space follows |
| Letter keys | A long trace that ends on the letters | `GlideCompleted`: the trace is decoded as a word |
| Letter keys | Little or no movement | `Tap` on the key under the pointer when it lifts |
| Backspace key | Quick leftward flick (at least 28 px, mostly horizontal, within 450 ms) | `SwipeToDelete`: the unit before the cursor is removed (see below) |
| Space bar | Horizontal drag | `SpaceBarDrag`: the cursor moves in whole characters |
| Space bar | No movement | A space is typed |

Swipe-to-delete removes the last word together with one trailing space (`"hello world "`
loses `"world "`). Apostrophes, hyphens and underscores inside a word stay part of it
(`"don't "`), punctuation at the end of the text goes alone (`"hi there!!!"` loses `"!!!"`),
and two or more spaces in a row are removed without the word (`"hello   "` loses three
spaces). This is ZenithBoard's own rule, written in `wordToDeleteLength`; it is not claimed
to match another keyboard exactly.

A glide trace is decoded by `GestureDecoder`: the trace and the ideal line through each
dictionary word's keys are both normalised and resampled to 24 points, and words are ranked
by the mean distance between the two, with a penalty for unlikely lengths and a small bonus
for frequent words.

## Voice input

`VoiceInputManager` owns one voice session at a time. `VoiceRouter` decides where the
speech is processed:

| Voice mode | Device recognizer available | Cloud allowed by policy | Route |
| --- | --- | --- | --- |
| Device only | yes | any | Device |
| Device only | no | any | Refused (`UNAVAILABLE`) |
| Cloud only | any | yes | Cloud |
| Cloud only | any | no | Refused (`NETWORK_BLOCKED`) |
| Automatic | yes | any | Device |
| Automatic | no | yes | Cloud |
| Automatic | no | no | Refused (`NETWORK_BLOCKED`) |

The device engine uses the system speech recognizer service and asks it to prefer offline
models. The cloud engine records audio itself, stops after a pause in speech, and sends it
as WAV to an OpenAI-compatible transcription endpoint using the user's own API key. Audio
buffers are wiped after the request and are never written to disk.

## Privacy enforcement points

The same policy is applied at more than one layer, so a mistake in one place does not
become a leak:

| Where | What it enforces |
| --- | --- |
| `NetworkPolicy.decide` (`:core`) | Local-Only mode blocks everything; a private field blocks features that send user content unless the user allowed it; a feature that needs a credential is refused without one |
| `ProxyTunnel.decide` (`:settings`) | Reads the current settings and applies `NetworkPolicy` to every network purpose |
| `LocalOnlyInterceptor` (`:settings`) | Refuses any request made through a ZenithBoard HTTP client while Local-Only mode is on, even if a caller skipped the policy check |
| `KeyboardController.learn` (`:app`) | Never hands a word typed in a private or password field to the engine, not even to be refused |
| `KeyboardController.refreshSuggestions` (`:app`) | A password field gets no suggestions; in any private field the engine receives the word being typed and no other words from the field, and nothing is predicted while no word is being typed |
| `PredictiveEngine.onWordCommitted` (`:engine`) | Ignores words typed in a private or password field |
| `PrivacyGuard` (`:core`) | The only logging door. It has no destination in release builds, and every message passes `DataSanitizer` first |
| `AnalyticsGate` (`:core`) | Events are enum constants with numeric dimensions only; dropped in Local-Only mode |
| `network_security_config` (`:app`) | Cleartext traffic is refused; only the system CA store is trusted |
| Manifest (`:app`) | `allowBackup="false"`, so settings and sealed keys are never copied to a cloud backup |

## Dependency injection

Hilt builds one singleton graph. Each module contributes its own `@Module`:

| Module | Provides |
| --- | --- |
| `settings` | `SettingsModule`: the DataStore and the application-wide coroutine scope and dispatchers. `SettingsBindingModule`: `SecretCipher` and `HttpClientProvider`. |
| `engine` | `EngineModule`: the trie, the bigram model, `PredictionEngine`, the dictionary source and `PredictiveEngine` |
| `voice` | `VoiceModule`: the audio recorder and the two qualified speech engines |
| `ui` | `MediaModule`: the image-loading HTTP client and the `MediaRepository` binding |
| `app` | `AppModule`: `AnalyticsGate`. `ControllerModule`: the suggestion source and glide decoder the controller uses |

`KeyboardController` is the one deliberately short-lived object: a new instance is created
for each field that gains focus and discarded with it.

## Testing

Each module has JVM unit tests next to its sources. They cover the prediction engine, the
trie, the n-gram model, gesture classification and glide decoding, the JSON and layout
parsers, the privacy policy and sanitizer, the proxy client configuration, the voice
router, the endpointer, voice sessions with a fake engine, theme resolution, layouts, the
Giphy response parser, and the controller with a fake editor and fake engine.

Tests that need Android-only classes are written against fakes: a `TextEditor` that holds
its text in memory, a `SpeechEngine` that reports a scripted outcome, an in-memory
`DataStore`, and an `HttpClientProvider` that records decisions.

No instrumented test or device test exists yet. Touch behaviour, the IME lifecycle and the
 Compose layout have not been exercised on a device.
