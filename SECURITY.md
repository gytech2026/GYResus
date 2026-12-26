# Security policy

## Reporting

Do not open a public issue for a vulnerability, leaked key/password, real patient data exposure
or a safety-critical integrity bypass. Use GitHub's private vulnerability reporting on the
published repository, or contact the GYTech maintainer through the authorized organization
profile. Include affected version/commit, impact, reproduction with **synthetic** data only, and
your contact. Do not attach real clinical records, keystores, passwords or personal data.

No public repository is published yet; until then keep reports with the project owner out of band.
There is no bug bounty or guaranteed response time.

## Supported version

Only the latest `0.1.x-preview` release is in scope; all are training/documentation previews and
must not be used for real guidance. No debug APK is a production release.

## Security model and known limitations

- AES-256-GCM keys are held in Android Keystore (`gyresus.record.v1`), non-exportable, no user
  authentication; AAD binds field purpose. Keystore does not protect data while the device/app is
  unlocked and accessible to an attacker controlling the app process or device.
- Cloud/device backup is disabled; the key is device-bound. Losing/uninstalling/clearing app data
  destroys access to records. This is documented, not a recoverable-backup bug.
- SHA-256 event chain/head and verification detect casual corruption/tampering. They are unkeyed
  and not remote attestation; a root/modified-build/DB-write attacker can rewrite or delete data.
- PDF/CSV export is plaintext by design via Android's document picker. Users control copies.
- No network permission/telemetry/accounts. Third-party dependencies are pinned; review new
  versions via Dependabot/CI before adoption.
- FGS/audio behaviour under OEM battery restrictions is not a security boundary. No promise of
  playback after force-stop/shutdown/system restriction.

Read [docs/PRIVACY.md](docs/PRIVACY.md) and [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for details.

