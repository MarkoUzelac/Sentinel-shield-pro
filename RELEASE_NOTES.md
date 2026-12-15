# Sentinel Shield PRO — v1.0.4 Release Candidate

**Publisher:** UZY LABS  
**Package:** `com.uzylabs.sentinelshield.prosec`  
**Candidate versionName:** `1.0.4`  
**Derived versionCode:** `10004`  
**Status:** Release candidate — production publication is gated on source, CI, signing and device verification.

## Candidate feature scope supplied for v1.0.4

The requested release scope includes:

- **Forensic CSV and JSON export:** combine recorded telemetry and tower reference data in standardised export files, with SHA-256 integrity information.
- **Evidence & Reports:** add an export-format selection dialog for forensic output.
- **Real-time signal chart:** progressive curve animation with `PathMeasure` and vertical Phosphor styling.
- **Quick Settings:** an Android `TileService` for starting/stopping the IMSI scanner.

These are target release requirements. The production workflow checks the named implementation and Android manifest declarations in the exact source revision; the feature list is not, by itself, proof that the code is present or runtime-tested.

## Automated build and verification

The Android release workflow is:

`.github/workflows/release.yml`

It uses the checked-in Gradle Wrapper, JDK 17 and the project's Android SDK configuration. Pull requests run unit tests, Android lint and a Debug APK build. Release tags/manual signed-release requests additionally require:

1. The v1.0.4 feature inventory to pass against the source tree and manifest.
2. The existing production keystore and alias to be available through GitHub Actions secrets.
3. `PRODUCTION_CERT_SHA256` to contain the approved signer fingerprint.
4. Release APK/AAB compilation, package/version checks, APK alignment and signature verification.
5. SHA-256 checksums generated from the exact output files.

A Debug build is not a production release. Missing signing material or a signer mismatch must fail closed; no replacement certificate is generated.

## Publication

Only verified signed release assets may be published to the public repository:

https://github.com/MarkoUzelac/sentinel-shield-pro-download

The public catalogue and download portal are:

https://sentinel-shield-pro-download.pages.dev/

The publishing job requires a scoped `PUBLIC_DOWNLOAD_REPO_TOKEN`. Public publication remains opt-in for manual dispatch and automatic only for a valid release-tag workflow after all signed-release gates pass.

## Signing identity — unresolved evidence

Earlier public records contain conflicting SHA-256 certificate fingerprints for the original primary installation and the source manifest. Do not copy either value into a production workflow variable until the existing keystore certificate is compared with the APK installed by the owner and the signing lineage is confirmed. The workflow intentionally requires a protected `PRODUCTION_CERT_SHA256` value and verifies the exact APK/AAB signer against it.

## Previous baseline notes

The original v1.0.0 baseline introduced the primary package identity `com.uzylabs.sentinelshield.prosec`, local VPN/DNS filtering, tracker inspection, forensic workflows, threat-feed integrations and R8 optimisation.

The 14 December 2026 stability notes describe Radar IQ coordinate validation, RF scanner permission gating, lifecycle-aware GPS/compass handling and OpenCellID opt-in controls. Earlier local test results do not replace a fresh CI run on the release commit or physical-device validation.

## Production readiness

Do not mark v1.0.4 as production-ready until all required source features are present, CI passes, the approved signing identity matches, the exact assets are published with their checksums, and installation/upgrade testing has passed on a physical Android device.
