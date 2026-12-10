# About Sentinel Shield PRO

**Sentinel Shield PRO** is a native Android security-awareness and wireless diagnostics application built with Kotlin and Jetpack Compose.

## Product identity
- **Application ID:** `com.aistudio.sentinelshield.prosec`
- **Platform:** Android 7.0+ (API 24+); target SDK 36 in the current source configuration.
- **Technology:** Kotlin, Jetpack Compose, AndroidX, Room, WorkManager, MapLibre and WireGuard Tunnel.
- **Primary areas:** device security posture, cellular telemetry, Wi-Fi and BLE observations, GNSS diagnostics, network checks, VPN management and evidence export.

## Privacy and permissions
The application uses Android runtime permissions for functions that access location, cellular state, SIM line/subscription metadata, Bluetooth and notifications. Cellular identity collection requires precise location and phone-state access. SIM line/subscription metadata is a separate optional capability guarded by READ_PHONE_NUMBERS on Android 8.0+ (or the legacy phone-state permission on older versions); this permission is not call-log or audio access. BLE scanning and connected-device metadata require the corresponding Bluetooth runtime permissions on supported Android versions. Permission denial or unavailable hardware must be represented as unavailable; it must not be bypassed or replaced with fabricated telemetry.

Local data handling, backup exclusions, optional external lookups and AI-processing consent must be reviewed in the in-app privacy notice and the linked security documentation before a production release.

## Security scope and limitations
Sentinel Shield PRO provides diagnostic observations and heuristic indicators. It does **not** guarantee detection of all malware, spyware, rogue base stations, IMSI catchers, SS7/Diameter attacks or sophisticated exploits. A cell anomaly is not proof of malicious activity. VPN use protects eligible network traffic in transit; it does not make a user anonymous or prevent tracking by services.

## Release verification
- **Release status:** No verified production release is currently published.
- **Source repository:** Private.
- **Distribution rule:** Only an owner-approved, production-signed APK/AAB with verified signatures and SHA-256 checksums may be presented as an official release.
- **Debug builds:** CI-only validation artifacts; never production downloads.

## Verification references
- [Android CI](.github/workflows/android-ci.yml)
- [Release workflow](.github/workflows/release.yml)
- [Security audit](docs/SECURITY_AUDIT.md)
- [Production readiness checklist](docs/PRODUCTION_READINESS.md)
- [Google Play release checklist](docs/GOOGLE_PLAY_RELEASE_CHECKLIST.md)
- [Threat landscape and limitations](docs/SECURITY_THREAT_LANDSCAPE.md)
