# Sentinel Shield PRO v1.0.5 — Production Release Checklist

**Status: not ready for production.** Audited against main at `353b540`. The only installable 1.0.5 artifact is a debug test APK. Do not publish it as a production release.

Sentinel Shield PRO is a diagnostic and security-awareness tool. Its findings are heuristic indicators; it is not a spyware detector and cannot prove that a device is free of threats.

## 1. Build and signing

- [ ] **P0:** Restore GitHub Actions. Recent workflow runs, including CodeQL and the web workflow on the audited main commit, ended in `startup_failure`. Investigate the Actions settings and rerun CI on the exact release commit.
- [ ] **P0:** Revoke and rotate the two OpenCellID tokens that were committed in `.env.example` and embedded in the published debug APK. Removing them from the current tree does not remove them from Git history or downloaded APKs.
- [ ] **P0:** Locate and securely back up the owner's existing production keystore. The historical 1.0.0 AAB is signed by the UZY LABS certificate with SHA-256 `aec65b73cd4065461a934c17c43f588776f129300fe0ae4309d530c6c4c9b4d5`. The documented alias is `sentinelshieldpro-release`; Gradle defaults to `upload`, so always set the alias explicitly.
- [ ] **P0:** Configure GitHub Actions secrets `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, and `KEY_ALIAS`, plus the `PRODUCTION_CERT_SHA256` variable. Never commit keystores or passwords. Protect release tags and use a protected GitHub environment with required approval for signing and publishing.
- [ ] Keep `applicationId = com.uzylabs.sentinelshield.prosec`. Version 1.0.5 uses `versionCode = 10005`, `minSdk = 24`, `targetSdk = 36`, and `compileSdk = 36.1`. Confirm 10005 is higher than every version previously uploaded to Play. Future releases need a higher version code.
- [ ] Build with the existing signing configuration: `./gradlew :app:validateReleaseSigning :app:assembleRelease :app:bundleRelease`. R8 minification and resource shrinking are already enabled. Never sign a production artifact with the debug key.
- [ ] Verify both artifacts against the pinned production certificate, confirm the release APK is not debuggable, and inspect the merged release manifest for debug-only components.
- [ ] Move the Firebase App Check debug dependency into a debug-only source set. It is currently a regular `implementation` dependency, although runtime use is gated by `BuildConfig.DEBUG`.
- [ ] Run unit tests, `lintRelease`, and instrumented tests. The only instrumented test currently checks the application ID. Add release-build smoke tests for R8, Room, serialization, foreground services, maps, and WireGuard.
- [ ] Install the exact signed release candidate on physical devices across Android 7–16, including SIM and no-SIM devices, permission denial and revocation, Bluetooth, Wi-Fi, GNSS, foreground-service lifecycle, and VPN connect/disconnect and leak tests.
- [ ] Run CodeQL, dependency scanning, and MobSF against the final release candidate. CodeQL currently retains SARIF artifacts without uploading to GitHub Code Scanning; MobSF scans a debug APK.
- [ ] Archive the R8 `mapping.txt` and native symbols for each release and upload them to Play Console.
- [ ] If Firebase features are enabled, supply production Firebase configuration through CI secrets, register the release and Play App Signing certificates, enable Play Integrity App Check, and deploy the owner-only Firestore rules. Otherwise verify that the app degrades gracefully without Firebase.

## 2. Security and manifest

- [ ] Scan the final APK and AAB for embedded API keys and other secrets. Prefer user-supplied OpenCellID tokens or a protected backend; any shared key shipped in an APK is extractable.
- [ ] Replace `fallbackToDestructiveMigration` in `SentinelDatabase.kt` with explicit, tested Room migrations so upgrades do not erase saved evidence.
- [ ] Review the merged manifest. App-declared services are private except the Quick Settings tile, which requires `BIND_QUICK_SETTINGS_TILE`. The launcher activity is exported as expected. Libraries add further exported components and permissions; remove anything unused.
- [ ] Confirm `BLUETOOTH_SCAN` with `neverForLocation` matches actual use. If Bluetooth scan results are used to derive physical location, remove that flag and request location permission.
- [ ] Keep cleartext traffic disabled and backups disabled. Verify cloud backup and device-to-device transfer behavior on Android 11 and Android 12+.
- [ ] Verify VPN behavior on a device. The default WireGuard profile routes only IPv4 (`0.0.0.0/0`); test IPv6 and DNS leakage. Confirm that use of the Cloudflare WARP registration endpoint and VPN Gate directory complies with those services' terms, or limit production to user-imported WireGuard profiles.
- [ ] Provide local data deletion and, if accounts are enabled, in-app and web account deletion.

## 3. Distribution and GitHub release

- [ ] First run the release workflow manually with `build_release = true` and `publish_release = false`. Test the resulting signed artifacts.
- [ ] Choose the publication destination. The current workflow publishes to `MarkoUzelac/sentinel-shield-pro-download` and requires `PUBLIC_DOWNLOAD_REPO_TOKEN`; it does not create a release in the source repository. Prefer publishing a GitHub Release in the source repository, or publish to both.
- [ ] After approval, create the `v1.0.5` tag on the tested commit. Pushing a `v*` tag automatically starts signing and publishing, so do not tag early.
- [ ] Attach the production APK, production AAB, generated `SHA256SUMS.txt`, signature reports, and release notes. Download the published assets and verify their checksums again.
- [ ] Update README and both download pages to point to the production release. Remove committed APK/AAB binaries from the current tree afterward; removing them does not shrink existing Git history unless history is rewritten separately.
- [ ] If restoring a Cloudflare Pages portal, deploy it and verify every download. The current web workflow packages download pages without copying the APK into the web bundle.
- [ ] Tell debug testers that Android cannot update the debug app in place to a differently signed production app. They must export any data they need, uninstall the debug app, and then install production.
- [ ] For direct APK distribution, check Android developer verification requirements and register the package and signing certificate as required. Scan the release with Play Protect.
- [ ] F-Droid is optional. Create a separate build flavor without proprietary Firebase and Google Play services dependencies, add Fastlane metadata, and provide a reproducible tagged build. F-Droid normally signs with its own key, so users cannot switch between channels without matching signatures.

## 4. Google Play and policy

- [ ] Confirm the developer account and create the app with the existing package name. Enroll in Play App Signing and decide whether to upload the existing production key as the app signing key to preserve compatibility with direct APKs.
- [ ] Upload the signed AAB. Recheck the current target API requirement in Play Console; the project targets API 36.
- [ ] Publish a public privacy policy URL and link it inside the app and in Play Console.
- [ ] Complete Data Safety from actual behavior: precise and approximate location, cellular identifiers, nearby Bluetooth devices, account name and email, VPN traffic, maps, public-IP checks, OpenCellID lookups, optional AI analysis, and cloud sync of evidence. Correct `docs/PERMISSION_PRIVACY_AUDIT.md`, which currently says no personal data is transmitted.
- [ ] Add prominent in-app disclosure and consent before collecting or sending sensitive data. Declare the location foreground services and provide any requested demonstration.
- [ ] Submit the VpnService declaration in Play Console, obtain VPN consent before starting the tunnel, and disclose where VPN traffic goes.
- [ ] Complete content rating, target audience, ads, app access, and account deletion declarations.
- [ ] Create the store listing with the final icon, feature graphic, and screenshots from the release build. Use consistent wording: diagnostic and security-awareness tool, heuristic findings, not a spyware detector.
- [ ] Use internal testing and review the pre-launch report and Play Protect results. Complete closed testing if the developer account requires it, then use a staged production rollout and monitor crashes and ANRs.
