# Sentinel Shield PRO — Audit & Repair Walkthrough

# Security Summary

- **Evidence CSV & PDF Export Hardening (`EvidenceExportManager.kt`, `file_paths.xml`):**
  - Fixed a runtime crash when sharing CSV exports by exposing `files/exports/` in `res/xml/file_paths.xml` alongside `cache/exports/` and `files/reports/`.
  - Neutralized spreadsheet formula prefixes (`=`, `+`, `-`, `@`, `\t`) in CSV cells and wrapped `PdfDocument` generation in `try { ... } finally { pdf.close() }`.
- **Untrusted Relay Export Confinement & HTTP Resource Cleanup (`VpnRepository.kt`, `CellTowerResolver.kt`, `NetworkCollector.kt`, `SpeedTestEngine.kt`):**
  - Sanitized external VPN Gate metadata (`countryShort`, `ip`) used for `.ovpn` filenames and enforced canonical destination path confinement inside `cacheDir/exports/`.
  - Enforced `https` scheme validation in `NetworkCollector.executeProbe` and guaranteed `HttpURLConnection.disconnect()` / stream closure inside `finally` / `.use {}` blocks across all network clients.
- **API Compatibility, Manifest Scope & Non-Blocking URL Inspection (`SecurityRepository.kt`, `CellularRepository.kt`, `AndroidManifest.xml`, `SentinelAudioManager.kt`):**
  - Guarded Android P/Q/S platform constants (`FEATURE_STRONGBOX_KEYSTORE`, `FEATURE_HARDWARE_KEYSTORE`, `ACCESS_BACKGROUND_LOCATION`, `CellInfo.UNAVAILABLE`) so Android 7.0–9 devices never throw runtime link/constant errors.
  - Replaced blocking `InetAddress.getByName()` inside `SecurityRepository.inspectUrl()` with offline IPv4/IPv6 literal validation.
  - Declared launcher `<queries>` in `AndroidManifest.xml` for Android 11+ visibility without requesting `QUERY_ALL_PACKAGES`.
  - Updated `SentinelAudioManager` to retain `applicationContext` and promoted `androidx.security:security-crypto` from `1.1.0-alpha06` to stable `1.1.0`.
- **No Committed Credentials:** Verified `.gitignore` excludes `.env`, `debug.keystore`, and `local.properties`; release signing remains controlled strictly via `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` environment variables.

## PoC Verification

- Added automated regression checks in `app/src/test/java/com/example/AuditRegressionTest.kt` verifying:
  - CSV export formula escaping (`=CMD`, `+SUM`, `-2+3`, `@HYPERLINK`, `\t=1+1`), valid PDF header generation, and `FileProvider` `content://` share intent resolution without crashing.
  - OpenVPN `.ovpn` export path confinement when supplied traversal payloads (`../../pwn`, `../../../evil.host`).
  - Non-blocking IPv6 literal (`https://[2001:db8::1]/admin`), punycode/redirect classification, and API-safe `refreshDeviceSecurity()` execution.
- Reconciled `RfBandScannerTest` and verified the complete Gradle debug build (`:app:assembleDebug`), JUnit + Robolectric test suite (`:app:testDebugUnitTest`), and Android Lint (`:app:lintDebug`).
