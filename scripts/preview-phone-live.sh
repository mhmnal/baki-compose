#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
BAKI_SHELL=phone exec ./scripts/gradle-capped.sh :composeApp:run --offline --no-daemon --max-workers=1 "$@"
