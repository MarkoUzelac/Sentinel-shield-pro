# Sentinel Shield PRO — v1.0.4 Release Candidate

**Publisher:** UZY LABS  
**Package:** `com.uzylabs.sentinelshield.prosec`  
**Candidate versionName:** `1.0.4`  
**Selected versionCode:** `10400` (continues the previously recorded `1.0.1 / 10100` numbering and is higher)  
**Status:** Release candidate — NOT production-ready.

## Candidate feature scope

The requested v1.0.4 scope is:

- Forensic CSV and JSON export with SHA-256 integrity information.
- Evidence & Reports export-format selection.
- Animated real-time signal chart using `PathMeasure` and Phosphor styling.
- Android Quick Settings **Cell Watch** tile for starting/stopping cellular telemetry. It does not read IMSI or independently confirm IMSI-catcher activity.

The feature list is a target specification, not proof that each feature exists
or has passed runtime testing. The production workflow checks the concrete
source identifiers and manifest declarations before signing.

## CI/CD architecture

Canonical workflow:

`.github/workflows/release.yml`

It uses the checked-in Gradle Wrapper and JDK 17. Pull requests run:

1. `:app:testDebugUnitTest`
2. `:app:lintDebug`
3. `:app:assembleDebug`
4. APK package/version, signature and SHA-256 checks
5. A 30-day Debug artifact upload

CodeQL remains a separate source-analysis workflow and uses the Gradle Wrapper
for its Android debug build. Duplicate Android CI and Test Build workflows
are retired to prevent repeated runner allocation and ambiguous status checks.

## Current validation record

PR #27 merged the release workflow architecture into `main`, but its
GitHub Actions runs ended in `startup_failure` before normal job steps
executed. Therefore this record does NOT claim a successful build, unit-test,
lint, APK assembly or CodeQL result on the merge commit.

The new pull request must demonstrate fresh successful CI runs before this
candidate can advance.

## Production signing configuration

The signed release requires these repository secrets:

- `KEYSTORE_BASE64`
- `STORE_PASSWORD`
- `KEY_PASSWORD`
- `KEY_ALIAS`

It also requires the repository variable:

- `PRODUCTION_CERT_SHA256`

The fingerprint must be established by comparing the original installed
production APK with the existing keystore certificate and confirming signing
lineage. Existing records contain conflicting fingerprints. Do not guess,
copy an unverified value or generate a replacement production key.

Missing signing material or a signer mismatch must fail closed.

## Public publication

Only the exact signed APK/AAB files that pass all release checks may be
published to:

https://github.com/MarkoUzelac/sentinel-shield-pro-download

The public catalogue is:

https://sentinel-shield-pro-download.pages.dev/

The public site must display a version as a production download only after
the corresponding public Release assets exist and their SHA-256 and signer
evidence have been checked. The catalogue must not turn a Debug artifact or
private-source URL into a public production download.

## Physical-device acceptance

Before production publication:

- Verify clean installation on a physical Android device.
- Verify upgrade compatibility with the existing production-signed app.
- Exercise forensic CSV/JSON export and its integrity information.
- Exercise the IMSI Quick Settings tile and permission behavior.
- Record device/Android version, test outcome and tested APK SHA-256.

## Release decision

v1.0.4 remains a release candidate. Do not create a production tag, publish
an APK/AAB, or remove the production gate until source implementation, CI,
signing identity, public asset publication and physical-device verification
are all complete.
