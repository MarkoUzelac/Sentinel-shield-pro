# Sentinel Shield PRO — Production Readiness Evidence Register

**Status: NOT PRODUCTION READY — release blocked.**

This document records evidence, not aspirations. A module is not marked complete merely because source files exist or documentation describes an intended capability.

## 1. Confirmed repository and CI evidence

| Check | Evidence | Status |
|---|---|---|
| Source repository visibility | GitHub repository metadata reports `private` | PASS |
| Default branch | `main` | CONFIRMED |
| Android CI baseline | Run #155 for commit `b03c3b4748ba2344fde15520f0d37dcf2697d33d`; debug build, unit tests and lint all completed successfully | PASS for that SHA only |
| Production APK/AAB | No verified signed production artifact supplied in this audit | NOT VERIFIED |
| GitHub Release | No verified production release supplied in this audit | NOT PUBLISHED |
| CodeQL | Existing workflow contains a conditional gate that skips analysis when code-scanning API is unavailable | NOT VERIFIED |
| MobSF | No static or dynamic MobSF report supplied | NOT RUN |
| Physical-device testing | No device test evidence supplied | NOT RUN |
| Play Protect / Play services | No Play Console, Play Protect scan, or Google Play services device evidence supplied | NOT VERIFIED |

## 2. Android permission and foreground-service correction

The dedicated work branch `work/cell-telemetry-location-fgs-2026-12-10` contains a proposed correction:

- `CellTelemetryService` no longer falls back from the location foreground-service type to `dataSync`.
- The service start path requires precise location and phone-state permissions and reports the service as not running when those checks fail.
- The manifest declares `CellTelemetryService` as `location` only and removes the `FOREGROUND_SERVICE_DATA_SYNC` permission.
- `CellularRepository.hasFineLocationPermission()` now requires `ACCESS_FINE_LOCATION`, not coarse-only location.
- `READ_PHONE_NUMBERS` is removed from the proposed manifest; runtime SIM functionality still requires a separate complete usage audit before claiming it is unnecessary.
- A Robolectric manifest test and a coarse-only cellular identity test have been added.

**Validation status:** the latest workflow run observed during this audit was cancelled after the build, unit-test and lint steps had succeeded on an earlier intermediate branch commit. The final branch head has no confirmed successful CI run yet. Do not treat these changes as validated until a successful run is linked to the exact final commit.

## 3. CI/CD and dependency automation

- A weekly Dependabot configuration for Gradle and GitHub Actions has been added on the work branch; it is not on `main`.
- Android CI currently archives debug validation artifacts. They are not release assets.
- The current release workflow on `main` still has a tag-push trigger and uses a broad `dist/*` Release asset pattern. It must not be used for production publishing.
- A candidate manual-gate release workflow exists on a separate work branch. Its YAML and release artifact selection still require dedicated workflow execution and review; Android CI success does not validate the release workflow.
- CodeQL analysis is not verified. A workflow reporting success after skipping checkout and analysis is not a CodeQL pass.

## 4. Required production gates

| Gate | Required proof | Current status |
|---|---|---|
| Kotlin compile, unit tests, lint | Successful Android CI on exact proposed release SHA | OPEN |
| Cell telemetry FGS | API 29/31/34/35/36 tests, permission-denial behavior, service lifecycle tests | OPEN |
| SIM/telephony | Permission-to-feature matrix, no overcollection, physical SIM test | OPEN |
| Wi-Fi and BLE | Runtime permission tests and physical-device scan tests | OPEN |
| VPN | WireGuard connect/disconnect, DNS/IP leak and offline tests on physical device | OPEN |
| Secrets and storage | Secret scan, Keystore review, backup/data-extraction inspection, exported-component review | OPEN |
| OWASP MASVS/MASTG | Versioned test plan, evidence, findings, severity and remediation record | OPEN |
| MobSF static analysis | Report for the exact release APK, with SHA-256 recorded | OPEN |
| MobSF dynamic analysis | Emulator/device report for the exact build, with limitations recorded | OPEN |
| CodeQL | Completed analysis run and uploaded SARIF/security findings | OPEN |
| Dependabot | Configuration on approved branch and successful dependency update PR cycle | OPEN |
| Release signing | Owner-controlled keystore, verified APK/AAB signatures, certificate fingerprint and SHA-256 | OPEN |
| Store readiness | Play listing, Data safety, privacy policy, content rating, app signing and policy review | OPEN |
| Play Protect / Google Play services | Install and scan on certified device, Play services status, Play Console pre-launch checks | OPEN |
| Screenshots | Authentic, unaltered screenshots captured from validated app build/device | OPEN |
| About and privacy documentation | Accurate feature descriptions, permission explanations, contact/support and limitations | PARTIAL |
| Public release | Explicit owner approval after every gate above | BLOCKED |

## 5. Release policy

1. Keep the source repository private.
2. Never publish debug, unsigned, or unverified APK/AAB artifacts as production.
3. Do not create or publish a production release until all mandatory gates are evidenced.
4. Do not claim that Play Protect, Google Play services, MobSF, CodeQL, or physical-device checks passed without the corresponding reports.
5. Keep SaaS, accounts, subscriptions and monetization out of the release critical path until the standalone app is stable and accepted.

## 6. Current decision

**NOT PRODUCTION READY.** The next permissible action is to run Android CI against the exact final work-branch SHA, inspect test results, then continue with real static/dynamic security testing and device validation. No merge or release is authorized by this document.
