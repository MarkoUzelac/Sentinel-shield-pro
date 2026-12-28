#!/usr/bin/env bash
# Shared by the GitHub release job and the standalone runner. Match semverCode in Gradle.
set -euo pipefail
if [[ ! "${1:-}" =~ ^([0-9]{1,6})\.([0-9]{1,2})\.([0-9]{1,2})([.-][A-Za-z0-9.-]+)?$ ]]; then
  echo "Expected an Android release version such as 1.0.6" >&2
  exit 1
fi
code=$((10#${BASH_REMATCH[1]} * 10000 + 10#${BASH_REMATCH[2]} * 100 + 10#${BASH_REMATCH[3]}))
if (( code < 1 || code > 2100000000 )); then
  echo "Version is outside the Android versionCode range" >&2
  exit 1
fi
echo "$code"
