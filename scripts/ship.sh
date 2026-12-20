#!/usr/bin/env bash
# Canonical one-command release: ship [minor|patch|major|X.Y.Z] [--dry-run]
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TOOLS="${BAKI_TOOLS:-$ROOT/../.tools}"
ADB="${ADB:-$TOOLS/sdk/platform-tools/adb}"
cd "$ROOT"

MODE="minor"
DRY=0
for arg in "$@"; do
  case "$arg" in
    --dry-run) DRY=1 ;;
    patch|minor|major) MODE="$arg" ;;
    [0-9]*.[0-9]*.[0-9]*) MODE="$arg" ;;
    *) echo "usage: $0 [minor|patch|major|X.Y.Z] [--dry-run]" >&2; exit 2 ;;
  esac
done
if ! [[ "$MODE" =~ ^(minor|patch|major|[0-9]+\.[0-9]+\.[0-9]+)$ ]]; then
  echo "invalid version mode: $MODE" >&2; exit 2
fi

BRANCH="$(git branch --show-current)"
if [ -z "$BRANCH" ] || [ "$BRANCH" = "master" ]; then
  echo "Ship must run from a clean feature branch (not master)." >&2
  exit 2
fi
if [ -n "$(git status --porcelain)" ]; then
  echo "Working tree is not clean:" >&2
  git status --short >&2
  exit 2
fi
if ! git merge-base --is-ancestor master HEAD; then
  echo "$BRANCH is not based on current master." >&2
  exit 2
fi
if [ "$(git rev-list --count master..HEAD)" -eq 0 ]; then
  echo "No new commits ahead of master." >&2
  exit 2
fi

PREV_VERSION="$(grep -E '^baki\.version=' gradle.properties | cut -d= -f2)"
PREV_CODE="$(grep -E '^baki\.versionCode=' gradle.properties | cut -d= -f2)"
NEW_VERSION="$(python3 - "$PREV_VERSION" "$MODE" <<'PY'
import sys
v, mode = sys.argv[1], sys.argv[2]
a,b,c = (int(x) for x in v.split('.'))
if mode == 'minor': a,b,c = a,b+1,0
elif mode == 'patch': c += 1
elif mode == 'major': a,b,c = a+1,0,0
elif mode.count('.') == 2: a,b,c = (int(x) for x in mode.split('.'))
print(f'{a}.{b}.{c}')
PY
)"
NEW_CODE=$((PREV_CODE + 1))

if [ "$DRY" = 1 ]; then
  echo "==> DRY RUN"
  echo "branch:   $BRANCH"
  echo "commits:  $(git rev-list --count master..HEAD)"
  echo "version:  $PREV_VERSION -> $NEW_VERSION (code $PREV_CODE -> $NEW_CODE)"
  echo "pipeline: gate -> merge -> R8/sign/publish -> install -> docs -> push"
  exit 0
fi

COMMITS_FILE="$(mktemp /tmp/baki-ship-commits.XXXXXX)"
trap 'rm -f "$COMMITS_FILE"' EXIT
git log --reverse --format='%s' master..HEAD | grep -Ev '^(Merge branch|Add one-word ship release pipeline|test\()' > "$COMMITS_FILE" || true

BAKI_WAS_RUNNING=0
MERGED=0
PUBLISHED=0
OLD_MASTER="$(git rev-parse master)"
ORIG_COMMIT="$(git rev-parse HEAD)"
cleanup() {
  local status=$?
  rm -f "$COMMITS_FILE"
  if [ "$status" -ne 0 ] && [ "$MERGED" = 1 ] && [ "$PUBLISHED" = 0 ]; then
    echo "==> ship failed before publish; resetting master to $OLD_MASTER" >&2
    git switch master >/dev/null 2>&1 || true
    git reset --hard "$OLD_MASTER" >/dev/null 2>&1 || true
    git switch "$BRANCH" >/dev/null 2>&1 || true
  fi
  if [ "$BAKI_WAS_RUNNING" = 1 ] && ! pgrep -x Baki >/dev/null 2>&1; then
    nohup "${HOME}/.local/opt/baki/bin/Baki" >/tmp/baki-desktop-launch.log 2>&1 &
  fi
}
trap cleanup EXIT

echo "==> stopping desktop Baki to clear memory for the gate and R8"
if pgrep -x Baki >/dev/null 2>&1; then
  BAKI_WAS_RUNNING=1
  pkill -x Baki 2>/dev/null || true
  sleep 1
fi

echo "==> full release gate"
if ! ./scripts/test-safe.sh :composeApp:desktopTest --offline --no-build-cache --rerun-tasks >/tmp/baki-ship-tests.log 2>&1; then
  tail -30 /tmp/baki-ship-tests.log >&2
  exit 1
fi
TESTS="$(python3 - <<'PY'
import glob,re
n=0
for p in glob.glob('composeApp/build/test-results/desktopTest/TEST-*.xml'):
    s=open(p,errors='ignore').read()
    m=re.search(r'tests="(\d+)"',s)
    if m: n += int(m.group(1))
