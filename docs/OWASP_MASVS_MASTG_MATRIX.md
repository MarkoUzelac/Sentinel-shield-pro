# Sentinel Shield PRO — OWASP MASVS / MASTG verification matrix

**Assessment state: OPEN — no MASVS conformance claim is made.**

**Framework baseline:** OWASP MASVS v2 control groups, OWASP MASTG v2.0.0 test catalog, and MASWE v1.0.0 weakness taxonomy. Record the exact framework revision and app SHA for every completed assessment.

## Evidence rules

1. Every test must record app artifact SHA-256, source commit SHA, device/emulator model, Android/API version, tool version, test ID, raw evidence, result and reviewer.
2. A static scan finding is not automatically a confirmed vulnerability; reproduce and classify it.
3. A missing finding is not proof of a secure implementation.
4. Debug APK results are pre-release evidence only. Repeat release-relevant checks against the exact signed production APK/AAB.
5. Mark a test PASS only when its required evidence exists and has been reviewed. Otherwise leave it OPEN or BLOCKED.

## MASVS control matrix

| MASVS group | Sentinel Shield PRO attack surface | Required checks / MASTG references | Evidence required | Status |
|---|---|---|---|---|
| MASVS-STORAGE | Room database, DataStore/SharedPreferences, app files, evidence export, backup rules, logs, screenshots | MASTG-TEST-0207 (unencrypted sandbox data), 0287 (unencrypted SharedPreferences), 0289 (sensitive content in background screenshots), 0200–0203 (external storage/logging) | MobSF storage findings; inspect database, WAL/SHM, preferences, files, logs, export and backup; screenshot/recents test | OPEN |
| MASVS-CRYPTO | Android Keystore, encrypted preferences, WireGuard private keys, TLS, local secret material | MASTG-TEST-0208 (key sizes), 0232 (symmetric modes), current MASTG key-management and randomness tests | Identify algorithms, key sizes, modes, Keystore protection, nonce/IV handling, key lifecycle and error paths | OPEN |
| MASVS-AUTH | App Check, Firebase authentication/AI features, optional API key settings, authorization around sensitive actions | Verify authentication boundaries, authorization checks, token expiry/revocation, fail-closed behavior and no client-trusted SaaS entitlements | Test matrix for signed-in/out, expired/revoked token, unauthorized operation, API error paths | OPEN |
| MASVS-NETWORK | Retrofit/OkHttp, Firebase, OpenCellID, MapLibre tile providers, VPN tunnel, external lookup and AI requests | MASTG-TEST-0233 (hardcoded HTTP), 0234 (hostname verification), 0282 (custom trust), 0283 (hostname verification), 0284 (WebView TLS errors), 0286 (network security config) | MobSF network findings; TLS interception on a controlled test device; certificate/hostname validation; inspect cleartext and endpoint inventory | OPEN |
| MASVS-PLATFORM | Android permissions, foreground services, exported activity/provider/services, intents, FileProvider, BLE/Wi-Fi/telephony APIs | Verify least privilege, API-level behavior, exported components, URI grants, deep links, FGS type and runtime permission denial | Merged manifest, permission-to-feature matrix, component tests and physical Android API 29/31/34/35/36 test evidence | OPEN |
| MASVS-CODE | Kotlin code, Gradle/dependencies, WorkManager, coroutines, telemetry parsers, error handling | MASTG-TEST-0203 / 0231 (logging), dependency weakness analysis, input validation, exception handling and concurrency checks | Android CI, CodeQL SARIF, Dependabot results, dependency inventory/SBOM, reviewed logs and regression tests | OPEN |
| MASVS-RESILIENCE | Release signing, R8/minification, debuggable flags, app integrity, reverse-engineering surface | MASTG-TEST-0224 (APK signature scheme), 0225 (signature key size), 0226 (debuggable flag), 0227 (WebView debugging), 0288 (debug symbols) | Exact signed release APK/AAB, apksigner/jarsigner output, certificate fingerprint, manifest, R8 mapping handling and integrity checks | OPEN |
| MASVS-PRIVACY | Location, SIM/phone state, BLE, Wi-Fi, GNSS, telemetry retention, OpenCellID lookups, AI prompt data | MASTG-TEST-0206 (undeclared PII in traffic), data minimization, purpose limitation, consent, retention, deletion and permission revocation | Permission mapping, privacy notice/Data Safety review, network capture, AI prompt redaction/consent tests, retention/deletion evidence | OPEN |

## Priority Android test cases

| Priority | Scenario | Expected secure behavior | Status |
|---|---|---|---|
| P0 | Start cellular foreground service without fine location | Service refuses start; no fallback to dataSync; state reports unavailable | OPEN |
| P0 | Revoke location/phone-state permission while service is active | Listener unregisters or safely stops; no crash or continued collection | OPEN |
| P0 | Coarse location only | Cellular identity is unavailable; no cell identifier is fabricated | OPEN |
| P0 | SIM metadata permission denied | SIM line metadata is unavailable; other app functions remain usable | OPEN |
| P0 | Exported component and FileProvider URI | No unintended external access; URI grants are narrow and revocable | OPEN |
| P0 | VPN tunnel failure / disconnect / DNS | UI reports disconnected/error accurately; no false connected state; leak testing is required | OPEN |
| P1 | BLE scan without runtime permission | Scan is refused and shown unavailable; no permission bypass | OPEN |
| P1 | Wi-Fi scan/state unavailable | No fabricated BSSID/SSID or location data; clear evidence provenance | OPEN |
| P1 | Firebase AI diagnostic request | User consent is required; cell identifiers/raw evidence are redacted | OPEN |
| P1 | OpenCellID lookup not explicitly consented or backend unavailable | No external request without consent; app continues with on-device evidence and local cache; consent revocation blocks subsequent lookups | OPEN |
| P1 | App background/recents screenshot | Sensitive content is not disclosed beyond documented product behavior | OPEN |
| P1 | Backup / restore / export | Sensitive databases and key material are excluded or protected as designed | OPEN |
| P2 | Offline, captive portal, DNS failure and timeout | Bounded retries, clear unavailable state, no false security claims | OPEN |

## Tooling and report artifacts

- **CodeQL:** `.github/workflows/codeql-private-sarif.yml` runs analysis on the private work branch and keeps SARIF as a private GitHub Actions artifact (`upload: never`). It does not create GitHub Code Scanning alerts. The personal-account private-repository limitation for GitHub Code Security must remain documented.
- **MobSF static:** `.github/workflows/mobsf-static.yml` runs MobSF v4.7.1 locally in the GitHub runner against a debug validation APK. This is preliminary static evidence, not release certification.
- **MobSF dynamic:** NOT CONFIGURED. Requires a supported Android emulator/device connected to MobSF dynamic analyzer and tested with the exact app build.
- **Physical-device testing:** NOT RUN. Required for SIM/telephony, BLE, Wi-Fi, VPN, FGS lifecycle, battery and Play services behavior.
- **Play Protect:** NOT VERIFIED. Requires a Play Protect-certified device and scan evidence.
- **Screenshots:** Robolectric Compose snapshots may be stored in the Android CI reports artifact. They are UI test snapshots, not physical-device captures.

## Current release decision

**NOT PRODUCTION READY.** No public release may be made until P0 tests, release signing, actual CodeQL/MobSF results, dynamic/physical-device testing, Play Protect/Play Console checks, privacy review and artifact checksums are reviewed for the same final release SHA.