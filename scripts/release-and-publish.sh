#!/usr/bin/env bash
# Safe end-to-end R8 release: preflight -> release-r8-safe.sh -> zipalign -> sign -> verify -> /dl publish.
#   ./scripts/release-and-publish.sh [--install] [--skip-build]
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TOOLS="${BAKI_TOOLS:-$ROOT/../.tools}"
BT="$TOOLS/sdk/build-tools/36.0.0"
KS="$TOOLS/keystore/baki-release.jks"
export JAVA_HOME="${JAVA_HOME:-$TOOLS/jdk21}"
export PATH="$JAVA_HOME/bin:$PATH"

INSTALL=0
SKIP_BUILD=0
for arg in "$@"; do
  case "$arg" in
    --install) INSTALL=1 ;;
    --skip-build) SKIP_BUILD=1 ;;
    *) echo "usage: $0 [--install] [--skip-build]" >&2; exit 2 ;;
  esac
done

cd "$ROOT"
VERSION="$(grep -E '^baki\.version=' gradle.properties | cut -d= -f2)"
CODE="$(grep -E '^baki\.versionCode=' gradle.properties | cut -d= -f2)"
OUT="dist/baki-compose-$VERSION.apk"

if [ "$SKIP_BUILD" = 0 ]; then
  echo "==> building R8 $VERSION (code $CODE) via release-r8-safe.sh"
  ./scripts/release-r8-safe.sh --check
  ./scripts/release-r8-safe.sh
fi

mkdir -p dist
"$BT/zipalign" -p -f 4 composeApp/build/outputs/apk/release/composeApp-release-unsigned.apk dist/aligned.apk
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:baki-local-2026 --key-pass pass:baki-local-2026 \
  --ks-key-alias baki --min-sdk-version 24 \
  --out "$OUT" dist/aligned.apk
rm -f dist/aligned.apk "$OUT.idsig"

if [ -d ../grab-tracker/dist-android ]; then
  cp "$OUT" ../grab-tracker/dist-android/
fi

CERT="$("$BT/apksigner" verify --print-certs "$OUT" | grep -m1 'SHA-256' || true)"
SHA="$(sha256sum "$OUT" | awk '{print $1}')"
BYTES="$(stat -c '%s' "$OUT")"
LAN_IP="$(hostname -I 2>/dev/null | awk '{print $1}' || echo 127.0.0.1)"

"$ROOT/gradlew" --stop >/dev/null 2>&1 || true

echo ""
echo "==> Released Baki $VERSION (code $CODE)"
echo "    APK:     $OUT ($BYTES bytes)"
echo "    SHA-256: $SHA"
echo "    Cert:    $CERT"
echo "    /dl:     http://$LAN_IP:8787/dl"
echo "    /apk:    http://$LAN_IP:8787/apk"

if [ "$INSTALL" = 1 ]; then
  DEV="$(adb devices | awk 'NR>1 && $2=="device"{print $1; exit}')"
  if [ -z "$DEV" ]; then
    echo "==> No connected ADB device for --install" >&2
    exit 1
  fi
  echo "==> installing on $DEV"
  adb -s "$DEV" install -r "$OUT"
fi
