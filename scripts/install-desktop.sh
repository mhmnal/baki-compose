#!/usr/bin/env bash
# Safely package and install the Linux Desktop companion into ~/.local/opt/baki.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TOOLS="${BAKI_TOOLS:-$ROOT/../.tools}"
export JAVA_HOME="${JAVA_HOME:-$TOOLS/jdk21}"
export PATH="$JAVA_HOME/bin:$PATH"

cd "$ROOT"
VERSION="$(grep -E '^baki\.version=' gradle.properties | cut -d= -f2)"
echo "==> packaging Desktop $VERSION via gradle-capped.sh"
./scripts/gradle-capped.sh :composeApp:createDistributable --offline --no-daemon --max-workers=1
./gradlew --stop >/dev/null 2>&1 || true

SRC="$ROOT/composeApp/build/compose/binaries/main/app/Baki"
DST="${BAKI_DESKTOP_DIR:-$HOME/.local/opt/baki}"
if [ ! -x "$SRC/bin/Baki" ]; then
  echo "Distributable binary missing at $SRC/bin/Baki" >&2
  exit 1
fi

pkill -x Baki 2>/dev/null || true
sleep 0.5
mkdir -p "$(dirname "$DST")"
rm -rf "${DST}.bak"
[ -d "$DST" ] && mv "$DST" "${DST}.bak"
cp -a "$SRC" "$DST"
echo "==> Installed Baki Desktop $VERSION to $DST"
