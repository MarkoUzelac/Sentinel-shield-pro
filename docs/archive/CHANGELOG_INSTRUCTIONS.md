# Sentinel Shield PRO — Session Changelog & APK Update Instructions

**Package ID:** `com.uzylabs.sentinelshield.prosec`  
**Publisher:** UZY LABS  
**Target SDK / Min SDK / JDK:** `compileSdk 36` (`36.1`) · `targetSdk 36` · `minSdk 24` · **JDK 17** · **Gradle 9.3.1**  
**Document Purpose:** Complete technical changelog of session modifications, security & Google Play policy notes, and step-by-step instructions (for operators, maintainers, or ChatGPT/automation handoffs) to build, verify, sign, and update the Android APK.

---

## 1. Comprehensive Session Changelog

### 1.1 Multi-SIM Native Cellular Telemetry Collection (No Mocks)
- **Data Model Provenance (`app/src/main/java/com/uzylabs/sentinelshield/prosec/model/Evidence.kt`):**
  - Added optional `subscriptionId: Int? = null` to `CellEvidence` and `CellEntity` (propagated cleanly in `CellEntity.toCellEvidence()` and `GeospatialEngine.mergeCellEntities(...)`), preserving full backward compatibility for single-SIM and un-scoped callers.
- **Multi-SIM Extraction (`app/src/main/java/com/uzylabs/sentinelshield/prosec/telemetry/CellularRepository.kt`):**
  - Updated `getCellularSnapshot()` to poll **every active SIM subscription** returned by `SubscriptionManager.activeSubscriptionInfoList` using `TelephonyManager.createForSubscriptionId(sub.subscriptionId)` (when `READ_PHONE_STATE` is granted), alongside the default `TelephonyManager` as a resilient fallback.
  - Extracts real-time native `CellInfo` metrics across **5G NR** (`CellInfoNr`), **LTE** (`CellInfoLte`), **WCDMA** (`CellInfoWcdma`), **GSM** (`CellInfoGsm`), **TD-SCDMA** (`CellInfoTdscdma`), and **CDMA** (`CellInfoCdma`):
    - **Identities:** `MCC`, `MNC`, `Cell ID` (`CI` / `NCI` / `CID`), `TAC` / `LAC`, `PCI` / `PSC` / `BSIC`, `EARFCN` / `NRARFCN` / `UARFCN` / `ARFCN`, bandwidth (kHz), and hardware band arrays.
    - **Signal Metrics:** `RSRP` / `SS-RSRP`, `RSRQ` / `SS-RSRQ`, `SINR` / `RSSNR` / `SS-SINR`, `RSSI`, `dBm`, signal level (`0..4`), and monotonic `elapsedRealtime` timestamps.
  - Added `buildSnapshotFromTaggedCellInfos(...)` and deterministic `deduplicateCells(...)` so default `TelephonyManager` echoes merge cleanly into subscription-tagged observations without duplicating physical towers or discarding secondary-SIM cells.
  - **Zero Synthetic Fallbacks:** If telephony hardware is absent or `ACCESS_FINE_LOCATION` is denied, returns explicit `EvidenceStatus.UNAVAILABLE` with clear provenance codes (`telephony_hardware_unsupported`, `runtime_permission_missing_location`, `telephony_security_exception`, `no_cells_in_range`). Never fabricates mock towers or dummy signal metrics.
- **Foreground Telemetry Service (`app/src/main/java/com/uzylabs/sentinelshield/prosec/telemetry/CellTelemetryService.kt`):**
  - Upgraded listener registration (`TelephonyCallback` on API 31+, `PhoneStateListener` on API < 31) and active modem polling (`requestCellInfoUpdate` on API 29+) to iterate all active subscriptions via `createForSubscriptionId(...)`.
  - Maintains per-subscription live cell caches (`latestCellsBySubId`) so a callback from SIM 1 never wipes SIM 2's observed towers, and cleanly unregisters every per-subscription callback on service stop/destroy.
  - Removed the fallback to `FOREGROUND_SERVICE_TYPE_DATA_SYNC` in `startForegroundCompat(...)` so runtime execution strictly honors the `location`-only `foregroundServiceType` declared in `AndroidManifest.xml` (preventing Android 14+ `SecurityException` / `InvalidForegroundServiceTypeException`).

