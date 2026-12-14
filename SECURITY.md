# Security Policy

## Supported Versions

The intended support policy is the latest 1.x production line. The repository currently has no verified signed GitHub production release; TEST/debug artifacts are evaluation builds and are not production releases.

| Version | Supported          |
| ------- | ------------------ |
| 1.x     | :white_check_mark: |
| < 1.0   | :x:                |

`versionName` and `versionCode` are derived from the git tag `vX.Y.Z` (or from `VERSION_NAME` / `VERSION_CODE` supplied by CI). A local build with no tag falls back to `1.0.0` / `1`.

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

Public releases are signed only when GitHub Actions secrets `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, and `KEY_ALIAS`, plus the pinned `PRODUCTION_CERT_SHA256` repository variable, are configured. The workflow decodes the keystore into the runner temporary directory, validates the alias and certificate fingerprint, and does not upload the keystore. If any required secret or the certificate pin is missing, the production signing job fails closed and does not publish an APK/AAB. The separate TEST workflow may upload a clearly labeled debug APK; that artifact is not a production release or a signing fallback. Verify production downloads with [VERIFICATION.md](VERIFICATION.md).

## Code scanning

`.github/workflows/codeql.yml` initializes CodeQL for Java/Kotlin, builds the debug variant for extraction, runs analysis with GitHub Code Scanning upload disabled (`upload: never`), validates the generated SARIF, and preserves the SARIF output as a private Actions artifact. This workflow does not upload results to the GitHub Code Scanning alerts interface. A successful workflow run is required before claiming that analysis completed; a failed or pre-job run is not evidence of a clean scan.

## Permissions

Foreground cellular and RF scanning uses the location foreground-service type because Android treats CellInfo and Wi-Fi scan results as location-sensitive. Both `RfBandScannerService` and `CellTelemetryService` are declared `exported=false` with `foregroundServiceType="location"`; the current manifest does not declare a `dataSync` type for either service. Both services require `ACCESS_FINE_LOCATION` for CellInfo/location work. The app checks `FEATURE_TELEPHONY_RADIO_ACCESS` on Android 13+ (API 33+) and falls back to `FEATURE_TELEPHONY` on Android 7–12 (API 24–32), because the radio-access feature flag was introduced in API 33. If the applicable telephony capability is absent, CellInfo is reported as hardware-unsupported rather than as a missing-permission error. `CellTelemetryService` can start its location foreground service and continue adaptive CellInfo polling without `READ_PHONE_STATE`; it registers event-driven `TelephonyCallback`/`PhoneStateListener` updates only when phone-state access is granted. `READ_PHONE_STATE` is optional for SIM/subscription metadata and those listener callbacks. `POST_NOTIFICATIONS` is optional on Android 13+: denying it hides ordinary and foreground-service notifications from the notification drawer, but does not prevent foreground-service launch; Android continues to expose FGS notices in Task Manager. See https://developer.android.com/develop/ui/compose/notifications/notification-permission. The FileProvider authority is `${applicationId}.fileprovider` and the provider is not exported. The manifest does not request `READ_PHONE_NUMBERS`, `ACCESS_BACKGROUND_LOCATION`, camera, microphone, contacts, SMS, or broad external-storage permissions. The app's `SecurityRepository` includes several of those permission names only in a watchlist when auditing other installed apps; that does not mean Sentinel Shield PRO requests those permissions for itself.
