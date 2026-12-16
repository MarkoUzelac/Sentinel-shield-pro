<p align="center">
  <img src="docs/assets/sentinel_hero_banner.jpg" alt="Sentinel Shield PRO Banner" width="100%" />
</p>

<h1 align="center">SENTINEL SHIELD PRO</h1>
<p align="center"><strong>UZY LABS · Android Security Operations, Cellular Intelligence, RF Radar &amp; Encrypted VPN Suite</strong></p>

<p align="center">
  <img alt="Publisher" src="https://img.shields.io/badge/Publisher-UZY%20LABS-FF6D00?style=for-the-badge&logo=shield&logoColor=white" />
  <img alt="Release candidate" src="https://img.shields.io/badge/Release%20candidate-v1.0.4-FFC66D?style=for-the-badge&logo=android&logoColor=black" />
  <img alt="Platform" src="https://img.shields.io/badge/Android-API%2024%2B-3DDC84?logo=android&logoColor=white" />
  <img alt="Source" src="https://img.shields.io/badge/Source-private-6E7781?logo=github&logoColor=white" />
</p>

> **Release integrity:** the Android source repository remains private. Public downloads and product documentation are maintained separately in the [Sentinel Shield PRO download portal](https://github.com/MarkoUzelac/sentinel-shield-pro-download). Never publish signing keystores, passwords, API keys, Firebase service-account files, or private environment files.

## Official downloads & preview builds

- **Public download portal:** https://sentinel-shield-pro-download.pages.dev/
- **Version catalogue:** https://sentinel-shield-pro-download.pages.dev/download.html
- **Public catalogue repository:** https://github.com/MarkoUzelac/sentinel-shield-pro-download/releases
- **Android CI runs:** https://github.com/MarkoUzelac/Sentinel-shield-pro/actions/workflows/release.yml

### Unfinished preview binary (v1.0.4 debug APK)

> **Pre-release notice:** This APK is an **unfinished, debug-signed preview build** for testing only. It is **not** a production-signed release, has **not** yet been verified on physical hardware over ADB, and will not install in-place over an app signed with the production release key.

- **Download APK (v1.0.4 debug):** [SentinelShieldPRO-1.0.4-unfinished-debug.apk](release/SentinelShieldPRO-1.0.4-unfinished-debug.apk)
- **SHA-256 checksums:** [SHA256SUMS-1.0.4-unfinished.txt](release/SHA256SUMS-1.0.4-unfinished.txt)
- **Artifact SHA-256:** `5402a040d99e85d43fd0b8102fa989f5ecf2e1a3135cc123ed305b85f58eecaf`
- **Debug signer (`CN=Android Debug`):** `ac9c951f05cc87c1959f2f8d4d790ff58517e0eb8bfb20ac7400099b83e058ea`

The public portal distinguishes verified public artifacts from private-source records and preview builds. A version is not labelled as a public production download until the exact binary has been built, signed with the approved release key, verified on hardware, and published.

## v1.0.4 release candidate

**Package:** `com.uzylabs.sentinelshield.prosec`  
**VersionName:** `1.0.4`  
**Derived versionCode:** `10004`  
**Minimum Android:** API 24 (Android 7.0)  
**Compile SDK:** Android 36.1 (project configuration)  
**Local verification:** 106/106 unit & Robolectric tests (`:app:testDebugUnitTest`), Android Lint (`:app:lintDebug`), and `:app:assembleDebug` pass; production keystore signing, physical ADB testing, and Cloudflare Pages publication are still pending outside AI Studio.

Implemented v1.0.4 capabilities:

- **Refined Phosphor Matrix UI:** polished Material 3 dark theme with elevated hairline cards, consistent spacing, and updated screen hierarchy across Dashboard, Threat Center, Cell Anomalies, Cell Towers, Evidence & Reports, GNSS Monitor, and Radar.
- **Phosphor Radar IQ:** full-precision signal/device radar with radial atmospheric scope, expanding sonar wave & pulsing anomaly rings, **orange (`HIGH_ANOMALY`) / red (`CRITICAL_ANOMALY`) IMSI-catcher visualization, lock badges & alerts**, `"THREATS"` filter, and **tap-to-inspect geolocation** (verified tower coordinates and live GPS capture coordinates).
- **Cell Tower Intelligence:** serving cell hero telemetry with pulsing beacon indicator, **orange/red IMSI-catcher alert banners and air-ciphering risk correlation**, elevated KPI tiles, and expandable animated neighboring cell tower detail panels.
- **Forensic CSV and JSON export:** `ForensicDataExporter` format chooser with deterministic SHA-256 integrity digests.
- **Animated real-time signal chart:** progressive curve animation using `PathMeasure` and `PhosphorPrimary` styling.
- **Quick Settings `Cell Watch` tile:** `ImsiScannerTileService` bound to `CellTelemetryService` with permission-safe fallback.
- **App Check & Firebase AI Logic:** Play Integrity (`PlayIntegrityAppCheckProviderFactory`) on release builds and Debug (`DebugAppCheckProviderFactory`) on debug builds protecting Firestore sync and `Firebase.ai`.

**Release gate:** the production workflow checks the v1.0.4 feature inventory in source and `AndroidManifest.xml`, runs unit tests and lint, and requires valid signing secrets + `PRODUCTION_CERT_SHA256` before producing or publishing a signed release APK/AAB.

## Android CI/CD

Workflow: [Android CI & Signed Release](https://github.com/MarkoUzelac/Sentinel-shield-pro/actions/workflows/release.yml)

The workflow is designed to:

1. Run on pull requests to `main`, version tags, or manual dispatch.
2. Use JDK 17 and the repository Gradle Wrapper (`./gradlew`).
3. Run `:app:testDebugUnitTest` and `:app:lintDebug`.
4. Build a Debug APK and publish it as a 30-day Actions artifact for phone installation/testing.
5. On a release tag or explicit manual request, enforce the v1.0.4 feature inventory and produce a production Release APK/AAB only when signing secrets and signer pinning are valid.
6. Verify package ID, version, ZIP alignment, APK/AAB signatures and SHA-256.
7. Optionally publish only verified signed binaries to the public download repository.

### Required GitHub Actions configuration

Configure these **repository secrets** in the private source repository:

| Secret | Purpose |
|---|---|
| `KEYSTORE_BASE64` | Base64-encoded existing production keystore |
| `STORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Private-key password |
| `KEY_ALIAS` | Existing production key alias |
| `PUBLIC_DOWNLOAD_REPO_TOKEN` | Fine-grained token limited to `MarkoUzelac/sentinel-shield-pro-download`, with Contents read/write, for optional public release publication |

Configure this **repository variable** only after comparing the actual existing keystore certificate with the original production APK / signing lineage:

| Variable | Purpose |
|---|---|
| `PRODUCTION_CERT_SHA256` | Approved production certificate SHA-256 fingerprint, 64 hexadecimal characters |

Do not copy the keystore or secrets into the repository. Do not invent a fingerprint. Existing release records contain conflicting certificate fingerprints; resolve the mismatch before setting `PRODUCTION_CERT_SHA256`.

### Run from an Android phone

1. Open the [Actions workflow](https://github.com/MarkoUzelac/Sentinel-shield-pro/actions/workflows/release.yml).
2. Select **Run workflow** and enter version `1.0.4`.
3. Leave production signing/publication disabled for a Debug test build.
4. Open the completed run and download the Debug APK from **Artifacts**.
5. For a production release, configure the secrets/variable and separately authorize the signed-release and publication inputs.

A Debug APK is a test build, not a production update. Android may refuse an in-place installation over an app signed with a different certificate.

## Application features

- Cellular serving-cell information and signal telemetry (device, carrier, Android and permission dependent).
- RF radar and signal visualisation.
- Local VPN/DNS filtering utilities.
- App tracker inspection and privacy-oriented workflows.
- Evidence and forensic export functionality where present in the validated build.
- Threat intelligence and OSINT utilities.

Actual capabilities depend on hardware, Android version, permissions, carrier behavior and the feature set in the corresponding verified release.

## Version and signing policy

- Package identity: `com.uzylabs.sentinelshield.prosec`.
- Never change the package ID or replace the production signing key without an approved migration plan.
- Never describe a Debug build as a production release.
- Never publish an APK URL, checksum, signing identity, or test result before verifying the exact artifact.
- Test installation and upgrade behavior on a physical Android device before declaring production readiness.
- Keep alternate package variants clearly separated from the primary PRO application.

See the [public version catalogue](https://github.com/MarkoUzelac/sentinel-shield-pro-download/blob/main/docs/VERSIONS.md), [validation register](https://github.com/MarkoUzelac/sentinel-shield-pro-download/blob/main/docs/VALIDATION.md), and [signing register](https://github.com/MarkoUzelac/sentinel-shield-pro-download/blob/main/download/SIGNING-CERTS.txt).

## License

See [LICENSE](LICENSE).