# Release hardening report

> **Historical snapshot — not the current release state.** This report describes an earlier repository snapshot (head `629691f`) and includes the former package ID `com.aistudio.sentinelshield.prosec` plus a temporary test-keystore fingerprint. The current canonical application ID is `com.uzylabs.sentinelshield.prosec`. Do not use any temporary test certificate or fingerprint in this report as the production signing identity. Current release status and approved certificate must be verified from the current workflow, repository settings, and signed release artifacts.

Head verified at `629691f` (`feat: implement RfBandScanner and update telemetry`). The reference repository `MarkoUzelac/privacy-hardening-apk` was read only (`.github/workflows/android.yml`, `app/build.gradle.kts`, `AndroidManifest.xml`, `app/proguard-rules.pro`, `VERIFICATION.md`, `RELEASE_NOTES.md`) and was not modified.

## (a) Findings and what changed

### 1. Duplicate Room layer — confirmed

`data/local` and `persistence` both defined `CellDao` and `CellEntity`. `SentinelDatabase` registered both entity classes, which is a Room/KSP name clash, and several call sites imported `com.example.persistence`.

Before: two databases (`sentinel_telemetry.db` and `sentinel_persistence.db`) and two cell tables.

After: `app/src/main/java/.../persistence/` is deleted. `CellRepository`, the anomaly detector, the telemetry screen, and the ViewModels use `data.local.CellDao` / `CellEntity` only. `CellEntity.observation(...)` plus `signalStrength` / `timestamp` accessors cover the old persistence fields. Live captures are written once, through `CellHistoryRepository.recordSnapshot`. Database version is 6 with the existing destructive migration. ProGuard no longer keeps a `persistence` package.

### 2. Package name — confirmed

Before: `namespace = "com.example"` while `applicationId` was already `com.aistudio.sentinelshield.prosec`, and sources lived under `com/example/` for `main`, `test`, and `androidTest`.

After: the three source trees are under `com/aistudio/sentinelshield/prosec`. `namespace` matches that package. `applicationId` is unchanged. The release APK badging is `package: name='com.aistudio.sentinelshield.prosec'`.

### 3. Release CI did not sign — confirmed

Before: `.github/workflows/release.yml` ran `assembleDebug`, hashed that APK, and published it as a prerelease titled "CI Debug Build".

