#!/usr/bin/env bash
# Read-only check before answering anything about the live ledger.
set -euo pipefail
cd "$(dirname "$0")/.."

echo "== git =="
git status --short
echo
echo "== server data file =="
DATA_PATH="${BAKI_DATA_DIR:-$HOME/.local/share/baki-server}/data.json"
if [ ! -f "$DATA_PATH" ] && [ -f ../grab-tracker/data.json ]; then
  DATA_PATH="../grab-tracker/data.json"
fi
stat -c '%y  %s bytes  %n' "$DATA_PATH" 2>/dev/null || echo "data.json not found"
echo
echo "== live API =="
AUTH_ARGS=()
if [ -f "$HOME/.config/baki-sync.env" ]; then
  TOKEN_VAL="$(grep -E '^BAKI_TOKEN=' "$HOME/.config/baki-sync.env" | head -n1 | cut -d= -f2- | tr -d '"'\''\r')"
  if [ -n "$TOKEN_VAL" ]; then
    AUTH_ARGS=(-H "X-Baki-Token: $TOKEN_VAL")
  fi
fi
if curl -fsS --max-time 3 "${AUTH_ARGS[@]}" http://127.0.0.1:8787/api/data -o /tmp/baki-preflight.json; then
  python3 - <<'PY'
import json
raw=json.load(open('/tmp/baki-preflight.json'))
d=raw.get('data') or {}
ss=sorted(d.get('shifts',[]), key=lambda s:(s.get('date',''),s.get('start','')))
print('version:', raw.get('version'))
print('shifts:', len(ss), ' entries:', len(d.get('entries',[])))
for s in ss[-3:]:
    print('latest:', s.get('date'), s.get('start'), 'fee', s.get('grabFee'), 'id', s.get('id'))
fees=[e for e in d.get('entries',[]) if e.get('date')==(ss[-1].get('date') if ss else '') and e.get('cat')=='grabfee']
print('latest-date grabfee rows:', [(e.get('id'), e.get('amount'), e.get('note')) for e in fees])
PY
else
  echo "server unavailable — do not answer from cached data"
  exit 1
fi
