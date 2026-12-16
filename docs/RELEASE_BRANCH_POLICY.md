# Sentinel Shield PRO — canonical release policy

## Single source of truth
- Source repository: `MarkoUzelac/Sentinel-shield-pro`
- Production integration branch: `main`
- Release version under validation: `1.0.4`
- Canonical Android workflow: `.github/workflows/release.yml`
- Security analysis remains separate: `.github/workflows/codeql.yml`

## Branch hygiene
- Use short-lived `work/*` branches for changes and pull requests into `main`.
- Retain `main`, the current release branch, explicitly active feature branches, and dated immutable backup refs.
- Historical branches are eligible for deletion only after all their commits have been compared to the canonical branch and unique code/tests/docs have been integrated or preserved as archival commits.
- Never force-push/rewrite `main`; never delete tags or release assets as part of branch cleanup.

## CI design
- `release.yml` is the only Android compile/test/lint/Debug APK validation pipeline and gated signed-release workflow.
- `android-ci.yml` and `test-build.yml` are inert manual-only stubs with no automatic push/pull-request triggers.
- CodeQL remains an independent security-analysis workflow.
- Runner-admission `startup_failure` with zero jobs is not a Gradle failure. Capture the run's workflow path/name, check-suite output message/summary and timing. Verify repository/account Actions enablement, billing/payment/budget restrictions, action allow-list, workflow registration, YAML/expressions and reusable-workflow permissions before editing Android source.

## Release gates
1. Exact candidate source revision passes unit tests, Android lint, debug assembly, APK integrity/alignment/signature verification, package/version identity and checksum verification.
2. Production signing uses the existing owner-controlled keystore and verified installed-app signing lineage. Never generate or substitute a new production key.
3. APK/AAB signer fingerprints match the approved certificate and package/version identity.
4. Physical Android device install and upgrade checks pass, including Radar navigation, runtime permission denial/regrant, service lifecycle and telemetry unavailable/error states.
5. Only production-signed, verified assets may be published. Debug artifacts are test-only.

## Status
This policy is not a release approval. No production merge, keystore change, release tag, APK/AAB publication or deployment is authorized by this file alone.
