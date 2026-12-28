<p align="center">
  <img src="docs/assets/sentinel_hero_banner.jpg" alt="Sentinel Shield PRO Banner" width="100%" />
</p>

<h1 align="center">SENTINEL SHIELD PRO</h1>
<p align="center"><strong>UZY LABS · Android security diagnostics for cellular, Wi-Fi, Bluetooth, GNSS, and VPN telemetry</strong></p>

<p align="center">
  <a href="site/"><img alt="Project page" src="https://img.shields.io/badge/Project-Sentinel%20Shield%20PRO-65FF9A?style=for-the-badge&logo=android&logoColor=082012" /></a>
  <a href="release/1.0.6/"><img alt="1.0.6 release candidate" src="https://img.shields.io/badge/1.0.6-release%20candidate-FFC66D?style=for-the-badge" /></a>
  <img alt="Android API 24+" src="https://img.shields.io/badge/Android-API%2024%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
  <img alt="MIT License" src="https://img.shields.io/badge/License-MIT-blue?style=for-the-badge" />
</p>

Sentinel Shield PRO is a Kotlin and Jetpack Compose app for reading what Android exposes about the phone’s radio, location, network, and privacy posture. It is a diagnostic and security-awareness tool. A finding is an observation or a heuristic indicator. It is not proof of spyware, an IMSI catcher, or another person watching the phone.

## 1.0.6 · Google Play candidate

[Project page](site/) · [Release folder](release/1.0.6/) · [Release notes](RELEASE_NOTES.md) · [Play Console guide](docs/PLAY_CONSOLE_SUBMISSION.md) · [Play checklist](docs/GOOGLE_PLAY_RELEASE_CHECKLIST.md) · [Production release checklist](PRODUCTION_RELEASE_CHECKLIST.md)

Version **1.0.6 (10006)** is intended for paid distribution through Google Play. It is not yet published. The candidate includes dark-mode and themed radar icons, an offline privacy policy, and separate controls for WARP setup and VPN connections. Signed and unsigned release outputs stay off the public site.

The recommended launch price is 5.99 EUR. See the [Play Console guide](docs/PLAY_CONSOLE_SUBMISSION.md).

GitHub Pages serves the `gh-pages` branch. The public site source is in [`web/`](web/). The [Pages workflow](.github/workflows/pages.yml) builds that site, copies [`site/legal/privacy.html`](site/legal/privacy.html) and [`download.html`](download.html), and publishes the result.

- Public site: <https://markouzelac.github.io/Sentinel-shield-pro/>
- Download page: <https://markouzelac.github.io/Sentinel-shield-pro/download.html>
- Privacy policy: <https://markouzelac.github.io/Sentinel-shield-pro/legal/privacy.html>

## Historical 1.0.5 debug download

The following links are for the **1.0.5 debug test APK** only. It is not a production release or a Google Play update.

