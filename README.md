<p align="center">
  <img src="docs/assets/sentinel_hero_banner.jpg" alt="Sentinel Shield PRO Tactical Banner" width="100%" />
</p>

<h1 align="center">SENTINEL SHIELD PRO</h1>

<p align="center">
  <strong>Professional Android Security Operations, Cellular Intelligence, RF Radar, Geospatial Mapping &amp; Encrypted VPN Suite</strong>
</p>

<p align="center">
  <img alt="Android" src="https://img.shields.io/badge/Platform-Android%20(API%2024--36)-3DDC84?logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-4285F4?logo=jetpackcompose&logoColor=white" />
  <img alt="MapLibre" src="https://img.shields.io/badge/Maps-MapLibre%20GL%20%2B%20EOX%20Sentinel--2-00E5FF" />
  <img alt="WireGuard" src="https://img.shields.io/badge/VPN-WireGuard%20Tunnel-88171A" />
  <img alt="Firebase AI Logic" src="https://img.shields.io/badge/AI-Firebase%20AI%20Logic%20%2B%20App%20Check-FFCA28" />
</p>

---

## 📲 Download Sentinel Shield PRO

**Current status: production release not yet created.** The application ID is `com.uzylabs.sentinelshield.prosec`. TEST and debug APKs are installable evaluation builds signed with an ephemeral debug keystore. They are not a production-signed package.

