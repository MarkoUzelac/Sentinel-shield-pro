#!/usr/bin/env bash
# Sentinel Shield Pro — reproducible Android validation
# Run inside Ubuntu/proot-distro (glibc), not directly in Termux's Bionic shell.
set -Eeuo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

fail() { printf '\n[FAIL] %s\n' "$*" >&2; exit 1; }
pass() { printf '[PASS] %s\n' "$*"; }

printf '%s\n' '=== Sentinel Shield Pro validation ==='
printf 'Repository: '; git remote get-url origin 2>/dev/null || true
printf 'Branch: '; git branch --show-current
printf 'Commit: '; git rev-parse --short HEAD

command -v java >/dev/null 2>&1 || fail "Java not installed. Install JDK 17 or newer in Ubuntu."
command -v git >/dev/null 2>&1 || fail "Git not installed."
[[ -x ./gradlew ]] || fail "./gradlew missing or not executable."
[[ -n "${ANDROID_HOME:-}${ANDROID_SDK_ROOT:-}" ]] || fail "Android SDK not configured. Set ANDROID_HOME (or ANDROID_SDK_ROOT)."
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[[ -d "$SDK/platforms" ]] || fail "Android SDK platforms directory missing: $SDK/platforms"
[[ -d "$SDK/build-tools" ]] || fail "Android SDK build-tools directory missing: $SDK/build-tools"

JAVA_MAJOR="$(java -version 2>&1 | sed -n '1s/.*version "\([0-9]*\).*/\1/p')"
[[ -n "$JAVA_MAJOR" && "$JAVA_MAJOR" -ge 17 ]] || fail "JDK 17+ required; detected: ${JAVA_MAJOR:-unknown}"
pass "Java $JAVA_MAJOR"
pass "Android SDK path: $SDK"

# Prevent local secrets from being printed or uploaded.
if [[ -f local.properties ]]; then
  grep -q '^sdk.dir=' local.properties || printf '[WARN] local.properties exists but sdk.dir is not set.\n'
fi
if [[ -f app/google-services.json ]]; then
  printf '[INFO] app/google-services.json exists; contents will not be printed.\n'
else
  printf '[INFO] Firebase config absent; repository config says Google Services is optional.\n'
fi

chmod +x ./gradlew
./gradlew --version

printf '\n=== Static/build/unit validation ===\n'
./gradlew --no-daemon --stacktrace clean :app:assembleDebug :app:testDebugUnitTest :app:lintDebug

APK="app/build/outputs/apk/debug/app-debug.apk"
[[ -s "$APK" ]] || fail "Debug APK was not produced at $APK"
pass "Debug APK exists ($(du -h "$APK" | awk '{print $1}'))"

printf '\n=== Release signing configuration check ===\n'
if [[ -n "${KEYSTORE_PATH:-}" && -n "${STORE_PASSWORD:-}" && -n "${KEY_ALIAS:-}" && -n "${KEY_PASSWORD:-}" ]]; then
  ./gradlew --no-daemon --stacktrace :app:validateReleaseSigning
  pass "Release signing inputs are configured (secrets were not displayed)."
else
  printf '[BLOCKED] Release signing not checked: set KEYSTORE_PATH, STORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD securely before release build.\n'
fi

printf '\n=== Optional connected-device checks ===\n'
if command -v adb >/dev/null 2>&1 && adb get-state >/dev/null 2>&1; then
  adb devices -l
  printf '[INFO] Device connected. Install/run app and perform the RF/Tower checks listed below.\n'
else
  printf '[SKIP] No ADB device connected; hardware-dependent RF/Tower validation is not proven.\n'
fi

printf '\n=== MANUAL DEVICE VALIDATION REQUIRED ===\n'
cat <<'CHECKS'
1. Install the generated debug APK on a supported physical Android device.
2. Deny ACCESS_FINE_LOCATION: RF Band Scan must remain blocked and must not start
   RfBandScannerService.
3. Grant precise location and enable Location Services: start one RF scan; verify
   the service starts once and the UI reports the real result (or an explicit
   unsupported/unavailable reason), never fabricated channel data.
4. Revoke location while app is backgrounded, return to the app, and retry:
   scan must fail closed until permission is granted again.
5. Test cellular/tower scan separately: grant location; grant READ_PHONE_STATE
   only if the feature actually requires subscription/SIM metadata; verify
   CellInfo results on a device with telephony support. A Wi-Fi-only device
   cannot prove cellular tower scanning.
6. Save sanitized Logcat for scan start/stop, permission denial, service failure,
   and telephony API errors. Do not include IMSI/IMEI, phone numbers, or precise
   location in shared logs.
7. Do not publish this debug APK. Production requires signed release AAB/APK,
   verified certificate fingerprint, upgrade test over the installed release,
   and successful CI.
CHECKS

pass "Build/unit/lint stage completed. Hardware and release gates are reported separately."
