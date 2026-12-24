#!/usr/bin/env bash
# Tests, builds and signs SnapeOS Arcade into dist/. Publishes nothing.
set -euo pipefail
cd "$(dirname "$0")/.."
KEYS="${KEYS:-$HOME/Developer/DiPlay-MG4/tools}"   # folder holding platform.pk8 and platform.x509.pem
EXPECTED="c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8"
VERSION=$(sed -nE 's/^ *versionName = "([^"]+)".*/\1/p' app/build.gradle.kts)
OUT="dist/SnapeOS-Arcade-$VERSION.apk"
SIGN=$(ls ~/Library/Android/sdk/build-tools/*/apksigner | sort -V | tail -1)
./gradlew -q :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
mkdir -p dist
"$SIGN" sign --key "$KEYS/platform.pk8" --cert "$KEYS/platform.x509.pem" --out "$OUT" app/build/outputs/apk/release/app-release-unsigned.apk
rm -f dist/*.idsig
"$SIGN" verify --print-certs "$OUT" | grep -q "$EXPECTED" || { echo "Wrong signing certificate"; exit 1; }
echo "$OUT $(du -h "$OUT" | cut -f1)"
