# Permission and Privacy Review

## Principle of Least Privilege
All non-essential permissions (such as `READ_PHONE_NUMBERS` and `READ_SMS`) have been removed from `AndroidManifest.xml` to ensure full compliance with Google Play Developer Program policies.

## Retained Permissions & Purpose
- `INTERNET` & `ACCESS_NETWORK_STATE`: Fetching threat intelligence feeds and online vulnerability checks.
- `ACCESS_FINE_LOCATION` & `ACCESS_COARSE_LOCATION`: GNSS signal telemetry and Cell tower monitoring.
- `BLUETOOTH_SCAN` & `BLUETOOTH_CONNECT`: BLE security scanner.
- `FOREGROUND_SERVICE`: Continuous local VPN DNS sinkhole and telemetry worker execution.
- `POST_NOTIFICATIONS`: Security alert notifications.

## Data Governance
- All core security scans, telemetry logs, and DNS blocking actions occur 100% locally on-device.
- No personal user data or telemetry is transmitted to external servers.
