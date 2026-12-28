# Sentinel Shield PRO v1.0.6 — Production Release Checklist

**Status: not ready for production.** Updated for v1.0.6 (version code `10006`) based on `main` at `98239f3`, plus the remaining privacy fixes and workflow pinning from PR #49. The intended distribution channel is a **paid Google Play download**. The only downloadable APK committed to this repository is the historical **1.0.5 debug test APK**. Do not publish it as a production release.

See also the [1.0.6 candidate notes](release/1.0.6/README.md) and the [Google Play checklist](docs/GOOGLE_PLAY_RELEASE_CHECKLIST.md).

Sentinel Shield PRO is a diagnostic and security-awareness tool. Its findings are heuristic indicators; it is not a spyware detector and cannot prove that a device is free of threats.

## Completed in source

- [x] Default version is 1.0.6 / `10006`, with `minSdk = 24`, `targetSdk = 36`, and `compileSdk = 36.1`.
- [x] Release builds disable Java and JNI debugging and enable R8 minification and resource shrinking. Regular release builds require signing credentials.
- [x] Firebase App Check debug provider is a `debugImplementation` dependency. Release builds exclude developer OpenCellID tokens; `.env.example` contains empty placeholders.
- [x] Firestore error logs and returned error details contain only the error code or exception type, operation type, and a redacted collection path. They no longer include account details, full document paths, or exception messages.
- [x] `data_extraction_rules.xml` excludes all listed app-data domains from Android 12+ cloud backup and device-to-device transfer. The manifest also sets `android:allowBackup="false"` and disables cleartext traffic.
- [x] All GitHub Actions in `.github/workflows/` are pinned to full commit SHAs, with version comments for Dependabot.
- [x] The historical 1.0.5 download metadata matches the committed debug APK, and the web workflow always verifies it with `scripts/verify-debug-download.py`.
- [x] The privacy policy is available offline in the app and in `site/legal/privacy.html`. WARP registration and VPN connection require separate approval.

The earlier unsigned 1.0.6 inspection build from Android source `30398d0` passed 136 Android unit/Robolectric tests; debug and release lint reported 93 warnings each and no errors. Those results apply only to that earlier build. Rebuild and retest the final release commit.

## 1. Build and signing

