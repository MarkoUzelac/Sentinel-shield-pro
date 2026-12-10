# Production Signing Readiness Report

## Status: KEY GENERATED — GITHUB CONFIGURATION PENDING

- **Product:** Sentinel Shield PRO
- **Developer:** UZY LABS
- **Application ID:** `com.uzylabs.sentinelshield.prosec`
- **Keystore:** New permanent production JKS generated for the first official release.
- **Alias:** `sentinelshieldpro-release`
- **Key algorithm:** RSA 4096
- **Certificate signature:** SHA256withRSA
- **Certificate SHA-256:** `AEC65B73CD4065461A934C17C43F588776F129300FE0AE4309D530C6C4C9B4D5`
- **Local verification:** JKS contains one `PrivateKeyEntry`; alias and certificate fingerprint verified.
- **Repository hygiene:** Keystore and credentials are not committed to Git.
- **GitHub Actions secrets:** Not yet configured.
- **GitHub Actions variable:** `PRODUCTION_CERT_SHA256` not yet configured.
- **Production APK/AAB:** Not yet built or signed for the new package identity.

## Required owner configuration

Add these repository Actions secrets:

- `KEYSTORE_BASE64`
- `STORE_PASSWORD`
- `KEY_PASSWORD`
- `KEY_ALIAS` = `sentinelshieldpro-release`

Add this repository Actions variable:

- `PRODUCTION_CERT_SHA256` = `AEC65B73CD4065461A934C17C43F588776F129300FE0AE4309D530C6C4C9B4D5`

After configuration, run the signed production workflow on the reviewed release commit. Confirm APK and AAB signatures match the pinned fingerprint before publishing.

Never commit the keystore, private key, Base64 keystore payload, or passwords. Never paste passwords into issues, pull requests, or chat messages.
