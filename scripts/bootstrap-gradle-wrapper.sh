#!/usr/bin/env bash
set -Eeuo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

GRADLE_VERSION="9.3.1"

if ! command -v gradle >/dev/null 2>&1; then
  echo "ERROR: Gradle CLI is not installed."
  echo "Install a compatible Gradle distribution, then rerun this script."
  exit 1
fi

echo "Generating the Gradle Wrapper pinned to Gradle ${GRADLE_VERSION}..."
gradle wrapper --gradle-version "${GRADLE_VERSION}" --distribution-type bin

if [[ ! -s gradlew || ! -s gradle/wrapper/gradle-wrapper.jar || ! -s gradle/wrapper/gradle-wrapper.properties ]]; then
  echo "ERROR: Gradle Wrapper generation did not produce all required files."
  exit 2
fi

chmod +x gradlew
echo "Gradle Wrapper is ready."
./gradlew --version