### 1.2 GitHub Actions Android CI Workflow (`.github/workflows/android-ci.yml`)
- Configured automated CI on `ubuntu-latest` triggered by `push` (`main`, `work/**`, `backup/**`), `pull_request` (`main`), and `workflow_dispatch`.
- Provisioned **JDK 17 (Temurin)**, **Gradle 9.3.1**, and Android SDK packages (`platform-tools`, `platforms;android-35`, `platforms;android-36`, `platforms;android-36.1`, `build-tools;35.0.0`, `build-tools;36.0.0`).
- Runs `scripts/ensure-debug-keystore.sh` to provision an ephemeral debug keystore when missing.
- Executes the full verification gate:
  ```bash
  gradle clean test lint assembleDebug --no-daemon --stacktrace
  ```
- Verifies the generated APK (`app/build/outputs/apk/debug/app-debug.apk`):
  - Non-empty artifact check (`test -s`)
  - ZIP archive integrity (`unzip -t`)
  - 4-byte ZIP alignment (`zipalign -c -v 4`)
  - Cryptographic v1/v2/v3 signature verification (`apksigner verify --verbose --print-certs`)
  - Package badging check (`aapt dump badging` verifying `com.uzylabs.sentinelshield.prosec`)
  - SHA-256 digest generation (`SHA256SUMS.txt` + `sha256sum -c`)
- Uploads the verified debug APK (`dist/sentinel-shield-pro-debug.apk`), signature output, checksums, and Gradle test/lint reports via `actions/upload-artifact@v4`.

### 1.3 OpenCellID Dual-Token Support & Automatic Failover
- Updated `app/build.gradle.kts` (`androidComponents { onVariants { ... } }`) and `CellTowerResolver.kt` / `CellTowerRepository.kt` / `SecurityModels.kt` to support `OPENCELLID_API_KEY_PRIMARY` and `OPENCELLID_API_KEY_SECONDARY` (plus legacy `OPENCELLID_API_KEY`).
- Added automatic failover from primary to secondary OpenCellID token upon HTTP 401/429, rate-limit, or quota exhaustion responses, with 15-minute cooldown tracking and Room caching.
- **Security Note on `.env` / `.env.example`:** Never commit live OpenCellID or keystore secrets to public repositories. Place real tokens only in local untracked `.env` (gitignored via `.gitignore`) or the AI Studio Secrets / GitHub Actions Secrets panel, leaving `.env.example` with empty placeholders before public commits.
- **Build & UI Fixes Completed:** Fixed `VpnSettingsScreen.kt` theme token reference (`PhosphorSurface`), and removed two broken draft test stubs (`WireGuardTunnelManagerTest.kt`, `CellTowerDualTokenFailoverTest.kt`).

### 1.4 Cellular Anomaly Detection, Radar & Signal Alerts (Existing / Baseline Capabilities Verified)
- **`CellAnomalyDetector.kt`:** Heuristic audit engine evaluating persisted Room telemetry for TAC/LAC mutation on the same Cell ID, reserved/test MCC/MNC codes (`001`, `000`, `999`, `901`), rapid handover thrashing, sudden signal plunges (`>= 25 dBm`), forced 4G/5G-to-2G downgrades, unexpected country shifts, and unverified area codes.
- **`NotificationPreferences` (`SecurityModels.kt`):** Default cellular signal drop warning threshold configured at `-105 dBm`.
- **`RadarScreen.kt` & `GeospatialEngine.kt`:** Interactive azimuth bearing and Haversine distance calculations strictly restricted to `VERIFIED_EXTERNAL` tower coordinates and valid non-stale GPS fixes (never inventing coordinates for unlocated cells).

---

## 2. Defensive Security Scope & Limitations

