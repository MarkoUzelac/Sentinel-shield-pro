# Download Sentinel Shield PRO 1.0.5

This page is the download and install guide for the 1.0.5 debug test build.

**This APK is not a production release.** It is signed with the Android debug certificate. It is intended for installation on a test device. It will not replace an app signed with a different key.

## Files

| File | Purpose |
|---|---|
| [SentinelShieldPRO-1.0.5-debug.apk](../release/SentinelShieldPRO-1.0.5-debug.apk) | Debug test APK |
| [SHA256SUMS-1.0.5-debug.txt](../release/SHA256SUMS-1.0.5-debug.txt) | SHA-256 of that exact APK |
| [Download page](https://markouzelac.github.io/Sentinel-shield-pro/download.html) | Public browser download page |
| [Download page source](../download.html) | The same page in this repository |

- Package: `com.uzylabs.sentinelshield.prosec`
- Version name: `1.0.5`
- Version code: `10005`
- Minimum Android: 7.0 (API 24)

SHA-256 of `SentinelShieldPRO-1.0.5-debug.apk`:

```
859d7e5e90748c6bc8fdbcf562a0d21d22b64505e7e22bcffebe1c04357a8a12
```

File size: 91,028,673 bytes. Debug signer certificate SHA-256: `8ee04b7a7bad02422e11b2a38e59b88036d5614f0de149fa2744d9a936ba671a`.

Do not install a file whose hash does not match.

## Install

1. Download the APK and the checksum file onto the phone or a computer.
2. Check the hash:
   - Linux or macOS: `sha256sum -c SHA256SUMS-1.0.5-debug.txt` from the directory that contains the APK, after adjusting the path if needed.
   - Windows PowerShell: `Get-FileHash .\SentinelShieldPRO-1.0.5-debug.apk -Algorithm SHA256`
3. On Android, open the APK. If prompted, allow installs from that browser or file manager.
4. Install, then turn the unknown-app install permission off again.
5. Launch Sentinel Shield PRO and complete the permission steps for the features you want to use.

If Android says the app conflicts with an existing package, the installed copy was signed with another certificate. Uninstall the old copy only if you accept losing its local data, then install this APK.

## First launch

The app asks for permissions when a feature needs them:

- **Location** for GNSS, and for cell or Wi-Fi information that Android classifies as location.
- **Phone state** for serving-cell details Android exposes to apps.
- **Bluetooth / nearby devices** for the BLE scanner on Android versions that require those runtime permissions.
- **Notifications** so foreground scans and alerts can be shown.
- **VPN consent** only when you start a VPN profile from Command.

Declining a permission leaves that reading unavailable. The app should not invent cell, location, or radio values.

## Using the app

- **Dashboard** is the starting posture view.
- **Radar** shows observed wireless and cellular targets. Use the threat filter to focus on elevated heuristic findings.
- **Map** shows GNSS and plotted cell observations when coordinates are available. A plotted tower position is an estimate or a recorded observation, not a guarantee of the antenna’s surveyed location.
- **Intel** groups towers, the signal stream, anomaly history, GNSS, and Bluetooth.
- **Command** contains VPN controls, permission review, notification settings, and evidence export.

Export CSV or JSON from the evidence tools when you need a local record. Check the SHA-256 shown for the export before sharing the file.

## Limits

Sentinel Shield PRO is a diagnostic and security-awareness app. It does not guarantee detection of spyware, stalkerware, rogue base stations, or operator-network attacks. A red or orange cellular finding means the configured rule matched the observations available at that time. It does not identify an attacker.

A VPN protects eligible traffic while it is connected. It does not make the phone anonymous.

## Production builds

A production download requires a release-signed APK or AAB, a matching approved certificate, a published checksum, and install testing on a physical device. Those production artifacts are not the file offered on this page.
