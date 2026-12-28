# Security Policy

## Supported Versions

Security fixes are applied to the current public release line of Sentinel Shield PRO.

| Version | Supported          |
| ------- | ------------------ |
| 1.x     | :white_check_mark: |
| < 1.0   | :x:                |

`VERSION_NAME` and `VERSION_CODE` can be supplied by CI. Otherwise Gradle uses an exact `vX.Y.Z` tag on the current commit or `sentinelVersion` in `gradle.properties`, with code `X * 10000 + Y * 100 + Z`.

## Reporting a Vulnerability

Please report suspected vulnerabilities privately. Do not open a public issue for an unfixed security bug, and do not include keystores, `.env` values, Firebase configs, or captured telemetry.

1. Use GitHub private vulnerability reporting on this repository if it is enabled (Security → Advisories → Report a vulnerability).
2. If private reporting is unavailable, contact the repository owner through the address published on their GitHub profile and wait for acknowledgement.
3. Expect an acknowledgement within 7 days and a status update at least every 14 days while the report is being reproduced.
4. If the report is accepted, a fix is prepared on a branch and released with a new `vX.Y.Z` tag. If it is declined, the response explains why (not a vulnerability, out of scope, or already fixed).

In scope: the Android application, its release signing path, backup and data-extraction rules, and the GitHub workflows that build artifacts. Out of scope: third-party network behavior of cell operators, map tile hosts, VPN Gate, or Cloudflare WARP, and claims that the app detects every class of spyware.

## Data that must not leave the device

`android:allowBackup` is `false`. `res/xml/backup_rules.xml` and `res/xml/data_extraction_rules.xml` still exclude Room databases (`sentinel_telemetry.db` and the legacy `sentinel_persistence.db`, including `-shm` and `-wal`), the WireGuard vault (`sentinel_wg_vault` / `sentinel_wg_fallback`), Firebase App Check debug preferences, DataStore files, evidence exports, VPN config directories, and `.env` files. Those rules are referenced from `AndroidManifest.xml` as `android:dataExtractionRules` and `android:fullBackupContent`.

Do not commit `.env`, `google-services.json`, `*.jks`, or `*.keystore`. `.gitignore` already excludes them.

## Release signing

The manual signing check on `main` requires `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` and the pinned upload certificate `PRODUCTION_CERT_SHA256`. Missing or mismatched inputs fail the signing job. Only hashes and verification reports are archived by the release workflow. The runner removes the temporary keystore. Never distribute debug or unsigned candidates as a paid release. See the [signing guide](docs/RELEASE_SIGNING_SETUP.md).

## Code scanning

`.github/workflows/codeql.yml` analyzes Java/Kotlin with `build-mode: none` when the code-scanning API is available. On a private repository without GitHub Advanced Security the API returns 403 and the workflow skips analysis instead of failing. Once code scanning is enabled, or the repository is public, the same workflow runs the analysis.

## Permissions

Foreground cellular and RF scanning uses the location foreground-service type because Android treats cell-info and Wi-Fi scans as location. `RfBandScannerService` is not exported and does not use `dataSync`. `CellTelemetryService` remains a non-exported foreground service with `location|dataSync` because its implementation falls back to data sync when the location runtime permission is missing, and `FOREGROUND_SERVICE_LOCATION` plus `FOREGROUND_SERVICE_DATA_SYNC` are declared. The FileProvider authority is `${applicationId}.fileprovider` and the provider is not exported.
