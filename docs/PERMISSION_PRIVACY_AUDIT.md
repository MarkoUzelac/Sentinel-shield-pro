# Permission and Privacy Review

## Principle of Least Privilege
The manifest does not request `READ_PHONE_NUMBERS` or `READ_SMS`. This is not a Google Play compliance determination. Check the merged manifest in the release bundle and the [store checklist](GOOGLE_PLAY_RELEASE_CHECKLIST.md).

## Retained Permissions & Purpose
- `INTERNET` & `ACCESS_NETWORK_STATE`: Network status, map tiles, optional tower lookups, connectivity tests and VPN features.
- `ACCESS_FINE_LOCATION` & `ACCESS_COARSE_LOCATION`: GNSS signal telemetry and Cell tower monitoring.
- `READ_PHONE_STATE`: Optional SIM and carrier details.
- `ACCESS_WIFI_STATE`: Wi-Fi connection and access point information where Android permits it.
- `BLUETOOTH_SCAN` & `BLUETOOTH_CONNECT`: BLE security scanner.
- `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_LOCATION`: User-started monitoring that can continue while another app is visible. Idle cell logging is a separate WorkManager option and is off by default.
- `POST_NOTIFICATIONS`: Security alert notifications.

## Data Governance
Core diagnostics use local storage. Internet requests can disclose an IP address and, depending on the feature, map tile coordinates, cell identifiers or VPN connection information. Reports may contain location and device identifiers. The default 1.0.6 candidate has no configured cloud account. A build with cloud sync or AI enabled needs a separate assessment of data handling and account deletion before distribution.

The [privacy notice](../site/legal/privacy.html) is also bundled for offline access in the permission wizard and system settings. WARP registration and VPN routing require separate confirmation. Verify the disclosures on a device before completing Data safety.
