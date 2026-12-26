# Testing and QA record

**Test date:** 2026-12-26 (Asia/Kuala_Lumpur)
**Verdict:** Automated suites pass on this host/emulator; preview is usable for training and
documentation. **Not a clinical or real-device validation.** All untested items remain open.

## Environment actually used

- Host: Windows 11 (NT 10.0.26300), 16 GB RAM, hardware virtualization via WHPX.
- JDK: Eclipse Temurin **17.0.21.1+2**; Gradle wrapper **8.14.3**; AGP **8.13.0**; Kotlin
  2.2.20; compile/target SDK **36**; Build-Tools **36.0.0**.
- Device: **headless Android emulator**, AVD `GYResus_API37`, Pixel 7 device profile, 1080×2400,
  Android **17 / API 37** (`system-images;android-37.0;google_apis_playstore;x86_64`), emulator
  37.2.13.0, WHPX, 3 GB configured RAM. No physical device was available/tested. Software-emulated
  cold start was ~5 s (not representative of fast hardware); screenshots look slow/flaky under
  heavy emulator load.
- Airplane mode enabled, Wi‑Fi/data disabled (`svc phone` unavailable at early boot; airplane
  icon shown). App release cold launch and all core actions worked without network.

## Automated test results

### JVM unit tests (pass)

| Task | Suites / tests | Result |
|---|---|---|
| `:core:protocol:test` | ProtocolGovernanceTest, ProtocolSessionEngineTest, EventAuditTest — **24 tests** | **PASS** |
| `:core:audio:testDebugUnitTest` | MetronomeSchedulerTest (4), VoiceResourcesTest (1) — **5 tests** | **PASS** |
| `:core:data:testDebugUnitTest` | SessionRepositoryTest (8 Robolectric/Room tests), SettingsRepositoryTest (1) — **9 tests** | **PASS** (with host-only Windows junction workaround, see BUILD.md) |

Total JVM tests: **38 passed, 0 failed**. Coverage includes:

- registry validity/approval digest gate, training-only lock, test-only approved fixture,
  newborn/infant separation, broken graphs, BPM bounds, doc-only constraints;
- assessment gating, deterministic 30:2 transitions, five-cycle check/restart, explicit pause/AED/
  ROSC/newborn branches, late catch-up only final cue, monotonic elapsed, finish, no-clock-pause,
  same-boot recovery, reboot wall estimate with warning, wall-clock rewind/jump, doc-only no cues;
- event validation for shock actual 150/360/200.5 J and unknown, missing device/flag, invalid
  energy, medication name/numeric fields, airway, rhythm, end reason, note, late-entry/future
  bounds, correction reason/target/type; projection of multiple corrections; orphan correction;
  hash determinism, tamper sensitivity, length-prefix ambiguity;
- Room append-only chain, transactional rollback on invalid event, unique IDs on repeated taps,
  encrypted raw columns (no plaintext), correction preserves original, completion encryption,
  correction after completion, single-active-session conflict, training/real governance boundary,
  file DB close/reopen persistence, integrity detection of ciphertext tamper and tail deletion,
  CSV escaping/correction columns, cross-version CSV labels;
- DataStore defaults/updates, coerce volume/speed/repetition, invalid mode guarded, independent
  UI/voice language keys;
- metronome absolute schedule with coarse fake clock for 10 minutes/no drift, 30-beat cap boundary;
  voice catalog 66 unique non-zero raw resources.

### Instrumented tests on API 37 emulator (pass)

`.\gradlew.bat :app:connectedDebugAndroidTest` → **Starting 3 tests … Finished 3 tests … BUILD
SUCCESSFUL**:

1. `androidKeystoreAesGcmIsRandomizedAuthenticatedAndAadBound` — real Android Keystore AES-256-GCM:
   randomized ciphertext, AAD mismatch fails, tampered byte fails auth, key status ready.
2. `keystoreEncryptedRoomAuditIntegrityCsvAndPdfRoundTripOnDevice` — real Room + real Keystore
   cipher: create training infant session, append CPR started, shock with manual device/150 J,
   append correction; encrypted DB columns; valid integrity; CSV contains correct class/energy/
   correction; PDF bytes start `%PDF-`, contain `%%EOF`, >5 KB, and Android **PdfRenderer** opens
   page 1 at 595×842 and rasterizes it.
