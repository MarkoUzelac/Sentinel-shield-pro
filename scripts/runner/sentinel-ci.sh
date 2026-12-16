#!/usr/bin/env bash
# Standalone Sentinel Shield PRO release runner.
# Runs on Linux with JDK 17 + Android SDK; no GitHub Actions runner required.
set -Eeuo pipefail
IFS=$'\n\t'

ROOT="$(git rev-parse --show-toplevel 2>/dev/null || pwd)"
cd "$ROOT"

APP_ID="com.uzylabs.sentinelshield.prosec"
BUILD_TOOLS_VERSION="${BUILD_TOOLS_VERSION:-36.0.0}"
ANDROID_API_PACKAGE="${ANDROID_API_PACKAGE:-platforms;android-36.1}"
PORTAL_REPO="${PORTAL_REPO:-MarkoUzelac/sentinel-shield-pro-download}"
PORTAL_PROJECT="${CF_PAGES_PROJECT:-sentinel-shield-pro-download}"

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

version_code(){
  local v="$1" core major minor patch
  core="${v%%[-+]*}"
  IFS='.' read -r major minor patch <<< "$core"
  [[ "$major" =~ ^[0-9]+$ && "$minor" =~ ^[0-9]+$ && "$patch" =~ ^[0-9]+$ ]] || die "Version must be semantic, e.g. 1.0.4"
  printf '%d' "$((10#$major * 10000 + 10#$minor * 100 + 10#$patch))"
}

setup(){
  need java
  need git
  need curl
  need unzip
  need python3
  [[ "$(java -version 2>&1 | head -n1)" == *'17.'* ]] || die "JDK 17 is required."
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
  sha256sum dist/debug/SentinelShieldPRO-debug.apk > dist/debug/SHA256SUMS.txt
  log "Debug validation finished. This artifact is TEST ONLY and will not be published."
}

check_features(){
  local source="app/src/main/java" manifest="app/src/main/AndroidManifest.xml"
  grep -R -F -q --include='*.kt' 'ForensicDataExporter' "$source" || die "ForensicDataExporter is missing."
  grep -R -F -q --include='*.kt' 'ImsiScannerTileService' "$source" || die "ImsiScannerTileService is missing."
  grep -R -F -q --include='*.kt' 'PathMeasure' "$source" || die "PathMeasure chart animation is missing."
  grep -R -F -q --include='*.kt' 'PhosphorPrimary' "$source" || die "PhosphorPrimary styling is missing."
  grep -Fq 'ImsiScannerTileService' "$manifest" || die "IMSI Quick Settings tile is not registered in manifest."
  grep -Fq 'android.permission.BIND_QUICK_SETTINGS_TILE' "$manifest" || die "Quick Settings binding permission is missing."
  grep -Fq 'android.service.quicksettings.action.QS_TILE' "$manifest" || die "Quick Settings tile intent action is missing."
}

