#!/usr/bin/env bash
# Create an ephemeral Android debug keystore when one is not already present.
# The generated file matches the debug signing config in app/build.gradle.kts
# (alias androiddebugkey, store and key password "android").
# *.keystore is gitignored. Never commit this file or any production key.

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
KEYSTORE="${DEBUG_KEYSTORE_PATH:-${ROOT}/debug.keystore}"

if [[ -e "${KEYSTORE}" ]]; then
  echo "Debug keystore already present at ${KEYSTORE}; leaving it unchanged."
  exit 0
fi

mkdir -p "$(dirname "${KEYSTORE}")"
keytool -genkeypair \
  -keystore "${KEYSTORE}" \
  -storetype PKCS12 \
  -alias androiddebugkey \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -storepass android \
  -keypass android \
  -dname "CN=Android Debug,O=Android,C=US"
chmod 600 "${KEYSTORE}"

echo "Generated an ephemeral debug keystore at ${KEYSTORE}."
echo "This is not a production signing key. Do not commit it."