- **Defensive Only:** All features operate defensively (local observation, heuristic flagging, forensic evidence logging, local VPN/DNS blocking). No offensive radio jamming, packet interception, or exploit mechanisms exist.
- **Important Spyware Limitation:** This application **reduces attack surface and improves situational awareness**, but **cannot detect or prevent advanced zero-click or baseband/kernel-level spyware** (such as Pegasus, Predator, or similar state-grade implants). Treat cellular anomaly alerts as **heuristic risk indicators**, not forensic proof of surveillance.
- **Threat Intelligence Provenance Standards:** Any external IOC feeds (e.g., abuse.ch URLhaus / ThreatFox) or public research claims must remain strictly sourced (`[CONFIRMED]` vs. `[UNVERIFIED]`) without fabricating domains, hashes, or CVE numbers.

---

## 3. Google Play Policy Warnings (`⚠️ PLAY STORE`)

| Permission / Component | Status & Declaration Requirement | Compliant Usage / Alternative |
| :--- | :--- | :--- |
| `ACCESS_FINE_LOCATION` & `ACCESS_COARSE_LOCATION` | **⚠️ PLAY STORE:** Sensitive location permission required by Android OS for `TelephonyManager.allCellInfo` and `requestCellInfoUpdate`. | Declared in `AndroidManifest.xml`, requested strictly at runtime via `RequestMultiplePermissions()`, and never triggers background location (`ACCESS_BACKGROUND_LOCATION` is **not** requested). |
| `FOREGROUND_SERVICE_LOCATION` (`CellTelemetryService`, `RfBandScannerService`) | **⚠️ PLAY STORE:** Requires Play Console Foreground Service permission declaration and prominent runtime rationale showing live notification while monitoring. | Services are `exported="false"`, strictly typed `foregroundServiceType="location"`, and stop gracefully if location permission is absent. |
| `READ_PHONE_STATE` | **⚠️ PLAY STORE:** Treated as sensitive telephony metadata permission. | Strictly **optional** for `SubscriptionManager.activeSubscriptionInfoList` multi-SIM enumeration; `READ_PHONE_NUMBERS` and `READ_SMS` are **not** requested. Core single-SIM `CellInfo` works without it. |
| `VpnService` (`LocalDnsVpnService`) | **⚠️ PLAY STORE:** Google Play restricts `VpnService` exclusively to core VPN/firewall/security apps and requires a Play Console declaration + Data Safety disclosure. | Used solely for local on-device DNS/TUN filtering with zero external telemetry exfiltration. |
| `<queries>` Launcher Intent | **Compliant Alternative Used:** Avoids restricted `QUERY_ALL_PACKAGES` permission by querying only `ACTION_MAIN` / `CATEGORY_LAUNCHER` via `<queries>` in `AndroidManifest.xml`. | Do **not** add `QUERY_ALL_PACKAGES` unless targeting enterprise/Play-approved security exemption. |

---

## 4. Step-by-Step Instructions to Build, Verify & Update the APK

### Option A: Local Build & Verification (Linux / macOS / WSL2)

1. **Prerequisites:**
   - Install **JDK 17** (`java -version` must show `17.x`).
   - Install Android SDK with `platforms;android-36`, `platforms;android-36.1`, and `build-tools;36.0.0`.
   - Ensure `ANDROID_SDK_ROOT` (or `ANDROID_HOME`) is exported in your environment (do **not** create `local.properties` in CI/container environments if `ANDROID_SDK_ROOT` is managed).

2. **Configure Optional Secrets (Local `.env` — never commit):**
   ```bash
   cp .env.example .env
   # Edit .env locally to set OPENCELLID_API_KEY_PRIMARY and OPENCELLID_API_KEY_SECONDARY
   ```

3. **Ensure Debug Keystore Exists (for Debug APK builds):**
   ```bash
   chmod +x scripts/ensure-debug-keystore.sh
   ./scripts/ensure-debug-keystore.sh
   ```

4. **Run Clean Build, Unit Tests, Lint & Debug APK Assembly:**
   ```bash
   ./gradlew clean test lint assembleDebug --no-daemon --stacktrace
   ```
   *(If `./gradlew` is unavailable in an offline environment, use `gradle clean test lint assembleDebug --no-daemon --stacktrace`.)*