release_build(){
  local version="${1:-}"
  [[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+([.-][A-Za-z0-9.-]+)?$ ]] || die "Usage: $0 release <version>, e.g. 1.0.4"
  local code; code="$(version_code "$version")"
  need java; need git; need keytool; need sha256sum
  local root manager bt aapt apksigner zipalign
  root="$(sdk_root)"
  [[ -n "$root" && -d "$root" ]] || die "ANDROID_SDK_ROOT is not configured."
  bt="$root/build-tools/$BUILD_TOOLS_VERSION"
  aapt="$bt/aapt"; apksigner="$bt/apksigner"; zipalign="$bt/zipalign"
  for p in "$aapt" "$apksigner" "$zipalign"; do [[ -x "$p" ]] || die "Missing Android build tool: $p"; done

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

  log "Checking v1.0.4 release feature inventory."
  check_features
  chmod +x ./gradlew
  log "Running tests, lint, release signing validation, APK and AAB build."
  ./gradlew :app:testDebugUnitTest :app:lintDebug :app:lintRelease \
    :app:validateReleaseSigning :app:assembleRelease :app:bundleRelease \
    --no-daemon --stacktrace -PVERSION_NAME="$version" -PVERSION_CODE="$code"

  local apk="app/build/outputs/apk/release/app-release.apk"
  local aab="app/build/outputs/bundle/release/app-release.aab"
  [[ -s "$apk" ]] || die "Release APK missing."
  [[ -s "$aab" ]] || die "Release AAB missing."
  "$zipalign" -c -v 4 "$apk" >/dev/null
  local badging
  badging="$("$aapt" dump badging "$apk")"
  grep -F "package: name='$APP_ID' versionCode='$code' versionName='$version'" <<< "$badging" >/dev/null || die "APK package/version identity mismatch."
  ! grep -q 'application-debuggable' <<< "$badging" || die "Release APK is marked debuggable."

  mkdir -p dist/release
  local apk_name="SentinelShieldPRO-$version-release.apk"
  local aab_name="SentinelShieldPRO-$version-release.aab"
  cp "$apk" "dist/release/$apk_name"
  cp "$aab" "dist/release/$aab_name"
  "$apksigner" verify --verbose --print-certs "dist/release/$apk_name" > dist/release/APK-SIGNATURE.txt
  jarsigner -verify -certs "dist/release/$aab_name" > dist/release/AAB-SIGNATURE.txt 2>&1 || die "AAB signature verification failed."
  local apk_cert aab_cert
  apk_cert="$(sed -n 's/.*Signer #1 certificate SHA-256 digest: //p' dist/release/APK-SIGNATURE.txt | head -n1 | tr -d '[:space:]:' | tr '[:lower:]' '[:upper:]')"
  aab_cert="$(keytool -printcert -jarfile "dist/release/$aab_name" 2>/dev/null | awk -F': ' '/SHA256:/{print $2; exit}' | tr -d '[:space:]:' | tr '[:lower:]' '[:upper:]')"
  [[ "$apk_cert" == "$expected" ]] || die "APK signer fingerprint mismatch."
  [[ "$aab_cert" == "$expected" ]] || die "AAB signer fingerprint mismatch."

  (cd dist/release && sha256sum "$apk_name" "$aab_name" > SHA256SUMS.txt && sha256sum -c SHA256SUMS.txt)
  cat > dist/release/BUILD-REPORT.md <<EOF
# Sentinel Shield PRO signed release

- Version: $version
- Version code: $code
- Package: $APP_ID
- Source commit: $(git rev-parse HEAD)
- Build host: $(uname -a)
- Unit tests: passed
- Debug and Release lint: passed
- v1.0.4 feature inventory: passed
- APK ZIP alignment: passed
- APK signature: verified; signer matched pinned certificate
- AAB signature: verified; signer matched pinned certificate
- SHA-256: dist/release/SHA256SUMS.txt
- Build timestamp UTC: $(date -u +%Y-%m-%dT%H:%M:%SZ)
EOF
  log "Signed release artifacts verified in dist/release/."
}

