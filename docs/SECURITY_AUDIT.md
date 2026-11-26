# Sentinel Shield PRO — Security & Privacy Audit

## Security Architecture
1. **Evidence-First Doctrine:** Zero synthetic telemetry or `Math.random()` fallbacks. Unreachable or restricted hardware states explicitly report `UNAVAILABLE` or `ACTIVE_UNVERIFIED`.
2. **Runtime Permissions:** Explicitly checks and requests `ACCESS_FINE_LOCATION`, `READ_PHONE_STATE`, `ACCESS_WIFI_STATE`, `BLUETOOTH_SCAN`, and `BLUETOOTH_CONNECT`.
3. **Data Minimization:** No sensitive telemetry is uploaded to external servers. Local storage uses secure encrypted preferences where applicable.
4. **Network Security:** Strict HTTPS enforcement for connectivity probes and throughput benchmarks.
