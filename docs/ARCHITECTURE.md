# Architecture

## Module boundaries

| Module | Type | Responsibilities | Depends on |
|---|---|---|---|
| `:core:protocol` | Kotlin/JVM library | Serializable domain models, protocol definitions, validation/digest, approval gate, deterministic session engine, event validation, audit projection/hash chain, clock interfaces | kotlinx.serialization, JUnit/Truth for tests |
| `:core:data` | Android library | Room entities/DAOs/database, DataStore settings, Android Keystore cipher, append-only `SessionRepository`, integrity verification, CSV/PDF exporters | `:core:protocol`, Room, DataStore, AndroidX Security Crypto (dependency present; key handling uses platform Keystore directly) |
| `:core:audio` | Android library | `ResusRuntime` graph, `ResusAudioEngine`, `MetronomeScheduler`, wake lock, `SessionCoordinator`, `ResusForegroundService`, notification/MediaSession, Android clocks | `:core:protocol`, `:core:data`, coroutines, AndroidX Media |
| `:app` | Android application | Compose Material 3 UI, navigation, locale/theme, `AppViewModel`, screens, localized resources/voice assets, Android manifest/backups/icon | all core modules, Compose BOM, Navigation, AppCompat |

All clinical prompt/transition definitions and their validation live in `:core:protocol`; UI/audio
consume keys and resources rather than duplicating clinical logic. The production registry in
`ProtocolRegistry.Production` contains training-only abstractions plus the non-clinical
documentation-only definition and an empty approval list.

## Toolchain and dependency versions

- Gradle wrapper: **8.14.3**; Android Gradle Plugin **8.13.0**; Kotlin **2.2.20**; KSP
  **2.2.20-2.0.4**; JDK **17**.
- compileSdk/targetSdk **36**; minSdk **26**; applicationId **`com.gytech.gyresus`**;
  versionName **`0.1.0-preview.1`**, versionCode **1**.
- Compose BOM **2025.10.01**; Material 3; Activity Compose 1.11.0; Lifecycle 2.9.4; Navigation
  Compose 2.9.5; AppCompat 1.7.1; Media 1.7.0; Room 2.8.3; DataStore 1.1.7; coroutines 1.10.2;
  kotlinx.serialization 1.9.0; JUnit 4.13.2; Truth 1.4.4; Robolectric 4.16.

These are stable versions selected for a reproducible JDK 17 / AGP 8.13 toolchain. Newer versions
exist as of the build date; they are intentionally not pulled in without an upgrade/test pass.
`docs/TESTING.md` records the Android SDK/build-tools actually used.

## Runtime graph

`GYResusApplication.onCreate` creates the process-wide `ResusRuntime` singleton:

```text
ResusRuntime
  ├─ GyResusDatabase / SessionRepository / KeystorePayloadCipher
  ├─ SettingsRepository (DataStore)
  ├─ ProtocolRegistry.Production
  ├─ ResusAudioEngine (SoundPool, MediaPlayer voice queue, AudioManager focus/routes)
  ├─ Android clocks / boot counter
  └─ SessionCoordinator (engine snapshot, ticker job, beat job, wake lock, UI state)
```

`MainActivity` (AppCompatActivity) hosts Compose UI. `ResusForegroundService` is started from an
explicit user Start/Resume action. Both use the same application-scoped coordinator, so Activity
destruction, screen-off, Home and app switching do not cancel coordinator jobs. The service's
`onDestroy` calls `coordinator.onServiceDestroyed()`: if a session was still active, it stops audio,
persists a checkpoint and exposes a recovery candidate; it does not mark the session ended.

## Protocol engine and deterministic timing

- `ProtocolDefinition` contains a version, guideline metadata, category, intended use, review
  record, initial state and state list. `ProtocolState` contains kind, prompt key, optional next-step
  label, optional fixed `autoAfterMs` and one automatic target, explicit human transitions, and
  optional metronome BPM/compressions per round.
- `ProtocolSessionEngine` is pure Kotlin. It never touches Android, audio or storage.
- `perform(action, nowMonotonic, nowWall)` first catches up due automatic transitions silently,
  then validates the requested transition. It returns the snapshot and zero or one cue.
- `tick(now)` catches up all due automatic transitions. During a long gap (process pause), only the
  final entered state's prompt is returned; missed prompts are never queued/replayed.