deploy_portal(){
  local version="${1:-}"
  [[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+([.-][A-Za-z0-9.-]+)?$ ]] || die "Usage: $0 deploy <version>"
  : "${CLOUDFLARE_API_TOKEN:?Set CLOUDFLARE_API_TOKEN (Pages:Edit only)}"
  : "${CLOUDFLARE_ACCOUNT_ID:?Set CLOUDFLARE_ACCOUNT_ID}"
  : "${PORTAL_DIR:?Set PORTAL_DIR to a clean checkout of $PORTAL_REPO}"
  need node; need npx; need python3; need curl
  local src="dist/release" dest="$PORTAL_DIR/downloads/v$version"
  local apk_name="SentinelShieldPRO-$version-release.apk" aab_name="SentinelShieldPRO-$version-release.aab"
  [[ -s "$src/SentinelShieldPRO-$version-release.apk" && -s "$src/SentinelShieldPRO-$version-release.aab" ]] || die "Verified APK/AAB not found. Run release first."
  [[ -s "$src/SHA256SUMS.txt" && -s "$src/BUILD-REPORT.md" ]] || die "Release integrity files missing."
  [[ -s "$PORTAL_DIR/download.html" && -s "$PORTAL_DIR/index.html" ]] || die "PORTAL_DIR is not the expected download portal checkout."
  mkdir -p "$dest"
  cp "$src/"* "$dest/"
  python3 - "$PORTAL_DIR/download.html" "$version" "$APP_ID" "$dest" <<'PY'
import hashlib, pathlib, re, sys
page = pathlib.Path(sys.argv[1])
version, package, dest = sys.argv[2], sys.argv[3], pathlib.Path(sys.argv[4])
html = page.read_text(encoding="utf-8")
apk = f"SentinelShieldPRO-{version}-release.apk"
aab = f"SentinelShieldPRO-{version}-release.aab"
for name in (apk, aab, "SHA256SUMS.txt", "BUILD-REPORT.md", "APK-SIGNATURE.txt", "AAB-SIGNATURE.txt"):
    p = dest / name
    if not p.is_file() or p.stat().st_size == 0:
        raise SystemExit(f"Required verified release file missing: {p}")
checks = {}
for line in (dest / "SHA256SUMS.txt").read_text().splitlines():
    digest, filename = line.split(maxsplit=1)
    checks[filename.strip().lstrip("*")] = digest
for name in (apk, aab):
    actual = hashlib.sha256((dest / name).read_bytes()).hexdigest()
    if checks.get(name) != actual:
        raise SystemExit(f"Checksum mismatch: {name}")
marker_start = f"<!-- AUTO_RELEASE:{version}:START -->"
marker_end = f"<!-- AUTO_RELEASE:{version}:END -->"
card = f'''{marker_start}
<article class="card release-card">
<p class="eyebrow">PRIMARY LINE / VERIFIED PRODUCTION / VERSION {version}</p>
<h2>v{version} — Verified signed release</h2>
<p><strong>Package:</strong> <code>{package}</code></p>
<p>APK and Android App Bundle were built from the same source revision, signature-verified against the approved production certificate and SHA-256 checked before publication.</p>
<p><a class="button" href="/downloads/v{version}/{apk}">DOWNLOAD SIGNED APK</a>
<a class="button button-secondary" href="/downloads/v{version}/{aab}">DOWNLOAD SIGNED AAB</a></p>
<p><a class="text-link" href="/downloads/v{version}/SHA256SUMS.txt">SHA-256 checksums</a> ·
<a class="text-link" href="/downloads/v{version}/BUILD-REPORT.md">Build report</a> ·
<a class="text-link" href="/downloads/v{version}/APK-SIGNATURE.txt">APK signature evidence</a></p>
<div class="details"><div><small>BUILD STATE</small><b class="success">SIGNED / VERIFIED</b></div><div><small>ARTIFACTS</small><b>APK + AAB</b></div></div>
</article>
{marker_end}'''
pattern = re.compile(re.escape(marker_start) + r".*?" + re.escape(marker_end), re.S)
if pattern.search(html):
    html = pattern.sub(card, html)
else:
    match = re.search(r'(<section class="section release-list">)', html)
    if not match:
        raise SystemExit("Cannot find .release-list section in download.html; refusing to alter page.")
    insert_at = html.find("</section>", match.end())
    if insert_at < 0:
        raise SystemExit("Cannot find end of .release-list section; refusing to alter page.")
    html = html[:insert_at] + card + "\n" + html[insert_at:]
page.write_text(html, encoding="utf-8")
print(f"Portal catalogue updated for v{version}; binary hashes verified.")
PY
  log "Deploying static portal and signed artifacts to Cloudflare Pages."
  (cd "$PORTAL_DIR" && CLOUDFLARE_API_TOKEN="$CLOUDFLARE_API_TOKEN" CLOUDFLARE_ACCOUNT_ID="$CLOUDFLARE_ACCOUNT_ID" npx --yes wrangler pages deploy . --project-name "$PORTAL_PROJECT" --branch main --commit-dirty=true)
  local base="https://$PORTAL_PROJECT.pages.dev"
  for path in "/" "/download.html" "/downloads/v$version/$apk_name" "/downloads/v$version/$aab_name" "/downloads/v$version/SHA256SUMS.txt"; do
    curl --fail --silent --show-error --location "$base$path" -o /dev/null || die "Cloudflare smoke test failed: $base$path"
  done
  log "Cloudflare Pages deployment and artifact URL smoke tests passed: $base"
}

case "${1:-help}" in
  setup) setup ;;
  test) test_build ;;
  release) shift; release_build "${1:-}" ;;
  deploy) shift; deploy_portal "${1:-}" ;;
  all) shift; release_build "${1:-}"; deploy_portal "${1:-}" ;;
  *)
    cat <<'HELP'
Sentinel Shield PRO standalone release runner

  bash scripts/runner/sentinel-ci.sh setup
  bash scripts/runner/sentinel-ci.sh test
  bash scripts/runner/sentinel-ci.sh release 1.0.4
  bash scripts/runner/sentinel-ci.sh deploy 1.0.4
  bash scripts/runner/sentinel-ci.sh all 1.0.4

Required release environment:
  KEYSTORE_PATH STORE_PASSWORD KEY_PASSWORD KEY_ALIAS EXPECTED_CERT_SHA256

Required deployment environment:
  CLOUDFLARE_API_TOKEN CLOUDFLARE_ACCOUNT_ID PORTAL_DIR

The script never creates or replaces the production keystore and never publishes Debug APKs.
HELP
    ;;
esac
