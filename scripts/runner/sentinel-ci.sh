#!/usr/bin/env bash
# Standalone Sentinel Shield PRO release runner.
# Runs on Linux with JDK 17 + Android SDK; no GitHub Actions runner required.
set -Eeuo pipefail
IFS=$'\n\t'

ROOT="$(git rev-parse --show-toplevel 2>/dev/null || pwd)"
cd "$ROOT"

BUILD_TOOLS_VERSION="${BUILD_TOOLS_VERSION:-36.0.0}"
ANDROID_API_PACKAGE="${ANDROID_API_PACKAGE:-platforms;android-36.1}"

log(){ printf '\n[runner] %s\n' "$*"; }
die(){ printf '\n[runner][ERROR] %s\n' "$*" >&2; exit 1; }
need(){ command -v "$1" >/dev/null 2>&1 || die "Missing command: $1"; }

sdk_root(){
  printf '%s' "${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
}

sdkmanager_path(){
  local root; root="$(sdk_root)"
  if [[ -n "$root" ]]; then
    for p in "$root/cmdline-tools/latest/bin/sdkmanager" "$root/cmdline-tools/bin/sdkmanager" "$root/tools/bin/sdkmanager"; do
      [[ -x "$p" ]] && { printf '%s' "$p"; return 0; }
    done
  fi
  command -v sdkmanager || true
}

setup(){
  need java
  need git
  need curl
  need unzip
  need python3
  local root manager
  root="$(sdk_root)"
  [[ -n "$root" && -d "$root" ]] || die "Set ANDROID_SDK_ROOT (or ANDROID_HOME) to an installed Android SDK."
  manager="$(sdkmanager_path)"
  [[ -n "$manager" && -x "$manager" ]] || die "sdkmanager not found under Android SDK command-line tools."
  export ANDROID_HOME="$root" ANDROID_SDK_ROOT="$root"
  log "Installing project-matched Android SDK packages (API 36.1; build-tools $BUILD_TOOLS_VERSION)."
  yes | "$manager" --sdk_root="$root" --licenses >/dev/null 2>&1 || true
  "$manager" --sdk_root="$root" --install \
    "platform-tools" \
    "platforms;android-36" \
    "$ANDROID_API_PACKAGE" \
    "build-tools;$BUILD_TOOLS_VERSION"
  [[ -d "$root/platforms/android-36.1" ]] || die "Android platform 36.1 was not installed."
  [[ -x "$root/build-tools/$BUILD_TOOLS_VERSION/apksigner" ]] || die "apksigner is missing."
  log "SDK ready. No android-37 package is requested."
}

test_build(){
  need java
  need git
  chmod +x ./gradlew
  log "Running unit tests, lint and Debug APK build."
  ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --no-daemon --stacktrace
  local apk="app/build/outputs/apk/debug/app-debug.apk"
  [[ -s "$apk" ]] || die "Debug APK was not produced."
  mkdir -p dist/debug
  cp "$apk" dist/debug/SentinelShieldPRO-debug.apk
  (cd dist/debug && sha256sum SentinelShieldPRO-debug.apk > SHA256SUMS.txt)
  log "Debug validation finished. This artifact is TEST ONLY and will not be published."
}

check_features(){
  local source="app/src/main/java/com/uzylabs/sentinelshield/prosec" manifest="app/src/main/AndroidManifest.xml"
  test -s "$source/data/local/ForensicDataExporter.kt" || die "ForensicDataExporter is missing."
  test -s "$source/telemetry/ImsiScannerTileService.kt" || die "ImsiScannerTileService is missing."
  grep -Fq 'PathMeasure' "$source/ui/components/RealTimeSignalChart.kt" || die "PathMeasure chart animation is missing."
  grep -Fq 'PhosphorPrimary' "$source/ui/components/RealTimeSignalChart.kt" || die "PhosphorPrimary styling is missing."
  grep -Fq 'ImsiScannerTileService' "$manifest" || die "IMSI Quick Settings tile is not registered in manifest."
  grep -Fq 'android.permission.BIND_QUICK_SETTINGS_TILE' "$manifest" || die "Quick Settings binding permission is missing."
  grep -Fq 'android.service.quicksettings.action.QS_TILE' "$manifest" || die "Quick Settings tile intent action is missing."
}

