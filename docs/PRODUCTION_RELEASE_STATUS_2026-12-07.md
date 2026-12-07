# Production release status — 2026-12-07

This is a status record for the current default branch. It does not approve a production release.

## Verified on current main
- Default branch head: `b6ee15f8ccfef6a1552c74637b0710e4bc7b3a72`.
- Android CI completed successfully: https://github.com/MarkoUzelac/Sentinel-shield-pro/actions/runs/47731010140
  - Debug APK build: passed.
  - Unit tests: passed.
  - Android lint: passed.
- CodeQL workflow completed with success status, but the analysis and checkout steps were skipped because code scanning is not enabled for this private repository. This is not a completed CodeQL analysis: https://github.com/MarkoUzelac/Sentinel-shield-pro/actions/runs/47851810372
- No GitHub Releases currently exist: https://github.com/MarkoUzelac/Sentinel-shield-pro/releases

## Release workflow safety
- Manual GitHub Release publishing is restricted to workflow dispatch on `main`.
- Tag-based releases remain limited to semantic version tags matching `v*`.
- Publishing requires the signed-build output; a debug-only artifact cannot pass the publish job.
- The release workflow change is proposed in a draft PR and is not yet on `main`.

## Blocking owner-controlled requirements
- Configure the production signing secrets: `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, and `KEY_ALIAS`. Keep the keystore and passwords outside Git.
- Confirm the release signing certificate fingerprint and store it as the permanent upload identity. Back up the keystore securely.
- Complete physical-device validation for cellular telemetry, BLE, location permissions, foreground-service lifecycle, VPN, audio and offline/unavailable states.
- Configure Firebase only if production Gemini/App Check functionality is required; the base app build can proceed without Firebase, but AI functionality will not initialize.
- Review the Dependabot security-update failure separately; the latest observed failure is not an Android compile/test failure.
- Rebase and resolve the outstanding production-hardening PR before accepting its code changes. The current PR branch is not mergeable with the latest main and has no current-head CI result.
- Perform final privacy, permission, dependency/license and threat-claim review.

## Release prohibition until gates pass
Do not create a release tag, dispatch the release workflow with publishing enabled, publish an APK/AAB, or submit to Play Console until signing, current-head CI, device testing and human review are complete.

## Explicit status
- Production signed APK/AAB: NOT VERIFIED.
- Physical device validation: NOT VERIFIED.
- Current main Android CI: PASS.
- CodeQL analysis: SKIPPED, not PASS.
- GitHub Release: NOT PUBLISHED.
