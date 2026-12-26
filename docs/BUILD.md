# Build, signing and versioning

## Toolchain

- JDK **17** (Temurin 17.0.21.1 used locally).
- Gradle wrapper **8.14.3** (`distributionUrl` in `gradle/wrapper/gradle-wrapper.properties`).
- Android SDK Platform **36**, Build-Tools **36.0.0**; compileSdk/targetSdk 36; minSdk 26.
- Android Gradle Plugin **8.13.0**, Kotlin **2.2.20**, KSP **2.2.20-2.0.4**; Compose BOM
  **2025.10.01**. Newer dependencies exist but were not adopted without a migration pass.

Set `ANDROID_HOME`/`ANDROID_SDK_ROOT` or create a gitignored `local.properties` containing
`sdk.dir=...`. JDK 17 must be discoverable via `JAVA_HOME`.

## Common commands

```bash
./gradlew :core:protocol:test :core:audio:testDebugUnitTest :core:data:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest
./gradlew :app:lintDebug
./gradlew :app:assembleRelease
```

On Windows use `gradlew.bat`. The first build downloads dependencies from Google Maven/Maven Central;
the installed app itself has no network requirement.

### Robolectric on Windows with a space in the user profile

This environment's username contains a space. Robolectric 4.16 native-library loading looked up its
downloaded Android jar at a percent-encoded `C:\Users\LIM%20GUAN%20YOU\.m2\...` path. The repository
does not hardcode a machine path. For local runs only, a space-free junction to `.m2` was used:

```powershell
New-Item -ItemType Directory D:\gyhome -Force
New-Item -ItemType Junction D:\gyhome\.m2 C:\Users\<name with space>\.m2
$env:GRADLE_USER_HOME='C:\Users\<name with space>\.gradle'
$env:JAVA_TOOL_OPTIONS='-Duser.home=D:\gyhome'
.\gradlew.bat :core:data:testDebugUnitTest --no-daemon
```

CI Linux runners do not need this. `SettingsRepositoryTest` passed without it; the eight Room tests
need the native Robolectric runtime.

## Release signing configuration (never commit secrets)

Expected local gitignored files:

```text
release-keystore/
  gyresus-release.jks
  signing.properties
```

`signing.properties` keys:

```properties
storeFile=release-keystore/gyresus-release.jks
storePassword=<strong random password>
keyAlias=gyresus-release
keyPassword=<same strong random password for PKCS12>
```

`app/build.gradle.kts` reads these only if the file exists. If missing, `assembleRelease` produces
an **unsigned** release artifact and must not be published. The signing key must stay outside git,
ideally backed up in an offline institutional vault with documented custodians and rotation plan.
The generated preview key has:

- RSA 4096-bit, PKCS12, alias `gyresus-release`, validity to 2054-05-13;
- certificate SHA-256 `38:68:FC:2D:F8:2D:41:D9:2A:93:C1:E9:01:28:9A:15:B1:BB:34:89:A2:1D:82:FC:80:10:71:6B:8D:66:7B:11`.

Do not lose this key: Android app updates must be signed with the same key. Do not paste its
password into issues, docs, logs or commits.

## CI secrets for `.github/workflows/release.yml`

| Secret | Meaning |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Base64 of the `.jks` file, no passphrase in repo |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore/store password |
| `ANDROID_KEY_ALIAS` | e.g. `gyresus-release` |
| `ANDROID_KEY_PASSWORD` | Key password (same as store password for PKCS12 in this project) |

The workflow writes the decoded keystore and a `signing.properties` only inside the ephemeral
GitHub runner, verifies with `apksigner`, creates SHA-256 checksums and refuses to overwrite an
existing release/tag. It passes the repository/release URLs as Gradle properties to populate
About links:

```bash
-Pgyresus.repositoryUrl=https://github.com/<owner>/GYResus
-Pgyresus.releaseUrl=https://github.com/<owner>/GYResus/releases/latest
```

For a local build, omit these properties (blank = “Not configured” disclosed in About). A local
release built without those properties is byte-for-byte different from a CI build; checksums are
recorded per artifact.

## Versioning

- `versionName`: `MAJOR.MINOR.PATCH-preview.N` while all real guidance is disabled; first preview
  is `0.1.0-preview.1`.
- `versionCode`: positive integer incremented for every distributed APK; first is `1`.
- Protocol content is separately versioned (`0.1.0-training-draft.1`), frozen with each session.
  Changing protocol content requires a new protocol version, updated traceability/review and
  digest-bound approval if real-use. Do not reuse a tag/asset name; never overwrite an existing
  release asset.

## Output and verification

- Debug: `app/build/outputs/apk/debug/app-debug.apk` (applicationId suffix `.debug`; debug-signed;
  development only).
- Release: `app/build/outputs/apk/release/app-release.apk`; copy to
  `dist/GYResus-<version>-universal-release.apk` with `.sha256` and `SHA256SUMS.txt`.
- Verify with:

```bash
apksigner verify --verbose --print-certs app-release.apk
sha256sum GYResus-0.1.0-preview.1-universal-release.apk
aapt2 dump badging app-release.apk | head
```

`dist/` is gitignored; artifacts belong in GitHub Releases or an institutional artifact store.

## Reproducibility notes

- Gradle wrapper jar/properties are committed; dependency versions are pinned in the version
  catalog. Wrapper distribution SHA-256 should be checked in CI (`gradle-wrapper-validation`).
- Builds use JDK 17, UTF-8, and current timestamp in APK metadata, so APK hashes can differ by build
  timestamp even with identical source. Publish the checksum of the actual uploaded asset.
- Generated voice/catalog scripts are committed for reproducibility. Asset generation tools
  (`espeakng-loader`, FFmpeg) are development-time only and not bundled.
- Room schema JSON is exported under `core/data/schemas` by KSP; do not enable destructive
  migration. A schema change requires a real Room migration and backup/export compatibility tests.