check_signer(){
  : "${KEYSTORE_PATH:?Set KEYSTORE_PATH to the EXISTING production keystore}"
  : "${STORE_PASSWORD:?Set STORE_PASSWORD}"
  : "${KEY_PASSWORD:?Set KEY_PASSWORD}"
  : "${KEY_ALIAS:?Set KEY_ALIAS}"
  : "${EXPECTED_CERT_SHA256:?Set EXPECTED_CERT_SHA256 to the approved 64-hex SHA-256 certificate fingerprint}"
  [[ -s "$KEYSTORE_PATH" ]] || die "Keystore file is missing or empty."
  local expected actual
  expected="$(printf '%s' "$EXPECTED_CERT_SHA256" | tr -d '[:space:]:' | tr '[:lower:]' '[:upper:]')"
  [[ "$expected" =~ ^[A-F0-9]{64}$ ]] || die "EXPECTED_CERT_SHA256 must be exactly 64 hexadecimal characters."
  keytool -list -keystore "$KEYSTORE_PATH" -alias "$KEY_ALIAS" -storepass:env STORE_PASSWORD >/dev/null
  actual="$(keytool -exportcert -keystore "$KEYSTORE_PATH" -alias "$KEY_ALIAS" -storepass:env STORE_PASSWORD 2>/dev/null | sha256sum | awk '{print toupper($1)}')"
  [[ "$actual" == "$expected" ]] || die "Keystore certificate does not match EXPECTED_CERT_SHA256. Signing blocked."
}

release_build(){
  local mode="$1" version="$2" code
  code="$(bash scripts/android-version-code.sh "$version")"
  need java; need git; need keytool; need sha256sum; need python3
  local -a tasks
  if [[ "$mode" == signed ]]; then
    check_signer
    tasks=(:app:validateReleaseSigning :app:assembleRelease :app:bundleRelease --no-configuration-cache)
  else
    tasks=(-PunsignedCandidate=true :app:stageUnsignedRelease)
  fi
  [[ -s "${BUNDLETOOL_JAR:-}" ]] || die "Set BUNDLETOOL_JAR to the official bundletool-all JAR."
  export BUILD_TOOLS_VERSION
  log "Checking v$version release feature inventory."
  check_features
  chmod +x ./gradlew
  log "Running tests, lint and $mode release packaging."
  ./gradlew :app:testDebugUnitTest :app:lintDebug :app:lintRelease \
    "${tasks[@]}" \
    --no-daemon --stacktrace -PVERSION_NAME="$version" -PVERSION_CODE="$code"
  python3 scripts/verify-play-build.py "$mode" "$version"
  (cd "release/$version/$mode" && sha256sum -c SHA256SUMS.txt)
}

case "${1:-help}" in
  setup) setup ;;
  inventory) check_features ;;
  test) test_build ;;
  candidate) release_build unsigned "${2:-}" ;;
  release) release_build signed "${2:-}" ;;
  deploy|all) die "Direct binary publication is disabled. Use the verified signed AAB in Google Play Console." ;;
  *)
    cat <<'HELP'
Sentinel Shield PRO standalone release runner

  bash scripts/runner/sentinel-ci.sh setup
  bash scripts/runner/sentinel-ci.sh test
  bash scripts/runner/sentinel-ci.sh candidate 1.0.6
  bash scripts/runner/sentinel-ci.sh release 1.0.6

Candidate and release: ANDROID_HOME and BUNDLETOOL_JAR.
Signed release also requires:
  KEYSTORE_PATH STORE_PASSWORD KEY_PASSWORD KEY_ALIAS EXPECTED_CERT_SHA256

Artifacts stay local in release/VERSION/{unsigned,signed}. No publication or key creation.
HELP
    ;;
esac
