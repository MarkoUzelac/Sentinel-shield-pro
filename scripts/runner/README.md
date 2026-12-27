# Standalone Android release runner

Run on a controlled build host. The paid Play build is never copied to the public site, GitHub releases or public CI artifacts.

## Why this exists

The supplied SDK installation log failed while requesting `platforms;android-37`. The app module declares Android SDK 36.1. The runner installs the project-matched SDK packages and deliberately does not request API 37.

## Host requirements

- Ubuntu/Debian x86_64 (recommended), JDK 17 or 21, Git, curl, unzip, Python 3.11 or newer.
- Android SDK command-line tools with `sdkmanager`.
- Android platform 36.1, platform 36 and Build Tools 36.0.0 (the `setup` command installs these).
- Enough disk space for Gradle, Android SDK and release artifacts.
- Set `ANDROID_HOME` and `BUNDLETOOL_JAR` to absolute paths. Use Google's [bundletool-all 1.18.3](https://github.com/google/bundletool/releases/tag/1.18.3); verify the JAR with the published SHA-256 pinned in [release.yml](../../.github/workflows/release.yml).

Termux on the phone can be used to SSH into this Linux runner, but Android/Termux is not the supported Android SDK build host for this project. Keep the actual signing key on a controlled Linux host or encrypted secret store.

## Commands

```bash
bash scripts/runner/sentinel-ci.sh setup
bash scripts/runner/sentinel-ci.sh test
bash scripts/runner/sentinel-ci.sh candidate 1.0.6
# Only after securely configuring the existing upload key:
bash scripts/runner/sentinel-ci.sh release 1.0.6
```

`candidate` uses the release variant, including R8 and resource shrinking, with no signing identity. The APK and AAB in `release/1.0.6/unsigned/` are for inspection only. The regular `assembleRelease` and `bundleRelease` tasks still require signing. The `release` command stages verified files separately in `release/1.0.6/signed/`.

## Signing environment

Use the existing production keystore only. Never generate a replacement key for an app update.

```bash
export KEYSTORE_PATH="$HOME/secure/sentinel-production.jks"
export STORE_PASSWORD='...'
export KEY_PASSWORD='...'
export KEY_ALIAS='...'
export EXPECTED_CERT_SHA256='64_HEX_CHARACTERS_FROM_APPROVED_PRODUCTION_CERT'
```

The runner validates the keystore alias certificate fingerprint before Gradle is allowed to sign. It then verifies APK alignment, package/version identity, APK signature, AAB signature, both signer fingerprints and SHA-256 checksums. Secrets are read from the process environment and are never written to the build report.

Use the **upload** certificate from Play Console for `EXPECTED_CERT_SHA256`. With Play App Signing the app signing key used by Google for installed APKs may differ. Never pin a debug signer. Do not commit either staging folder. Keep the R8 mapping for each signed release on private storage.

## Submission

Set the paid price and countries in Play Console before any public distribution. Use only the verified signed AAB for testing and promotion. The runner never creates a key, assigns a price, or publishes an APK. See the [Play checklist](../../docs/GOOGLE_PLAY_RELEASE_CHECKLIST.md).