3. `audioFocusLossFromAnotherRequestPausesAndDoesNotAutoResume` — real AudioManager focus request,
   competing focus gain fires `FOCUS_LOST`; engine pauses/records interruption; after competitor
   abandons focus, engine does **not** auto-resume or clear the interruption within 1.2 s.

### Static/build results

- `:app:lintDebug`: **0 errors**, 56 warnings, 6 hints. Fixed one real NewApi error
  (`android:forceDarkAllowed` below API 29) by removal. Remaining warnings are 14 unused resources,
  dependency/AGP newer-version notices, AutoboxingStateCreation, UseKtx, API-33-only attributes,
  MonochromeLauncherIcon, LocalContextResourcesRead, OldTargetApi (newer API exists in 2026),
  one typo suggestion, DiscouragedApi; none block preview. Report:
  `app/build/reports/lint-results-debug.html` (build artifact, regenerate locally).
- `:app:assembleDebug` and `:app:assembleRelease` **pass**. Release is shrunk/minified.
- `apksigner verify`: v2 signature true, one signer, RSA-4096 certificate SHA-256
  `38:68:…:7B:11`; package `com.gytech.gyresus`, versionCode 1, versionName
  `0.1.0-preview.1`, compile/target 36.
- Signed release universal APK **installed on the emulator** and cold-launched in airplane mode
  (`Status: ok`, process start display ~4.9 s); release build UI flows rechecked below. Debug APK
  also installed/tested (application ID `.debug`).

## Manual emulator QA actually performed

The emulator was driven via `adb` + UIAutomator dumps/screenshots/logcat/dumpsys. Screenshots in
`docs/screenshots/` were captured from debug/release builds; UI text confirms build version where
visible.

