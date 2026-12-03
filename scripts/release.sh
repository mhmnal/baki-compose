#!/usr/bin/env bash
# Legacy wrapper: delegates to safe release-and-publish.sh (never uses gradle-capped.sh for R8).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
exec "$ROOT/scripts/release-and-publish.sh" "$@"
