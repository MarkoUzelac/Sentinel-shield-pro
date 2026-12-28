# Google Play, Play Protect and Google Play services — release checklist

**Current status: NOT VERIFIED.** This checklist distinguishes source/build checks from Google Play Console and real-device checks.

Use the [Play Console guide](PLAY_CONSOLE_SUBMISSION.md) for the price, Data safety, content rating and declaration answers. The [1.0.6 candidate folder](../release/1.0.6/) contains the listing drafts and explains the separate local signing and inspection paths. Public project pages must not host the paid APK or AAB.

## Repository/build checks

- [x] Source declares `minSdk 24` and `targetSdk 36` in the current Gradle configuration.
- [ ] Validate the final APK/AAB build against current Google Play target API and policy requirements.
- [ ] Verify package ID, versionCode/versionName, 64-bit native libraries, manifest permissions and exported components from the actual signed release artifact.
- [ ] Verify APK signature and AAB upload certificate fingerprint; record SHA-256 for each artifact.
- [ ] Complete dependency, license, privacy and data-safety review.

## Google Play Console

- [ ] Confirm developer account and app ownership.
- [ ] Confirm the existing listing can be sold as a paid download, activate the merchant profile and confirm the base price, currency and target countries. Do not set a temporary free price.
- [ ] Verify the Play upload certificate separately from Google's app signing certificate, and confirm that the proposed version code has not been used.
- [ ] Complete store listing, app icon, feature graphic and screenshots captured from the final app.
- [ ] Publish a privacy policy URL and complete the Data safety form based on actual collection, transmission, sharing, retention and deletion behavior.
- [ ] Complete content rating, target audience and app access declarations.
- [ ] Review policy declarations for location, phone state, Bluetooth, VPN and background/foreground service behavior.
- [ ] Document VpnService eligibility, disclosures, consent and decline paths in the required videos. Verify permission to distribute any third-party integration commercially.
- [ ] Upload the signed AAB to an internal testing track.
- [ ] Review pre-launch report and resolve crashes, ANRs, accessibility issues and device compatibility findings.
- [ ] Complete required testing track and rollout checks before production deployment.

## Google Play Protect and Play services

These checks require a certified Android device or emulator with Google Play services and an actual installable signed APK. Source inspection alone cannot pass them.

- [ ] Verify the test device is Play Protect certified in Play Store settings.
- [ ] Confirm Google Play services is installed, enabled and updated.
- [ ] Install the exact signed candidate APK from a trusted source.
- [ ] Run Play Protect app scan and record the displayed result/date/device.
- [ ] Confirm app install and launch without Play Protect warnings or harmful-app detections.
- [ ] Validate Firebase App Check / Play Integrity behavior, if enabled, on a configured production Firebase project. Debug tokens must not be used as production proof.
- [ ] Complete Google Play Console pre-launch and Play Integrity checks where available.
- [ ] Record device model, Android version, Google Play system update, Play services version, app SHA-256 and test outcome.

## Evidence required

Attach the Play Console pre-launch report, Play Protect result, device test matrix, signed APK/AAB verification output, certificate fingerprint and artifact checksums to the release evidence bundle.

**No Play Protect or Play services verification is claimed until these records exist.**
