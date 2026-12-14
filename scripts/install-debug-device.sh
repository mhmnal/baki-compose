#!/usr/bin/env bash
# Install the side-by-side debug package on one explicitly named device.
# Never touches app.baki.compose, its data, the release keystore, or /dl.
set -euo pipefail
cd "$(dirname "$0")/.."

ADB="${ADB:-/home/min/Documents/deepseek-harness/default-workspace/.tools/sdk/platform-tools/adb}"
PKG="app.baki.compose.debug"
APK="composeApp/build/outputs/apk/debug/composeApp-debug.apk"

if [ "$#" -gt 1 ]; then
  echo "usage: $0 [device-serial]" >&2
  exit 2
fi

serial="${1:-}"
if [ -z "$serial" ]; then
  serial="$("$ADB" devices | awk 'NR>1 && $2=="device" {print $1}' | head -1)"
fi
if [ -z "$serial" ]; then
  echo "No ADB device. Connect and authorise the phone first." >&2
  exit 1
fi
if ! "$ADB" -s "$serial" get-state >/dev/null 2>&1; then
  echo "Device $serial is not available." >&2
  exit 1
fi

echo "==> building debug APK"
./scripts/gradle-capped.sh :composeApp:assembleDebug --offline --no-build-cache --no-daemon --max-workers=1 >/tmp/baki-debug-build.log 2>&1 || {
  tail -20 /tmp/baki-debug-build.log >&2
  exit 1
}

echo "==> installing $PKG on $serial"
"$ADB" -s "$serial" install -r "$APK"
"$ADB" -s "$serial" shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true

echo "==> installed"
"$ADB" -s "$serial" shell dumpsys package "$PKG" | grep -E 'versionName|versionCode|firstInstallTime' | head -3 || true
echo "Release package app.baki.compose was not touched."
