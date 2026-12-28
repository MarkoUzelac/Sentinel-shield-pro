#!/usr/bin/env bash
# Install the project's Android SDK packages with the sdkmanager already on GitHub-hosted
# Ubuntu runners. Workflows that used android-actions/setup-android ended in startup_failure.
set -euo pipefail

SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
SDKMANAGER="$SDK_DIR/cmdline-tools/latest/bin/sdkmanager"
if [[ ! -x "$SDKMANAGER" ]]; then
  SDKMANAGER="$(find "$SDK_DIR/cmdline-tools" -type f -name sdkmanager 2>/dev/null | sort -V | tail -n 1 || true)"
fi
if [[ -z "$SDKMANAGER" ]]; then
  echo "::error::Android SDK command-line tools not found in $SDK_DIR."
  exit 1
fi

# `yes` ends with SIGPIPE once sdkmanager stops reading.
yes 2>/dev/null | "$SDKMANAGER" --licenses >/dev/null || true
"$SDKMANAGER" --install \
  "platform-tools" \
  "platforms;android-36" \
  "platforms;android-36.1" \
  "build-tools;36.0.0"

if [[ -n "${GITHUB_ENV:-}" ]]; then
  {
    echo "ANDROID_HOME=$SDK_DIR"
    echo "ANDROID_SDK_ROOT=$SDK_DIR"
  } >> "$GITHUB_ENV"
fi
