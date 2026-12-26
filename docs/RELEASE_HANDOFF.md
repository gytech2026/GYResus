# Release handoff and exact publication steps

## What exists locally

- Git repository prepared with source, tests, docs, workflows and tag `v0.1.0-preview.1`.
- Signed preview APK in `dist/`:
  - `GYResus-0.1.0-preview.1-universal-release.apk` — 6,310,693 bytes; SHA-256
    `ae88fc8a9d5cedcf15042f623c30bf384a28bb74c77cacc291344e6575b51da0`.
  - development-only debug APK + SHA-256 file, `SHA256SUMS.txt`.
- Release signing keystore **outside git** at `release-keystore/gyresus-release.jks` with
  `release-keystore/signing.properties` (ACL restricted to current Windows user, directory
  gitignored). Certificate SHA-256:
  `38:68:FC:2D:F8:2D:41:D9:2A:93:C1:E9:01:28:9A:15:B1:BB:34:89:A2:1D:82:FC:80:10:71:6B:8D:66:7B:11`.
- **No GitHub repository or release was created/pushed** because the environment had no
  authenticated GitHub credentials (`GET /user` = 401, no `gh` login, no credential helper/token,
  no existing GYResus repository found via public search). This is a hard external blocker; do not
  treat the repository URL as live until the steps below succeed.
- About links (`BuildConfig.REPOSITORY_URL`, `RELEASE_URL`) are blank in the local preview build.

## Authorised maintainer steps

1. **Back up the release key securely** (offline encrypted vault/HSM or password manager with
   institutional custody). Keep both `.jks` and passwords out of git, issues, CI logs and chat.
   Losing it prevents update-signing the installed app with the same identity.
2. **Create the public repo** in the authorised GYTech GitHub account:
   ```bash
   gh auth login
   gh repo create <owner>/GYResus --public --description "GYResus — offline-first resuscitation training and documentation preview (unreviewed, not for real guidance)"
   git remote add origin https://github.com/<owner>/GYResus.git
   git push -u origin main
   git push origin v0.1.0-preview.1
   ```
   If the repo name is unavailable, stop and choose a name with the owner; do not overwrite an
   unrelated repo/release. Enable branch protection, secret scanning, Dependabot alerts, private
   vulnerability reporting and required CI checks.
3. **GitHub environment/secrets** (repository Settings → Environments → `release` or Actions
   secrets):
   - `ANDROID_KEYSTORE_BASE64`: `[Convert]::ToBase64String([IO.File]::ReadAllBytes('release-keystore\gyresus-release.jks'))` stored as a secret;
   - `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS=gyresus-release`, `ANDROID_KEY_PASSWORD` from
     `signing.properties`. Restrict the `release` environment to authorized maintainers/tags.
4. **Run the Release workflow** (`release.yml`) via GitHub Actions on tag `v0.1.0-preview.1` (or
   manual dispatch). It builds with repository/release URL Gradle properties, verifies signature,
   writes checksum and creates the release only if tag/release does not exist. It will refuse to
   overwrite existing assets. If the tag was already pushed before secrets were configured, delete
   only the remote tag with owner authorization and re-tag the same commit, or use a new version;
   never overwrite an asset.
5. **Verify public artifacts**: download the asset anonymously, compare SHA-256, run
   `apksigner verify --print-certs`, install on a clean device, read release notes warnings. The
   CI build includes About URLs and may have a different hash than the local standalone artifact;
   publish the checksum of the actual uploaded asset. Replace local-artifact hash in README/release
   notes only after verifying the CI asset.
6. **Update README** `<authorized-account>` placeholders and About settings URL values only after
   live verification. Mark “Publication status” as published with real URL/tag.
7. **Do not promote to real use.** Keep “training/documentation preview” labelling and the
   `UNREVIEWED_DRAFT`/real-guidance-locked state until [RELEASE_GATE.md](RELEASE_GATE.md) real-use
   clinical/regulatory/engineering gates are genuinely satisfied.

## GitHub Actions overview

- `.github/workflows/ci.yml` (push main/PR/manual): JDK 17, Android SDK 36/Build-Tools 36, wrapper
  validation, unit tests for protocol/audio/data, `lintDebug`, `assembleDebug`; uploads debug +
  reports as development-only artifacts.
- `.github/workflows/release.yml` (tag `v*` or manual dispatch): decodes the four signing secrets;
  refuses if keystore/signing file missing; runs unit tests/lint/`assembleRelease`; verifies
  `apksigner` and checksum; creates a GitHub Release with signed universal APK, debug APK marked
  development-only and release notes; never overwrites an existing release/tag/asset.

## Local git / tag (final values are also in the final report)

Run `git status`, `git log -1 --format=%H` and `git tag --list` in the workspace for the exact
delivered commit. The handoff report quotes the commit SHA and tag. `.gitignore` excludes
`.tooling/`, `release-keystore/`, `dist/`, `local.properties`, `*.jks`, `*.keystore`,
`keystore.properties`, `signing.properties`.

