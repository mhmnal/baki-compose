#!/usr/bin/env bash
# Real-device cold-start and gfxinfo frame-jank benchmark harness for Baki.
# Usage: ./scripts/perf-device.sh [adb-serial] [iterations]
set -euo pipefail

SERIAL="${1:-}"
RUNS="${2:-5}"
PKG="${BAKI_PKG:-app.baki.compose}"
ACTIVITY="${PKG}/app.baki.MainActivity"

ADB=(adb)
if [ -n "$SERIAL" ]; then
  ADB=(adb -s "$SERIAL")
fi

if ! "${ADB[@]}" get-state >/dev/null 2>&1; then
  echo "No ADB device connected${SERIAL:+ (serial $SERIAL)}. Connect Pixel 8a or Nothing 3a via USB debugging and re-run." >&2
  exit 1
fi

MODEL="$("${ADB[@]}" shell getprop ro.product.model | tr -d '\r')"
SDK="$("${ADB[@]}" shell getprop ro.build.version.sdk | tr -d '\r')"
echo "# Baki Hardware Perf Report"
echo "- Device: ${MODEL} (API ${SDK})"
echo "- Package: ${PKG}"
echo "- Cold-start runs: ${RUNS}"
echo ""

"${ADB[@]}" shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
"${ADB[@]}" shell wm dismiss-keyguard >/dev/null 2>&1 || true
"${ADB[@]}" shell dumpsys gfxinfo "$PKG" reset >/dev/null 2>&1 || true

TIMES=()
for i in $(seq 1 "$RUNS"); do
  "${ADB[@]}" shell am force-stop "$PKG"
  sleep 1
  OUT="$("${ADB[@]}" shell am start -W -n "$ACTIVITY" 2>&1 | tr -d '\r')"
  TOTAL="$(printf '%s\n' "$OUT" | awk '/TotalTime:/ {print $2; exit}')"
  if [ -z "$TOTAL" ]; then
    echo "Run $i: failed to parse TotalTime ($OUT)" >&2
    exit 1
  fi
  TIMES+=("$TOTAL")
  echo "- Run $i cold start: ${TOTAL} ms"
  sleep 2
done

MEDIAN="$(printf '%s\n' "${TIMES[@]}" | sort -n | awk '{a[NR]=$1} END {if (NR%2==1) print a[(NR+1)/2]; else printf "%.0f", (a[NR/2]+a[NR/2+1])/2}')"
MIN="$(printf '%s\n' "${TIMES[@]}" | sort -n | head -n 1)"
MAX="$(printf '%s\n' "${TIMES[@]}" | sort -n | tail -n 1)"

echo ""
echo "## Cold-Start Summary"
echo "- Min: **${MIN} ms** · Median: **${MEDIAN} ms** · Max: **${MAX} ms**"
echo ""
echo "## Cold-Start Frame Timing (dumpsys gfxinfo)"
"${ADB[@]}" shell dumpsys gfxinfo "$PKG" | tr -d '\r' | grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile" || true
echo ""
echo "## Interactive Scroll Frame Timing (10 flings)"
"${ADB[@]}" shell dumpsys gfxinfo "$PKG" reset >/dev/null 2>&1 || true
sleep 1
for _ in 1 2 3 4 5; do
  "${ADB[@]}" shell input swipe 540 1600 540 500 220
  sleep 0.6
  "${ADB[@]}" shell input swipe 540 600 540 1600 220
  sleep 0.6
done
"${ADB[@]}" shell dumpsys gfxinfo "$PKG" | tr -d '\r' | grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile" || true
