#!/usr/bin/env bash
# Complete release gate: full JVM suite (via test-safe.sh), Android lane, safe R8 build.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

echo "==> gate 1/3: full JVM suite (caged test-safe.sh) + server tests"
./scripts/test-safe.sh :composeApp:desktopTest --offline
if [ -f server/server.test.mjs ] && [ -d server/node_modules ]; then
  node --test server/server.test.mjs
fi

echo "==> gate 2/3: Android verification lane"
./scripts/android-test.sh

echo "==> gate 3/3: unsigned R8 release build (caged release-r8-safe.sh)"
./scripts/release-r8-safe.sh

echo "==> gate passed. Sign/publish with:"
echo "    ./scripts/release-and-publish.sh"