After: one verify job builds, tests, lints, and uploads the debug APK plus `SHA256SUMS.txt`. `assembleRelease` and `bundleRelease` run in that same job only when `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, and `KEY_ALIAS` are all set. The keystore is decoded into the runner temp directory (not the repo). Signed artifacts get `SHA256SUMS.txt` and `SIGNING-CERTS.txt` (`apksigner verify --print-certs` for the APK, `jarsigner -verify` for the AAB). If any secret is missing, signing is skipped with a notice and the workflow stays green. The debug APK remains the fallback artifact and is not published as the production release.

This is stricter than the reference workflow, which signs with the runner debug key when `RELEASE_KEYSTORE_B64` is absent. A debug signature must not be published as this app's public release.

### 4. Backup — flag confirmed; rule files already existed but were incomplete

Before: `android:allowBackup="true"`. `backup_rules.xml` and `data_extraction_rules.xml` already existed and were referenced, and they excluded the WireGuard prefs and the two Room database names. They did not exclude `.env`, WAL/SHM sidecars on the extraction rules, exports, or VPN config directories.

After: `android:allowBackup="false"` (confirmed in the release APK as `0x0`). Both XML files exclude Room DBs and WAL/SHM files, the WireGuard vault and fallback, App Check debug prefs, DataStore, exports, VPN/WireGuard directories, and `.env`. The manifest still points at `@xml/data_extraction_rules` and `@xml/backup_rules`.

### 5. Google services — confirmed

Before: `missingGoogleServicesStrategy = WARN` and `googleServices.missing.passthrough=true`, with no `google-services.json`. The debug build logs `File google-services.json is missing` and continues.

After: `app/google-services.json.example` has placeholders and `package_name` `com.aistudio.sentinelshield.prosec`. Android CI and the release workflow print a notice when the real file is absent. README section V states that Firebase AI Logic is optional and the app builds without it. The real JSON stays gitignored.

Extra build blocker found while compiling, not in the original list: `.env.example` sets `OPENCELLID_API_KEY=` to empty, and secrets-gradle-plugin 2.0.1 emits `public static final String OPENCELLID_API_KEY = ;`, which does not compile. `.env.example` was not edited. `app/build.gradle.kts` writes an empty-string `BuildConfig` field when that key is blank, and leaves a non-empty `.env` value to the plugin.

### 6. Code scanning — workflow added; the 403 was not reproduced from this environment

There was no CodeQL workflow. `.github/workflows/codeql.yml` analyzes `java-kotlin` with `build-mode: none` on push and pull request to `main`, on a weekly schedule, and via `workflow_dispatch`.

GitHub rejects `github/codeql-action` on a private repository unless GitHub Advanced Security (code scanning) is enabled. The API error is typically HTTP 403. `.github/workflows/codeql.yml` calls the code-scanning alerts API first. HTTP 200 runs the analysis. Any other status, including 403, skips CodeQL and leaves the job green. After code scanning is enabled, or the repository is public, the same workflow runs the analysis.

### 7. ProGuard — partially already present; reference rules are not enough on their own

Before: `app/proguard-rules.pro` kept ViewModels, services, a broad Moshi package, Retrofit annotated methods, Room (including the duplicate `com.example.persistence` package), Play Services location, MapLibre, and `com.wireguard.**`. It did not keep WorkManager `ListenableWorker` (the reference rule), Moshi generated `JsonAdapter` types, Retrofit `Call`/`Response`, or Compose.

The reference file only keeps WorkManager workers and line-number attributes. Copying it alone would shrink Room entities and the WireGuard JNI classes.

After: line numbers and `ListenableWorker` match the reference pattern. Rules also keep this app's model, ViewModel, Room entity/DAO, and `data.local` types under `com.aistudio.sentinelshield.prosec`, Compose `@Composable` members, Moshi adapters, Retrofit interfaces, and WireGuard / native methods. There are no Retrofit interfaces or Moshi `@JsonClass` types in the current sources; the dependencies are on the classpath, so the rules are in place for R8 when those libraries are reached. Release minify is on, and `assembleRelease` completed with these rules.

### 8. Versioning — confirmed

Before: `versionCode = 1` and `versionName = "1.0"` were literals.

After: `-PVERSION_NAME` / `-PVERSION_CODE` or the same environment variables win (release CI sets both from the tag). Otherwise the nearest git tag `vX.Y.Z` is used and `versionCode` is `major*10000 + minor*100 + patch`. With no tag and no properties, the fallback is `1.0.0` / `1`. This machine has no `v*` tags. `aapt dump badging` on both APKs reported `versionCode='1' versionName='1.0.0'`.

### 9. Reference patterns

Added release signing inputs, a lint gate (`abortOnError = true`, `checkReleaseBuilds = true`; the reference sets `abortOnError = false`), checksum verification, `SIGNING-CERTS.txt`, `VERIFICATION.md`, and `RELEASE_NOTES.md`. `SECURITY.md` now describes supported 1.x versions, private vulnerability reporting, backup exclusions, signing secrets, and code scanning. README section V is the only README change.

### 10. Manifest services — exported and FileProvider confirmed; RfBandScanner type was wrong

`CellTelemetryService` and `RfBandScannerService` are `exported=false`. The FileProvider authority is `${applicationId}.fileprovider` (the release APK shows `com.aistudio.sentinelshield.prosec.fileprovider`).

`RfBandScannerService` is a real foreground service: `onStartCommand` calls `startForeground`. It reads cellular info (`TelephonyManager.requestCellInfoUpdate`) and Wi-Fi. Android treats both as location, so `foregroundServiceType="location"` is the right type. `dataSync` is for transferring data, which this scanner does not do. The release manifest type is `0x8` (location only). `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_LOCATION` were already declared and still match.

`CellTelemetryService` still uses `location|dataSync` (`0x9` in the APK). Its code selects `FOREGROUND_SERVICE_TYPE_DATA_SYNC` when location permission is missing on Android 14, and `FOREGROUND_SERVICE_DATA_SYNC` is declared. The finding called out RfBandScanner, not this service. The unit test still requires both bits on `CellTelemetryService`. That dual type was left in place so the manifest matches the code.

## (b) What still blocks a fully successful signed public release

- The four GitHub Actions secrets are not configured. CI no longer fails without them: signing is skipped and the debug APK is the artifact. A signed public release still needs `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, and `KEY_ALIAS`. A local throwaway PKCS12 keystore under `/tmp` proved the Gradle signing path. It was not committed. Modern `keytool` ignores a distinct `-keypass` for PKCS12, so `KEY_PASSWORD` should equal `STORE_PASSWORD` unless the keystore is a JKS with a separate key password.
- `app/google-services.json` is absent. Debug and release builds succeed without it. Firebase AI Logic will not initialize until a real file is supplied locally or in CI and not committed.
- Code scanning is not enabled for this private repository. The CodeQL workflow skips analysis on the resulting HTTP 403 instead of failing. Analysis starts only after Advanced Security is turned on, or the repository is made public.
- No `vX.Y.Z` tag exists yet, so published version numbers stay at the local fallback until the first tag.
- `OPENCELLID_API_KEY` is empty, so OpenCellID coordinate lookups stay unavailable. That does not block the APK build.
- Play Console upload, a physical-device pass, and a public VirusTotal link are still owner steps. They are not things this change can finish.

