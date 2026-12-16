# Sentinel Shield PRO — canonical release policy

## Single source of truth
- Source repository: `MarkoUzelac/Sentinel-shield-pro`
- Production integration branch: `main`
- Release version under validation: `1.0.4`
- Canonical Android workflow: `.github/workflows/release.yml`
- Security analysis remains separate: `.github/workflows/codeql.yml`

## Branch hygiene
- Use short-lived `work/*` branches for changes and pull requests into `main`.
- Keep only `main`, the current release work branch, and explicitly documented active feature branches.
- Do not delete historical branches until their commits have been compared with `main` and any unique production fixes have been integrated or archived.
- Backup branches are immutable recovery evidence until release acceptance and a retention review.
- Never force-push or rewrite `main`; never delete tags or release assets as part of branch cleanup.

## CI design
- `release.yml` is the only Android compile/test/lint/Debug APK validation pipeline.
- `android-ci.yml` and `test-build.yml` are retained as inert manual stubs for compatibility and historical traceability; they must not trigger on push or pull request.
- CodeQL remains an independent security-analysis workflow.
- Runner-admission failures with zero jobs are not Gradle failures. Record the Actions run ID and GitHub's top-level admission message; verify repository Actions policy, billing/quota, workflow registration, YAML/expressions, action allow-list, and reusable workflow access before changing Android source.

## Release gates
1. Exact candidate source revision passes unit tests, Android lint, debug assembly, APK integrity/alignment/signature verification, package identity and checksum verification.
2. Production signing uses the existing owner-controlled keystore and the verified installed-app signing lineage. Never generate or substitute a new production key.
3. APK/AAB signer fingerprints match the approved certificate and package/version identity.
4. Physical Android device install and upgrade checks pass, including Radar navigation, runtime permission denial/regrant, service lifecycle and telemetry unavailable/error states.
5. Only production-signed, verified assets may be published. Debug artifacts are test-only.

## Status
No branch cleanup, production merge, keystore change, release tag, APK/AAB publication or deployment is implied by this policy file.