- The active session clock is cumulative **elapsed session time**, computed from the boot-relative
  monotonic clock plus a re-anchor at every action/transition/checkpoint. Wall-clock changes do not
  affect same-boot elapsed time. Pausing audio or a CPR step does not stop the session clock.
- Target timings for the training draft: 30 compressions at 110/min = **16,364 ms** rounded from
  `30 × 60000 / 110`; ventilation window 6,000 ms; rhythm-check pause 10,000 ms; 5 cycles per
  check. These are explicitly unreviewed GYResus training design choices (see traceability matrix).
- `ProtocolValidators` checks non-blank identities, graph reachability, valid auto/transition
  targets, no direct self-loop, at least one human-waiting state, BPM within 100–120 only on
  compression states, compressions/round bounds, category separation, documentation-only
  non-clinical constraints, and metadata rules. Tests cover broken graphs and boundary cases.

### Persistence and recovery

`EngineSnapshot` stores session identity, protocol identity/version/state, started wall time,
anchor elapsed ms, monotonic anchor, wall anchor, boot count, current state entry elapsed,
timing confidence, ended flag and final duration. `SessionEntity.engineSnapshotJson` persists it.
Every automatic/manual transition and periodic 5 s ticker checkpoint writes the snapshot through
Room. At start/recovery:

1. Read the single ACTIVE session and the protocol definition frozen by ID+version.
2. `ProtocolSessionEngine.recover(saved, nowMonotonic, nowWall, currentBootCount)`:
   - same boot → add exact monotonic delta;
   - different boot → add `max(0, nowWall − saved.wallAnchor)` and mark
     `WALL_ESTIMATED_AFTER_REBOOT`.
3. Construct engine with recovered snapshot; `tick()` advances current state silently.
4. Persist/checkpoint; show a recovery card. **No audio/service starts automatically.** Resume is a
   deliberate foreground action that starts the FGS, announces recovered context and the current
   step, then resumes the pace loop from the current state.

Room transactions are used for session creation (one ACTIVE maximum), event/correction append plus
sequence/chain-head advance, and completion. A failed append rolls back the session sequence/head
change. `SessionCoordinator` serializes engine operations with a coroutine `Mutex`; the dedicated
metronome job is independent of storage so a slow/broken write never blocks beat scheduling.
Storage exceptions are caught, logged and surfaced through `storageError`, without cancelling
timing/audio jobs.

### Reboot / force-stop / system restriction policy

The service returns `START_NOT_STICKY`. It does not request boot-complete restart and has no
`RECEIVE_BOOT_COMPLETED` permission. After force-stop, shutdown or OS restriction, audio stops;
there is no promise of uninterrupted playback. On the next user launch, an ACTIVE record is
reconstructed as above and offered for deliberate recovery. `recoveryBehavior` controls whether
Resume or Review is the primary button; neither option auto-plays stale prompts.

## Audio and foreground service

- **Consent/start boundary:** FGS starts only from Start/Resume in UI (or lock-screen test button).
  Notification permission is requested when needed; denied permission does not crash, and a
  warning explains the missing lock-screen notification.
- **Service declaration:** `ResusForegroundService`, `android:foregroundServiceType="mediaPlayback"`,
  `exported=false`, `stopWithTask=false`; permissions `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`, `WAKE_LOCK`, `VIBRATE`.
- **Foreground start:** `ServiceCompat.startForeground(..., FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)`
  is called immediately in `onStartCommand` before coordinator work. Notification channel is LOW,
  silent, private, generic; no patient identifiers. Training title/colour differ from real
  documentation; real guidance would use a general title. It has Pause/Resume audio actions (not
  End), and content intent returns to the app/open active session.
- **MediaSession:** Platform MediaSession exposes PLAY/PAUSE/STOP callbacks wired to coordinator
  pause/resume (STOP pauses, never ends a record). PlaybackState tracks elapsed ms, playing/paused.
- **Metronome:** `MetronomeScheduler` computes beat times from an absolute anchor using rounded
  absolute index; no accumulated delay drift. The coordinator beat job polls at a scheduled beat
  time (`delay(nextBeat−now)`), plays a low-latency `SoundPool` tick and optional haptic, and caps
  audible beats at `compressionsInRound` so a 31st beat cannot fire at the next state boundary.
  Fake-clock tests verify schedule. UI updates at 10 Hz, independent from beat scheduling.
