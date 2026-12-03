#!/usr/bin/env bash
# Fast safe inner loop: runs targeted test or filtered preview inside test-safe.sh (6 GB cap).
#   ./scripts/fastcheck.sh                       # renders PhoneShot previews
#   ./scripts/fastcheck.sh app.baki.WeekCloseTest
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if [ $# -eq 0 ] || [ "${1:-}" = "app.baki.PhoneShot" ]; then
  shift || true
  exec ./scripts/test-safe.sh :composeApp:renderPreviews --offline "$@"
else
  TEST="$1"
  shift
  exec ./scripts/test-safe.sh :composeApp:desktopTest --tests "$TEST" --offline "$@"
fi
