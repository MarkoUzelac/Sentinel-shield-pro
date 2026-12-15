<p align="center">
  <img src="docs/assets/sentinel_hero_banner.jpg" alt="Sentinel Shield PRO Banner" width="100%" />
</p>

<h1 align="center">SENTINEL SHIELD PRO</h1>

<p align="center">
  <strong>Advanced Mobile Security Operations, Cellular Intelligence, RF Radar &amp; Encrypted VPN Suite</strong>
</p>

<p align="center">
  <img alt="Publisher" src="https://img.shields.io/badge/Publisher-UZY%20LABS-FF6D00?style=for-the-badge&logo=shield&logoColor=white" />
  <img alt="Release" src="https://img.shields.io/badge/Release-v1.0.1%20CANDIDATE-FFC66D?style=for-the-badge&logo=android&logoColor=black" />
  <img alt="Test APK" src="https://img.shields.io/badge/DEBUG%20APK-METADATA%20VERIFIED-0A7A48?style=for-the-badge&logo=android&logoColor=white" />
  <img alt="Download asset" src="https://img.shields.io/badge/DOWNLOAD%20ASSET-PENDING-F59E0B?style=for-the-badge" />
  <img alt="Platform" src="https://img.shields.io/badge/Android-7.0%20--%2017%20(API%2024--37)-3DDC84?logo=android&logoColor=white" />
  <img alt="License" src="https://img.shields.io/badge/License-MIT-7F52FF?logo=opensourceinitiative&logoColor=white" />
</p>

---

## 📲 Download & Installation

**v1.0.1 is a release candidate under validation. The supplied APK metadata is verified as DEBUG/TEST only; the binary is not yet published. No verified production APK or AAB is currently available.** The official download portal intentionally keeps the download disabled until the release artifact passes package, version, checksum, signing-certificate and device-upgrade verification.

- **Official download portal:** https://sentinel-shield-pro-download.pages.dev/download/
- **Release notes and verification status:** https://sentinel-shield-pro-download.pages.dev/readme/
- **GitHub Releases:** https://github.com/MarkoUzelac/sentinel-shield-pro-download/releases (DEBUG prerelease will appear here only after fresh CI build and explicit publish step)
- **Expected package ID:** `com.uzylabs.sentinelshield.prosec`
- **Candidate version:** `1.0.1` / versionCode `10100`

### Original installation signing identity

The owner-supplied original v1.0.0 APK was matched to its previously recorded SHA-256 and its signing certificate was verified. The public certificate SHA-256 fingerprint is:

```text
EF:D2:10:81:1D:FD:78:F9:BA:9D:22:D1:6C:A2:25:59:
A0:81:BB:B9:76:E4:8F:B6:0D:98:F1:F1:48:D8:FD:43
```

This is certificate metadata, **not the private signing key**. The matching private keystore has not yet been recovered. A separately generated key with a different fingerprint must not be used to sign an update for existing installations. Do not install a differently signed APK over the original app.

## 🖼️ Interface Showcase

<p align="center">
  <img src="docs/screenshots/screenshot_4_dashboard.png" alt="Dashboard" width="30%" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/screenshot_5_radar.png" alt="RF Radar" width="30%" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/screenshot_6_map_dark.png" alt="Tactical Map" width="30%" />
</p>

<p align="center">
  <img src="docs/screenshots/screenshot_8_cell_intel.png" alt="Cellular Intelligence" width="30%" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/screenshot_1_settings.png" alt="Settings" width="30%" />
</p>

---

## ✨ Key Features

1. **Cellular Intelligence & Monitoring:**
   - Real-time serving cell tracking (`5G NR`, `LTE`, `WCDMA`, `GSM`), TAC/LAC, Cell IDs, and signal strength metrics (`RSRP`, `RSRQ`, `RSSI`).
   - RF Radar visualization and MapLibre OpenGL vector maps with OpenCellID tower cache enrichment.
2. **Local DNS Blocker & VPN Service:**
   - On-device local TUN VPN resolver blocking spyware C2 domains, malware, and ad-trackers without external traffic exfiltration.
   - Selective categorical toggling and local query logging.
3. **Ad/Tracker SDK Scanner:**
   - Automated app inspection identifying embedded tracking and advertising SDK signatures (Exodus Privacy standards).
4. **Paranoia Mode & Forensic Export:**
   - Advanced hardening features supporting export formats compatible with Amnesty International's Mobile Verification Toolkit (MVT).
5. **Threat Feeds & OSINT Center:**
   - Automated feed updates fromabuse.ch URLhaus and ThreatFox indicators.

---

## 🛡️ Privacy & Security Guarantee
- **100% Local Processing:** Core telemetry, DNS blocking, and security evaluations run entirely on your device.
- **Minimal Permissions:** Stripped of unnecessary telephonic (`READ_PHONE_NUMBERS`) and SMS permissions to respect user privacy and Google Play policy.
- **Cryptographic Integrity:** Existing v1.0.0 signer certificate identity is documented above. A v1.0.1 production signature and matching private key remain pending verification.

---

## ⚙️ Compatibility & Requirements
- **Publisher:** UZY LABS
- **Minimum Android Version:** Android 7.0 Nougat (API 24)
- **Target Android Version:** Android 15 / 16 (API 36)
- **Architectures:** `arm64-v8a`, `armeabi-v7a`, `x86_64`

---

## 📄 License
Sentinel Shield PRO is released under the **MIT License**. See [LICENSE](LICENSE) for details.


## Release candidate

The supplied v1.0.1 APK was inspected as a DEBUG/TEST artifact only. Its package/version identity matches the candidate, but it is debuggable and Android Debug-signed; it is not an EF-signed update. See [`Release/README.md`](Release/README.md). The binary itself is not in this repository yet, so no download URL is published. The original EF private key is not available.
