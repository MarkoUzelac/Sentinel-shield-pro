# Standalone Android release runner

This runner replaces the need for a GitHub-hosted Actions build machine. It runs the Gradle build locally on a dedicated Linux host, a self-managed VM, or a Linux workstation, then can publish the verified static download portal to Cloudflare Pages.

## Why this exists

The supplied SDK installation log failed while requesting `platforms;android-37`. The app module declares Android SDK 36.1. The runner installs the project-matched SDK packages and deliberately does not request API 37.

## Host requirements

- Ubuntu/Debian x86_64 (recommended), JDK 17, Git, curl, unzip, Python 3, Node.js/npm.
- Android SDK command-line tools with `sdkmanager`.
- Android platform 36.1, platform 36 and Build Tools 36.0.0 (the `setup` command installs these).
- Enough disk space for Gradle, Android SDK and release artifacts.

Termux on the phone can be used to SSH into this Linux runner, but Android/Termux is not the supported Android SDK build host for this project. Keep the actual signing key on a controlled Linux host or encrypted secret store.

## Commands

```bash
bash scripts/runner/sentinel-ci.sh setup
bash scripts/runner/sentinel-ci.sh test
bash scripts/runner/sentinel-ci.sh release 1.0.5
bash scripts/runner/sentinel-ci.sh deploy 1.0.5
# Or build, verify and deploy in one invocation:
bash scripts/runner/sentinel-ci.sh all 1.0.5
```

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

Do not use the supplied 1.0.1 Debug APK as a production signing source. The production signer fingerprint must be reconciled against the installed production app / trusted release record before setting `EXPECTED_CERT_SHA256`.

## Cloudflare deployment

Clone the public portal separately and provide its local path:

```bash
git clone https://github.com/MarkoUzelac/sentinel-shield-pro-download.git "$HOME/sentinel-shield-pro-download"
export PORTAL_DIR="$HOME/sentinel-shield-pro-download"
export CLOUDFLARE_ACCOUNT_ID='your-cloudflare-account-id'
export CLOUDFLARE_API_TOKEN='token-with-pages-edit-only'
```

The deploy command copies only the verified Release APK/AAB, checksum, build report and signature evidence into `downloads/vVERSION/`. It updates the release card in `download.html`, deploys the static portal using Wrangler and performs HTTP smoke tests against the homepage, catalogue, APK, AAB and checksum URLs.

The Cloudflare token must have Pages:Edit for the intended account. Do not put the token in source control or the public portal repository.

## Release policy

- Pull request / test command: tests, lint and Debug artifact only; no public publication.
- Production release: explicit `release VERSION` command, approved existing keystore and pinned certificate.
- Deployment: only after successful signing and integrity checks.
- No Debug APK is copied to the public portal.
- This runner does not create a GitHub Release or modify the Android repository's production `main` branch.
