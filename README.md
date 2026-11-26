# Sentinel Shield PRO

**Native Android security diagnostics, cellular intelligence and network visibility.**

Sentinel Shield PRO is an Android diagnostic application that presents device-observed cellular, wireless, location, network and security-related information in one interface. It helps users inspect connectivity conditions, review unusual observations and export an evidence-oriented activity report.

> **Important:** Sentinel Shield PRO is a diagnostic and security-awareness tool. It is not an antivirus, penetration-testing suite, law-enforcement instrument, certified radio measurement device or guarantee of protection. A warning is an investigative indicator—not proof of an attack, rogue base station, IMSI catcher or surveillance. A clean result does not prove that a device or network is safe.

## Contents

- [Capabilities at a glance](#capabilities-at-a-glance)
- [Core modules](#core-modules)
- [Using the app](#using-the-app)
- [Android permissions](#android-permissions)
- [Evidence, interpretation and privacy](#evidence-interpretation-and-privacy)
- [Troubleshooting](#troubleshooting)
- [Compatibility and installation](#compatibility-and-installation)
- [Known limitations](#known-limitations)
- [Support](#support)

## Capabilities at a glance

| Area | What the user can inspect |
|---|---|
| Cellular Intelligence | Serving and neighboring cell observations, radio technology, operator and area identifiers, and signal measurements when Android and the modem expose them. |
| Network Audit | Connection state and transports, connectivity checks, network diagnostics and optional throughput measurements. |
| Threat Intelligence | Contextual security findings based on available device and network observations. |
| Evidence Engine | Timestamped observations, source/provenance context, freshness or availability state, history and report export where available. |
| Wi-Fi and BLE | Connected Wi-Fi details and nearby wireless/Bluetooth observations subject to Android restrictions and granted permissions. |
| Location and GNSS | Device location and satellite status when location services, hardware and permissions permit. |
| VPN diagnostics | VPN state and supported tunnel-management functions. VPN operation requires explicit Android user consent. |
| Alerts and notifications | User-configurable notification, audio and haptic feedback for supported events. |

The app reports unavailable or restricted observations as unavailable/unverified where supported; missing information should not be interpreted as evidence that no nearby device or event exists.

## Core modules

### 1. Cellular Intelligence

Cellular Intelligence presents information that the Android telephony framework makes available to the app. Depending on handset, modem, carrier, Android version, SIM state and permissions, observations can include:

- Radio technology such as 5G NR, LTE, WCDMA, GSM or CDMA.
- Serving-cell and neighboring-cell observations.
- Mobile Country Code (MCC) and Mobile Network Code (MNC).
- Cell identity and tracking/location area identifiers (CI/NCI, TAC/LAC), when exposed.
- Physical cell identifiers and channel numbers, when supported.
- Signal measurements such as RSRP, RSRQ, RSSI and SINR, when provided by the device.
- Observation time, availability/freshness status and source context.

**How to use it:** Open the cellular, cell-tower or signal-intelligence view from the dashboard. Review the serving cell first, then compare neighboring observations and signal values over time. Use refresh/monitoring controls shown in the app to request an updated observation or start/stop supported monitoring.

**Interpretation:** Cell identifiers and signal values vary naturally as a device moves, the network performs handovers, radio conditions change or the carrier reconfigures its network. A 2G connection, an unusual identifier or an abrupt signal change may deserve attention, but none independently confirms interception or malicious activity. Location estimates obtained from an external cell registry are database estimates, not a live survey of an antenna's exact physical position.

### 2. Network Audit

Network Audit summarizes the connectivity information accessible through Android and the app's configured diagnostic checks. Depending on the installed version and network availability, this can include:

- Whether a network connection is present and which transport is active (for example, Wi-Fi, cellular or VPN).
- Basic reachability/latency checks and diagnostic probe status.
- Public-IP lookup or other explicitly identified external checks.
- DNS/network information exposed by the platform.
- Optional download/upload throughput tests.
- VPN state as reported by Android network capabilities and the app.

**How to use it:** Open **Network Audit**, inspect the active transport and diagnostic status, then run an optional connectivity or speed test. A throughput test transfers data and can consume mobile data; use it on an appropriate connection and stop it if needed.

**Interpretation:** A successful connectivity probe confirms only that the particular probe succeeded at that time. A speed-test result depends on the selected test endpoint, server load, signal conditions, routing and device workload. A VPN indicator does not mean that every app-level tracking method is prevented.

### 3. Threat Intelligence

Threat Intelligence organizes contextual findings from the observations available to Sentinel Shield PRO. Findings can relate to cellular conditions, wireless-network security, connectivity or VPN status, missing telemetry and other supported device checks. The interface may present severity, classification, supporting details, observation time and suggested next steps.

**How to use it:** Open the Security/Threat Center and select a finding to review its explanation and supporting observation. Check whether the source is current, whether the relevant permission was granted and whether the condition can be reproduced. Follow the recommended low-risk verification steps before taking action.

**Interpretation:** Threat labels are diagnostic classifications, not forensic conclusions. Environmental interference, carrier behavior, device-specific reporting and temporary connectivity failures can produce unusual observations. Do not accuse a person or organization, change critical device settings, or make safety decisions based only on one alert.

### 4. Evidence Engine

The Evidence Engine provides context around recorded observations so that users can understand what was seen and when. Depending on the enabled screens and build, records can include:

- Event or observation category and timestamp.
- Source/provenance and availability/freshness information.
- A technical summary and associated diagnostic classification.
- Local history and supported CSV/PDF export options.

**How to use it:** Open **Evidence Reports** or the relevant history screen. Filter by the available category, inspect individual records and use the in-app export action where available. Treat exported reports as sensitive because they may contain network identifiers, timestamps, location-related information or nearby-device observations.

**Evidence quality:** A record documents what the app received or derived from an identified source; it is not automatically independently verified. Externally resolved tower coordinates and network lookups must be interpreted according to their displayed source and confidence. Preserve original exports when using them for troubleshooting and avoid editing them if you need an audit trail.

## Using the app

1. **Install and launch** Sentinel Shield PRO on a supported Android device.
2. **Review the permission setup.** Grant only the permissions needed for the features you intend to use. Android may ask for permissions when a feature is first opened.
3. **Check the dashboard.** Review system status and which telemetry sources are active, unavailable or awaiting permission.
4. **Inspect cellular and wireless observations.** Open Cellular Intelligence, Wi-Fi, BLE, GNSS or map/radar views as needed.
5. **Run network checks deliberately.** Connectivity and speed tests may contact external services and transfer data.
6. **Review findings.** Open Threat Intelligence and inspect the underlying evidence and timestamp before drawing conclusions.
7. **Export only when needed.** Use the Evidence Reports export controls if available, and store exported files securely.
8. **Configure alerts.** Audio, vibration and notification behavior can be adjusted in the app's settings where those controls are available.

Names and exact placement of controls may change between releases. If a control described above is not present in your installed version, consult the release notes for that version.

## Android permissions

Android permissions are controlled by the operating system. Availability and exact behavior can vary by Android release, vendor, region and hardware. The app should request access in context; denying a permission should disable or limit the corresponding function rather than fabricate an observation.

| Permission | Why it may be needed | Features affected | If denied or restricted |
|---|---|---|---|
| `ACCESS_FINE_LOCATION` | Precise device location and access to certain cellular/Wi-Fi/Bluetooth scan information governed by Android location rules. | GNSS/map, cellular details and wireless discovery on applicable Android versions. | Location fixes and some radio/network identifiers or scan results may be unavailable. |
| `ACCESS_COARSE_LOCATION` | Approximate location where supported/requested. | Location-dependent views. | Approximate location features may be unavailable. |
| `READ_PHONE_STATE` | Read supported telephony/subscription and cellular state information. | Cellular Intelligence and signal views. | Some subscription, cell and signal fields may be unavailable. |
| `READ_PHONE_NUMBERS` | Read phone-number information where the OS, carrier and subscription expose it. | Subscription-related details, if used. | Phone-number fields may remain unavailable; the permission is not required for general cellular diagnostics. |
| `INTERNET` | Communicate with configured map, lookup, connectivity, AI or VPN-related services. | Network Audit and online enrichments. | External checks, online maps and services cannot run. Local observations may still work. |
| `ACCESS_NETWORK_STATE` | Read current network connectivity and transport state. | Network Audit and VPN/network status. | Connection-state diagnostics may be limited. |
| `ACCESS_WIFI_STATE` | Read Wi-Fi connection/state information exposed by Android. | Wi-Fi Analysis. | Wi-Fi state/details may be unavailable. |
| `CHANGE_WIFI_STATE` | Request supported Wi-Fi state/scan operations where allowed by Android. | Wi-Fi scanning/operations, if exposed by the app. | App-initiated Wi-Fi operations may be unavailable; Android may independently throttle scans. |
| `BLUETOOTH_SCAN` | Discover nearby Bluetooth Low Energy advertisements on Android 12 and later. | BLE Discovery and related proximity views. | BLE scanning is unavailable. |
| `BLUETOOTH_CONNECT` | Access supported Bluetooth connection/device details on Android 12 and later. | Bluetooth device details and supported interactions. | Some Bluetooth details/interactions may be unavailable. |
| `BLUETOOTH` / `BLUETOOTH_ADMIN` | Legacy Bluetooth permissions for Android 11 and earlier. | Legacy Bluetooth operations. | Bluetooth functions may be limited on older Android versions. |
| `POST_NOTIFICATIONS` | Show app notifications on Android 13 and later. | Security/status notifications. | Alerts may remain in-app but will not appear in the notification shade. |
| `FOREGROUND_SERVICE` and applicable service-type permissions | Run a user-visible foreground monitoring task where supported and started under current Android rules. | Continuous/background monitoring. | Background monitoring may not start or may be stopped by the OS. |

### Location permission and privacy

Android may require location permission for cellular identifiers and Wi-Fi/Bluetooth scan results even when the user is not asking for a map. Granting location access can expose sensitive information. Enable it only when needed, choose the least-privileged option that supports the feature, and review Android's permission indicators/settings. Location permission does not guarantee that a device will provide every radio field.

### VPN consent

Android requires a system confirmation before an app can create a VPN connection. Review the VPN provider/configuration and approve only when you intend to route traffic through it. Disconnect the tunnel from the app or Android settings when it is no longer needed.

## Evidence, interpretation and privacy

- **Real-world conditions:** Data depends on the Android framework, device hardware, modem firmware, carrier, permissions and current radio/network environment.
- **Missing is not negative:** `UNAVAILABLE`, `STALE`, `ERROR` or `UNVERIFIED` means the data could not be obtained or validated to the expected level; it does not mean the environment is safe.
- **No guaranteed detection:** Consumer Android apps cannot independently authenticate every cellular base station or inspect all baseband, kernel, radio-firmware or hardware behavior.
- **External services:** Some features may contact external providers for map tiles, cell registry enrichment, public-IP/connectivity checks, speed tests, AI analysis or VPN directory/provisioning. Refer to the relevant screen and Android network indicators before running those functions. External services may receive request metadata such as IP address and request timing.
- **Local records:** The app includes local persistence for supported history/evidence features. This README does not promise that every feature is offline-only or that no information is ever sent externally; online features necessarily communicate with their configured providers.
- **Sensitive exports:** Reports can contain identifiers, timestamps and location/network context. Share them only with trusted recipients and remove them from shared storage when no longer required.

## Troubleshooting

| Symptom | Checks and suggested action |
|---|---|
| No cell ID or cellular values | Confirm that the device has telephony hardware and an active SIM/eSIM where required. Grant `READ_PHONE_STATE` and the location permission requested by Android. Turn on Location services if required by the OS. Reopen the screen or refresh. Some carriers/devices intentionally omit fields. |
| Cellular information is stale | Move to an area with coverage, wait for the modem to report a new observation, then refresh. A handover or temporary radio outage can interrupt updates. |
| Wi-Fi scan list is empty | Confirm Wi-Fi is enabled, grant the requested location/nearby-device permissions, and retry in the foreground. Android limits scan frequency and may return cached or no results. |
| BLE devices are not visible | Confirm Bluetooth is enabled and `BLUETOOTH_SCAN` (and, if requested, `BLUETOOTH_CONNECT`) is granted. Nearby devices must be advertising and in range. Some devices use rotating/private addresses. |
| GNSS position is unavailable or inaccurate | Go outdoors with a clear view of the sky, enable device Location, grant the required permission and allow time for a satellite fix. Indoor use and urban obstructions reduce accuracy. |
| Network check fails | Check internet connectivity, captive-portal sign-in, mobile-data limits, DNS/firewall restrictions and provider availability. Retry later if the external endpoint is unavailable. |
| Speed test is slow or inconsistent | Stop downloads/VPNs running elsewhere, compare Wi-Fi and cellular separately, and repeat at another time. Remember that test endpoints and network load affect results. |
| VPN will not connect | Confirm Android VPN consent was granted, the device has internet access, the profile/server is valid and another VPN is not conflicting. Check system VPN settings and any displayed error. |
| Notifications are missing | On Android 13+, grant notification permission. Check notification channels, app notification settings, Do Not Disturb and configured quiet hours. |
| Monitoring stops in the background | Check battery optimization/background restrictions and notification permission. Start monitoring from the app's visible control; Android may limit background execution. |
| Export cannot be saved/shared | Check available storage and the file-sharing destination. Grant any permission explicitly requested by Android and use the app's share/export flow. |
| App crashes or displays unexpected values | Update to the latest available build, restart the app/device and capture the screen, Android version, device model and non-sensitive error details for a support report. Do not post API keys, tokens, phone numbers or raw location data publicly. |

## Compatibility and installation

The project configuration declares a **minimum Android API level of 24** and a **target API level of 36**. Actual feature support depends on Android version, device hardware and the permissions available on that device. A device without cellular hardware or BLE support can still use unrelated features, but those telemetry functions will be unavailable.

### Install from an official release

1. Open the project's [GitHub Releases](https://github.com/MarkoUzelac/Sentinel-shield-pro/releases).
2. Download the APK attached to the release you intend to install.
3. Verify any checksum published with that same release.
4. Open the APK on your Android device and follow the system installation prompts. Android may require you to allow the source app to install unknown apps.
5. Launch Sentinel Shield PRO and review the permission setup.

Only install APKs from a release source you trust. A debug APK is intended for testing and is not equivalent to a Play Store production release. Do not assume a file exists or is current merely because a previous release or README mentioned it; check the actual release assets and checksums.

## Known limitations

- Cellular and radio data availability differs by phone, chipset, modem firmware, carrier and Android build.
- Android permission and background-execution policies can throttle or deny location, Wi-Fi, Bluetooth and continuous monitoring operations.
- External cell databases provide estimates and may be incomplete, delayed or inaccurate.
- Nearby BLE broadcasts do not reliably identify a device owner or establish malicious intent.
- Signal anomalies and rule-based threat findings are not proof of an IMSI catcher, rogue base station or targeted surveillance.
- A VPN can protect traffic routed through the tunnel on an untrusted network, but it does not make a user anonymous, prevent all tracking or protect a compromised device.
- This application does not replace mobile OS updates, secure configuration, endpoint protection, professional incident response or carrier/network-operator investigation.

## Support

For a reproducible issue, open a GitHub issue in the [Sentinel Shield PRO repository](https://github.com/MarkoUzelac/Sentinel-shield-pro). Include the app version, device model, Android version, affected screen and sanitized error details. Do not attach credentials, API keys, private signing material, phone numbers, precise location history or other personal data.

---

**Sentinel Shield PRO — inspect observations, understand limitations, and verify before concluding.**
