<p align="center">
  <img src="docs/assets/sentinel_hero_banner.jpg" alt="Sentinel Shield PRO Tactical Banner" width="100%" />
</p>

<h1 align="center">SENTINEL SHIELD PRO</h1>

<p align="center">
  <strong>Evidence-First Native Android Cellular Intelligence, Tactical RF Radar, Geospatial Mapping &amp; Encrypted WireGuard VPN Suite</strong>
</p>

<p align="center">
  <img alt="Android" src="https://img.shields.io/badge/Platform-Android%20(API%2024--36)-3DDC84?logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-4285F4?logo=jetpackcompose&logoColor=white" />
  <img alt="MapLibre" src="https://img.shields.io/badge/Maps-MapLibre%20GL%20%2B%20EOX%20Sentinel--2-00E5FF" />
  <img alt="WireGuard" src="https://img.shields.io/badge/VPN-WireGuard%20GoBackend-88171A" />
  <img alt="Firebase AI Logic" src="https://img.shields.io/badge/AI-Firebase%20AI%20Logic%20%2B%20App%20Check-FFCA28" />
</p>

---

## Overview

**Sentinel Shield PRO** is a production-grade native Android security operations and RF telemetry platform built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room**, **MapLibre GL**, **WireGuard GoBackend**, and **Firebase AI Logic**.

Every subsystem follows an **Evidence-First Engineering Doctrine**:
- **Zero Synthetic Telemetry:** Never fabricates cellular observations, tower coordinates, satellite counts, threat alerts, or VPN handshakes. Missing or restricted hardware values surface transparently as `UNAVAILABLE` or `UNVERIFIED`.
- **Clean Secret Management:** Third-party API keys (`OPENCELLID_API_KEY`) flow through `.env` / Secrets Gradle Plugin (`BuildConfig`), while Gemini security intelligence authenticates keyless via **Firebase AI Logic (`Firebase.ai`) + Firebase App Check**.
- **Privacy & Storage Hardening:** WireGuard `.conf` profiles are stored exclusively inside Android Keystore-backed `EncryptedSharedPreferences` (or volatile session memory if Keystore is unavailable — never plaintext XML on disk), with sensitive stores excluded from Android Auto Backup and cloud extraction rules.

---

## Key Capabilities

### 1. Cellular & RF Intelligence (`TelephonyManager` + Room Persistence)
- Multi-generation cellular extraction across **5G NR**, **LTE**, **WCDMA**, **GSM**, and **CDMA** (`CellInfo`, `SignalStrength`, `ServiceState`, `TelephonyDisplayInfo`).
- **Evidence Freshness Engine:** Monotonic elapsed-realtime comparison with a 5-minute TTL separating live, stale, and unverified radio readings.
- **Persistent Telemetry Stream (`CellTelemetryService`):** Battery-adaptive Foreground Service (`location|dataSync` with Android 15+ `onTimeout()` lifecycle compliance) persisting observations to **Room** (`AppDatabase` / `CellRepository`) and exposed reactively via `CellViewModel` & `CellTelemetryScreen`.
- **15-Minute Periodic Backup:** Battery-constrained `WorkManager` verification (`CellTelemetryWorker`).

### 2. MapLibre Tactical Map & Satellite Imagery
- Native interactive **MapLibre GL (`org.maplibre.gl:android-sdk-opengl`)** rendering with three basemaps:
  - **Phosphor Dark Matrix** (OSM raster with dark matrix CSS/raster shader)
  - **OpenStreetMap Street** (`tile.openstreetmap.org`)
  - **Satellite Imagery** defaulting to **MapLibre's official EOX Sentinel-2 Cloudless** layer (`tiles.maps.eox.at`) with one-tap switch to **Esri World Imagery** — zero API key or URL text box required.
- Dedicated GeoJSON overlays for **GPS accuracy radius**, **live RF cells**, **OpenCellID verified towers** (`BuildConfig.OPENCELLID_API_KEY` + Room cache + CC BY-SA 4.0 provenance), **BLE RSSI devices**, and **Wi-Fi APs**.