| Link | What it is |
|---|---|
| [Download page](https://markouzelac.github.io/Sentinel-shield-pro/download.html) | Public browser page with install steps and screenshots |
| [Download page source](download.html) | The same page in this repository |
| [Install guide](docs/DOWNLOAD.md) | Plain-text download and install instructions |
| [SentinelShieldPRO-1.0.5-debug.apk](release/SentinelShieldPRO-1.0.5-debug.apk) | Debug APK, 91,028,673 bytes |
| [SHA256SUMS-1.0.5-debug.txt](release/SHA256SUMS-1.0.5-debug.txt) | Checksum for that APK |
| [Release notes](RELEASE_NOTES.md) | What changed in 1.0.5 |
| [GitHub APK download](https://github.com/MarkoUzelac/Sentinel-shield-pro/raw/main/release/SentinelShieldPRO-1.0.5-debug.apk) | Direct download of the same debug APK |
| [GitHub download page source](https://github.com/MarkoUzelac/Sentinel-shield-pro/blob/main/download.html) | Download page in the repository |

- Package: `com.uzylabs.sentinelshield.prosec`
- Version name: `1.0.5`
- Version code: `10005`
- Minimum Android: 7.0 (API 24)
- Target SDK: 36
- SHA-256: `859d7e5e90748c6bc8fdbcf562a0d21d22b64505e7e22bcffebe1c04357a8a12`
- Signer: `CN=Android Debug`
- Signer certificate SHA-256: `8ee04b7a7bad02422e11b2a38e59b88036d5614f0de149fa2744d9a936ba671a`

Verify the file before installing:

```bash
cd release
sha256sum -c SHA256SUMS-1.0.5-debug.txt
```

On Windows PowerShell:

```powershell
Get-FileHash .\SentinelShieldPRO-1.0.5-debug.apk -Algorithm SHA256
```

The hash must be `859d7e5e90748c6bc8fdbcf562a0d21d22b64505e7e22bcffebe1c04357a8a12`.

A production download still requires the existing owner keystore, a reconciled certificate fingerprint, and install testing on a physical device. Those production artifacts are not the APK linked above. The 1.0.0 AAB in `release/` is a separate historical artifact and is not this 1.0.5 test build.

## Install on a phone

1. Download the APK and checksum file onto the phone or a computer.
2. Confirm the SHA-256 matches.
3. Open the APK. If Android asks, allow installs from that browser or file manager.
4. Install Sentinel Shield PRO.
5. Turn the unknown-app install permission off again.
6. Launch the app and finish the permission wizard for the checks you want.

If Android reports a package conflict, the phone already has Sentinel Shield PRO signed with another certificate. Uninstall that copy only if you accept losing its local data, then install this APK. A debug build cannot update a differently signed install in place.

This 1.0.5 APK was checked with unit tests, lint, `aapt`, `apksigner`, `zipalign`, and SHA-256. It has not been installed on a physical phone in this update.

## First launch

The app opens with an initialization sequence, then a permission wizard. Core groups are location and the permissions needed for cellular observation. Optional groups cover notifications, Bluetooth, and VPN consent.

| Permission | Why the app asks | If you decline |
|---|---|---|
| Precise and coarse location | GNSS readings, and cell or Wi-Fi details that Android treats as location data | Those readings stay unavailable |
| Android location switch | The system location master switch must be on for location-backed scans | Cell and GNSS views cannot collect location-backed data |
| Phone state | Serving-cell details Android exposes to apps | Tower identity stays unavailable |
| Notifications | Foreground scan and alert notices on Android 13+ | Scans can still run, but alerts may be hidden |
| Bluetooth scan and connect | BLE discovery on Android versions that require those runtime permissions | The BLE screen stays unavailable |
| VPN consent | Shown only when you start a VPN profile | The rest of the app still works |

The app does not request phone numbers or SMS. Grant only what you intend to use. You can review the same choices later under **Command → PERMS**.

## How the screens work

The bottom bar has five destinations: **Dashboard**, **Radar**, **Map**, **Intel**, and **Command**. Back returns to Dashboard.

### Dashboard

Dashboard is the starting posture view. It summarizes recent findings and links into Radar, Map, and Intel. Treat the summary as a reading of the data available at that moment. An empty or quiet dashboard means the current checks did not raise a configured finding. It does not certify that the phone is clean.

### Radar

Radar plots nearby observations on a scope. Use the threat filter when you want to focus on elevated heuristic findings. Tap a target to inspect the values the app recorded, including coordinates when a usable position exists. Orange and red markers mean a configured rule matched. They do not identify an attacker.

### Map

Map shows GNSS status and cell observations that have coordinates. A plotted tower position is an estimate or a recorded observation. It is not a surveyed antenna location. If location permission is missing, the map cannot place live observations.

### Intel

Intel is a row of tools:

- **TOWERS** — serving cell and neighboring cells, with signal values Android returns.
- **STREAM** — recent cellular telemetry.
- **ANOMALIES** — history of heuristic cellular findings.
- **GNSS** — satellite and location diagnostics.
- **BLE** — nearby Bluetooth Low Energy advertisements.
- **WI-FI** — nearby access-point observations.
- **SIGNAL** — signal history chart.
- **NET** — local network audit.
- **SECURITY** — device and app security review.

What appears depends on hardware, SIM, carrier, Android version, and permissions. A tablet without telephony cannot show a serving cell. Some carriers and Android versions omit cell identifiers even when permission is granted.

### Command

Command holds the controls that are not live scanners:

- **SYSTEM** — app settings.
- **VPN** — import a WireGuard profile or explicitly approve WARP registration. Confirm VPN routing and grant the Android VPN prompt to connect. OpenVPN profiles require an external client. A connected VPN protects eligible traffic in transit. It does not make the phone anonymous.
- **EVIDENCE** — CSV and JSON export of recorded observations, with a SHA-256 digest for the exported file. Check that digest before sharing the file.
- **ALERTS** — notification center and alert settings.
- **AUDIO** — scan and alert sounds.
- **PERMS** — permission review and the setup wizard.

You can also add the **Cell Watch** Quick Settings tile. Pull down the system shade, edit tiles, and add Cell Watch. The tile starts or reflects cellular monitoring when the required permissions are already granted.

## How to read results

Use the evidence state, not the color alone:

| What you see | What it means |
|---|---|
| A value is shown | Android returned that value during the check |
| Unavailable | The OS, hardware, SIM, carrier, or a denied permission did not provide the data |
| Potential anomaly | A measured pattern is unusual and can still have a normal explanation |
| No detected anomaly | No configured rule matched the observations available during that check |
| Insufficient evidence | There was not enough telemetry to judge the condition |

In 1.0.5, mobile country code **901** is treated as a shared international assignment. It is not classified as a reserved test network. Codes `001`, `000`, and `999` remain test-network indicators. Even those findings are heuristics.

Missing telemetry is not a clean result. A positive heuristic is not a confirmed attack.

## Privacy

Core diagnostics keep local records. Maps, lookups, network tests, VPN features and report sharing may send information off the device. The [privacy policy](site/legal/privacy.html) is included offline in the permission wizard and Settings. The default build has no `google-services.json`, so Firebase AI analysis and cloud sync are unavailable. Do not commit `google-services.json`, keystores, or passwords.

Read [docs/ABOUT.md](docs/ABOUT.md), [docs/PERMISSION_PRIVACY_AUDIT.md](docs/PERMISSION_PRIVACY_AUDIT.md), and [docs/SECURITY_THREAT_LANDSCAPE.md](docs/SECURITY_THREAT_LANDSCAPE.md) for scope and limitations.

## What changed in 1.0.5

- Launcher icon, adaptive foreground, monochrome icon, and notification glyph come from the Sentinel Shield PRO icon pack.
- Dashboard, Radar, Map, Intel, and Command use the pack feature icons.
- MCC 901 is no longer treated as a test network.
- Cellular test-network findings are worded as heuristic indicators.
- Version advances from 1.0.4 / 10004 to 1.0.5 / 10005.

## Build from source

Requirements: JDK 21, Android SDK with platforms 36 and 36.1 and Build Tools 36.0.0, and the repository Gradle wrapper.

```bash
git clone https://github.com/MarkoUzelac/Sentinel-shield-pro.git
cd Sentinel-shield-pro
printf 'sdk.dir=%s\n' "$ANDROID_HOME" > local.properties
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. `local.properties` is machine-specific and must stay untracked.

A signed release build needs the existing approved upload key. Do not create a replacement production key. See the [runner instructions](scripts/runner/) for prerequisites, including bundletool.

```bash
bash scripts/runner/sentinel-ci.sh candidate 1.0.6
bash scripts/runner/sentinel-ci.sh release 1.0.6
```

The first command produces unsigned verification files. The second requires the keystore, alias, passwords and pinned certificate, then verifies the APK and AAB. Neither command publishes an app.

## Android CI

Workflow: [Android CI & Signed Release](https://github.com/MarkoUzelac/Sentinel-shield-pro/actions/workflows/release.yml)

Pull requests and version tags run checks. Only an explicit manual run on `main` with signing enabled can enter the `google-play` environment. CI archives verification records, not the paid binaries. The old debug APK above is a separate local test build.

Required repository secrets for a future production build:

| Secret | Purpose |
|---|---|
| `KEYSTORE_BASE64` | Base64-encoded existing production keystore |
| `STORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Private-key password |
| `KEY_ALIAS` | Existing production key alias |

Set `PRODUCTION_CERT_SHA256` only after comparing the keystore with the approved Play **upload** certificate. Google's app signing certificate may differ. Do not infer a pin from a historical release record or debug APK.

## Version and signing policy

- Package identity stays `com.uzylabs.sentinelshield.prosec`.
- Do not change the package ID or replace the production signing key without an approved migration plan.
- Do not describe a debug build as a production release.
- Do not publish an APK URL, checksum, or signing identity before verifying that exact artifact.
- Test installation on a physical Android device before declaring production readiness.

## License

MIT. See [LICENSE](LICENSE).
