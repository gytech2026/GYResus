# Release handoff and publication record

## Published repository

- **Public repository:** https://github.com/gytech2026/GYResus
- **Authorised account:** `@gytech2026` (GYTech)
- **Created:** 2026-12-26, public, default branch `main`
- **Preview tag:** `v0.1.0-preview.1`
- **Preview release:** https://github.com/gytech2026/GYResus/releases/tag/v0.1.0-preview.1
- The release is marked **pre-release** and is a training/documentation preview only. Clinical
  status remains `UNREVIEWED_DRAFT`; real guidance remains locked.
- **Published tag/build commit:** `56853f387fd27e32fad9e331ad320cee1439fa8d`.
- **Successful GitHub Actions runs:** Android CI `51930786048`; Release preview APK `51930800829`.

## Published artifact verification

- Anonymous download of `GYResus-0.1.0-preview.1-universal-release.apk`: 6,310,693 bytes;
  computed SHA-256 `1a54ec238489925ce3ac3827f9491ec4d76bbb4e4d962e6b2f900be24a99ae5a` exactly
  matched the attached `SHA256SUMS.txt` and `.apk.sha256`.
- Downloaded APK verified independently with `apksigner`: v2 true, one RSA-4096 signer, certificate
  SHA-256 `3868fc2df82d41d92a93c1e901289a15b1bb3489a21d82fc8010716b8d667b11`.
- Published APK DEX contains the live repository and tag release URLs used by the About screen.
- Development-only debug APK SHA-256:
  `651cc2bb2072c6e655ad395b9e6381a8b53038fbc83fc75f1681ae60c46b5877`.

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

## Local `dist/` handoff artifacts (mirror the published CI asset)

`dist/` is gitignored. It now contains the **verified assets downloaded anonymously from the
published GitHub Release** (not the earlier local rehearsal builds):

- `GYResus-0.1.0-preview.1-universal-release.apk` — 6,310,693 bytes; SHA-256
  `1a54ec238489925ce3ac3827f9491ec4d76bbb4e4d962e6b2f900be24a99ae5a`.
- `GYResus-0.1.0-preview.1-development-debug.apk` — SHA-256
  `651cc2bb2072c6e655ad395b9e6381a8b53038fbc83fc75f1681ae60c46b5877`.
- `dist/SHA256SUMS.txt` and per-asset `.sha256` files match the Release attachments.
- `GYResus-0.1.0-preview.1-source.zip`, `GYResus-0.1.0-preview.1.bundle` and source checksums in
  `dist/SOURCE_SHA256SUMS.txt` are local handoff snapshots of `main` and the tag.

Earlier local rehearsal builds were also signed with the same external release key but are not the
published asset. **The authoritative checksum is the `SHA256SUMS.txt` / `*.apk.sha256` attached to
the GitHub Release; the copies in `dist/` were checked against those values.**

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
- Note: the first tagged run (`51930673805`) failed before building because the old
  `android-actions/setup-android@v3` action called a removed `sdkmanager tools` package. No release
  or asset had been created. Both workflows were fixed to locate the runner's `sdkmanager` and
  install Platform 36/Build-Tools 36.0.0 directly; the tag was moved from the failed commit to
  `56853f387fd27e32fad9e331ad320cee1439fa8d`, and the successful runs above followed. No existing
  release asset was overwritten.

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
