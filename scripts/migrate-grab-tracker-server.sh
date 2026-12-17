#!/usr/bin/env bash
# Non-destructive cutover from legacy ../grab-tracker/server.mjs to baki-compose/server/server.mjs.
# Copies live runtime data into ~/.local/share/baki-server/ (out of git), updates baki-sync.service,
# restarts it, and verifies /api/ping, /api/latest, and /dl. Never deletes ../grab-tracker/.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
LEGACY="${1:-$ROOT/../grab-tracker}"
DATA_DIR="${BAKI_DATA_DIR:-$HOME/.local/share/baki-server}"
APK_DIR="${BAKI_APK_DIR:-$ROOT/dist}"
UNIT="$HOME/.config/systemd/user/baki-sync.service"

echo "==> Baki server cutover"
echo "    Source (legacy) : $LEGACY"
echo "    New server code : $ROOT/server/server.mjs"
echo "    Runtime data    : $DATA_DIR"
echo "    APK directory   : $APK_DIR"

if [ ! -f "$ROOT/server/server.mjs" ]; then
  echo "ERROR: $ROOT/server/server.mjs missing" >&2
  exit 1
fi

mkdir -p "$DATA_DIR" "$DATA_DIR/backups" "$DATA_DIR/encrypted-backups"

# Stop old service cleanly before copying so data.json / routes.json are quiescent
if systemctl --user is-active --quiet baki-sync.service 2>/dev/null; then
  echo "==> Stopping baki-sync.service for clean snapshot copy..."
  systemctl --user stop baki-sync.service
fi

copy_if_missing_or_newer() {
  local src="$1" dst="$2"
  if [ -e "$src" ]; then
    if [ ! -e "$dst" ] || [ "$src" -nt "$dst" ]; then
      cp -a "$src" "$dst"
      echo "    copied $(basename "$src")"
    else
      echo "    kept newer $(basename "$dst") in $DATA_DIR"
    fi
  fi
}

if [ -d "$LEGACY" ]; then
  copy_if_missing_or_newer "$LEGACY/data.json" "$DATA_DIR/data.json"
  # Only copy legacy routes.json if chunk store has not already migrated
  if [ ! -f "$DATA_DIR/routes/index.json" ]; then
    copy_if_missing_or_newer "$LEGACY/routes.json" "$DATA_DIR/routes.json"
  fi
  copy_if_missing_or_newer "$LEGACY/ops.json" "$DATA_DIR/ops.json"
  if [ -d "$LEGACY/backups" ]; then
    cp -an "$LEGACY/backups/." "$DATA_DIR/backups/" 2>/dev/null || true
    echo "    synced backups/"
  fi
  if [ -d "$LEGACY/tls" ]; then
    mkdir -p "$DATA_DIR/tls"
    cp -an "$LEGACY/tls/." "$DATA_DIR/tls/" 2>/dev/null || true
    echo "    synced tls/"
  fi
fi

# Install minimal runtime dependency (bonjour-service) if missing
if [ ! -d "$ROOT/server/node_modules/bonjour-service" ]; then
  echo "==> Installing bonjour-service in $ROOT/server..."
  (cd "$ROOT/server" && npm install --omit=dev --no-audit --no-fund)
fi

mkdir -p "$(dirname "$UNIT")"
cat > "$UNIT" <<EOF
[Unit]
Description=Baki sync server (what your shift really pays)
After=network-online.target
Wants=network-online.target
StartLimitIntervalSec=0

[Service]
EnvironmentFile=-%h/.config/baki-sync.env
Type=simple
WorkingDirectory=$ROOT/server
Environment=PORT=8787
Environment=BAKI_DATA_DIR=$DATA_DIR
Environment=BAKI_APK_DIR=$APK_DIR
ExecStart=/usr/bin/node $ROOT/server/server.mjs
Restart=on-failure
RestartSec=3

[Install]
WantedBy=default.target
EOF

echo "==> Reloading & starting baki-sync.service..."
systemctl --user daemon-reload
systemctl --user enable baki-sync.service >/dev/null 2>&1 || true
systemctl --user restart baki-sync.service

# Wait up to 5s for server to come up
for _ in $(seq 1 20); do
  if curl -fsS --max-time 1 http://127.0.0.1:8787/api/ping >/dev/null 2>&1; then
    break
  fi
  sleep 0.25
done

echo "==> Verifying live endpoints..."
curl -fsS http://127.0.0.1:8787/api/ping; echo
curl -fsS http://127.0.0.1:8787/api/latest; echo
DL_CODE="$(curl -sS -o /dev/null -w '%{http_code}' http://127.0.0.1:8787/dl)"
echo "/dl HTTP $DL_CODE"
if [ "$DL_CODE" != "200" ]; then
  echo "ERROR: /dl returned HTTP $DL_CODE" >&2
  exit 1
fi

echo "==> Cutover verified! Legacy folder ($LEGACY) was NOT deleted; archive or remove it once satisfied."