| Scenario | Result | Notes/evidence |
|---|---|---|
| Cold install/launch in airplane mode (debug; then signed release) | **PASS after settled emulator** | First-ever debug launch happened during extreme emulator cold boot (launcher/system UI ANRs) and showed a transient “Unable to read active session” storage strip. Added `Log.e` diagnostics; after clean reinstall/relaunch and on signed release, no storage error occurred. Root cause not conclusively proven (host emulator overload suspected); treat as unresolved robustness follow-up for low-end devices. |
| Launch directly to emergency interface; no login/splash delay | **PASS** | Platform starting window only; Home immediately shows Emergency, locked guidance disclosure, Call 999, preferences. |
| Malaysia 999 dialer shortcut, no silent call | **PASS** | Release tap opened Google Dialer `com.google.android.dialer`; Dialer `digits` field showed `999`; no call in progress (`dumpsys telecom` no active call). `ACTION_DIAL`, no CALL_PHONE permission. |
| Real Bystander guidance is locked; gated dialog/Start prominent | **CODE/TESTS ONLY — dialog not manually opened** | Gated dialog code compiled; registry tests assert real guidance denied for all categories; Start is present in Home. The locked dialog was not separately tapped/screenshotted during manual QA. |
| Start in Training Mode requires explicit confirmation | **PASS** | Enter Training Mode → AlertDialog warning → Yes enters amber armed screen, training pre-recorded intro played (logcat MediaPlayer). Cancel path not separately tapped. |
| Training start/foreground service/notification/media session | **PASS** | Start training, notification permission prompt, allow; `ResusForegroundService isForeground=true foregroundId=4101 types=0x2`; notification title “Training simulation active”, text “Synthetic session — not a real emergency. Tap to return.”; MediaSession state PLAYING; generic/private visibility. |
| Prompter assessment → Begin CPR; metronome state and visual cue | **PASS** | Prompt remains assessment until Guidance “Begin CPR” tapped; no auto compression cue before; state becomes compression, BPM 110, step countdown, pulse circle, explicit “does not measure CPR quality” text. Audio tick/voice observed in logcat/audio player creation and active session; subjective listen testing not possible in headless automation (no speaker listening). |
| Anchored quick-record bar and one-tap events | **PASS on signed release** | Release fixed bar at `[32,2140…]` / chips `[…,2284-2333]` stayed at same bounds across state changes; tapping CPR started recorded one event; “Recorded: CPR started / Add details / Dismiss” appeared above bar without shifting chips; recent entries updated. This addressed mis-tap hazard found in earlier debug layout. |
| Structured details and append-only correction | **PASS** | Debug flow: CPR started quick → Add details (correction sheet prefilled reason) → note entered → append; UI marked “CORRECTED ×1”, note shown, raw DB had rows CPR_STARTED, CORRECTION, SHOCK…; original ciphertext row unchanged (sequence/prev checks, raw dump). Release anchored flow quick recording verified; full correction DB test covered instrumentation/repository tests. |
| Shock manual actual 360 J; unknown energy normalization | **PASS** | Debug form: select Manual defibrillator, toggle actual known, enter 360, record; timeline showed “Device: Manual defibrillator”, “Actual energy delivered: 360 J”; DB ciphertext; CSV included. Unit test covers unknown discarding entered 999. |
| Timeline, audit integrity, correction display | **PASS** | Debug Session record: “Audit chain verified · 3 events”; effective timeline correction badge/note; raw DB rows and chain. Instrumentation real Room/Keystore integrity passes. |
| CSV export via document picker | **PASS** | Document picker Downloads, suggested `GYResus-TRAINING-<id>.csv`, SAVE; file 1842 bytes; header/rows included TRAINING_SIMULATION, correction, manual device 360 J, hash columns. |
| PDF export via document picker | **PASS** | `GYResus-TRAINING-<id>.pdf` 90,267 bytes, `%PDF-1.4`, pypdf 1 page with training banner/metadata/effective timeline/audit; instrumentation uses Android PdfRenderer successfully. |
| Home / background / screen lock timing and audio service | **PASS** | Home → FGS still foreground, MediaSession PLAYING, partial wake lock held. Power off screen 14 s → `mWakefulness=Asleep`, wake lock held, media session PLAYING; wake/unlock/relaunch → elapsed advanced to 01:15, same simulation progressed, service/playing intact. |
| Pause/resume audio by UI; timing continues; wake lock release/reacquire | **PASS** | Tap Pause audio: status “paused by you — timing continues”; MediaSession PAUSED speed 0; current wake lock gone; notification action became “Resume audio”. Elapsed advanced 05:51→05:59 across pause. Resume: PLAYING, wake lock reacquired, audio_resumed+current prompt sequence used (logcat MediaPlayers; no stale cue replay by design/tests). |
| Media volume mute warning | **PASS after fix** | Initial detection only checked index==0; Android mute key also sets stream mute flag while index may be nonzero. Fixed to check `isStreamMute`; added 1 s status refresh in active ticker. Release/debug Settings and active prompter showed “Device media volume is muted. Turn it up to hear prompts.” at volume 0/muted. |
| Lock-screen playback test | **PASS** | Settings Audio → Run lock-screen test: foreground test notification “GYResus audio test / Lock your screen…”, FGS type mediaPlayback, wake lock `GYResus:lock-screen-test` held while asleep, released after ~20 s; FGS/test notification stopped; elapsed/test message surfaced. |
| End session safeguards | **PASS in debug; code identical in release** | Dedicated outlined End simulation distinct from event controls. Blank reason + confirm attempt showed “Enter a reason before ending.” and kept session active. Selecting “Training scenario finished” + checkbox + End simulation now completed session, stopped FGS, no GYResus wake lock held, DB status COMPLETED, encrypted endReasonCipher non-null/plaintext absent. Real doc-only end dialog offered handover/ROSC/clinical/documentation/other quick-fill choices; ended with “Documentation finished” and required confirmation. Release automated end attempt was retried with stale coordinates during dynamic height changes; not counted as a clean release end test (see H-12). |
| History separation, search and filters | **PASS core flows; filter menu clicks not all manually exercised** | Real tab empty initially, training session only under Training tab (amber SIMULATION/Completed, duration, category/mode, end reason). Real doc-only session later appeared only under Real tab (REAL/Completed, Child·Professional, duration, Documentation finished); training not mixed. Free-text search on real found end reason; training with “Documentation” showed no matches; correction replacement note search fix applied and covered by logic review, not re-run end-to-end after reinstall. Category/mode dropdowns displayed; only All selection manually used. |
| Documentation-only Professional mode | **PASS on debug (same code in release)** | Preference Professional → Start documentation-only session (Child). Prompter showed “DOCUMENTATION ONLY · NO CLINICAL GUIDANCE”, no metronome/pace/wake lock/MediaSession playback, no guidance step buttons; manual CPR started recorded. End produced Real history entry; privacy banner. |
| Language switching en/ms/zh and layout | **PASS** | App UI switched English→Bahasa Melayu→简体中文→English through Settings; app recreated via AppCompat locale, Malay/Chinese strings rendered; screenshots of Malay Home and Chinese Settings checked for overflow; voice language remains independent DataStore key; voice pack availability shows “Bundled · 22 cues available” for all. Not every screen viewed in every language. |
| Process death and recovery | **PASS** | During active debug training (started, audio playing), `run-as … kill -9 <pid>` killed process. Relaunch showed “Unfinished session found… Elapsed 00:36… monotonic clock (same boot)”, training banner, Resume session/Review record. Resume started FGS; Prompter showed “Session recovered. Missed prompts were not replayed.”, current compression step, elapsed 00:56, audio PLAYING/wake lock reacquired, notification active. No stale audio auto-start occurred while app was not relaunched. |
| Audio focus loss | **PASS (instrumentation)** | Competing AudioFocusRequest test passed: engine pauses with FOCUS_LOST and does not auto-resume on focus regain. Emulator console `gsm call 5551234` returned OK but `dumpsys telecom` showed no actual call/ring; real incoming-call UI not validated. |
| Settings collapsible grouping and controls | **PASS** | General expanded/collapsed; Language/Audio expanded; changing UI/voice/volume controls by code/tests; list of audio output route/volume/focus displayed. Other groups rendered via same component; not every control manually toggled (theme/font/button/high contrast/screen-on/recovery behavior etc. covered by DataStore tests or code). |
| Signed release install/signature/checksum | **PASS** | apksigner v2 true, 1 signer RSA4096; aapt2 badging package/version, min/target 36; release installed and launched airplane mode; SHA-256 recorded in dist. |
| Emergency dialer during active session | **Not manually tapped** | Same composable emergency button present in prompter top bar always; Home dialer tested. Code path identical `callEmergency()`. Mark unverified separately. |