### 3. Encrypted VPN Center (WireGuard + VPN Gate OpenVPN Directory)
- **Bundled Asset Template Fallback (`assets/default_vpn.conf`):** On startup (`VpnRepository.init`) or connect when no user-provided `.conf` exists in the encrypted vault, `loadBundledWireGuardTemplate()` loads `app/src/main/assets/default_vpn.conf`, substitutes `{{GENERATED_PRIVATE_KEY}}` with a freshly generated on-device Curve25519 key via `com.wireguard.crypto.KeyPair`, validates via `com.wireguard.config.Config.parse(...)`, and stores the `.conf` encrypted at rest with `1.1.1.1 / 1.0.0.1` DNS — allowing immediate tunnel initialization offline or online with zero manual input.
- **Zero-Import Cloudflare WARP Auto-Provisioning:** When network connectivity is available, `VpnRepository` automatically registers the device key with Cloudflare WARP (`api.cloudflareclient.com/v0a2158/reg`) and upgrades the active profile to authenticated WARP credentials.
- **Real Userspace Kernel Tunnel:** Executes via `com.wireguard.android.backend.GoBackend` + Android `VpnService`, reporting authentic **Rx/Tx byte counters**, **Noise handshake timestamps**, **active VPN DNS servers**, and user-initiated **Public IP leak diagnostics**.
- **Live VPN Gate OpenVPN Directory:** Fetches live volunteer OpenVPN relays from `https://www.vpngate.net/api/iphone/`, decodes Base64 `.ovpn` configs (remote endpoint, protocol, `dhcp-option DNS`), and exports ready-to-import `.ovpn` files via `FileProvider`. *(In-app OpenVPN packet tunneling is transparently marked unavailable without native C++/SWIG GPLv2 binaries; WireGuard handles in-app encrypted tunneling.)*

### 4. Multi-Domain Telemetry & Threat Center
- **GNSS Monitor:** Live satellite constellation tracking (GPS, GLONASS, Galileo, BeiDou, QZSS, SBAS) with C/N0 SNR bars.
- **Wi-Fi & BLE Collectors:** Active SSID/BSSID/link speed/frequency and Bluetooth LE RSSI scanning (`BLUETOOTH_SCAN` with `neverForLocation`).
- **Network & Speed Benchmark:** Real HTTPS connectivity audit, TLS/DNS checks, and live HTTP socket downlink/uplink benchmark.
- **AI Security Intelligence (`GeminiApiService`):** Powered by **Firebase AI Logic (`gemini-3.8-flash`)** and **Firebase App Check**, analyzing sanitized device posture and RF events via streaming responses.
- **Runtime Permission Manager (`PermissionManager`):** Unified Compose permission controller for `ACCESS_FINE_LOCATION`, `READ_PHONE_STATE`, `READ_PHONE_NUMBERS`, `POST_NOTIFICATIONS`, `BLUETOOTH_SCAN`, and `BLUETOOTH_CONNECT`.

---

## Screenshots & Media Placeholders

### Core Operations & RF Telemetry
| Phosphor Command Dashboard | Tactical RF Radar | Cell Tower Intelligence |
| :---: | :---: | :---: |
| <img src="docs/screenshots/screenshot_4_dashboard.png" width="240" alt="Phosphor Command Dashboard" /> | <img src="docs/screenshots/screenshot_5_radar.png" width="240" alt="Phosphor RF Scanner Radar" /> | <img src="docs/screenshots/screenshot_8_cell_intel.png" width="240" alt="Cell Tower Intelligence" /> |

### Geospatial Mapping, System Settings & Encrypted VPN
| MapLibre Dark Matrix | MapLibre Street OSM | System & Satellite Settings |
| :---: | :---: | :---: |
| <img src="docs/screenshots/screenshot_6_map_dark.png" width="240" alt="MapLibre Dark Matrix Map" /> | <img src="docs/screenshots/screenshot_7_map_street.png" width="240" alt="MapLibre Street OSM Map" /> | <img src="docs/screenshots/screenshot_9_settings.png" width="240" alt="System Settings with OpenCellID Active" /> |

| OpenVPN (VPN Gate Directory) | WireGuard Tunnel & Encrypted Vault |
| :---: | :---: |
| <img src="docs/screenshots/screenshot_2_vpn_openvpn.png" width="240" alt="VPN OpenVPN Directory Screen" /> | <img src="docs/screenshots/screenshot_3_vpn_wireguard.png" width="240" alt="WireGuard Tunnel Control Screen" /> |

### Additional Banner & Screenshot Placeholders (Optional Device Captures)
Replace or uncomment the slots below as you capture physical-device screenshots (e.g., live WireGuard handshake, EOX Sentinel-2 satellite view, or Threat Center alerts):

```markdown
<!-- Banner Placeholder (16:9 recommended):
![Sentinel Shield PRO Release Banner](docs/assets/banner_placeholder.png)
-->

<!-- Additional Screenshot Slots:
| EOX Sentinel-2 Satellite View | Threat & AI Security Center | Connected WireGuard Handshake |
| :---: | :---: | :---: |
| ![Satellite View](docs/screenshots/placeholder_satellite.png) | ![Threat Center](docs/screenshots/placeholder_threat_center.png) | ![WireGuard Connected](docs/screenshots/placeholder_wg_connected.png) |
-->
```

