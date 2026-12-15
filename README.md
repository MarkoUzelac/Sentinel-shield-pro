<p align="center"><img src="docs/assets/sentinel_hero_banner.jpg" alt="Sentinel Shield PRO — UZY LABS" width="100%" /></p>
<h1 align="center">SENTINEL SHIELD PRO</h1>
<p align="center"><strong>UZY LABS · Android Security & Device Intelligence</strong></p>
<p align="center">
<img alt="Version" src="https://img.shields.io/badge/version-1.0.4--RC-9EEA78?style=for-the-badge&logo=android&logoColor=101820" />
<img alt="Android" src="https://img.shields.io/badge/Android-API%2024%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
<img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" />
<img alt="Source" src="https://img.shields.io/badge/Source-private-6E7781?style=for-the-badge&logo=github&logoColor=white" />
<img alt="Release" src="https://img.shields.io/badge/Production-release%20gated-orange?style=for-the-badge&logo=githubactions&logoColor=white" />
</p>

> **Release integrity:** this is the private Android source repository. Public documentation and verified downloads are published separately. v1.0.4 remains a release candidate until source-feature inventory, CI, signing identity and device validation all pass.

## Official links

| Resource | Link |
|---|---|
| Download portal | [sentinel-shield-pro-download.pages.dev](https://sentinel-shield-pro-download.pages.dev/) |
| Version catalogue | [Download page](https://sentinel-shield-pro-download.pages.dev/download.html) |
| Public distribution repository | [sentinel-shield-pro-download](https://github.com/MarkoUzelac/sentinel-shield-pro-download) |
| CI / release workflow | [GitHub Actions](https://github.com/MarkoUzelac/Sentinel-shield-pro/actions/workflows/release.yml) |
| Security policy | [SECURITY.md](SECURITY.md) |
| Release notes | [RELEASE_NOTES.md](RELEASE_NOTES.md) |

## v1.0.4 release candidate

| Field | Value |
|---|---|
| Status | Release candidate — production not authorized |
| Package | `com.uzylabs.sentinelshield.prosec` |
| Version name | `1.0.4` (planned) |
| Version code | `10004` (derived) |
| Minimum Android | API 24 / Android 7.0 |
| Compile SDK | Android 36.1 (current project configuration) |
| Build | Kotlin, Jetpack Compose, Gradle Wrapper |

Expected feature inventory: forensic CSV/JSON export with integrity metadata; Evidence & Reports format selection; animated real-time signal chart; Quick Settings tile for IMSI scanner. These are release requirements, not claims that the current source has passed verification. The production workflow checks the actual code and manifest.

## Capabilities

The existing native application contains device-dependent workflows for cellular telemetry, RF/radio visualisation, Wi-Fi and Bluetooth discovery, GNSS, network audit, VPN/DNS utilities, threat intelligence, evidence logging and privacy controls. Availability depends on device hardware, Android version, permissions, carrier behavior and the feature set in the selected build. Security indicators are diagnostic signals, not proof of compromise, interception or surveillance.

## Repository architecture

```text
.
├── .github/                # CI workflows, Dependabot and policy checks
├── app/
│   ├── src/main/            # Kotlin sources, AndroidManifest and resources
│   ├── src/test/            # JVM and Robolectric tests
│   ├── src/androidTest/     # Instrumented Android tests
│   └── build.gradle.kts
├── docs/                    # Architecture, audits and release evidence
│   ├── assets/              # Approved README/product assets
│   └── screenshots/         # Product screenshots
├── gradle/wrapper/          # Pinned Gradle Wrapper
├── scripts/                 # Deterministic helpers; no credentials
├── release/                 # Historical release evidence only
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradle/libs.versions.toml
├── gradlew
├── .env.example
├── SECURITY.md
└── README.md
```

Generated APK/AAB files and temporary reports do not belong in source control. The historical `release/` directory is archival evidence, not a build output directory. New binaries belong in Actions artifacts and the public distribution repository only after verification.

## Local build and validation

Requirements: JDK 17, Android SDK packages matching the project compile SDK, and network access for Gradle dependencies.

```bash
chmod +x ./gradlew
./gradlew --version
./gradlew :app:testDebugUnitTest --no-daemon
./gradlew :app:lintDebug --no-daemon
./gradlew :app:assembleDebug --no-daemon
```

Debug APK output: `app/build/outputs/apk/debug/`. A Debug APK is for testing and is not a production update.

## GitHub Actions

Primary workflow: [Android CI & Signed Release](https://github.com/MarkoUzelac/Sentinel-shield-pro/actions/workflows/release.yml)

- Pull requests to `main`: unit tests, Android lint, Debug APK build, identity checks and checksum/signature evidence.
- Version tag or authorized manual run: production feature gates, signing and optional publication.
- Workflow permissions remain least-privilege. Public publishing uses a fine-grained token scoped to the distribution repository.

### Required protected configuration

Repository secrets (never commit):

| Secret | Purpose |
|---|---|
| `KEYSTORE_BASE64` | Existing production keystore, base64 encoded |
| `STORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Private-key password |
| `KEY_ALIAS` | Existing production key alias |
| `PUBLIC_DOWNLOAD_REPO_TOKEN` | Fine-grained Contents write token for the public download repository |

Repository variable: `PRODUCTION_CERT_SHA256`, containing the approved signing certificate fingerprint. Set it only after comparing the original installed production APK and signing lineage. Never invent or rotate the production signer to make CI pass. If the original signing identity is unavailable, production release stays blocked.

## Branching and contribution policy

- `main`: protected integration branch.
- Short-lived branches: `feat/*`, `fix/*`, `docs/*`, `chore/*`.
- `release/*`: temporary release stabilization only while actively preparing a version.
- `backup/*`: dated recovery snapshots with documented provenance; never mass-delete.
- Open focused pull requests to `main`; merge after required checks and review pass.
- Delete merged short-lived branches only after verifying merge SHA and preserving required evidence.
- Do not maintain parallel long-lived `work/*` and `recovery/*` branches for the same change.

## Security and privacy

Preserve package identity and approved signing certificate. Never commit API tokens, Firebase credentials, service-account files, keystores, passwords, local properties or customer data. Request explicit consent for optional external data lookups. Report unsupported hardware, missing permission, unavailable data and negative findings distinctly. See [SECURITY.md](SECURITY.md).

## License

See [LICENSE](LICENSE). Third-party libraries remain subject to their own licenses.