- [ ] **P0:** Confirm that the Android release, CodeQL, and web workflows start and complete successfully on the exact release commit. If a workflow fails at startup, check whether the repository's Actions policy requires full commit SHAs and whether all referenced actions are allowed.
- [ ] **P0:** Revoke and rotate the two OpenCellID tokens that were previously committed in `.env.example` and embedded in the published 1.0.5 debug APK. Removing them from the current tree does not remove them from Git history or downloaded APKs.
- [ ] **P0:** Locate and securely back up the owner's existing upload keystore. Confirm its certificate against the **upload certificate** in Play Console. The historical 1.0.0 AAB is signed by the UZY LABS certificate with SHA-256 `aec65b73cd4065461a934c17c43f588776f129300fe0ae4309d530c6c4c9b4d5`; do not assume this is the current Play upload certificate without checking. The documented alias is `sentinelshieldpro-release`; Gradle defaults to `upload`, so always set the alias explicitly. Do not create a substitute key.
- [ ] **P0:** If using CI signing, configure `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, and `KEY_ALIAS`, plus the `PRODUCTION_CERT_SHA256` variable, for the `google-play` environment or the repository. The environment did not exist on 28 December 2026. Never commit keystores or passwords. Protect release tags and restrict the `google-play` environment to `main` with required approval.
- [ ] Keep `applicationId = com.uzylabs.sentinelshield.prosec`. Confirm `10006` is higher than every version previously uploaded to Play. Future releases need a higher version code.
- [ ] On a trusted machine, follow [the release runner instructions](scripts/runner/README.md) and run `bash scripts/runner/sentinel-ci.sh release 1.0.6`. Alternatively, set `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`, and `KEY_ALIAS` and run `./gradlew :app:validateReleaseSigning :app:assembleRelease :app:bundleRelease`, then verify the outputs. Never sign a production artifact with the debug key. Unsigned inspection builds must not be installed or uploaded.
- [ ] Verify both artifacts against the pinned upload certificate, confirm the release APK is not debuggable, and inspect the merged release manifest for debug-only components. Recheck 16 KB native library and ZIP alignment.
- [ ] Run `python3 -B -m unittest discover -s scripts/tests`, `./gradlew :app:testDebugUnitTest :app:lintDebug :app:lintRelease`, and instrumented tests. The only instrumented test currently checks the application ID. Add release-build smoke tests for R8, Room, serialization, foreground services, maps, and WireGuard.
- [ ] Install the exact signed release candidate on physical devices across Android 7–16, including SIM and no-SIM devices, permission denial and revocation, Bluetooth, Wi-Fi, GNSS, foreground-service lifecycle, VPN consent, and VPN connect/disconnect and leak tests.
- [ ] Run CodeQL, dependency scanning, and MobSF against the final release candidate. CodeQL retains SARIF artifacts without uploading to GitHub Code Scanning; review the retained results. The MobSF workflow scans a debug APK, so separately scan the final release candidate.
- [ ] Archive the R8 `mapping.txt` and native symbols for each release in private storage and upload them to Play Console.
- [ ] If Firebase features are enabled, supply production Firebase configuration, register the release and Play App Signing certificates, enable Play Integrity App Check, and deploy the owner-only Firestore rules. Reassess the privacy policy and Data Safety for that build. Otherwise verify that the default build works without Firebase.

## 2. Security and manifest

- [ ] Scan the final APK and AAB for embedded API keys and other secrets. Prefer user-supplied OpenCellID tokens or a protected backend; any shared key shipped in an APK is extractable.
- [ ] Replace `fallbackToDestructiveMigration(dropAllTables = true)` in `SentinelDatabase.kt` with explicit, tested Room migrations so upgrades do not erase saved evidence.
- [ ] Review the merged manifest. App-declared services are private except the Quick Settings tile, which requires `BIND_QUICK_SETTINGS_TILE`. The launcher activity is exported as expected. Libraries add further exported components and permissions; remove anything unused.
- [ ] Confirm `BLUETOOTH_SCAN` with `neverForLocation` matches actual use. If Bluetooth scan results are used to derive physical location, remove that flag and request location permission.
- [ ] Keep cleartext traffic disabled and backups disabled. Verify cloud backup and device-to-device transfer behavior on Android 11 and Android 12+. Android 11 and earlier use the separate, more selective `backup_rules.xml`, together with `android:allowBackup="false"`.
- [ ] Verify VPN behavior on a device. The default WireGuard profile routes only IPv4 (`0.0.0.0/0`); test IPv6 and DNS leakage. Confirm that use of the Cloudflare WARP registration endpoint and VPN Gate directory complies with those services' terms, or limit production to user-imported WireGuard profiles.
- [ ] Verify local data deletion and, if accounts are enabled, provide in-app and web account deletion.

## 3. Distribution and GitHub

- [ ] Build the signed upload candidate privately on a trusted machine. The manual release workflow can also verify signing when run on `main` with `build_release = true`, but it saves only verification reports and checksums, not the paid APK or AAB.
- [ ] Pushing a `v*` tag runs the workflow's test and debug-build job only. The signed job runs only through a manual dispatch on `main`. Create the `v1.0.6` tag on the tested commit after approval.
- [ ] Keep paid APKs and AABs out of public GitHub releases, public CI artifacts, and public websites. Upload the verified signed AAB to Google Play internal testing.
- [ ] Keep GitHub Pages on the `gh-pages` branch. The policy workflow copies `legal/privacy.html` there from `main`. After each policy change, open the public URL and compare it with the copy in the app.
- [ ] Update README and the project site with the actual Google Play listing URL after approval. Consider removing the historical committed APK/AAB binaries from the current tree afterward; removing them does not shrink existing Git history unless history is rewritten separately.
- [ ] If restoring the optional Cloudflare Pages portal, configure `CLOUDFLARE_API_TOKEN` and `CLOUDFLARE_ACCOUNT_ID`, deploy manually from `main`, and verify every link. The web workflow packages download pages without copying the APK into the web bundle.
- [ ] Tell debug testers that Android cannot update the debug app in place to a differently signed production app. They must export any data they need, uninstall the debug app, and then install production.
- [ ] If direct APK distribution is added later, check Android developer verification requirements and register the package and signing certificate as required. Scan the release with Play Protect.
- [ ] F-Droid is optional. Create a separate build flavor without proprietary Firebase and Google Play services dependencies, add Fastlane metadata, and provide a reproducible tagged build. F-Droid normally signs with its own key, so users cannot switch between channels without matching signatures.

## 4. Google Play and policy

- [ ] Confirm the developer account and ownership of the app with the existing package name. Check that the package has never been offered free on Google Play, which would prevent switching it to paid. Configure the payments profile, currency, countries, and support email. The recommended price is 5.99 EUR; see the [Play Console guide](docs/PLAY_CONSOLE_SUBMISSION.md).
- [ ] Enroll in Play App Signing and distinguish the upload key from Google's app signing key. If direct APK distribution is planned, decide whether to use the existing production key as the app signing key to preserve compatibility.
- [ ] Upload the signed AAB. Recheck the current target API requirement in Play Console; the project targets API 36.
- [ ] Enter `https://markouzelac.github.io/Sentinel-shield-pro/legal/privacy.html` in Play Console. Confirm the offline privacy policy remains accessible inside the app.
- [ ] Complete Data Safety from actual behavior: precise and approximate location, cellular identifiers, nearby Bluetooth devices, VPN traffic, maps, public-IP checks, OpenCellID lookups, and, if enabled, account name and email, AI analysis, and cloud sync of evidence. Review `docs/PERMISSION_PRIVACY_AUDIT.md` against the final build.
- [ ] Verify prominent in-app disclosure and consent before collecting or sending sensitive data. Declare the location foreground services and provide any requested demonstration.
- [ ] Submit the VpnService declaration in Play Console, verify VPN consent before starting the tunnel, and disclose where VPN traffic goes.
- [ ] Complete content rating, target audience, ads, app access, and account deletion declarations.
- [ ] Review the English and Croatian listing drafts in `release/1.0.6/play/`. Replace the preview screenshots with captures from the approved signed build. Use consistent wording: diagnostic and security-awareness tool, heuristic findings, not a spyware detector.
- [ ] Use internal testing and review the pre-launch report and Play Protect results. Complete closed testing if the developer account requires it, then use a staged production rollout and monitor crashes and ANRs.
