# ZenithBoard — Forensic Architecture Audit (v2.1.0)

Auditor scope: full source review of the release commit, module by module
(`core`, `engine`, `voice`, `ui`, `packs`, `settings`, `app`). Every claim below
names the file it was verified in. Date: 2026-12-15.

---

## Phase 1 — The Forensic Audit

| # | Pillar | Verdict | Technical justification (verified in code) |
| --- | --- | --- | --- |
| 1 | **Architectural robustness** — the crash-proof core | **PASS** (v2.0.1+) | `InputConnectionEditor` wraps every IPC in a guard: a dead host connection is a refused edit, not a crash. `ZenithImeService.dispatchAction` funnels all view actions through one `runCatching`; a fault escalates to Safe Mode (`KeyboardController.enterSafeMode` drops panels/palette/translation, plain QWERTY survives) and rebuilds the controller for the same field if the controller itself is broken. `onDestroy` releases voice, view lifecycle owner and controller; `onFinishInput` cancels the voice session. **Gap found and fixed in this audit:** no `onTrimMemory` handling existed — `ZenithCoreService` + `PerformanceOptimizer` now forward memory pressure into cache/session release before the system escalates to killing the IME. |
| 2 | **The size mystery** — 2.6 MB vs 386 MB | **PASS** | Verified content-based, not luck: no bundled TTS voices (system `SpeechRecognizer` via `SystemSpeechEngine`), no GIF encoder/thumbnailer (GIFs resolve URLs through `GiphyClient`), no neural LM (prediction is a hand-rolled `TrieDictionary` + `NgramModel` bigram, tens of KB), no emoji font (system emoji), no translations resources, hand-written `MiniJson` (no kotlinx-serialization), per-ABI splits. With R8 and resource shrinking back on, the v2.1.0 universal APK measures **2.6 MB** (from 9.1 MB unminified) — about 150× lighter than Gboard. Nothing critical is *missing native* — the app has no native code because no feature needs it. Feature parity gap honestly declared: no on-device neural next-word model (Gboard-class), no offline STT engine. That is the real 377 MB difference: two ML stacks ZenithBoard chose not to ship. |
| 3 | **UX & UI maturity** — the human touch | **PASS after fixes** | Material You: accent derived from the actual wallpaper (`WallpaperAccent`, API 31+) plus theme presets and per-slot overrides; transitions via `animateFloatAsState`. Suggestion bar is a **keyed** `LazyRow` (key = entry text) — no re-shuffle jank on update. **Gaps found and fixed:** zero haptic feedback existed (now `HapticFeedbackConstants.KEYBOARD_TAP` on key touch-down, gated by a new *Key vibration* setting), and no low-end degradation (now the `PerformanceOptimizer` jank watch snaps animations on devices that measure >24 ms p95 for two consecutive windows). Hacker Mode UX verdict: intuitive for its audience — every advanced entry is opt-in behind Settings → Developer, Standard mode hides `/screenshot` and `/open` from the palette, and the palette is a searchable fuzzy list, not a bare text box. |
| 4 | **Privacy engine integrity** | **PASS** | No leakage path to the host: the keyboard never writes outside the field's own `InputConnection`. Learning is double-gated — `KeyboardController.learn` refuses private fields before the engine is called, and the engine refuses again at `onWordCommitted` (`FieldContext.learningAllowed`). Password fields get no suggestions at all; private fields get completion of the current word only, never context words. `ContextDetector` merges `IME_FLAG_NO_PERSONALIZED_LEARNING` + password variations + the `PrivacyProfileMatcher` curated table (Signal, WhatsApp, ProtonMail…) with min-semantics; cloud features need the explicit `cloudInIncognito` opt-in. **Formalised in this audit:** the merged decision is now a typed `PrivacyDecision` on a `PrivacyStateFlow`, published once per field bind. |
| 5 | **Feature completeness** — the missing links | **PASS after fixes** | No silent failures remain: every palette command has a real executor (`CommandExecutor`: date/time commit stamps, copy/paste go through editor context-menu actions every editor implements, `open` launches by package, `screenshot` is honest best-effort `SYSRQ`); the GIF panel degrades to a visible "needs a key" state rather than pretending; the update check is wired to the real releases API. Barge-in verified: a second tap while Processing cancels the stale session and starts fresh — the microphone cannot wedge. Migration import is fault-guarded and reports failure text instead of dying. |

**One architectural caveat carried deliberately:** R8 was re-enabled for v2.1.0 with a
complete, codebase-specific keep-rule set (`app/proguard-rules.pro`); the release build
is verified locally (compile + tests + `assembleRelease`), and the 2.0.1 unminified
escape hatch is no longer needed.