---

## Architecture

```text
app/src/main/
├── assets/
│   └── default_vpn.conf             # Bundled WireGuard .conf template fallback (on-device keygen)
└── java/com/example/
    ├── MainActivity.kt              # Edge-to-edge host, AppCheck bootstrap, 5-tab SOC navigation
    ├── ai/
    │   ├── AppCheckInitializer.kt   # Debug/Play Recaptcha App Check initialization
    │   └── GeminiApiService.kt      # Firebase.ai streaming & unary security analyst
    ├── data/
    │   ├── CellRepository.kt        # Reactive Room CRUD repository for CellEntity
    │   └── local/                   # SentinelDatabase, CachedCellTowerDao, EvidenceLogDao, NotificationDao
    ├── model/                       # Immutable Evidence, CellularSnapshot, VPN, and Security models
    ├── persistence/                 # AppDatabase (sentinel_persistence.db), CellDao, CellEntity
    ├── repositories/                # Cellular, Location/GNSS, Map, Network, Security, Vpn, CellTower, Permission
    ├── telemetry/                   # CellTelemetryService (FGS), Collectors, ThreatEngine, GeospatialEngine
    ├── ui/
    │   ├── PermissionManager.kt     # Reusable runtime permission panel & launcher controller
    │   ├── CellViewModel.kt         # Reactive StateFlow & technology filter ViewModel
    │   ├── components/              # Phosphor TacticalCard, StatusBadge, Sparklines
    │   └── screens/                 # Dashboard, Radar, TacticalMap, Towers, Stream, GNSS, BLE, Wi-Fi, VPN, Settings
    └── viewmodel/SentinelViewModel.kt # Unified reactive state coordinator
```

---

## Configuration & Secrets Setup

1. **Firebase AI Logic (`google-services.json` & App Check):**
   - Already provisioned via Firebase project `gen-lang-client-0640598200`.
   - `AppCheckInitializer` initializes **before** Compose UI in `MainActivity.onCreate()`.
2. **OpenCellID API Key (No Hardcoded Secrets):**
   - Define `OPENCELLID_API_KEY=<your_opencellid_key>` in the **AI Studio Secrets panel** (or a local gitignored `.env` file).
   - Never commit `.env` or hardcode keys into source files; `.env.example` documents `OPENCELLID_API_KEY=OPENCELLID_API_KEY_DEFAULT_VALUE`.
3. **Release Signing Credentials (Play Store / GitHub Release):**
   - Supply environment variables before running signed release tasks:
     ```bash
     export KEYSTORE_PATH=/path/to/my-upload-key.jks
     export STORE_PASSWORD=***
     export KEY_PASSWORD=***
     ```

---

## Build, Test & Release Commands

> **Important:** Use system `gradle` in this environment.

```bash
# Run all 32 unit & Robolectric Compose UI tests
gradle :app:testDebugUnitTest --console=plain

# Build debug APK (signed with debug.keystore)
gradle :app:assembleDebug

# Verify ProGuard / R8 release shrinking
gradle :app:minifyReleaseWithR8

# Build signed release APK & AAB (requires upload keystore env vars)
gradle :app:assembleRelease :app:bundleRelease
```

### Release Artifacts
- **Debug APK:** `releases/SentinelShieldPRO-v1.0.0-debug.apk` (SHA-256 sidecar: `releases/SentinelShieldPRO-v1.0.0-debug.apk.sha256`)
- **Signed Release APK/AAB:** Generated via `gradle :app:assembleRelease :app:bundleRelease` once `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` are supplied.

---

## Security & Compliance Notes

- **Target SDK / Min SDK:** `compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`.
- **Android 15+ FGS Timeout Compliance:** `CellTelemetryService` implements `onTimeout(startId)` and `onTimeout(startId, fgsType)` to cleanly detach listeners and stop foreground execution.
- **Backup & Extraction Exclusions:** `backup_rules.xml` and `data_extraction_rules.xml` exclude `sentinel_wg_vault.xml`, Room telemetry DBs, DataStore preferences, and App Check debug tokens from cloud/device transfers.
- **Attributions:** Map tiles © OpenStreetMap contributors & Sentinel-2 cloudless by EOX (MapLibre); Cell tower database © OpenCelliD (CC BY-SA 4.0); Public OpenVPN relay directory © VPN Gate Academic Project.
