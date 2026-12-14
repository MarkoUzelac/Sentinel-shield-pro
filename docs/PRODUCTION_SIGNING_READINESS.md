# Production Signing Readiness Report

## Status: RELEASE 1.0.1 — SIGNING CONFIGURATION REQUIRED

- **Product:** Sentinel Shield PRO
- **Developer:** UZY LABS
- **Application ID:** `com.uzylabs.sentinelshield.prosec`
- **Keystore:** New permanent production JKS generated for the 1.0.1 public release candidate.
- **Alias:** `sentinelshieldpro-release`
- **Key algorithm:** RSA 4096
- **Certificate signature:** SHA256withRSA
- **Certificate SHA-256:** `AEC65B73CD4065461A934C17C43F588776F129300FE0AE4309D530C6C4C9B4D5`
- **Local verification:** JKS contains one `PrivateKeyEntry`; alias and certificate fingerprint verified.
- **Repository hygiene:** Keystore and credentials are not committed to Git.
- **GitHub Actions secrets:** Not yet configured.
- **GitHub Actions variable:** `PRODUCTION_CERT_SHA256` not yet configured.
- **Production APK/AAB:** Not yet built or signed for version 1.0.1 (versionCode 10100).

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


## Release 1.0.1 gate

- Target version: `1.0.1`.
- Target versionCode: `10100` (derived by the release workflow from tag `v1.0.1`).
- The recorded certificate fingerprint above is a candidate key record only. The actual APK and AAB signer must still be verified against `PRODUCTION_CERT_SHA256` on the release artifacts.
- Do not publish a public download until the signed workflow passes and the public release asset has been independently verified.