- **Voice:** local OGG cues from `res/raw`, compile-time `VoiceResources` map. A main-thread
  `MediaPlayer` queue plays cue sequences; a new cue clears stale queued prompts. Speech speed
  parameter is capped 0.8–1.2; repetition 1–2. A missing/failed asset emits an alert tone and an
  on-screen notice; large on-screen text is always the fallback. No runtime TTS/network.
- **Volumes:** independent app gains for metronome/voice/alert multiplied into playback; device
  media volume is still authoritative. Settings warns if media stream is muted/zero; coordinator
  refreshes audio status once per second so active prompter shows the warning.
- **Focus:** requests `AUDIOFOCUS_GAIN` for USAGE_MEDIA/CONTENT_TYPE_SPEECH with speech attributes.
  On transient/permanent loss: stop audio, abandon focus, mark INTERRUPTED, cancel beats, release
  wake lock, continue timing, show warning. On regaining gain: do not auto-resume. On
  `CAN_DUCK`: lower app gain and show focus state, no pause. Resume re-requests focus and if denied
  remains interrupted.
- **Route changes:** registers `AudioDeviceCallback` and `ACTION_AUDIO_BECOMING_NOISY` receiver while
  audio is active. Any output-route change away from the session baseline pauses guidance and shows
  “output device changed”/“audio output disconnected”; user confirms by resuming. Actual Bluetooth
  hardware disconnection was not device-tested (see hazard log).
- **Wake lock:** `SessionWakeLock` usage `PARTIAL_WAKE_LOCK`, non-reference-counted, tag
  `GYResus:active-session`, acquired only while guidance audio is PLAYING, timeout 4 h, released on
  pause/interruption/end/service destruction. Documentation-only sessions never hold it. Expiry or
  acquisition failure interrupts guidance and warns. Lock-screen test uses a separate 45 s tag.
- **Lock-screen test:** a foreground-service test action (no session DB row) plays the bundled
  test voice, then 10 s of 110/min ticks, holds a 45 s bounded wake lock, checks focus/route
  state, updates a test notification, then stops/releases. It is disabled while a session is
  active.

## Data and cryptographic design

### Room

`sessions` contains lifecycle metadata, frozen protocol identity, encrypted end reason/closing
notes, engine snapshot JSON, next event sequence, chain-head hash and timing confidence.
`events` has composite primary key `(sessionId, sequence)`, unique `id`, optional
`correctsEventId`, type/occurrence/entry/source, encrypted `detailsCipher`/`notesCipher`, previous
hash and hash. `EventDao` exposes only SELECT and INSERT; no update/delete methods exist.
`SessionDao` updates only checkpoint/completion/session-chain fields.

### Append-only event write

`SessionRepository.appendEvent` (inside `withTransaction`):

1. Find the single ACTIVE session.
2. Validate draft fields (`EventValidator`: time bounds, type-specific required fields, numeric
   sanity, lengths).
3. Normalize details (trim blanks; if shock energy unknown, discard any entered energy rather than
   inventing or retaining a contradictory value).
4. Serialize `EventPayload(details)`; encrypt details and notes independently with AES-256-GCM and
   distinct AAD strings.
5. Allocate next sequence and UUID; compute SHA-256 chain hash over length-prefixed fields including
   previous hash, type, times, source, corrects id and ciphertexts.
6. Insert event row and update session sequence/chain head in the same transaction.

`appendCorrection` targets an existing non-correction event, requires a reason, encrypts a
`CorrectionPayload` containing original target id, reason and full replacement type/time/notes/
details. The correction is appended with `type=CORRECTION`, `source=CORRECTION`, and
`correctsEventId`. Originals are never modified. Multiple corrections are allowed; the latest
applied correction forms the effective timeline, while every raw row remains in the audit trail.
Corrections are permitted after session completion (documentation addendum/clarification);
ordinary new event entry requires an active recorder.

### Encryption, key and backup

- `KeystorePayloadCipher` creates a 256-bit AES key in `AndroidKeyStore` alias `gyresus.record.v1`,
  GCM, no padding, randomized IV required, no user-authentication requirement. Ciphertext is
  `v1:` + Base64(12-byte IV || ciphertext||tag). AAD values:
  `gyresus.event.details.v1`, `gyresus.event.notes.v1`, `gyresus.session.end-reason.v1`,
  `gyresus.session.handover.v1`.
