# Sentinel Shield PRO — artifact verification

This procedure applies to artifacts produced by
`.github/workflows/release.yml`.

## 1. Identify the artifact class

The workflow creates two different classes of artifacts:

- `SentinelShieldPRO-<version>-debug.apk`: installable CI test build, signed
  with a debug key. It is not a production release and may not update an
  existing production-signed installation.
- `SentinelShieldPRO-<version>-release.apk` and
  `SentinelShieldPRO-<version>-release.aab`: produced only after the
  production feature, signing, certificate, build and verification gates pass.

A Debug artifact must never be labelled or published as a production APK.

## 2. Verify SHA-256

The matching artifact directory contains `SHA256SUMS.txt`.

Linux/macOS:

```bash
sha256sum -c SHA256SUMS.txt
```

Windows PowerShell:

```powershell
Get-FileHash .\SentinelShieldPRO-1.0.4-release.apk -Algorithm SHA256
```

Compare the computed digest with the exact filename entry in
`SHA256SUMS.txt`. A matching digest proves file integrity relative to that
checksum record; it does not prove that the application is free of defects.

## 3. Verify APK signer

The release artifact includes `APK-SIGNATURE.txt`.

```bash
apksigner verify --verbose --print-certs SentinelShieldPRO-1.0.4-release.apk
```

For a production release, the SHA-256 signer digest must match the approved
`PRODUCTION_CERT_SHA256` repository variable used by the workflow. Do not
substitute a debug key or an unverified historical fingerprint.

For a Debug artifact, expect a debug certificate. It is not the production
signing identity.

## 4. Verify AAB signer

The release artifact includes `AAB-SIGNATURE.txt` and
`AAB-CERTIFICATE.txt`.

```bash
jarsigner -verify -certs -verbose SentinelShieldPRO-1.0.4-release.aab
keytool -printcert -jarfile SentinelShieldPRO-1.0.4-release.aab
```

The AAB certificate fingerprint must equal the approved production
fingerprint and the APK signer fingerprint.

## 5. Production release gates

The workflow fails closed. It does not silently skip signing when required
secrets are missing. The signed release requires:

- `ForensicDataExporter` implementation in the Android source.
- `ImsiScannerTileService` implementation and correct Quick Settings
  declarations in `AndroidManifest.xml`.
- The required signal-chart implementation.
- `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD` and `KEY_ALIAS`
  repository secrets.
- A reconciled `PRODUCTION_CERT_SHA256` repository variable.
- Successful Release APK/AAB compilation, package/version checks,
  alignment/signature verification and checksums.

No replacement signing key or guessed fingerprint is permitted.

## 6. Physical-device validation

Before production publication, test the exact signed APK on a physical
Android device:

1. Record device model and Android version.
2. Confirm package ID and displayed app version.
3. Test clean installation.
4. Test upgrade over the existing production-signed installation.
5. Exercise the forensic export and Quick Settings tile.
6. Confirm app startup, permissions, background behavior and uninstall.
7. Record the test outcome and exact APK SHA-256.

Do not attempt an in-place upgrade with a Debug-signed APK.

## 7. Security limitations

SHA-256 proves that a downloaded file matches the checksum record. A valid
signature proves signing-key continuity relative to the trusted certificate.
Neither proves absence of vulnerabilities or correctness of telemetry.

VirusTotal or another static scan is supplementary evidence, not a
replacement for source review, automated testing or physical-device checks.


## 8. Hosted-runner admission recheck — 2026-12-16

A minimal checkout-free Ubuntu hosted-runner diagnostic completed successfully:

- Workflow: **Runner admission diagnostic**
- Run: https://github.com/MarkoUzelac/Sentinel-shield-pro/actions/runs/49684665194
- Commit: `78f9947c548699fe967ade95d00743abe6487ef6`
- Job: `Hosted runner admission probe`
- Result: `success`; the shell step executed and printed the runner metadata.

This proves that a GitHub-hosted runner could be admitted for this repository at the time of this probe. It does not prove Android build, tests, lint, CodeQL or Linkex review have passed. The Android workflow must be triggered again on the exact release-candidate head and its real job results inspected before release approval.