## Not tested / unresolved

- Physical Android devices/OEM skins (Samsung/Xiaomi/Huawei/etc.) and Android 8–16 matrix. Only
  API 37 emulator was run.
- Real incoming phone call, call audio focus, actual Bluetooth/A2DP/LE headset connect/disconnect
  and wired headset route changes. Code exists and instrumentation competing-focus passes, but
  hardware/GSM behavior is unverified.
- Automatic screen timeout (power-button lock was tested; screen timeout uses the same OS lock
  path but was not timed separately). Doze/battery saver, OEM battery restrictions, low-storage
  write failures, very long sessions, thermal/battery drain.
- Reboot while a session is active (unit tests cover boot-count/wall estimate; emulator reboot not
  performed). Force-stop recovery not separately tested (process kill tested; normal user launch
  recovery worked; START_NOT_STICKY policy code-inspected).
- Full TalkBack interaction/semantics audit; large system font settings, extra-large/high-contrast
  theme visual checks on device; RTL not applicable to the three supported languages.
- Preview/subjective audio listen tests could not be done in headless automation; audio decode
  logs and MediaPlayer sessions were observed, assets are valid Ogg. Human intelligibility/volume
  mix requires device listening.
- Manual UI end-session attempt on signed release after final bar refactor was affected by test
  automation tapping stale coordinates during dynamic layout changes; debug flow passed and same
  completion code is covered by repository tests. Anchored bar prevents event-tile mis-taps but
  other scrolling controls can still move with step height; human-factors validation is open.
- Category/mode filter selections, cancellation dialogs, every settings control, every event form
  type, negative/zero values in UI, and every screen in all three languages were not exhaustively
  manually exercised; automated tests cover representative validations and data paths.
- No clinical validation/human-factors study; no regulatory assessment/registration.
- Initial emulator-boot transient storage error: see residual follow-up above.

## Evidence and reproducibility

- JUnit XML: `core/*/build/test-results/...`; instrumentation XML:
  `app/build/outputs/androidTest-results/connected/debug/TEST-*.xml` (regenerate; build artifacts
  not committed).
- Screenshots: [docs/screenshots](screenshots/). Raw UI dumps and database/CSV/PDF evidence are in
  the local `.tooling/` directory only (gitignored) and are not distributable PHI; all test records
  were synthetic training data. No real patient data was entered.
- Test database dumps were synthetic; exported CSV/PDF in `.tooling/` are not committed.
