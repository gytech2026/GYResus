# Android platform references

Accessed 2026-12-26. These are engineering references for the API level 26–36 implementation; they
are not clinical sources. Always re-check current Android documentation before raising targetSdk.

| Topic | Official reference | How GYResus applies it |
|---|---|---|
| Foreground service types | https://developer.android.com/develop/background-work/services/fgs/service-types | `mediaPlayback` type; `FOREGROUND_SERVICE_MEDIA_PLAYBACK`; start from user action |
| Declare/start foreground service | https://developer.android.com/develop/background-work/services/fgs/declare | Immediate `startForeground`; `START_NOT_STICKY`; no boot restart |
| Foreground service launch restrictions | https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start | Start/resume and lock-screen test only from foreground UI; no background auto-start |
| Notification runtime permission | https://developer.android.com/develop/ui/views/notifications/notification-permission | Request POST_NOTIFICATIONS on Start; handle denial with warning, never crash |
| Notification channels / ongoing notification | https://developer.android.com/develop/ui/views/notifications/channels | LOW silent private ongoing channel, generic text/no patient details, Pause/Resume actions |
| MediaSession / media controls | https://developer.android.com/media/platform/media-sessions | Platform MediaSession callback controls, PlaybackState timing update |
| Audio focus | https://developer.android.com/media/optimize/audio-focus | AudioFocusRequest GAIN; focus loss pauses; resume requires user; duck handling |
| AudioDeviceCallback | https://developer.android.com/reference/android/media/AudioDeviceCallback | Route monitoring; pause and warn on unexpected output change while guidance active |
| ACTION_AUDIO_BECOMING_NOISY | https://developer.android.com/reference/android/media/AudioManager#ACTION_AUDIO_BECOMING_NOISY | Receiver pauses guidance on headphone/Bluetooth disconnect |
| SoundPool | https://developer.android.com/reference/android/media/SoundPool | Low-latency metronome tick and alert/confirm tones |
| MediaPlayer playback rate | https://developer.android.com/reference/android/media/MediaPlayer#setPlaybackParams(android.media.PlaybackParams) | Bounded speech speed 0.8–1.2 applied to bundled voice |
| Wake locks | https://developer.android.com/develop/background-work/background-tasks/awake/wakelock | Bounded partial wake lock only while guidance plays; released on pause/end |
| Vibration / VibratorManager | https://developer.android.com/reference/android/os/VibratorManager | Optional short pulse per beat; no permission beyond VIBRATE |
| Android Keystore / AES-GCM | https://developer.android.com/privacy-and-security/keystore · https://developer.android.com/privacy-and-security/cryptography | AES-256-GCM non-exportable key, randomized IV, AAD; status reports hardware backing if available |
| Auto Backup / data extraction rules | https://developer.android.com/guide/topics/data/autobackup · https://developer.android.com/about/versions/12/backup-restore | `allowBackup=false` plus exclude-all backup/data-extraction rules |
| Room | https://developer.android.com/training/data-storage/room | Room 2.8.3, exported schema, transactions, Flow DAOs, no destructive migration |
| DataStore | https://developer.android.com/topic/libraries/architecture/datastore | Preferences DataStore for non-clinical settings, IO error catch/defaults |
| Storage Access Framework / document picker | https://developer.android.com/training/data-storage/shared/documents-files | CreateDocument CSV/PDF export; no broad storage permission |
| PDF rendering | https://developer.android.com/reference/android/graphics/pdf/PdfDocument · https://developer.android.com/reference/android/graphics/pdf/PdfRenderer | Platform PdfDocument generation; PdfRenderer verification in instrumentation |
| Per-app language preferences | https://developer.android.com/guide/topics/resources/app-languages | AppCompatDelegate locales driven by DataStore setting; AppCompatActivity host |
| Compose Material 3 | https://developer.android.com/develop/ui/compose/designsystems/material3 | Material 3 color schemes, typography, components; custom high-contrast variants |
| Compose accessibility | https://developer.android.com/develop/ui/compose/accessibility | Large targets, semantic headings/live regions/descriptions, 48dp minimum |
| App startup / splash | https://developer.android.com/develop/ui/views/launch/splash-screen | No custom splash/onboarding; platform starting window only with zero animation duration |
| BOOT_COUNT | https://developer.android.com/reference/android/provider/Settings.Global#BOOT_COUNT | Reboot detection for wall-estimate recovery confidence |
| SystemClock.elapsedRealtime | https://developer.android.com/reference/android/os/SystemClock#elapsedRealtime() | Monotonic elapsed time incl. deep sleep, reset on boot |

## Notes/locations

- Service manifest: `core/audio/src/main/AndroidManifest.xml` and app manifest permissions.
- Backup rules: `app/src/main/res/xml/backup_rules.xml`, `data_extraction_rules.xml`.
- Locale config: `app/src/main/res/xml/locales_config.xml`.
- Foreground implementation: `core/audio/.../ResusForegroundService.kt`.
- Focus/route/engine: `core/audio/.../ResusAudioEngine.kt`.
- Coordinator/ticker/wakelock: `core/audio/.../SessionCoordinator.kt`, `SessionWakeLock.kt`.
- Keystore: `core/data/.../PayloadCipher.kt`; persistence: `Database.kt`, `SessionRepository.kt`.

