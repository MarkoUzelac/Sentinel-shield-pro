# Sentinel Shield PRO — UZY LABS

**Developer:** UZY LABS  
**Application ID:** `com.uzylabs.sentinelshield.prosec`

Defensive Android telemetry for cellular, Wi-Fi, BLE, GNSS, and an on-device WireGuard tunnel. This is not a guarantee against sophisticated spyware or radio attacks. Heuristic findings are investigative indicators, not confirmed proof of surveillance.

## Package identity

The Android namespace and application ID are `com.uzylabs.sentinelshield.prosec`. The previous `com.aistudio.sentinelshield.prosec` identity has been replaced throughout application source, tests, manifest metadata, and the release workflow. The new ID is a distinct Android package; existing installs under the old ID will not receive in-place updates.

## Release artifacts

The production pipeline is fail-closed. It creates release APK/AAB files only after all required signing secrets are configured and the APK/AAB signatures match the pinned `PRODUCTION_CERT_SHA256` repository variable.

Expected artifacts:

- `SentinelShieldPRO-<version>-release.apk`
- `SentinelShieldPRO-<version>-release.aab`
- `SHA256SUMS.txt`
- `APK-SIGNATURE.txt`
- `AAB-SIGNATURE.txt`

TEST/debug artifacts are evaluation builds only and must never be represented as production releases.

## Required GitHub Actions configuration

Secrets:
- `KEYSTORE_BASE64`
- `STORE_PASSWORD`
- `KEY_PASSWORD`
- `KEY_ALIAS`

Repository variable:
- `PRODUCTION_CERT_SHA256`

Never commit a keystore, private key, or password to the repository. Never print secret values in CI logs.

## Versioning

Use semantic version tags `vX.Y.Z`. Version name and version code are derived by the release workflow. Confirm the application version and code before creating the first official release.

## Firebase

Firebase AI Logic is optional. The project builds with `MissingGoogleServicesStrategy.WARN` when `app/google-services.json` is absent. Copy `app/google-services.json.example` to enable it. Do not commit the real file.

Android 7.0+ (API 24), targets API 36.
