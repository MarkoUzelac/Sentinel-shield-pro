# Sentinel Shield PRO v1.0.1 release candidate

- Version name: `1.0.1`
- Version code: `10100`
- Application ID: `com.uzylabs.sentinelshield.prosec`
- Minimum SDK: 24
- Target SDK: 36
- Release tag: `v1.0.1`

## Candidate fixes included in the 15 December refresh

- RF Band Scanner now starts only when precise location permission is granted **and** Android Location Services are enabled.
- Permission denial and disabled Location Services produce explicit diagnostics; the permission-result callback re-checks both conditions before invoking the scan action.
- A focused regression test covers all four permission/location readiness combinations.
- Codemagic Android SDK setup now selects a modern `cmdline-tools/*/bin/sdkmanager` and explicitly rejects the legacy SDK Manager path that failed with a missing JAXB class on Java 21.

These are source/configuration changes only. They are **not yet validated** by a successful Codemagic build, GitHub Actions run, device test or signed release artifact.

## Current decision

**NOT READY FOR PUBLIC APK DISTRIBUTION.** This candidate is prepared on a recovery branch. It must not be tagged or published until all mandatory gates below are evidenced on the exact release commit.

## Gates

| Gate | State | Required evidence |
|---|---|---|
| Android CI compile | PENDING | Successful workflow on exact candidate SHA |
| Unit tests | PENDING | Successful test task on exact candidate SHA |
| Android lint | PENDING | Successful lint task on exact candidate SHA |
| Production signing secrets | BLOCKED | Owner configures KEYSTORE_BASE64, STORE_PASSWORD, KEY_PASSWORD and KEY_ALIAS in repository Actions secrets |
| Pinned production certificate | BLOCKED | Owner configures PRODUCTION_CERT_SHA256 from the retained production JKS |
| Firebase production config | BLOCKED | Owner supplies FIREBASE_RECAPTCHA_SITE_KEY and matching FIREBASE_CONFIG_JSON if the release workflow requires Firebase App Check |
| APK/AAB build | BLOCKED | Successful signed release workflow |
| APK package/version | PENDING | apkanalyzer/aapt confirms package ID, 1.0.1 and versionCode 10100 |
| APK/AAB signer | PENDING | apksigner/jarsigner fingerprints match the pinned certificate |
| SHA256 | PENDING | sha256sum calculated from final signed artifacts |
| Physical device | NOT RUN | Install, upgrade, permissions, telephony, RF, GPS, VPN and privacy tests on supported hardware |
| Public release asset | BLOCKED | Only after all above gates pass; upload to public download repository |
| Cloudflare production | BLOCKED | Preview validated and owner approves production promotion |

## Owner-only steps

Do not paste keystore contents, passwords, API keys or Firebase private credentials into chat, issues or commits. Configure secrets directly in GitHub Settings → Secrets and variables → Actions.

A test/debug APK is never a substitute for the production release.
