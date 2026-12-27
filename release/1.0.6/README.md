# Sentinel Shield PRO 1.0.6 · Play release candidate

`com.uzylabs.sentinelshield.prosec` · version code `10006` · minimum Android 7.0 (API 24) · target Android 16 (API 36).

**Not published.** The intended channel is a paid download on Google Play. This directory does not offer an installable public APK. The older 1.0.5 debug download and the historical 1.0.0 bundle in the parent directory are not updates for this release.

## Contents

| Path | Purpose |
| --- | --- |
| [play/en-US](play/en-US/) and [play/hr](play/hr/) | Store title, short and full descriptions, and release notes for code 10006. The Android interface is in English. |
| [play/en-US/images](play/en-US/images/) | 512 × 512 icon, 1024 × 500 feature graphic and three phone previews. The previews use existing project screenshots, converted to RGB. Replace them with captures of the approved signed build before submission. |
| `unsigned/` (local only) | Optimized `SentinelShieldPRO-1.0.6-release-unsigned.apk` and `.aab`, `BUILD-REPORT.json`, `SHA256SUMS.txt`. Inspection only. Do not install or upload. |
| `signed/` (local only) | Generated only by the owner-key release process. Use `SentinelShieldPRO-1.0.6-release-signed.aab` for Play. Retain the local APK for device checks. |

## Build and verify

Follow the [runner setup](../../scripts/runner/README.md). Use `bash scripts/runner/sentinel-ci.sh candidate 1.0.6` for local inspection. After confirming the existing upload certificate in Play Console, use `bash scripts/runner/sentinel-ci.sh release 1.0.6` on a trusted machine. Do not create a substitute key. Recheck the relevant folder with `sha256sum -c SHA256SUMS.txt`.

The verifier checks the package, version, non-debuggable flags, bundled privacy notice, bundle validity, native and ZIP alignment, VPN service permission and signing mode. It does not verify Play eligibility or hardware behavior. Keep signing materials, mapping files and binaries out of Git.

## Before offering the app for sale

1. Confirm app ownership and that code 10006 is unused. Check whether this package has ever been offered free **on Google Play**. [Play pricing rules](https://support.google.com/googleplay/android-developer/answer/6334373) prohibit switching such a listing to paid. Do not change the package ID without an approved migration.
2. Configure the payments profile, paid price, currency, markets and support email in Play Console. A paid download is not an in-app subscription. Do not submit as free while waiting for the price.
3. Publish the [privacy policy](../../site/legal/privacy.html) on a publicly accessible URL and complete Data safety, app access, ads, audience, content rating, foreground service and [VPN declarations](https://support.google.com/googleplay/android-developer/answer/12564964). Verify eligibility for third-party services and supply the required recordings. Check cloud-enabled builds separately; this notice covers the build without a Firebase project.
4. Upload the verified signed AAB to internal testing, complete any required closed test and review the pre-launch report. Verify install/upgrade, permissions, VPN consent, maps, local data deletion and assertions on a physical device. Follow the [Play checklist](../../docs/GOOGLE_PLAY_RELEASE_CHECKLIST.md).
5. Promote the reviewed bundle in [Play Console](https://play.google.com/console/) only after confirming price and availability. Record the actual listing URL once Google has approved the release.
