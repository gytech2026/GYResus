# Changelog

All notable changes to GYResus are documented here. Versioning follows `MAJOR.MINOR.PATCH-preview.N`
until real-use clinical/regulatory gates are satisfied.

## [0.1.0-preview.1] — 2026-12-26

Initial training and documentation preview.

### Added

- Emergency-first Compose Material 3 UI with offline region-specific dialer shortcut (Malaysia 999
  default), no login/splash delay/network/location permission.
- Bystander, Professional and confirmed Training preferences; real-time guidance locked for all
  categories; Professional documentation-only recorder.
- Versioned deterministic training protocol definitions for Adult, Child, Infant and separate
  Newborn-at-delivery initial steps; protocol validator, review-status/digest approval gate and
  unit tests.
- Foreground `mediaPlayback` service, private notification, platform MediaSession, local voice
  assets in English/Malay/Simplified Chinese, 110/min anchored metronome, optional haptics,
  bounded wake lock, audio focus/route/noisy interruption handling, lock-screen playback test,
  volume-mute warning and recovery announcements.
- Append-only Room event recorder with all required event types, structured shock/medication/
  airway/rhythm fields, actual-or-unknown energy, late entry, one-tap shortcuts anchored in a
  fixed quick-record bar, corrections with required reason and preserved originals.
- Android Keystore AES-256-GCM payload encryption, AES-GCM AAD binding, SHA-256 hash chain/head,
  integrity verification, backup/data-transfer exclusion and transparent limitations.
- Real/training separated History with search/filters, effective timeline + audit trail, PDF/CSV
  export via document picker, integrity status.
- Grouped collapsible Settings with appearance/accessibility, independent UI/voice languages,
  draft translation/voice availability status, audio controls/status, clinical governance,
  event/timeline/privacy settings, Keystore/SQLite checks and About.
- Original launcher/status artwork, generated tones, eSpeak NG-generated voice assets and scripts.
- JVM unit tests (38), instrumentation tests (3), lint fixes, signed release configuration, CI and
  release workflows, privacy/architecture/clinical/traceability/hazard/testing/release docs,
  screenshots, LICENSE/NOTICE/CONTRIBUTING/CODE_OF_CONDUCT/SECURITY.

### Known limitations

- All clinical content unreviewed/unapproved; not for real guidance. Training single-rescuer 30:2
  abstraction and newborn initial-steps-only; no meds/energy recommendations/reminders.
- Only API 37 emulator tested; no physical device/Bluetooth/GSM/battery-saver/TalkBack full matrix.
- Draft UI translations/voices unreviewed; synthetic voice.
- GitHub repo/release publication blocked by missing credentials in the build environment.

