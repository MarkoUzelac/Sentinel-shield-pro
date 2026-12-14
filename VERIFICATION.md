# APK verification

Use this to check that a Sentinel Shield PRO download matches the CI build and was signed by the release key.

## 1. SHA-256

Every release publishes `SHA256SUMS.txt` next to the APK and, when signing secrets are configured, the AAB.

```bash
# Linux / macOS
sha256sum -c SHA256SUMS.txt

# Windows (PowerShell)
Get-FileHash .\SentinelShieldPRO-1.0.0-release.apk -Algorithm SHA256
# Compare the hash with SHA256SUMS.txt
```

A matching hash means the file is the one CI uploaded. It does not by itself prove the code is free of bugs.

The debug artifact is named `SentinelShieldPRO-<version>-debug.apk`. It is a fallback build, not the publicly signed release. Prefer `SentinelShieldPRO-<version>-release.apk` and the matching `.aab`.

## 2. Signing certificate

`SIGNING-CERTS.txt` in the signed release contains `apksigner verify --print-certs` output for the APK and `jarsigner -verify` output for the AAB.

```bash
# APK
apksigner verify --print-certs SentinelShieldPRO-1.0.0-release.apk
keytool -printcert -jarfile SentinelShieldPRO-1.0.0-release.apk

# App Bundle
jarsigner -verify -certs SentinelShieldPRO-1.0.0-release.aab
```

The certificate fingerprint must match `SIGNING-CERTS.txt`. A different fingerprint means the file was not produced by this repository's release key.

The production release workflow fails closed when any required signing secret (`KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, or `KEY_ALIAS`) or the pinned `PRODUCTION_CERT_SHA256` repository variable is missing. It does not fall back to a debug key, and it does not publish a release APK/AAB when signing validation fails. The separate TEST workflow may upload a clearly labeled debug APK for evaluation; it is not a production release, is not signed with the approved production identity, and must not be presented as an update-compatible production artifact.

## 3. VirusTotal

1. Download the release APK from the GitHub Release.
2. Upload it to https://www.virustotal.com.
3. Compare the report URL (`https://www.virustotal.com/gui/file/<SHA256>`) with the SHA-256 in `SHA256SUMS.txt`.

A clean VirusTotal result means no matching engine signature. It does not prove the absence of unknown vulnerabilities.

## 4. What this proves

- The file was not modified after CI hashed it.
- The signed file was produced with the repository release key whose fingerprint is in `SIGNING-CERTS.txt`.
- Unit tests and the Android lint gate ran in the verify job before the signed job.

It does not prove that heuristic cell-anomaly results are confirmed surveillance, or that the app blocks sophisticated exploits. See the limitations in the README.

## 5. Suggested order

1. Download the release APK or AAB, `SHA256SUMS.txt`, and `SIGNING-CERTS.txt`.
2. Check the SHA-256.
3. Check the signing certificate.
4. Optionally upload the APK to VirusTotal.
5. Install only the file you checked. Turn off "install unknown apps" again afterward.


## Recovery integration gate — 2026-12-14

Integration pull request: https://github.com/MarkoUzelac/Sentinel-shield-pro/pull/18

- PR #18 combines the CellInfo permission model, Radar/geospatial lifecycle hardening, App Check-protected OpenCellID Worker integration, Gradle/release workflow changes, and explicit external tower-lookup consent.
- External tower lookup is disabled by default. Consent is persisted on-device and revocation prevents subsequent external lookups. Local evidence and cached tower records remain available.
- Radar scope plotting is limited to externally geolocated cellular observations with a valid device GPS fix; Wi-Fi, BLE and unlocated cells are signal-feed items, not invented bearings or ranges.
- The production branch and production signing identity were not changed. The Worker deployment workflow is restricted to `main` pushes or manual dispatch.
- CI on the initial integrated commit and its follow-up attempts failed before visible job steps. GitHub returned `steps: null`; job-log downloads returned `BlobNotFound`. No Gradle compilation, unit-test, lint or CodeQL result was produced by those attempts. These failures are not evidence of a source-level test failure and are not passing validation.
- Physical-device checks for GPS/compass, CellInfo with/without optional phone-state access, RF scanner lifecycle, BLE/Wi-Fi and consent revocation remain outstanding.
- Do not merge this draft or publish a production APK/AAB until a fresh CI run on the exact PR head succeeds and the physical-device, Worker/App Check and production signing gates are independently verified.