## (c) Public release steps

1. Make the repository public: GitHub → Settings → General → Danger Zone → Change repository visibility → Public. After that, CodeQL in `.github/workflows/codeql.yml` can run without the paid Advanced Security add-on. If the repository must stay private, enable Settings → Code security → Code scanning first, or the CodeQL workflow returns 403.
2. Create an upload keystore on a machine you control. Do not commit it.

   ```bash
   keytool -genkeypair -v \
     -keystore upload.jks \
     -alias upload \
     -keyalg RSA \
     -keysize 2048 \
     -validity 10000
   base64 -w 0 upload.jks
   ```

   For PKCS12, set the key password equal to the store password.
3. Repository → Settings → Secrets and variables → Actions. Add `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, and `KEY_ALIAS`.
4. Optional Firebase: copy `app/google-services.json.example` to `app/google-services.json`, replace the placeholders, and keep the real file out of git. Skip this if AI Logic is not required. The build already succeeds without it.
5. Merge this branch to `main`.
6. Tag the release commit and push the tag:

   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```

   CI sets `VERSION_NAME=1.0.0` and `VERSION_CODE=10000` (`1*10000 + 0*100 + 0`).
7. Watch `.github/workflows/release.yml`. The verify job uploads `SentinelShieldPRO-1.0.0-debug.apk` and its checksum even if signing is misconfigured. The sign job must be green before the publish job attaches the release APK, the AAB, `SHA256SUMS.txt`, and `SIGNING-CERTS.txt`.
8. On the GitHub Release, follow [VERIFICATION.md](VERIFICATION.md): `sha256sum -c SHA256SUMS.txt`, then `apksigner verify --print-certs` (or `keytool -printcert -jarfile`) and compare the fingerprint to `SIGNING-CERTS.txt`.
9. Install the release APK on a device (API 24–36), or upload the AAB in Play Console. Turn off "install unknown apps" after a sideload.
10. Optionally upload the release APK to VirusTotal and keep the report link with the release notes.

## Local build results

Commands were run with Android SDK platform 36.1 and build-tools 36.0.0 under `$HOME/android-sdk` (installed for this run; not committed). JDK 21 drove Gradle 9.3.1, which compiled with Java 17 bytecode.