- **TEST build:** [Test build workflow](.github/workflows/test-build.yml) uploads the installable TEST APK on pull requests and on `main`.
- **TEST build instructions:** [TEST build and signing policy](docs/TEST_BUILD.md)
- **Production GitHub Releases:** [View published releases](https://github.com/MarkoUzelac/Sentinel-shield-pro/releases) — no production release is currently published.
- **Android CI:** [Build, tests and lint workflow](.github/workflows/android-ci.yml)
- **Production signing:** [Set the release secrets from a phone](docs/RELEASE_SIGNING_SETUP.md) and [strict signed production release](.github/workflows/release.yml)

The TEST workflow verifies package identity `com.uzylabs.sentinelshield.prosec`, version metadata, APK ZIP alignment and APK signature with Android `apksigner`; it also runs unit tests and Android lint. Debug signing is not the production signing identity and does not guarantee update compatibility with a production-signed installation or debug builds from another runner.

For UI references, see the [repository screenshots](docs/screenshots/), including the [dashboard](docs/screenshots/screenshot_4_dashboard.png).

### ⚙️ Android Compatibility
- **Minimum OS:** Android 7.0 Nougat (API Level 24)
- **Target OS:** Android 16 Baklava / Android 15 Vanilla Ice Cream (API Level 36)
- **Architecture Support:** `arm64-v8a`, `armeabi-v7a`, `x86_64`

---

## Security Research & Threat Landscape

For the extended threat model, specialist forensic references, cellular-surveillance indicators, OSINT resources, privacy considerations, and jurisdiction-aware legal references, see the [Mobile Security Threat Landscape & Defensive Research Appendix](docs/SECURITY_THREAT_LANDSCAPE.md).

This appendix distinguishes directly observed Android telemetry from heuristic indicators and external forensic methods. It does not claim that Sentinel Shield PRO detects every spyware family, IMSI catcher, SS7/Diameter attack, or state-surveillance capability.
---

## A. Product Overview

### What Sentinel Shield PRO Is
**Sentinel Shield PRO** is a professional-grade native Android security operations, cellular threat detection, and RF intelligence application. Designed for privacy-conscious individuals, mobile security researchers, field auditors, and professionals requiring deep visibility into their device's radio and network environment, Sentinel Shield PRO provides real-time monitoring across cellular towers, Wi-Fi networks, Bluetooth Low Energy (BLE) beacons, GNSS satellite constellations, and encrypted virtual private network (VPN) tunnels.

### What Problem It Solves
Modern smartphones constantly communicate with cellular base stations, Wi-Fi access points, Bluetooth peripherals, and network gateways. Without specialized tools, users remain blind to potential surveillance risks, unencrypted network sniffing, unauthorized tracking beacons, rogue cellular base stations (IMSI catchers), and insecure legacy radio handovers (such as unexpected 2G fallbacks). Sentinel Shield PRO aggregates these disparate data streams into a unified Security Operations Center (SOC) dashboard.

### Who Should Use It
- Privacy advocates and security-conscious mobile users.
- Field engineers and auditors monitoring wireless spectrum integrity.
- Researchers analyzing mobile network connections and device telemetry.
- Anyone seeking transparent, verifiable insight into their Android device's ambient connectivity.

### What Devices It Supports
Sentinel Shield PRO runs on smartphones, foldables, and tablets running Android 7.0 (API 24) through Android 16 (API 36). Due to varying hardware manufacturer implementations and Android permission security models, certain telemetry parameters (such as advanced cell neighbor measurements or raw C/N0 satellite data) may vary across device models.

### What Types of Security and Network Information It Provides
- **Cellular Intelligence:** Serving cell identity, multi-generation technology (`5G NR`, `LTE`, `WCDMA`, `GSM`, `CDMA`), MCC/MNC codes, Area Codes (TAC/LAC), Physical Cell IDs (PCI), and signal metrics (`RSRP`, `RSRQ`, `RSSI`, `SINR`).
- **RF Radar & Geospatial Mapping:** Live 360-degree radar visualization and MapLibre OpenGL vector maps displaying serving towers, neighboring cells, GPS precision rings, and OpenCellID database records.
- **Wireless & Bluetooth Proximity:** Wi-Fi SSID/BSSID link security evaluation and BLE beacon discovery with RSSI tracking.
- **Encrypted VPN & Network Audit:** WireGuard tunnel management, public IP leak diagnostics, connection transport checks, and bandwidth speed benchmarks.
- **AI Security Analysis:** Streaming security posture evaluations powered by Firebase AI Logic.

### Why Real-Device Telemetry Matters
Simulated or mock security applications provide false reassurance by generating fictitious data. Sentinel Shield PRO relies exclusively on direct Android system APIs and hardware radio measurements. If a sensor or permission is restricted, the application explicitly reports the state as `UNAVAILABLE` or `UNVERIFIED` rather than fabricating data.

### Limitations and Responsible Use
Sentinel Shield PRO is a security-awareness and diagnostic tool. **It is not a guarantee against every form of surveillance, malware, or cyberattack.** 
- Without root privileges, specialized baseband hardware, or kernel-level inspection, a non-rooted consumer Android application cannot independently verify cryptographic proof for every cellular base station or intercept all sophisticated zero-click exploits.
- **Anomaly Detection Disclaimer:** Heuristic findings (such as rapid handover thrashing, tracking area mutations, or sudden signal drops) indicate potential radio anomalies or environmental interference—**they are not automatically confirmed proof of malicious surveillance or attacks.** Users should interpret findings as investigative indicators requiring contextual verification.

---

## B. Main Dashboard — Complete User Guide

The **Dashboard** serves as the primary command center (SOC) upon launching Sentinel Shield PRO. It provides an immediate, high-level overview of device security posture across all telemetry domains.

### Visible Cards & Indicators
1. **System Status Header:** Displays active monitoring status, telemetry refresh timestamp, and a quick toggle to start or stop background monitoring services.
2. **Cellular Overview Card:** Summarizes current connection status (`LTE`, `5G`, `GSM`, etc.), operator MCC/MNC, serving Cell ID, and signal strength in dBm with a color-coded status badge. Tapping this card navigates directly to **Cell Towers / Stream**.
3. **RF Radar Quick Preview Card:** Displays a live indicator of nearby radio observations and radar targets. Tapping navigates to the **Radar** screen.
4. **Network & VPN Security Card:** Shows current transport encryption state (Wi-Fi/Cellular) and active VPN tunnel status. Tapping navigates to **Network Audit** or **VPN Center**.
5. **Threat & Anomaly Assessment Card:** Summarizes recent security findings, device integrity status, and AI analysis prompts. Tapping navigates to the **Threat Center**.

### Action Buttons & Controls
- **REFRESH Button:** Triggers an immediate full telemetry refresh across telephony, Wi-Fi, BLE, location, and network collector modules.
- **START / STOP SERVICE:** Controls the battery-optimized foreground telemetry monitoring service.
- **Quick Jump Buttons:** Navigation shortcuts leading to Towers, Radar, Map, Network, and Security screens.

---

## C. Complete Screen-by-Screen Documentation

### 1. Dashboard
- **Purpose:** Centralized command center and system overview.
- **Elements:** Status header, cellular summary card, radar preview, network/VPN status, threat card, refresh button, foreground service toggle.
- **Data Origin:** Aggregated state flows from all active collectors and repositories.
- **Permissions:** `ACCESS_FINE_LOCATION` for CellInfo; `READ_PHONE_STATE` is optional for SIM/subscription metadata and telephony listener callbacks.

### 2. Security Center (Threat Center)
- **Purpose:** Inspects security events, device integrity anomalies, and AI security analysis.
- **Elements:** Active security event list, severity badges (`INFO`, `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`), link inspection tool, and **Analyze with Gemini** AI button.
- **Data Origin:** `ThreatEngine` and `SecurityRepository` evaluating live hardware snapshots.
- **Permissions:** None additional (uses active telemetry).

### 3. Cellular Telemetry & Stream
- **Purpose:** Real-time stream of raw cellular telemetry events captured by the monitoring service.
- **Elements:** Live scrolling list of cell observations, timestamps, signal levels, technology badges, and database record counters.
- **Data Origin:** Room database (`cell_telemetry` table) populated by `CellTelemetryService` and `CellTelemetryWorker`.
- **Permissions:** `ACCESS_FINE_LOCATION` for CellInfo polling; `READ_PHONE_STATE` is optional for SIM/subscription metadata and event-driven telephony listener callbacks.

### 4. Cell Towers
- **Purpose:** Detailed inspection of serving and neighboring cell tower parameters.
- **Elements:** Serving tower panel, neighbor list, OpenCellID cache status, and coordinate resolution indicators.
- **Data Origin:** Android `TelephonyManager.getAllCellInfo()` and OpenCellID database cache.
- **Hardware requirement:** Android 13+ (API 33+) must expose `FEATURE_TELEPHONY_RADIO_ACCESS`. On Android 7–12 (API 24–32), the app checks the legacy `FEATURE_TELEPHONY` capability because the radio-access feature flag was introduced in API 33. Devices without the applicable telephony capability cannot provide CellInfo; the app reports hardware unsupported rather than asking for extra permissions.
- **Permissions:** `ACCESS_FINE_LOCATION` for CellInfo; `READ_PHONE_STATE` is optional for SIM/subscription metadata and event-driven telephony listener callbacks.

### 5. Signal Intelligence
- **Purpose:** Deep technical breakdown of radio signal propagation metrics.
- **Elements:** RSRP, RSRQ, RSSI, SINR, channel frequency (EARFCN / NRARFCN) displays, and signal quality meters.
- **Data Origin:** Android telephony signal strength APIs.
- **Permissions:** `ACCESS_FINE_LOCATION` for CellInfo; `READ_PHONE_STATE` is optional for SIM/subscription metadata and event-driven telephony listener callbacks.

### 6. Tactical Map
- **Purpose:** OpenGL vector map displaying device GPS position, cellular towers, and proximity overlays.
- **Elements:** MapLibre interactive map, layer toggles (Cellular, GPS Ring, Range Rings, BLE, Verified Towers), style selector (Dark Matrix, Street OSM, Satellite).
- **Data Origin:** Device GPS location and local tower database.
- **Permissions:** `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`.

### 7. Sentinel Radar
- **Purpose:** 360-degree tactical radar display visualizing nearby cellular towers and BLE devices relative to device heading.
- **Elements:** Circular radar sweep animation, target blips categorized by signal strength and category, filter chips (`ALL`, `CELL`, `BLE`), and target detail card.
- **Data Origin:** Active cellular and BLE scanner collections combined with orientation sensors.
- **Permissions:** `ACCESS_FINE_LOCATION`, `BLUETOOTH_SCAN`.

### 8. GNSS Monitor
- **Purpose:** Satellite constellation tracking and precision diagnostics.
- **Elements:** Satellite count by constellation (GPS, GLONASS, Galileo, BeiDou), C/N0 signal-to-noise ratio bars, fix status indicator.
- **Data Origin:** Android `GnssStatus` API via `LocationCollector`.
- **Permissions:** `ACCESS_FINE_LOCATION`.

### 9. Wi-Fi Analysis
- **Purpose:** Audit connected Wi-Fi network security and nearby wireless access points.
- **Elements:** Connected SSID/BSSID, link speed, frequency, encryption type (WPA2/WPA3 vs. Open/WEP), and nearby scan results.
- **Data Origin:** Android `WifiManager` and connectivity manager.
- **Permissions:** `ACCESS_WIFI_STATE`; `ACCESS_FINE_LOCATION` is required for nearby Wi-Fi scan results. The collector does not request `CHANGE_WIFI_STATE`.

### 10. BLE Discovery
- **Purpose:** Scan and log nearby Bluetooth Low Energy devices and tracking beacons.
- **Elements:** Discovered BLE device list, MAC/identifier, RSSI signal strength, last seen timestamp, clear history button, scan control.
- **Data Origin:** Android `BluetoothLeScanner` persisted to Room (`nearby_devices` table).
- **Permissions:** `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`, `ACCESS_FINE_LOCATION`.

### 11. Network Audit & Speed Test
- **Purpose:** Verify internet connectivity, public IP address, TLS/DNS health, and downlink/uplink bandwidth.
- **Elements:** Transport status, public IP diagnostic card, connection latency indicator, and **Run Speed Test** benchmark button.
- **Data Origin:** HTTPS socket probes and speed test engine.
- **Permissions:** `INTERNET`, `ACCESS_NETWORK_STATE`.

### 12. VPN Center (WireGuard)
- **Purpose:** Manage and connect to encrypted WireGuard VPN tunnels.
- **Elements:** Tunnel status (`DISCONNECTED`, `CONNECTING`, `CONNECTED`), Rx/Tx byte counters, handshake timestamps, connect/disconnect buttons, and Cloudflare WARP auto-provisioning.
- **Data Origin:** `com.wireguard.android.backend.GoBackend` and Android `VpnService`.
- **Permissions:** `BIND_VPN_SERVICE`, `INTERNET`.

### 13. OpenVPN Directory (VPN Gate)
- **Purpose:** Browse and export volunteer OpenVPN relay profiles from the VPN Gate directory.
- **Elements:** Public OpenVPN server list, ping latency, country flags, protocol (`UDP`/`TCP`), and **Export .OVPN Profile** button.
- **Data Origin:** Public VPN Gate API (`vpngate.net/api/iphone/`).
- **Permissions:** `INTERNET`.

### 14. Evidence Reports & Export
- **Purpose:** Comprehensive searchable audit trail of all captured security and telemetry events.
- **Elements:** Filterable log list by domain (`CELLULAR`, `WIFI`, `BLE`, `NETWORK`, `SECURITY`), search bar, delete buttons, **Export CSV**, and **Export PDF** report actions.
- **Data Origin:** Room database (`evidence_logs` table).
- **Permissions:** Storage / FileProvider access.

### 15. Audio & Alert Settings
- **Purpose:** Configure synthesized sound effects, haptic vibration, voice synthesis, and category alert toggles.
- **Elements:** Master audio switch, alert volume slider, haptic vibration toggle, voice synthesis (TTS) toggle, category alert switches, and interactive 8-effect live sound preview audition pad.
- **Data Store:** Android DataStore (`sentinel_audio_prefs`).
- **Permissions:** None.

### 16. Notification Settings
- **Purpose:** Configure 5-channel real-time notification preferences, severity thresholds, and quiet hours.
- **Elements:** Category notification toggles, minimum severity filter dropdown, quiet hours time selector, and **Send Test Notification** diagnostic button.
- **Data Store:** Android DataStore (`sentinel_notification_prefs`).
- **Permissions:** Optional `POST_NOTIFICATIONS` (Android 13+); denying it hides notifications from the drawer but does not prevent foreground-service launch.

### 17. Permission Setup Wizard
- **Purpose:** Guided walkthrough for granting necessary Android permissions and VPN consent.
- **Elements:** Step-by-step permission cards, status indicators, grant action buttons, and navigation continue buttons.
- **Permissions:** All required runtime permissions.

---

## D. Cellular Intelligence — Detailed Explanation

Sentinel Shield PRO extracts radio telemetry across supported cellular generations: **5G NR (New Radio)**, **LTE (4G)**, **WCDMA (3G)**, **GSM (2G)**, and **CDMA**.

### Field Reference & Interpretation
- **MCC (Mobile Country Code):** 3-digit code identifying the country of the mobile network operator (e.g., `219` for Croatia, `310` for USA). *Note: Test MCCs like `001` or `999` are flagged as critical anomalies.*
- **MNC (Mobile Network Code):** 2 or 3-digit code identifying the specific mobile network operator within a country.
- **Cell ID (CI / NCI):** Unique numeric identifier of the specific cellular antenna sector handling the device connection.
- **TAC / LAC (Tracking Area Code / Location Area Code):** Identifies a group of base stations forming a tracking area. Frequent tracking area mutations on the same Cell ID indicate potential rogue base station cloning.
- **PCI (Physical Cell ID):** Numeric identifier distinguishing LTE/5G cells on the same frequency channel.
- **EARFCN / NRARFCN:** E-UTRA / NR Absolute Radio Frequency Channel Number representing the operating radio frequency band.
- **RSRP (Reference Signal Received Power):** Primary LTE signal power metric measured in dBm (typically ranging from -44 dBm [excellent] to -140 dBm [dead zone]).
- **RSRQ (Reference Signal Received Quality):** Measures signal quality incorporating interference (ranges from roughly -3 dB [excellent] to -20 dB [poor]).
- **RSSI (Received Signal Strength Indicator):** Total received power including noise and interference.
- **SINR (Signal-to-Interference-plus-Noise Ratio):** Ratio of useful signal power to background interference power in dB. Higher positive values indicate clean connections.

---

## E. Tactical Map and Cell Tower Information

The **Tactical Map** combines device GPS positioning with cellular tower markers and external database enrichment.
- **Direct GPS Location:** Obtained via device GNSS hardware with real-time accuracy radius rendering.
- **Cellular Tower Markers:** Placed on the map based on device observation and cached OpenCellID records.
- **Important Distinction:** Tower coordinates retrieved from external databases (OpenCellID) represent estimated historical positions associated with a cell tower ID—**they do not guarantee the live, exact physical coordinates of a mobile transmitter.**

---

## F. Sentinel Radar and Threat Center

- **Radar Visualization:** 360-degree polar sweep rendering nearby cellular towers and BLE devices relative to compass heading.
- **Threat Center:** Evaluates telemetry against heuristic rule sets. When an anomaly (such as forced 2G downgrade or rapid handover thrashing) occurs, the system logs an evidence entry, triggers M3 audio/haptic feedback, and displays contextual recommendations.
- **Responsible Interpretation:** Heuristics are diagnostic indicators—never definitive proof of targeted attacks.

---

## G. Wi-Fi Intelligence

Audits connected networks and nearby access points (`SSID`, `BSSID`, `RSSI`, frequency, channel, encryption). Due to Android system privacy restrictions, Wi-Fi scanning frequency is throttled by the OS to prevent background tracking.

---

## H. Bluetooth and BLE Discovery

Scans for advertising BLE devices and tracking beacons (`RSSI`, MAC address, last seen). Discovering a Bluetooth advertisement indicates a nearby broadcasting device but **does not automatically identify its owner or prove malicious intent**.

---

## I. Network Audit and Speed Test

Performs HTTPS connectivity probes, public IP lookups, and TCP latency checks. The **Speed Test** engine executes multi-stream socket downloads and uploads to measure bandwidth. All external test servers are clearly disclosed in network audit screens.

---

## J. VPN Center and WireGuard

Manages secure WireGuard tunnels. 
- **Auto-Provisioning:** Automatically generates on-device Curve25519 keypairs and connects via secure GoBackend.
- **Security Boundary:** A VPN encrypts egress traffic traversing untrusted local networks but **does not make the user anonymous** or prevent service-level application tracking.

---

## K. Evidence Reports and History

Maintains a searchable SQLite/Room database (`evidence_logs`) capturing all telemetry findings, timestamps, confidence ratings, and verification statuses. Supports one-tap CSV and PDF report export.

---

## L. Notifications

Features a 5-channel real-time notification engine categorized by severity (`CRITICAL_SECURITY`, `NETWORK_ANOMALIES`, `CELLULAR_CHANGES`, `DEVICE_SECURITY`, `SYSTEM_STATUS`). Supports quiet hours and severity filtering.

---

## M. Android Permissions and Privacy

| Permission | Why It Is Needed | Feature Using It | What Happens If Denied |
| :--- | :--- | :--- | :--- |
| `ACCESS_FINE_LOCATION` | Required for Android CellInfo requests, GNSS/location, and nearby Wi-Fi scan results. | Cellular Intelligence, Tactical Map, GNSS Monitor, Wi-Fi Analysis | CellInfo, GNSS/location, and nearby Wi-Fi scan results become unavailable. |
| `ACCESS_COARSE_LOCATION` | Approximate location fallback for general location display. It is not sufficient for CellInfo or precise tower positioning. | Approximate map/location display | Approximate-only access leaves CellInfo and precise GNSS/tower features unavailable. |
| `READ_PHONE_STATE` | Optional for SIM/subscription metadata and TelephonyCallback/PhoneStateListener registration; it is not the gate for direct CellInfo retrieval. | SIM details, subscription metadata, event-driven telephony callbacks | SIM/subscription details and event-driven listener updates are unavailable; direct CellInfo polling can still run with `ACCESS_FINE_LOCATION` on supported radio hardware. |
| `BLUETOOTH_SCAN` | Discover nearby Bluetooth Low Energy devices and beacons. | BLE Discovery, Radar BLE layer | Nearby Bluetooth device discovery is disabled. |
| `BLUETOOTH_CONNECT` | Read permitted information about connected Bluetooth devices on Android 12+. | BLE Discovery | Connected-device metadata is unavailable where the OS requires this permission. |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` | Legacy Bluetooth compatibility permissions, limited to Android 11 (API 30) and lower by `maxSdkVersion`. | Legacy BLE discovery | Not used on Android 12+; replaced by `BLUETOOTH_SCAN` and `BLUETOOTH_CONNECT`. |
| `ACCESS_WIFI_STATE` | Read Wi-Fi adapter and connected-network state. | Wi-Fi Analysis | Connected Wi-Fi telemetry is unavailable. |
| `ACCESS_NETWORK_STATE` | Read active network connectivity and transport state. | Network Audit, VPN status | Network connectivity diagnostics become unavailable. |

| `FOREGROUND_SERVICE` | Normal manifest permission required to launch foreground services. | CellTelemetryService, RfBandScannerService | Continuous foreground telemetry cannot start. |
| `FOREGROUND_SERVICE_LOCATION` | Normal manifest permission for the location foreground-service type. | CellTelemetryService, RfBandScannerService | Android blocks location-type foreground-service promotion. |
| `VIBRATE` | Enables haptic feedback for configured alerts and controls. | Haptic alert engine | Haptic feedback is unavailable; visual/local logging remains. |
| `POST_NOTIFICATIONS` | Optional permission for security alerts and visible foreground-service notifications (Android 13+). It is not required to launch a foreground service. | Notification Engine | Alerts and FGS notifications are hidden from the notification drawer; Android still shows foreground-service notices in Task Manager. |
| `INTERNET` | Perform network audits, map tile loading, and VPN tunneling. | Network Audit, Map, VPN Center | Online features and map tile downloads are paused. |

---

## N. Information Sources and External Providers

1. **Android Framework Telephony APIs (`TelephonyManager`, `CellInfo`):** Primary source for live cellular telemetry.
2. **Android Location & Sensor APIs (`LocationManager`, `SensorManager`):** GPS positioning and compass heading.
3. **OpenCellID API & Local Cache:** Crowd-sourced cell tower coordinate enrichment.
4. **MapLibre & EOX Sentinel-2 / OpenStreetMap:** Vector map rendering and raster map tiles.
5. **Cloudflare WARP & VPN Gate:** Encrypted tunnel registration and public volunteer OpenVPN directory.

---

## O. Technologies and Tools Used
- **Kotlin & Jetpack Compose (M3):** Modern native Android UI development.
- **Android Room & DataStore:** Secure local database and preference persistence.
- **WireGuard GoBackend:** High-performance userspace VPN tunneling.
- **MapLibre GL Android:** OpenGL-accelerated vector mapping.
- **Firebase AI Logic:** Cloud AI security analysis powered by Gemini.

---

## P. Installation and First Launch
1. For evaluation, open the [verified TEST workflow run](https://github.com/MarkoUzelac/Sentinel-shield-pro/actions/runs/48494910194), download the `sentinel-shield-test-6` Actions artifact, and extract the APK.
2. Install the TEST APK on a test device or emulator (API 24–36). Android may ask you to allow the browser/file manager to install unknown apps.
3. This APK is debug-signed. Do not expect it to update an existing production-signed installation. Do not uninstall a production app just to test this build unless its data is backed up and you accept the consequences.
4. Complete the **Permission Setup Wizard** on first launch and review each permission before granting it.
5. Tap **Start Monitoring** on the Dashboard.

---

## Q. Troubleshooting
- **Missing Cell ID:** Ensure `ACCESS_FINE_LOCATION` is granted and Android Location Services are turned on. The device must also expose `FEATURE_TELEPHONY_RADIO_ACCESS`; without that hardware capability, Android cannot provide CellInfo and the app reports `telephony_radio_access_unsupported`. A missing SIM/phone-state permission alone must not block direct CellInfo polling.
- **Wi-Fi Scan Empty:** Android throttles background Wi-Fi scans. Ensure Wi-Fi is enabled and location permissions are active.
- **VPN Connection Fails:** Verify internet connectivity or switch VPN protocols in the VPN Center settings.

---

## R. Frequently Asked Questions
- **Does Sentinel Shield PRO require root?** No. It operates entirely within standard non-root Android APIs.
- **Does it work offline?** Yes, local cellular intelligence, radar, and local map caches function offline. Map tile streaming and AI analysis require internet access.
- **Does it send personal data to external servers?** No personal user data is transmitted. Telemetry data remains stored locally on-device in the Room database.

---

## S. Limitations and Responsible Use
Sentinel Shield PRO is an advanced security-awareness tool. It cannot prevent hardware-level baseband exploits or guarantee 100% detection of sophisticated IMSI catchers without specialized federal radio interception hardware.

---

## T. Support and Access Requests
For bug reports, feature requests, or documentation inquiries, please open an issue in the official GitHub repository:
- **Repository:** [https://github.com/MarkoUzelac/Sentinel-shield-pro](https://github.com/MarkoUzelac/Sentinel-shield-pro)

---

## Integration configuration

See [Firebase and OpenCellID integration requirements](docs/FIREBASE_OPENCELLID_INTEGRATION.md) and the [App Check protected Cloudflare Worker design](docs/OPENCELLID_WORKER.md). Firebase release builds require both FIREBASE_RECAPTCHA_SITE_KEY and FIREBASE_CONFIG_JSON; CI and TEST builds remain buildable without Firebase configuration.

**Privacy default:** external OpenCellID lookups are disabled until the user explicitly enables the external tower lookup switch in Settings. After opt-in, the app may send MCC, MNC, TAC/LAC, Cell ID and radio technology to the App Check-protected Worker/OpenCellID to resolve estimated tower coordinates. Device GPS coordinates and SIM/subscriber identifiers are not sent in this lookup payload. The user can revoke consent at any time; previously cached tower records remain local.

The OpenCellID credential is stored as a Cloudflare Worker secret, not embedded in the APK. Worker deployment requires a successful GitHub Actions run and valid repository secrets; do not trigger deployment from the recovery branch.

## U. Version and Release Information
- **Application Version:** 1.0.0 (versionCode 1)
- **Current verified artifact:** none yet for this package ID. The TEST workflow on `main` publishes the debug APK artifact. It is not a production release.
- **Application ID:** `com.uzylabs.sentinelshield.prosec`
- **Supported Android Versions:** Android 7.0 (API 24) through Android 16 (API 36)
- **License:** See the repository `LICENSE` file for the applicable project license.

---

## V. Build

Firebase AI Logic is **optional**. The app compiles and the on-device telemetry, radar, map, and VPN features run without `app/google-services.json`. The Google Services plugin uses `MissingGoogleServicesStrategy.WARN` (see `app/build.gradle.kts` and `googleServices.missing.passthrough` in `gradle.properties`), so a missing JSON file does not fail the build. AI analysis needs a real file: copy `app/google-services.json.example` to `app/google-services.json` and replace the placeholders. Do not commit `google-services.json`. CI prints a notice when the file is absent.

Requirements: JDK 17, Android SDK platform 36, build-tools 36.0.0.

```bash
# Debug APK. If debug.keystore is missing, CI creates an ephemeral one.
# Locally, a missing file uses the Android Gradle debug signing config.
./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest

# Signed release. The keystore stays outside the repository.
export KEYSTORE_PATH="$PWD/upload.jks"   # not committed
export STORE_PASSWORD="..."
export KEY_ALIAS="sentinelshieldpro-release"
export KEY_PASSWORD="..."
./gradlew :app:assembleRelease :app:bundleRelease
```

`versionName` and `versionCode` come from `-PVERSION_NAME` / `-PVERSION_CODE` or the same environment variables (what release CI sets from the `vX.Y.Z` tag). If those are unset, the build uses the nearest git tag `vX.Y.Z`. With no tag and no properties, the fallback is `versionName` `1.0.0` and `versionCode` `1`.

The repository has two separate build tracks:

- **TEST:** [`.github/workflows/test-build.yml`](.github/workflows/test-build.yml) builds the installable debug variant without production secrets, runs unit tests and lint, validates package/version and debug status, checks ZIP alignment and APK signature with `apksigner`, and uploads the APK, checksum, metadata and reports as a GitHub Actions artifact. Android CI and CodeQL do the same for the debug keystore: if `debug.keystore` is missing they generate an ephemeral one and do not commit it.
- **PRODUCTION:** [`.github/workflows/release.yml`](.github/workflows/release.yml) runs only on `v*` tags and on a manual workflow dispatch. It is fail-closed. It requires the owner-managed secrets `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`, plus the non-secret `PRODUCTION_CERT_SHA256` Actions variable. It does not fall back to a debug APK, and it does not run on ordinary pushes or pull requests.

Do not substitute the Android debug certificate fingerprint for `PRODUCTION_CERT_SHA256`. Never commit keystore files, private keys or passwords. A signed release stays blocked until those secrets and the variable are set. The phone-browser steps are in [release signing setup](docs/RELEASE_SIGNING_SETUP.md).

See [TEST build and signing policy](docs/TEST_BUILD.md) and [verification notes](VERIFICATION.md). CodeQL is [`.github/workflows/codeql.yml`](.github/workflows/codeql.yml). It builds only `:app:assembleDebug`, does not call release signing, and uploads the SARIF file as a private Actions artifact instead of GitHub code scanning.
