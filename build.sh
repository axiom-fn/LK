#!/usr/bin/env bash
# Build the LSPosed APK and package the KernelSU module zip.
#
# Requirements: JDK 17, Android SDK (ANDROID_HOME set), and the vendored Xposed api
# jar at app/libs/api-82.jar (see app/libs/README.txt).
set -euo pipefail
cd "$(dirname "$0")"

GRADLE="./gradlew"
[ -x "$GRADLE" ] || GRADLE="gradle"   # fall back to a system gradle if no wrapper

echo ">> Building APK (debug)…"
$GRADLE :app:assembleDebug

APK=app/build/outputs/apk/debug/app-debug.apk
[ -f "$APK" ] || { echo "APK not found at $APK"; exit 1; }

echo ">> Packaging KernelSU module…"
mkdir -p dist
cp "$APK" module/lk-mccmnc.apk
( cd module && zip -r -q ../dist/lk-mccmnc-module.zip . -x '.*' )
echo ">> Done:"
echo "   APK:    $APK"
echo "   Module: dist/lk-mccmnc-module.zip   (flash in KernelSU; bundles the APK)"