| Command | Result |
| --- | --- |
| `./gradlew :app:assembleDebug` | Success after the empty `OPENCELLID_API_KEY` BuildConfig fix. APK `app/build/outputs/apk/debug/app-debug.apk` (81 MB), signed with the default Android debug certificate `CN=Android Debug`. |
| `./gradlew :app:lintDebug` | Success. Lint report: 47 warnings, 0 errors. `abortOnError` is true. |
| `./gradlew :app:testDebugUnitTest` | Success. 13 suites, 72 tests, 0 failures, 0 errors, 0 skipped. |
| `./gradlew :app:assembleRelease :app:bundleRelease` | Success with `KEYSTORE_PATH=/tmp/sentinel-test-upload.jks` (not in git). Release APK 59 MB and AAB 31 MB. Signer `CN=Sentinel Test, OU=Release, O=Sentinel`. Certificate SHA-256 `0db9533b9ce836ca850baf7e913d70751cf5aae15e497afdad262a9263382e2a`. `versionCode` 1, `versionName` 1.0.0. |

The first `assembleDebug` failed in 2m 45s on the invalid BuildConfig line, then succeeded in 35s. Lint, unit tests, `assembleRelease`, and `bundleRelease` then succeeded together in 2m 29s.

## GitHub Actions failures

`gh run list --status failure` on 2026-12-06 returned 59 failed runs and **3 distinct workflows**. `fix/release-hardening` had no failed runs before this follow-up (only a successful Automatic Dependency Submission). Every failed run below is on `main` or an older `work/**` branch. Dev Environment Prebuilds and Automatic Dependency Submission have no failed runs.

| Workflow | Failed runs | Latest run | One-line cause | Fix on this branch |
| --- | --- | --- | --- | --- |
| Android CI | 52 | [47711983897](https://github.com/MarkoUzelac/Sentinel-shield-pro/actions/runs/47711983897) on `main` @ `629691f` | `validateSigningDebug` failed: `debug.keystore` was not found for signing config `debugConfig`. Older SHAs (`80ce18c`, `b983685`) also failed Kotlin compile (`Color` import clash, `CellAnomalyFinding.details`, `EvidenceLogDao.insert`). Three Nov 26 runs have no jobs and no retained logs. | Debug builds use the default Android debug keystore when `debug.keystore` is absent. The compile errors are already gone on this branch (local `assembleDebug` and unit tests passed). CI now caches Gradle (setup-gradle) and the Android SDK, pins `checkout@v4`, `setup-java@v4` Temurin 17, and `gradle/actions/setup-gradle@v4`, and installs platform 36.1. |
| Sentinel Shield PRO - Build and Release | 2 | [45992595344](https://github.com/MarkoUzelac/Sentinel-shield-pro/actions/runs/45992595344) | Same missing `debug.keystore`, plus the same Kotlin compile errors on that older commit. Publish was skipped. | Debug signing fallback, and release signing is a step inside the verify job. If `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, or `KEY_ALIAS` is missing, the step logs a notice and exits 0. The duplicate sign job that failed closed is gone. |
| Dependabot Updates | 5 | [47712225990](https://github.com/MarkoUzelac/Sentinel-shield-pro/actions/runs/47712225990) and [47712225975](https://github.com/MarkoUzelac/Sentinel-shield-pro/actions/runs/47712225975) | GitHub's security updater exited with `dependency_not_found`: the advisory coordinates (`io.netty:netty-codec`, `netty-codec-http`, `netty-handler`, `org.bouncycastle:bcprov-jdk18on`, and others) are not in the Gradle dependency snapshot Dependabot built. This workflow is not a file in the repository. | No repository change can make those historical runs pass. A new Dependabot security job stays red until the owner pauses Dependabot security updates for Gradle, or Dependabot's snapshot actually contains those coordinates. |

CodeQL had not run yet. It is gated on the code-scanning API so a private repo without GHAS does not fail the workflow.

Confirmation runs are recorded after the follow-up push.

