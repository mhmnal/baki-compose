#!/usr/bin/env bash
# Fast filtered PhoneShot preview runner inside test-safe.sh (6 GB cap).
#
# Usage:
#   ./scripts/preview.sh                                   # dark,light · all screens · phone,desk
#   ./scripts/preview.sh dark,light,dark-hc settings,plan  # filtered modes & screens
#   ./scripts/preview.sh --shell=desk dark-hc,light-hc settings
#   ./scripts/preview.sh --clean-ic dark,light overview    # clear corrupt test IC cache first
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

SHELLS="phone,desk"
CLEAN_IC=0
POSITIONAL=()

for arg in "$@"; do
  case "$arg" in
    --clean-ic) CLEAN_IC=1 ;;
    --shell=*) SHELLS="${arg#--shell=}" ;;
    -h|--help)
      sed -n '2,8p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *) POSITIONAL+=("$arg") ;;
  esac
done

MODES="${POSITIONAL[0]:-dark,light}"
SCREENS="${POSITIONAL[1]:-}"

if [ "$CLEAN_IC" -eq 1 ]; then
  echo "==> clearing composeApp/build/kotlin/compileTestKotlinDesktop"
  rm -rf composeApp/build/kotlin/compileTestKotlinDesktop
fi

ARGS=(
  :composeApp:desktopTest
  -PbakiPreviews=true
  --tests app.baki.PhoneShot
  "-Dbaki.preview.modes=$MODES"
  "-Dbaki.preview.shells=$SHELLS"
  --no-build-cache
  --offline
)

if [ -n "$SCREENS" ]; then
  ARGS+=("-Dbaki.preview.screens=$SCREENS")
fi

exec ./scripts/test-safe.sh "${ARGS[@]}"
