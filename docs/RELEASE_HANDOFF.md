# Release handoff and publication record

## Published repository

- **Public repository:** https://github.com/gytech2026/GYResus
- **Authorised account:** `@gytech2026` (GYTech)
- **Created:** 2026-12-26, public, default branch `main`
- **Preview tag:** `v0.1.0-preview.1`
- **Preview release:** https://github.com/gytech2026/GYResus/releases/tag/v0.1.0-preview.1
- The release is marked **pre-release** and is a training/documentation preview only. Clinical
  status remains `UNREVIEWED_DRAFT`; real guidance remains locked.

## Signing and secret custody

- Release signing keystore is **outside git** at `release-keystore/gyresus-release.jks`; local
  `release-keystore/signing.properties` is ACL-restricted to the current Windows user and excluded
  from git. No password/private key appears in source, docs, git history, CI logs or public assets.
- RSA 4096-bit, PKCS12, alias `gyresus-release`, valid to 2054-05-13. Certificate SHA-256:
  `38:68:FC:2D:F8:2D:41:D9:2A:93:C1:E9:01:28:9A:15:B1:BB:34:89:A2:1D:82:FC:80:10:71:6B:8D:66:7B:11`.
- GitHub **environment `release` secrets** were configured through GitHub's API using the
  environment public key and libsodium sealed-box encryption:
  `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`,
  `ANDROID_KEY_PASSWORD`. Repository-level secrets remain empty. Secret values were never printed.
- Back up the keystore/passwords offline with documented institutional custodians. Losing the key
  prevents update-signing an installed app with the same identity.
- The local ephemeral OAuth token from device authorization is stored under `.tooling/`
  (gitignored, ACL-restricted) only to operate on this repository. Revoke the GitHub CLI app
  authorization once release operations are finished if it is no longer needed:
  https://github.com/settings/connections/applications/178c6fc778ccc68e1d6a

## Local rehearsal artifacts (not the published CI asset)

`dist/` is gitignored. After rebuilding with live About links:

- `GYResus-0.1.0-preview.1-universal-release.apk` — 6,310,693 bytes; rehearsal SHA-256
  `667a980036872f5e324fe8d2435df1e4564b0f5cba1af81fdf2a7b1711e82542`.
- `GYResus-0.1.0-preview.1-development-debug.apk` — rehearsal SHA-256
  `5d59c77fbc3a3eceac6d0b0471eae4ec8eb5148c9444b958eb155b3bd75d0eb9`.
- `GYResus-0.1.0-preview.1-source.zip`, `GYResus-0.1.0-preview.1.bundle` and source checksums in
  `dist/SOURCE_SHA256SUMS.txt`.

CI builds the actual published APK on the GitHub runner; timestamps/environment can make its
checksum differ from the local rehearsal. **The authoritative checksum is the `SHA256SUMS.txt` /
`*.apk.sha256` attached to the GitHub Release.** Both local and CI builds were signed with the
same external release key.

## Workflows

- `.github/workflows/ci.yml` — push to `main`, pull requests and manual dispatch: JDK 17, Android
  SDK 36/Build-Tools 36.0.0, wrapper validation, JVM unit tests for protocol/audio/data,
  `lintDebug`, `assembleDebug`; uploads reports and development debug APK (not production).
- `.github/workflows/release.yml` — tag `v*` or manual dispatch of an existing tag: validates
  tag/commit, refuses to overwrite existing release/tag asset, decodes encrypted release
  environment secrets, runs tests/lint, builds signed release + debug with live repository/release
  links in About, verifies APK Signature Scheme v2, stages checksummed assets, uploads artifact,
  and creates a GitHub prerelease from `docs/release-notes/<tag>.md`.
- If a release already exists, the workflow exits with an error rather than overwrite it. Future
  releases must use a new tag/version and increment `versionCode`.

## After-publication verification

1. Check the `Android CI` run on `main` and `Release preview APK` run for
   `v0.1.0-preview.1` in GitHub Actions; inspect `signing-verification.txt` and `SHA256SUMS.txt`
   attached to the release.
2. Download the release APK anonymously, compute `sha256sum`, and run
   `apksigner verify --verbose --print-certs`; confirm the certificate digest equals the value
   above and compare the hash to the attached checksum.
3. Install on a clean Android device/emulator and verify About shows the live repository and
   release links; keep the training/documentation preview warnings.
4. Do not promote to real use. Keep real guidance locked until [RELEASE_GATE.md](RELEASE_GATE.md)
   real-use clinical/regulatory/engineering gates are genuinely satisfied.

## Future release checklist

- Update protocol content review/digest if clinical content changed; never fabricate approval.
- Increment `versionName`/`versionCode`, update `CHANGELOG.md`, add
  `docs/release-notes/<new-tag>.md`, run all tests/lint and rebuild; commit and create a new tag.
- Push tag only with release secrets available; let workflow verify and create prerelease; never
  overwrite a prior tag/asset. Review key custody and OAuth authorization periodically.

