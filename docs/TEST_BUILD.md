# Sentinel Shield PRO — Test Build and Signing Policy

## Why there are two build tracks

Sentinel Shield PRO has separate test and production build paths:

- **TEST BUILD** uses the Android Gradle debug variant. It is installable for evaluation, is explicitly debuggable, and is never represented as a production release.
- **PRODUCTION RELEASE** is blocked until the generated UZY LABS production keystore and its certificate SHA-256 fingerprint are configured as protected GitHub Actions secrets/variables.

A newly generated debug or test key is not the same identity as a previously distributed production key. Do not use a test APK to update an installation signed by another certificate.

## Automated TEST BUILD

Workflow: [Sentinel Shield PRO — Test Build](../.github/workflows/test-build.yml)

Triggers:
- Pushes to `main`.
- Pushes to `work/**` branches.
- Pull requests targeting `main`.
- Manual `workflow_dispatch`.

The workflow:
1. Builds `:app:assembleDebug`.
2. Runs `:app:testDebugUnitTest` and `:app:lintDebug`.
3. Confirms the expected application ID and version metadata.
4. Confirms the artifact is a debuggable build.
5. Checks ZIP alignment and verifies the APK signature with Android `apksigner`.
6. Creates a SHA-256 checksum and build metadata report.
7. Uploads the TEST APK and reports as a 30-day GitHub Actions artifact.

The workflow does not use or create a production keystore, does not create a GitHub Release, and does not upload binaries to the public `Veilward-Free` repository. If `debug.keystore` is missing, the job generates an ephemeral debug keystore and does not commit it.

## Verified baseline TEST APK (10 December 2026)

The latest successful baseline on `main` is Android CI run **#226**:

- Commit: `92035a1a152d02cac6f435d789897edf7d881233`
- Historical package ID: `com.aistudio.sentinelshield.prosec` (before the UZY LABS migration).
- Version: `1.0.0` (`versionCode=1`)
- Variant: `debug`
- Minimum SDK: API 24
- Target SDK: API 36
- Unit tests: **73 passed; 0 failures; 0 errors; 0 skipped**
- Android lint: **0 errors; 50 warnings**
- CI result: **success**
- Artifact: `sentinel-shield-ci-226`

Run URL: https://github.com/MarkoUzelac/Sentinel-shield-pro/actions/runs/48492788616

This historical baseline artifact was generated before the dedicated TEST BUILD workflow was added. The dedicated workflow will create its own artifacts on subsequent qualifying events.

## UZY LABS production signing identity

The new production keystore was generated and its JKS entry and certificate were verified locally. It is not committed to this repository. The application package migration to `com.uzylabs.sentinelshield.prosec` is a new Android package identity; existing installs under the old package do not update in place.

## Production signing prerequisites

The production workflow requires all of the following repository Actions secrets:

- `KEYSTORE_BASE64`
- `STORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

It also requires the non-secret Actions variable:

- `PRODUCTION_CERT_SHA256`

The approved new production identity was generated and locally verified for the first official release (no previous production release exists). Alias: `sentinelshieldpro-release`; RSA 4096; SHA256withRSA. Certificate SHA-256: `AEC65B73CD4065461A934C17C43F588776F129300FE0AE4309D530C6C4C9B4D5`. Set `PRODUCTION_CERT_SHA256` to this exact value. Do not substitute the debug certificate fingerprint.

Never commit a keystore, private key, or password to the repository. Do not paste credentials into issues, pull requests, or chat messages.

## Installation note

Download the APK from the Actions artifact attached to the relevant successful run, extract the APK from the artifact ZIP, and install it on a compatible Android device after granting the browser/file manager permission to install unknown apps.

Because runner-generated debug signing identity may change between clean CI runners, an update from one TEST BUILD to a later TEST BUILD is not guaranteed. Uninstalling the prior test build may be necessary. Never uninstall an existing production installation merely to test this APK unless its data has been backed up and the owner explicitly accepts the consequences.

## Release status

A successful TEST BUILD proves that the debug variant compiles and packages. It does **not** prove that the production release is ready. Production readiness still requires the generated signing identity to be added to protected GitHub Actions secrets, successful signed APK/AAB validation, review of remaining application findings, and explicit release approval.