print(n)
PY
)"
SERVER_TESTS=0
if [ -f server/server.test.mjs ] && [ -d server/node_modules ]; then
  echo "==> server tests"
  if ! node --test server/server.test.mjs >/tmp/baki-ship-server-tests.log 2>&1; then
    tail -30 /tmp/baki-ship-server-tests.log >&2
    exit 1
  fi
  SERVER_TESTS="$(grep -E '^ℹ tests' /tmp/baki-ship-server-tests.log | awk '{print $3}' | tail -1)"
  TESTS=$((TESTS + SERVER_TESTS))
fi

echo "==> merging $BRANCH into master"
git switch master >/dev/null
git merge --ff-only "$BRANCH" >/tmp/baki-ship-merge.log
MERGED=1

echo "==> bumping $PREV_VERSION -> $NEW_VERSION (code $NEW_CODE)"
python3 - "$NEW_VERSION" "$NEW_CODE" <<'PY'
import pathlib,re,sys
v,code=sys.argv[1],sys.argv[2]
p=pathlib.Path('gradle.properties'); s=p.read_text()
s=re.sub(r'baki\.version=.*','baki.version='+v,s)
s=re.sub(r'baki\.versionCode=.*','baki.versionCode='+code,s)
p.write_text(s)
p=pathlib.Path('composeApp/src/commonMain/kotlin/app/baki/Version.kt'); s=p.read_text()
s=re.sub(r'const val APP_VERSION = ".*"','const val APP_VERSION = "'+v+'"',s)
p.write_text(s)
PY

echo "==> R8 build, sign and publish"
if ! ./scripts/release-and-publish.sh >/tmp/baki-ship-release.log 2>&1; then
  tail -30 /tmp/baki-ship-release.log >&2
  exit 1
fi
APK="dist/baki-compose-$NEW_VERSION.apk"
if [ ! -f "$APK" ]; then echo "Release APK missing: $APK" >&2; exit 1; fi
PUBLISHED=1
SHA="$(sha256sum "$APK" | awk '{print $1}')"
BYTES="$(stat -c '%s' "$APK")"

PHONE_STATUS="Mobile install pending — no ADB devices enumerated"
mapfile -t DEVICES < <("$ADB" devices 2>/dev/null | awk 'NR>1 && $2=="device"{print $1}')
if [ "${#DEVICES[@]}" -gt 0 ]; then
  installed=()
  failed=()
  for serial in "${DEVICES[@]}"; do
    device="$("$ADB" -s "$serial" shell getprop ro.product.device 2>/dev/null | tr -d '\r' || true)"
    case "$device" in
      Asteroids) model="Nothing Phone 3a" ;;
      akita) model="Pixel 8a" ;;
      *) model="$("$ADB" -s "$serial" shell getprop ro.product.model 2>/dev/null | tr -d '\r' || echo "$serial")" ;;
    esac
    if "$ADB" -s "$serial" install -r "$APK" >/tmp/baki-ship-install-$serial.log 2>&1; then
      installed+=("$model")
    else
      failed+=("$model")
    fi
  done
  PHONE_STATUS="$NEW_VERSION R8 installed on $(IFS=,; echo "${installed[*]:-none}")"
  if [ "${#failed[@]}" -gt 0 ]; then
    PHONE_STATUS="$PHONE_STATUS; failed: $(IFS=,; echo "${failed[*]}")"
  fi
fi

echo "==> installing desktop"
DESKTOP_STATUS="$NEW_VERSION installed"
if ! ./scripts/install-desktop.sh >/tmp/baki-ship-desktop.log 2>&1; then
  DESKTOP_STATUS="$NEW_VERSION desktop install failed"
fi

echo "==> updating release canon"
python3 scripts/update-release-docs.py \
  --version "$NEW_VERSION" --code "$NEW_CODE" --apk "$APK" --bytes "$BYTES" --sha "$SHA" \
  --tests "$TESTS" --phone "$PHONE_STATUS" --desktop "$DESKTOP_STATUS" \
  --branch "$BRANCH" --commits "$COMMITS_FILE" --date "$(date +%Y-%m-%d)"

git add STATUS.md AGENTS.md HANDOFF.md DESIGN_LAW.md gradle.properties composeApp/src/commonMain/kotlin/app/baki/Version.kt
git commit -q -m "Release $NEW_VERSION $BRANCH"

echo "==> pushing master and handoff"
git push origin master >/tmp/baki-ship-push.log 2>&1
git switch handoff/0.94-seal >/dev/null
git merge --ff-only master >/dev/null
git push origin handoff/0.94-seal >>/tmp/baki-ship-push.log 2>&1
git switch master >/dev/null

echo ""
echo "==> SHIPPED Baki $NEW_VERSION (code $NEW_CODE)"
echo "    branch:  $BRANCH"
echo "    tests:   $TESTS"
echo "    APK:     $APK ($BYTES bytes)"
echo "    SHA-256: $SHA"
echo "    phones:  $PHONE_STATUS"
echo "    desktop: $DESKTOP_STATUS"
echo "    site:    http://$(hostname -I 2>/dev/null | awk '{print $1}'):8787/dl"
