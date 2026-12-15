# Sentinel Shield PRO — Production Recovery Status

**Mission date:** 2026-12-15  
**Source repository:** private — https://github.com/MarkoUzelac/Sentinel-shield-pro  
**Production branch:** `main`  
**Recovery branch:** `chore/uzy-production-recovery-dossier-2026-12-15`

## Scope and safety
This file is a recovery dossier, not a production release declaration. Preserve the existing production signing identity. Never commit keystores, signing passwords, Firebase configuration secrets, API keys, or customer data. Debug/test APKs must be labelled and must not be presented as production builds.

## Evidence found
- The default-branch README advertises APK/AAB files under `release/`, package ID `com.uzylabs.sentinelshield.prosec`, and a specific signer fingerprint. The actual tracked artifact existence and signature must be verified before these download links are represented as valid.
- Android CI uses JDK 17, Gradle 9.3.1, and manually provisions Android SDK packages.
- Test Build also uses JDK 17 and Gradle 9.3.1 but requests Android platform `android-36.1`; this SDK package must be validated against installed SDK availability.
- CodeQL uses JDK 17 and manual Gradle build mode.
- Recent historical PR descriptions report multiple workflow failures before visible job steps, with unavailable job logs. This does not prove a Gradle, Kotlin or application defect.
- The RF Band Scanner implementation currently checks returned ACCESS_FINE_LOCATION grant or re-reads current permission state, then checks Location Services before starting. The historical note about unconditional callback startup is therefore not confirmed on current `main`; regression tests and service-level fail-closed checks remain required.
- Current RF scanner readiness and permission callback source is in `app/src/main/java/com/uzylabs/sentinelshield/prosec/ui/components/RfBandScannerCard.kt`.

## Required verification
- [ ] Get fresh GitHub Actions runs on current recovery head; record runner initialization, job steps, and logs.
- [ ] Reconcile JDK/Gradle/SDK versions with Gradle wrapper and Android Gradle Plugin constraints.
- [ ] Run assembleDebug, unit tests, lint, dependency scan and static analysis on a functioning runner.
- [ ] Verify RF scanner permission denial, permanent denial, revoked permission, location disabled and foreground-service exception paths.
- [ ] Inspect service catch blocks and ensure errors are surfaced, not silently swallowed.
- [ ] Verify all release APK/AAB paths exist, hashes match release manifests, and signatures validate.
- [ ] Compare signing certificate fingerprint against previously approved production certificate without exposing private signing material.
- [ ] Perform physical-device test matrix before release.
- [ ] Confirm download portal URLs point to verified artifacts.
- [ ] Keep production release workflow gated and unmerged until all checks pass.

## Release status
NOT RELEASE-AUTHORIZED. No build, production signing, artifact upload, source release, or production portal deployment is claimed by this dossier.
