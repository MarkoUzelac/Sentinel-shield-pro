# Sentinel Shield PRO v1.0.0 (UZY LABS)

Official production release of **Sentinel Shield PRO**, developed by **UZY LABS**.

## What's New
- Migrated official package identity to `com.uzylabs.sentinelshield.prosec`.
- Rebranded to UZY LABS professional cybersecurity identity.
- Local DNS blocker via VpnService with selective category filtering (Spyware C2, Malware, Trackers).
- Ad/Tracker SDK detector (Exodus Privacy signatures).
- Paranoia Mode & Amnesty MVT forensic export.
- Automated threat feed intelligence (URLhaus & ThreatFox) and OSINT screen.
- Hardened security configuration, minimized permissions, and R8 optimization.

## Radar IQ Stability & Telemetry Hardening Update (14 December 2026)
- **Target Version Identity:** `com.uzylabs.sentinelshield.prosec` · `versionName = 1.0.0` · `versionCode = 10000` (`minSdk = 24`, `targetSdk = 36`).
- **Radar IQ Crash Prevention & Data Integrity:** `RadarCanvas` plots only `VERIFIED_EXTERNAL` cellular towers with valid finite coordinates and active GPS fixes; non-finite (`NaN`/`Infinity`) samples, zero-radius edge cases, and synthetic directions/distances for Wi-Fi, BLE, or unlocated cells are rejected while unlocated signals remain in the live feed.
- **RF Band Scanner Permission Fix:** `RequestMultiplePermissions()` no longer triggers `onStartScan()` when denied; enforces `ACCESS_FINE_LOCATION`, active Location Services, and foreground launch checks with explicit UI diagnostics (`LOCATION PERMISSION REQUIRED`, `LOCATION SERVICES DISABLED`, `CELLULAR RADIO UNSUPPORTED`).
- **GPS, Compass & Telephony Compatibility:** Lifecycle-bound (`ON_START`/`ON_STOP`) compass listener cleanup, stale GPS rejection, removal of `READ_PHONE_NUMBERS`, decoupling of `ACCESS_FINE_LOCATION` (`CellInfo`) from optional `READ_PHONE_STATE`, and API-gated checks for `FEATURE_TELEPHONY` (API 24–32) and `FEATURE_TELEPHONY_RADIO_ACCESS` (API 33+).
- **OpenCellID Privacy & Consent:** External lookups default to disabled (`OPT_IN_DISABLED`), require explicit revocable opt-in, transmit only MCC/MNC/TAC/Cell ID/radio tech without embedding API keys or sending GPS/SIM IDs, and retain local Room cache reads offline.
- **Validation Status:** Local `:app:assembleDebug`, `:app:testDebugUnitTest` (`80/80` passed), and `:app:lintDebug` passed. Physical-device testing (API 24–36, live Logcat, radio/SIM/GPS matrix) and signed `release` rebuild (`versionCode=10000`) remain required before production release publication.

## Verification & Integrity (Prior 2026-12-10 Baseline Artifacts)
- **Package ID:** `com.uzylabs.sentinelshield.prosec`
- **Signer Certificate SHA-256:** `AEC65B73CD4065461A934C17C43F588776F129300FE0AE4309D530C6C4C9B4D5`
- **Key Algorithm:** RSA 4096-bit
- **Baseline APK SHA-256 (`versionCode=1`):** `2bc39cf999c1dfa5028c63303d1fd7acc67d2b4cf5e5bc5c9cc675c68dc55c46`
- **Baseline AAB SHA-256 (`versionCode=1`):** `23d3f44a4a24d1c40ec8eea80b0d84796b317b7a417d00a71889b2d5d31183cf`
- *Note: Updated signed release APK/AAB hashes for `versionCode=10000` are generated exclusively by `.github/workflows/release.yml` using protected repository signing secrets after physical-device sign-off.*


## v1.0.1 debug candidate — inspected, not released

The supplied APK identifies as `com.uzylabs.sentinelshield.prosec` version `1.0.1` (code `10100`), but is `debuggable=true` and signed with the Android Debug certificate. It is not compatible as an update to the EF-signed v1.0.0 installation. Its SHA-256 is `9e68c01f79286a9cbb2f7f2a2631ef332850d7d0fa58e5926e00c9e0c3c12371`. This candidate is not published as a release asset. See `Release/README.md`.
