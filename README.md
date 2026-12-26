# GYResus

**Offline-first Android resuscitation assistant — training and documentation preview**

Published under **GYTech | Digital Services Solutions** · Application ID `com.gytech.gyresus` ·
Version `0.1.0-preview.1` (versionCode 1)

> [!CAUTION]
> **This is not an approved clinical device or real-time CPR guidance product.** All clinical
> content is `UNREVIEWED_DRAFT` and every real-time guidance path is locked. The preview supports a
> clearly labelled **Training Mode** and a Professional-preference **documentation-only** recorder.
> Do not use the training prompts to guide real care. No clinical validation, regulatory clearance
> or medical-device registration is claimed.
>
> **Publication status:** Public repository **[gytech2026/GYResus](https://github.com/gytech2026/GYResus)**
> with preview release **[v0.1.0-preview.1](https://github.com/gytech2026/GYResus/releases/tag/v0.1.0-preview.1)**.
> Only the signed preview is published; it is **not** approved for real guidance or clinical use.

## What is implemented

GYResus launches directly into an emergency screen with no login, onboarding delay, network call or
location permission. A large, region-specific **Call 999** action opens the dialer with the number
pre-filled — the user always confirms the call. A bundled offline safety prompt plays at startup
when enabled. The app works fully offline after installation.

| Bystander preference | Professional preference | Training Mode |
|---|---|---|
| Minimal launch screen, prominent emergency dialer, large text, category selection | One-tap event recorder, structured details, timeline, exports; no guidance in preview | Explicit confirmation, persistent amber labels, synthetic records, periodic audible “Training simulation” label, separate history |
| Real guidance locked pending clinical review | Documentation-only session available; not credential verification | Unreviewed draft simulations for Adult, Child, Infant and Newborn at delivery |

The preview implements:

- **Emergency launch** — Malaysia 999 by default, other regions selectable offline, `ACTION_DIAL`
  only, no `CALL_PHONE` or location permission. Emergency calling stays available in the prompter.
- **Versioned deterministic protocol engine** — assessment waits for a human action; 30:2
  compression/ventilation rounds at 110/min with an independent metronome; explicit pause, AED
  check, ROSC and newborn branches. No generative AI, network service or runtime TTS is in the
  real-time path. Newborn-at-delivery is a separate pathway and the validator forbids CPR states
  from that pathway.
- **Foreground audio service** — `mediaPlayback` foreground service, persistent private
  notification, MediaSession, audio focus, bounded partial wake lock, output-device and
  becoming-noisy monitoring, and a 20-second lock-screen playback test. Locking the screen,
  automatic timeout, Home and switching apps do not stop service timing or audio.
- **Interruption safety** — focus loss, output changes and noisy disconnect pause guidance and show
  an immediate warning. Resume requires a user action and announces the current step; missed
  prompts are never replayed. Wall-clock time is never used for active timing while the boot
  monotonic clock is available.
- **Append-only event recorder** — all requested event types, AED versus manual defibrillator,
  actual energy including unknown energy, medication preparation versus administration,
  structured medication fields, airway type, rhythm, ROSC, handover, end reason, notes and linked
  corrections. No doses, energy recommendations, recipes or automatic administration reminders
  are encoded. Spoken prompts and protocol steps never auto-record an intervention.
- **Integrity and correction audit** — unique event IDs, per-session sequence, occurrence time,
  entry time, source, notes, SHA-256 hash chain, SHA-256 over the session head and AES-256-GCM
  authenticated payloads bound to their field context. Corrections append a new row, reference the
  original and preserve it. Room has no update/delete DAO operation for events.
- **Encrypted local history** — Android Keystore AES-256-GCM encryption for notes, structured
  event payloads, end reason and closing notes. Cloud backup and device transfer are disabled.
  History is separated into Real records and Training simulations with search and category/mode
  filters.
- **PDF / CSV export** — via Android's document picker only. Exports are plaintext, explicitly
  confirmed, labelled `REAL_RECORD` or `TRAINING_SIMULATION`, and include both the effective
  timeline and raw append-only audit trail.
- **Grouped, collapsible Settings** — preferred mode, training entry confirmation, emergency
  region, startup audio, recovery behaviour, theme, button/font sizes, high contrast, keep-screen-on,
  prompter layout, next-step visibility, independent UI/voice languages, volume controls, voice
  and metronome previews, audio output status, voice repetition, reviewed speech-speed limits,
  haptics, lock-screen test, protocol/review status and category boundaries, shortcut layout,
  quick entry, audit display, exports, Keystore and SQLite status, privacy controls and About.
- **English, Bahasa Melayu and Simplified Chinese** UI resources, each with 22 bundled voice cues
  per language. UI and voice languages are independent. Translations are draft and have not been
  independently reviewed.

## Screenshots

Captured on the Android 17 (API 37) x86_64 emulator, Pixel 7 profile, airplane mode. See
[docs/TESTING.md](docs/TESTING.md) for what was actually tested and what was not.

| Emergency launch | Training prompter |
|---|---|
| ![Emergency launch](docs/screenshots/home.png) | ![Training prompter with anchored event bar](docs/screenshots/training-prompter.png) |
| **Training history (separate from real records)** | **Session record with append-only audit** |
| ![Training history](docs/screenshots/training-history.png) | ![Session audit](docs/screenshots/session-audit.png) |
| **Recovery after process death** | **Grouped collapsible settings** |
| ![Recovery card](docs/screenshots/recovery.png) | ![Settings](docs/screenshots/settings.png) |

## Installation

### Signed preview APK

The signed universal preview artifact is:

`GYResus-0.1.0-preview.1-universal-release.apk`

It is signed with APK Signature Scheme v2 using a 4096-bit RSA release key generated for this
preview and held outside the repository. Certificate SHA-256:

`38:68:FC:2D:F8:2D:41:D9:2A:93:C1:E9:01:28:9A:15:B1:BB:34:89:A2:1D:82:FC:80:10:71:6B:8D:66:7B:11`

**Download from GitHub Releases:**

- [Signed universal release APK](https://github.com/gytech2026/GYResus/releases/download/v0.1.0-preview.1/GYResus-0.1.0-preview.1-universal-release.apk)
- [SHA256SUMS.txt](https://github.com/gytech2026/GYResus/releases/download/v0.1.0-preview.1/SHA256SUMS.txt)
- [signing-verification.txt](https://github.com/gytech2026/GYResus/releases/download/v0.1.0-preview.1/signing-verification.txt)
- [Release page and notes](https://github.com/gytech2026/GYResus/releases/tag/v0.1.0-preview.1)

The authoritative APK SHA-256 is the value listed in the attached `SHA256SUMS.txt` and
`*.apk.sha256` files. Always verify the checksum of the asset you actually download; local
rehearsal builds are excluded from git and are not the published artifact.

**Published CI-built release APK (verified by anonymous download on 2026-12-26):**

- Size: **6,310,693 bytes**
- SHA-256: **`1a54ec238489925ce3ac3827f9491ec4d76bbb4e4d962e6b2f900be24a99ae5a`**
- Release workflow run: [51930800829 — success](https://github.com/gytech2026/GYResus/actions/runs/51930800829)
- Android CI run: [51930786048 — success](https://github.com/gytech2026/GYResus/actions/runs/51930786048)
- Downloaded APK verifies with `apksigner` (v2, one signer, same certificate SHA-256 above), and its
  About URLs contain the live repository and this release tag.
- Development-only debug APK SHA-256: `651cc2bb2072c6e655ad395b9e6381a8b53038fbc83fc75f1681ae60c46b5877`.

1. Transfer the APK to an Android 8.0+ device (minSdk 26, target/compile SDK 36).
2. Verify the SHA-256 against the release notes/checksum before installing.
3. Allow installation from the file manager/browser used to open the APK, then install it.
4. On first Start/Resume, Android 13+ asks for notification permission. The foreground service can
   still start if denied, but the lock-screen notification is hidden and the app warns you. Allow
   notifications to return to a session from the lock screen.
5. The first time the immersive prompter opens, Android 12+ may show its one-time “Viewing full
   screen” hint. This is platform UI, not a GYResus splash or onboarding step.

For a connected device:

```bash
adb install GYResus-0.1.0-preview.1-universal-release.apk
adb shell am start -n com.gytech.gyresus/.MainActivity
```

The **development-only debug APK** is `GYResus-0.1.0-preview.1-development-debug.apk` (application
ID `com.gytech.gyresus.debug`). It is larger, debuggable and signed with the Android debug key. It
must not be distributed as a production release.

### Links

- Repository: https://github.com/gytech2026/GYResus
- Release: https://github.com/gytech2026/GYResus/releases/tag/v0.1.0-preview.1
- All releases: https://github.com/gytech2026/GYResus/releases
- Security reports: see [SECURITY.md](SECURITY.md) (use GitHub private vulnerability reporting).

## Clinical governance

- All shipped protocol definitions are `TRAINING_ONLY` and `UNREVIEWED_DRAFT`. They are based on the
  AHA 2025 CPR & ECC Guidelines (published 21 October 2025), with accessible primary metadata
  checked on 26 December 2026. Full-text AHA web pages returned HTTP 403 to automated fetches;
  independent clinical review against the complete guideline text has **not** occurred.
- No reviewer sign-off exists. `ProtocolRegistry.Production` ships an empty approval list.
  Real-world guidance requires both an `APPROVED` content review and a digest-bound
  `ClinicalApproval` record; tests use a clearly labelled synthetic fixture to verify this gate.
- The "AHA 2025" training prompts are original, short abstractions, not copied algorithms,
  diagrams or substantial guideline text. They are disabled for real use.
- No AHA logo or endorsement is used. Regulatory classification with the Medical Device Authority
  Malaysia and applicable distribution policies must be assessed by qualified clinical and
  regulatory professionals before any real emergency use.

Read [clinical references](docs/CLINICAL_REFERENCES.md), the
[traceability matrix](docs/TRACEABILITY_MATRIX.md), the
[clinical review checklist](docs/CLINICAL_REVIEW_CHECKLIST.md), the
[hazard log](docs/HAZARD_LOG.md) and the [release gate](docs/RELEASE_GATE.md).

## Privacy and security summary

- No account, analytics, advertising, telemetry, internet permission or location permission.
  Core features work offline. Emergency call is a dialer shortcut only.
- No patient name or identity number is required. Notes and structured details are encrypted at
  rest with an Android Keystore AES-256-GCM key (`gyresus.record.v1`, non-exportable, no user
  authentication so emergency documentation remains possible). Hardware-backed status is shown
  only if Android reports it.
- Android cloud backup and device transfer are disabled. The key is device-bound and is not
  exported. Uninstalling, clearing app data or losing the device removes or can make records
  unrecoverable. There is no server copy and no account recovery.
- PDF/CSV exports are deliberately plaintext and leave the app through Android's document picker.
  GYResus cannot delete or control copies made afterwards.
- The hash chain and GCM authentication detect casual tampering/corruption, but this is not a
  hardware-attested, tamper-proof audit system. A user with app data access, root, or a modified
  build can remove records. Original events have no in-app delete or overwrite action.
- Retention is manual in this preview. Institution-controlled policy, role management and audited
  disposal are future deployment requirements.

Read [docs/PRIVACY.md](docs/PRIVACY.md) for the data map, key/backup strategy and limitations.

## Architecture at a glance

```text
app (Compose UI, navigation, AppViewModel, localizations)
  ├─ core:audio   (foreground mediaPlayback service, MediaSession, AudioEngine,
  │                SessionCoordinator, wake lock, metronome scheduler)
  ├─ core:data    (Room, DataStore, Keystore cipher, append-only repository,
  │                integrity checks, CSV/PDF exporters)
  └─ core:protocol (pure Kotlin models, versioned training definitions, validator,
                    deterministic ProtocolSessionEngine, audit hashing/event validation)
```

The application-scoped `ResusRuntime` owns the same engine/coordinator/audio graph used by the
Activity and foreground service. Audio/timing therefore do not depend on an Activity lifecycle.
See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for state transitions, recovery and durability.

## Build and test

Prerequisites: JDK 17, Android SDK Platform 36, Build-Tools 36.0.0, a connected device/emulator for
instrumented tests, and the repository's Gradle wrapper (Gradle 8.14.3). The toolchain versions are
in [gradle/libs.versions.toml](gradle/libs.versions.toml).

```bash
./gradlew :core:protocol:test :core:audio:testDebugUnitTest :core:data:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest   # emulator/device required
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease             # needs release-keystore/signing.properties, gitignored
```

Release signing material is expected at `release-keystore/signing.properties` and is never
committed. CI uses repository secrets instead. See [docs/BUILD.md](docs/BUILD.md) and
[docs/TESTING.md](docs/TESTING.md).

## Publication status

**Published by the authorised account `@gytech2026` on 2026-12-26:**

- Public repository: https://github.com/gytech2026/GYResus
- Preview release: https://github.com/gytech2026/GYResus/releases/tag/v0.1.0-preview.1
- Release tag: `v0.1.0-preview.1` · default branch `main`
- Tagged/build commit: `56853f387fd27e32fad9e331ad320cee1439fa8d` (subsequent docs-only commits may
  advance `main`; the Release workflow built and verified this tagged commit)
- Release signing material is stored outside git and configured only as encrypted GitHub Actions
  secrets. No signing password, private key or patient data is in source, docs or git history.
- The release workflow refuses to overwrite an existing release/tag asset; future versions must
  use new tags/assets. CI builds the APK with live repository/release links in About.
- The release is marked **pre-release** and remains a **training/documentation preview**.

Before any real emergency distribution, complete the clinical review and Malaysian regulatory
assessment in [docs/RELEASE_GATE.md](docs/RELEASE_GATE.md). Publication to GitHub does not change
the `UNREVIEWED_DRAFT` clinical status or unlock real-time guidance.

Detailed handoff: [docs/RELEASE_HANDOFF.md](docs/RELEASE_HANDOFF.md).

## Limitations

- No protocol is clinically approved; real-time guidance is disabled in every category.
- The training engine models only a narrow single-rescuer 30:2 abstraction for adult/child/infant
  and initial steps for newborn-at-delivery. It does not model compression-only CPR, two-rescuer
  pediatric ratios, medications, defibrillation energy recommendations, advanced airways or full
  neonatal resuscitation. Those are deliberate scope limits pending review.
- The metronome/timers are pacing cues and elapsed-time displays; they do not measure CPR quality.
- Tests ran on a headless Android 17 emulator, not physical devices. Actual incoming-call/GSM
  interruption, Bluetooth hardware disconnects, battery saver, low storage, reboot-during-session,
  full TalkBack walkthrough and every large-font combination were not manually validated.
- The draft Malay/Chinese UI translations and synthetic eSpeak NG voice prompts have not been
  independently linguistically or clinically reviewed.
- Publisher/CI builds pass the live repository/release URLs as Gradle properties. A local
  rehearsal build made without those properties intentionally shows “not configured” in About.

## License

Original code and documentation: Apache License 2.0 — see [LICENSE](LICENSE).
Third-party notices: [NOTICE](NOTICE) and [docs/AUDIO_ASSETS.md](docs/AUDIO_ASSETS.md).
Clinical references are citations, not endorsements or copied algorithms.