## Phase 2 — The Uniqueness Verdict

**Is ZenithBoard unique? Yes.**

- **vs Gboard (≈386 MB):** ZenithBoard is the opposite thesis. Gboard bundles two neural
  stacks, a cloud-assist layer on by default, and content services. ZenithBoard's
  prediction is a bigram + trie that runs in well under a megabyte, its transcription is
  the OS's own recognizer, and its privacy engine is *context-aware by design* — the
  owning app's identity decides what the keyboard is allowed to remember. No mainstream
  keyboard offers per-app privacy profiles, Local-Only mode, or an incognito-gated
  learning double-lock.
- **vs PixelBoard (≈86 MB):** PixelBoard is a Gboard derivative scoped down. ZenithBoard
  is a clean-room IME scoped *sideways*: power-user surface (Hacker Mode function row
  with sticky Ctrl/Alt and hardware keycodes, a fuzzy command palette, one-handed
  docking, hacker layouts) that mainstream keyboards don't ship at all.
- **The honest line:** uniqueness does not mean parity. Voice quality is capped by the
  device recognizer; next-word prediction is bigram-tier, not neural. That is the price
  of the philosophy, stated in the README and kept here.

**Uniqueness Score: 8.5/10** for power-user focus (mainstream Gboard ≈ 2/10 on the same
axis). Not a 10: no plugin/script surface yet, and the palette's command set is fixed.

## Phase 3 — The Mega-Refactor (shipped in this release)

| Module | Location | What it is |
| --- | --- | --- |
| `ZenithCoreService.kt` | `app/…/ime/` | Hardened `InputMethodService` base: null-safe connection access, guarded dispatch, `HapticFeedbackConstants` key ticks, `onTrimMemory`/`onLowMemory` → `onMemoryPressure`, abstract Safe-Mode escalation. `ZenithImeService` extends it. |
| `HackerModeController.kt` | `core/…/command/` | The layout-mode state machine (`LayoutMode`: hacker row × one-handed dock, orthogonal by design) and the palette grammar (`parse`: optional slash, case-insensitive, arguments only for commands that take them, hacker-only commands hidden in Standard mode). Pure Kotlin, fully unit-tested; mode changes never restart the service. |
| `PrivacyContextEngine.kt` | `core/…/privacy/` | `PrivacyTier` + `PrivacyDecision.of(...)` with min-merge semantics (a source can only add privacy) and `PrivacyStateFlow` — the one flow every consumer reads. `ContextDetector` publishes into it at bind time. |
| `VoiceTranslationPipeline.kt` | `voice/…/` | The single door for dictation: `resolveSessionPolicy` (local-first, cloud only with key + open field or explicit opt-in), guarded start/stop/cancel, barge-in semantics inherited from the manager, `pauseForHost()` releasing capture when the input view goes away, `release()` on destroy. |
| `PerformanceOptimizer.kt` | `app/…/ime/` | Preload (engine + packs + emoji index) at service start; Choreographer jank watch feeding the pure `JankSampler` (p95 > 24 ms twice consecutively → animations snap, sticky for the session; low-RAM devices start snapped); memory-pressure handler cancels pending warm-up and resets session state. |
| `app/build.gradle.kts` + `proguard-rules.pro` | `app/` | R8 + resource shrinking back on with codebase-specific rules (worker, Hilt entry points, enums, listener callbacks, metadata), ABI splits kept, stable upload signing — the 5–10 MB envelope is preserved by content, not by luck. |

New test suites: `HackerModeControllerTest`, `PrivacyContextEngineTest`,
`JankSamplerTest` (core), `SessionPolicyTest` (voice) — all green, alongside the
existing controller/session suites.

## Phase 4 — Deployment Checklist (v2.1.0)

1. ✅ `ktlintCheck detekt test` green locally and on CI.
2. ✅ `assembleDebug` + `assembleRelease` (R8 on) green; `apksigner verify` against the
   committed upload key.
3. ✅ `versionCode 4`, `versionName 2.1.0`, CHANGELOG entry.
4. ☐ Tag `v2.1.0` pushed; CI release job publishes the 5 assets (universal, 3 ABI
   APKs, AAB).
5. ☐ Post-install smoke on a device: setup steps 1–2, a password field shows no
   suggestions, a Signal chat shows the secure-app behaviour, `/date` commits, one
   handed dock swaps, haptic tick present, language pack downloads and hot-loads.
6. ☐ Monitor the release page for install-signature feedback (v2.0.0 → v2.1.0 needs one
   uninstall because the old build was per-run signed; v2.1.0 onward updates in place).