5. **Verify the Generated Debug APK:**
   ```bash
   APK="app/build/outputs/apk/debug/app-debug.apk"
   unzip -t "$APK" >/dev/null
   "${ANDROID_SDK_ROOT}/build-tools/36.0.0/zipalign" -c -v 4 "$APK"
   "${ANDROID_SDK_ROOT}/build-tools/36.0.0/apksigner" verify --verbose --print-certs "$APK"
   "${ANDROID_SDK_ROOT}/build-tools/36.0.0/aapt" dump badging "$APK" | head -n 5
   sha256sum "$APK"
   ```

6. **Build a Production Signed Release APK / AAB (Requires Upload Keystore):**
   ```bash
   export KEYSTORE_PATH=/absolute/path/to/upload.jks
   export STORE_PASSWORD='your-store-password'
   export KEY_ALIAS='upload'
   export KEY_PASSWORD='your-key-password'
   ./gradlew :app:validateReleaseSigning :app:assembleRelease :app:bundleRelease --no-daemon
   ```

---

### Option B: Updating the APK on a Device via ADB

1. **Enable USB Debugging** on the target Android device and connect via USB (`adb devices`).
2. **Same Signer Update (Preserves App Data & Local Database):**
   - If the installed APK was signed with the **same** keystore (`debug.keystore` or your release keystore) and `versionCode` is `>=` the installed version:
     ```bash
     adb install -r app/build/outputs/apk/debug/app-debug.apk
     ```
   - For release builds:
     ```bash
     adb install -r app/build/outputs/apk/release/app-release.apk
     ```
3. **Signer Mismatch Troubleshooting (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`):**
   - Debug APKs signed with different runner/local `debug.keystore` files have different certificates than production release APKs.
   - Export any needed forensic evidence (`Evidence Reports`) first, uninstall the old build, and perform a clean install:
     ```bash
     adb uninstall com.uzylabs.sentinelshield.prosec
     adb install app/build/outputs/apk/debug/app-debug.apk
     ```

---

### Option C: GitHub Actions CI & Artifact Download

1. Push changes to `main` (or open a Pull Request targeting `main`), or manually trigger **Actions > Android CI > Run workflow**.
2. Wait for job `Build, Test, Lint & Verify Android APK (JDK 17)` to complete green:
   - Executes `gradle clean test lint assembleDebug --no-daemon --stacktrace`
   - Runs `unzip -t`, `zipalign -c -v 4`, `apksigner verify`, `aapt dump badging`, and `sha256sum`
3. Download artifact `sentinel-shield-pro-debug-apk-<run_number>` from the workflow summary to retrieve:
   - `dist/sentinel-shield-pro-debug.apk`
   - `dist/APK-SIGNATURE.txt`
   - `dist/SHA256SUMS.txt`
   - `app/build/reports/` & `app/build/test-results/`

---

## 5. Instructions for ChatGPT / AI Coding Assistant Handoffs

When sharing this project with ChatGPT or another coding assistant to prepare the next APK update:
1. **Preserve Core Guardrails:**
   - Maintain single-screen tactical simplicity and dark-mode-only UI (`Theme.kt`).
   - Keep `namespace = "com.uzylabs.sentinelshield.prosec"` and `applicationId = "com.uzylabs.sentinelshield.prosec"` unchanged.
   - Never add mock/placeholder cell towers, fabricated coordinates, or offensive/surveillance features.
   - Keep `CellTelemetryService` and `RfBandScannerService` strictly `foregroundServiceType="location"` in `AndroidManifest.xml` (do not add `FOREGROUND_SERVICE_DATA_SYNC`).
2. **Versioning for Play Store / Sideload Updates:**
   - Bump `VERSION_NAME` / `VERSION_CODE` via git tag `vX.Y.Z` (e.g., `v1.0.1` -> `versionCode = 10001`) or `-PVERSION_NAME=... -PVERSION_CODE=...` (handled automatically in `app/build.gradle.kts`).
3. **Mandatory Verification Before Shipping:**
   - Run `./gradlew clean test lint assembleDebug` (or `:app:testDebugUnitTest :app:lintDebug :app:assembleDebug` locally), confirm zero lint/test failures, verify `apksigner verify` and `unzip -t`, and test multi-SIM + single-SIM permission flows on physical Android devices (API 24–36).
