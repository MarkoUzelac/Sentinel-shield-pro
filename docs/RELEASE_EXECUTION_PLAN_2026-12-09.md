# Sentinel Shield PRO — Release Execution Plan (2026-12-09)

## Current verified repository state

- Repository: `MarkoUzelac/Sentinel-shield-pro` (currently private).
- Default branch: `main`, head `d87f3585665056ae2bfce885838f283e654ccefd`.
- Latest observed Android CI on this head: success (run 47860365004).
- CodeQL workflow reports success, but a successful workflow status is not proof of analysis; the prior production status report records that CodeQL analysis was skipped because code scanning was not enabled for this private repository.
- No GitHub Releases exist.
- Open draft PR #3 (`work/production-release-hardening-2026-11`) is divergent from main: 56 commits ahead and 7 behind; no current-head PR workflow run was returned.
- PR #5's release-publish guard is merged to main. The release workflow requires a signed build for publishing and restricts manual publication to main.

## Priority order — execution gates

### P0 — Preserve production safety
- Keep `main` unchanged until a reviewed PR passes required checks.
- Do not create a release tag, dispatch publishing, or upload an APK/AAB until all P0/P1 gates are verified.
- Keep keystore, passwords, Firebase config and API keys out of Git and chat.

### P1 — Reconcile existing production-hardening work
- Review PR #3's full diff and commit history against current main.
- Rebase or reconstruct its changes on a fresh branch from current main; resolve conflicts deliberately, preserving unrelated main fixes.
- Recheck every changed Kotlin, Gradle, XML, test and workflow file.
- Do not merge PR #3 in its current divergent state.

### P1 — Permission and Android platform audit
- Trace every manifest permission to the exact call sites and user-visible feature.
- Verify whether `READ_PHONE_NUMBERS` is actually needed; remove it only after checking all usages and runtime permission flows.
- Verify foreground-service types and start/stop lifecycle against the implemented telemetry behavior and current Android requirements.
- Validate location, telephony, Wi-Fi, BLE, VPN, background work, notifications and unavailable/revoked permission states.

### P1 — Privacy, data flow and threat review
- Trace device identifiers, location, cell/BLE/Wi-Fi evidence, exports, logs and Firebase AI prompts end to end.
- Verify consent, minimization, redaction, retention, local storage, backup exclusions and network destinations.
- Review exported components, FileProvider paths, cryptographic storage, TLS, API-key handling and dependency provenance.
- Do not claim spyware-free, malware-free, OWASP-certified or fully secure without independent evidence. OWASP MASVS/MASTG are assessment frameworks, not an automatic certification.

### P1 — Reproducible CI and dependency security
- Run current-head Android build, unit/Robolectric tests and lint on the reconciled branch.
- Ensure CI fails on test, lint, dependency-review and release-signing failures; verify workflow permissions are least-privilege and actions are pinned/reviewed.
- Enable and verify actual CodeQL analysis for this repository; do not treat a skipped job as a passing scan.
- Triage Dependabot alerts individually; update dependencies in compatible groups and rerun tests. Do not blindly bump Kotlin/AGP/KSP/Compose versions.

### P1 — Release signing and artifact integrity (owner action required)
- Configure repository Actions secrets: `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, `KEY_ALIAS`.
- Confirm the signing certificate fingerprint and preserve a secure owner-controlled backup of the keystore.
- Verify the signed APK and AAB signatures and SHA-256 checksums from the release workflow.
- Never commit the keystore or secrets.

### P1 — Physical-device acceptance
- Test supported Android versions and at least one physical device with an active SIM.
- Exercise telephony/cell data, GPS/location permission changes, BLE, Wi-Fi, foreground-service lifecycle, VPN routing, offline/airplane mode, audio, exports, process death and battery restrictions.
- Record device model, Android version, test steps, expected/actual results and failures.

### P2 — Independent mobile security assessment
- Build the exact release candidate and run MobSF static analysis.
- Run dynamic testing on a controlled physical/emulated device where supported.
- Map findings to OWASP MASVS/MASTG, remediate high/critical issues and retain reports.
- This plan does not claim MobSF or dynamic testing has already run.

### P2 — Release documentation and distribution
- Reconcile README, privacy disclosures, data-safety statements, permissions, support/security contact and release notes with observed app behavior.
- Prepare version/tag, signed APK/AAB, checksums and provenance.
- Publish a GitHub Release only after every required gate above is evidenced.
- Google Play submission is a separate step and requires store listing, policy review, privacy/data-safety declarations and owner approval.

## Current release decision

**BLOCKED — do not publish yet.** Current main Android CI success is useful but insufficient. There is no verified signed production APK/AAB, no physical-device acceptance evidence, no completed independent MobSF assessment, and PR #3 is not reconciled with current main. Release workflow protection must remain enabled.

## Completion evidence required

For each gate, attach the exact commit SHA, workflow run URL, artifact checksum/signing certificate fingerprint, test report or owner confirmation. Mark an item complete only when evidence exists.