- Key material never leaves Keystore (non-exportable); hardware-backed status is reported only
  from `KeyInfo.isInsideSecureHardware` where available. No cloud backup or device-transfer of DB,
  prefs or key: `allowBackup=false` plus `backup_rules.xml` and `data_extraction_rules.xml` exclude
  all domains. Key is device/install-bound; uninstall/clear data destroys it and all records.
- `SessionRepository.verifyIntegrity` traverses rows in sequence order, checks contiguous sequence,
  previous-hash links, recomputed SHA-256, decrypts/authenticates payloads and notes, checks
  correction reference points to an earlier non-correction event, checks unique IDs, session
  chain-head and next sequence. UI shows verified or detailed warning. SQLite
  `PRAGMA integrity_check` is exposed separately in Settings.
- Limitations: local application-level integrity is not remote attestation or an append-only
  ledger. A user/process with DB write access can delete/rewrite rows (checks may detect casual
  edits, but the attacker could recompute unkeyed hashes); root/compromised device, debug build,
  screen-unlocked access, key loss, OS backup/restore of a modified app or forensic extraction
  are outside the threat model. No claim of impossible deletion/tampering is made.

### Export

`DocumentExporter` writes only to a URI returned by `ActivityResultContracts.CreateDocument`
(`ACTION_CREATE_DOCUMENT`); no broad storage permission. CSV uses RFC-4180 quoting, UTF-8 BOM,
stable columns and `record_class` (`REAL_RECORD`/`TRAINING_SIMULATION`); it includes raw events
including corrections. `PdfExporter` uses Android `PdfDocument`/Canvas, A4 pagination, training or
real banner, metadata, integrity status, effective timeline and append-only audit trail with
hashes. PDF/CSV labels are English by design; user-entered Unicode is preserved. Files are explicit
plaintext copies controlled by the user after saving.

## UI architecture

- Single `NavHost`: `home`, `history`, `settings`, `session/{id}`, `prompter`. Bottom navigation is
  shown only at top-level; never over the prompter. The prompter is system-bar immersive and
  intercepts Back to minimize rather than end. Notification content intent returns to active
  prompter.
- Root `GYResusTheme` maps theme/high-contrast/color scheme, font scale multiplier and component
  sizes. UI language is applied through AppCompat per-app locales (MainActivity extends
  `AppCompatActivity`); voice language is an independent DataStore/audio setting. All app text
  comes from `values`, `values-ms` and `values-zh-rCN` resources; protocol keys map to resources in
  `UiText.kt`.
- Prompter: banner (training/doc/real), large current prompt, next step (optional), elapsed/step
  remaining, visual beat indicator with explicit non-quality disclaimer, audio status and
  pause/resume, guidance step controls (clearly labelled as not logging events), distinct End
  control, anchored quick-record bar (one-tap shortcuts outside the scrolling content so live
  prompt-height changes cannot move them under a finger), All events sheet, full timeline link and
  recent effective entries. End opens a modal requiring reason + explicit checkbox (and second
  confirmation button). Correct/detailed entry uses ModalBottomSheet forms with optional details,
  occurrence-time picker for late entry, and separate correction mode requiring a reason.
- History/Detail: real vs training tabs on separate SessionKind, search over decrypted notes
  (including correction replacement notes/details) and metadata, category/mode filters, empty/
  error/loading states. Detail loads session + decrypted raw events + effective projection +
  integrity report off the main thread; effective timeline and audit trail tabs; export buttons.
- Settings: eight collapsible sections as required; local controls and disclosure text. Audio
  previews/lock test disabled while a session is active. All list/error messages remain usable
  with large fonts via scroll containers.

## Threat model boundaries

Out of scope: adversarial root attestation, server-backed multi-user roles, institutional device
management, export DLP, emergency dispatch integration, clinical decision support validation.
In scope: accidental event loss from UI deletion (none), casual DB tampering (detection), stale
prompt replay after interruption (avoided), silent call placement (never; ACTION_DIAL), training/real
history mixing (separate enum/kind + UI + governance + tests), unreviewed real guidance (locked).

