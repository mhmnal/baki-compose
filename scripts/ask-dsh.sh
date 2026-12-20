#!/usr/bin/env bash
# Locked one-way Neon -> DeepSeek Harness (dsh) bridge.
# Uses a dedicated automation session stored privately outside git (~/.config/baki/dsh-bridge).
# Never targets the user's live interactive dsh web thread.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CONFIG_DIR="${XDG_CONFIG_HOME:-$HOME/.config}/baki"
CONFIG_FILE="${BAKI_DSH_CONFIG:-$CONFIG_DIR/dsh-bridge}"
LOCK_FILE="${BAKI_AGENT_LOCK:-/tmp/baki-agent.lock}"

usage() {
  cat <<'EOF' >&2
usage:
  scripts/ask-dsh.sh --init [--force]
  scripts/ask-dsh.sh [--fresh] [--mode read-only|workspace-write|release] [--raw-json] [--add-dir PATH]... [--authorize-release] "<prompt>"

Flags:
  --fresh         Start a fresh dedicated bridge session instead of resuming ~/.config/baki/dsh-bridge
                  (avoids write-handle lock if dsh web has previously opened the bridge session).

Modes:
  read-only       (default) Read-only sandbox, no writes. Audits, verification, dry-runs.
  workspace-write Workspace writes inside baki-compose. Data repairs, tests.
  release         Full access for explicit user-authorized ship/release (requires --authorize-release
                  and a clean feature branch).
EOF
  exit 2
}

find_dsh() {
  if [ -n "${DSH_BIN:-}" ] && [ -x "$DSH_BIN" ]; then
    echo "$DSH_BIN"
    return 0
  fi
  if command -v dsh >/dev/null 2>&1; then
    command -v dsh
    return 0
  fi
  local candidate
  candidate="$(ls -1t "$HOME"/.npm/_npx/*/node_modules/.bin/dsh 2>/dev/null | head -n 1 || true)"
  if [ -n "$candidate" ] && [ -x "$candidate" ]; then
    echo "$candidate"
    return 0
  fi
  echo "error: dsh binary not found. Set DSH_BIN or install @deepseek-ai/dsh." >&2
  exit 1
}

INIT=0
FORCE=0
FRESH=0
MODE="read-only"
RAW_JSON=0
AUTHORIZE_RELEASE=0
ADD_DIRS=()
PROMPT_ARGS=()

while [ $# -gt 0 ]; do
  case "$1" in
    --init) INIT=1; shift ;;
    --force) FORCE=1; shift ;;
    --fresh) FRESH=1; shift ;;
    --mode)
      [ $# -ge 2 ] || usage
      MODE="$2"; shift 2 ;;
    --raw-json) RAW_JSON=1; shift ;;
    --authorize-release) AUTHORIZE_RELEASE=1; shift ;;
    --add-dir)
      [ $# -ge 2 ] || usage
      ADD_DIRS+=("$2"); shift 2 ;;
    -h|--help) usage ;;
    --) shift; PROMPT_ARGS+=("$@"); break ;;
    -*) echo "unknown option: $1" >&2; usage ;;
    *) PROMPT_ARGS+=("$1"); shift ;;
  esac
done

case "$MODE" in
  read-only|workspace-write|release) ;;
  *) echo "invalid --mode: $MODE" >&2; usage ;;
esac

DSH="$(find_dsh)"

# Serialize all bridge invocations with a global lock so Neon and DeepSeek never overlap git/Gradle/R8.
exec 9>"$LOCK_FILE"
if ! flock -w 300 9; then
  echo "error: timed out waiting for agent lock ($LOCK_FILE)" >&2
  exit 1
fi

cd "$ROOT"

if [ "$INIT" = 1 ]; then
  if [ -f "$CONFIG_FILE" ] && [ "$FORCE" != 1 ]; then
    echo "Bridge session already configured at $CONFIG_FILE (pass --force to recreate)." >&2
    exit 0
  fi
  mkdir -p "$CONFIG_DIR"
  chmod 700 "$CONFIG_DIR"

  SEED_PROMPT="Dedicated Baki Neon <-> DeepSeek automation bridge session. Read AGENTS.md and STATUS.md when needed. Rules: one-way delegation only (answer the single request and stop; never autonomously call Gemini back), enforce the release gate strictly (refuse dirty trees, failed tests, low-memory R8, or signing failures), and only run ship when explicitly requested from a clean feature branch. Acknowledge with: BRIDGE READY and current git branch."

  TMP_OUT="$(mktemp /tmp/baki-dsh-init.XXXXXX)"
  trap 'rm -f "$TMP_OUT"' EXIT

  "$DSH" --profile headless --patch "$ROOT/scripts/dsh-headless-auth.patch.yml" --json \
    --permission-mode read-only \
    --approval-policy never \
    "$SEED_PROMPT" >"$TMP_OUT"

  SESSION_ID="$(python3 - "$TMP_OUT" <<'PY'
import json, sys, re
sid = None
with open(sys.argv[1], 'r', encoding='utf-8', errors='replace') as f:
    for line in f:
        line = line.strip()
        if not line:
            continue
        try:
            obj = json.loads(line)
        except Exception:
            m = re.search(r'session-[A-Za-z0-9_-]+', line)
            if m:
                sid = m.group(0)
            continue
        for key in ('sessionId', 'session_id', 'id'):
            val = obj.get(key)
            if isinstance(val, str) and val.startswith('session-'):
                sid = val
                break
        if not sid and isinstance(obj.get('session'), dict):
            val = obj['session'].get('id')
            if isinstance(val, str) and val.startswith('session-'):
                sid = val
        if not sid:
            m = re.search(r'session-[A-Za-z0-9_-]+', line)
            if m:
                sid = m.group(0)
        if sid:
            break
if sid:
    print(sid)
PY
)"
  if [ -z "$SESSION_ID" ]; then
    echo "error: failed to detect session id from dsh headless output." >&2
    head -n 20 "$TMP_OUT" >&2
    exit 1
  fi

  umask 077
  printf 'SESSION_ID=%s\n' "$SESSION_ID" >"$CONFIG_FILE"
  chmod 600 "$CONFIG_FILE"

  echo "Dedicated dsh bridge session initialized and saved privately to $CONFIG_FILE."
  # Print the assistant reply without echoing the session id.
  python3 - "$TMP_OUT" <<'PY'
import json, sys
last_text = None
with open(sys.argv[1], 'r', encoding='utf-8', errors='replace') as f:
    for line in f:
        try:
            obj = json.loads(line)
        except Exception:
            continue
        for k in ('text', 'message', 'content', 'result', 'output'):
            v = obj.get(k)
            if isinstance(v, str) and v.strip():
                last_text = v.strip()
if last_text:
    print(last_text)
PY
  exit 0
fi

[ ${#PROMPT_ARGS[@]} -gt 0 ] || usage

SESSION_ID=""
if [ "$FRESH" != 1 ]; then
  if [ ! -f "$CONFIG_FILE" ]; then
    echo "error: bridge not initialized. Run: scripts/ask-dsh.sh --init (or pass --fresh)" >&2
    exit 1
  fi

  # shellcheck disable=SC1090
  source "$CONFIG_FILE"
  if [ -z "${SESSION_ID:-}" ]; then
    echo "error: SESSION_ID missing in $CONFIG_FILE" >&2
    exit 1
  fi
fi

PERM_MODE="$MODE"
if [ "$MODE" = "release" ]; then
  if [ "$AUTHORIZE_RELEASE" != 1 ]; then
    echo "error: --mode release requires --authorize-release (user must explicitly authorize ship)." >&2
    exit 2
  fi
  BRANCH="$(git branch --show-current)"
  if [ -z "$BRANCH" ] || [ "$BRANCH" = "master" ] || [ "$BRANCH" = "handoff/0.94-seal" ]; then
    echo "error: release handoff must run from a feature branch (currently: ${BRANCH:-detached})." >&2
    exit 2
  fi
  if [ -n "$(git status --porcelain)" ]; then
    echo "error: working tree is dirty; commit or stash before release handoff." >&2
    exit 2
  fi
  PERM_MODE="danger-full-access"
fi

CMD=(
  "$DSH" --profile headless
  --patch "$ROOT/scripts/dsh-headless-auth.patch.yml"
)
if [ -n "$SESSION_ID" ]; then
  CMD+=(--session-id "$SESSION_ID")
fi
CMD+=(
  --permission-mode "$PERM_MODE"
  --approval-policy never
)
if [ "$RAW_JSON" = 1 ]; then
  CMD+=(--json)
fi
for d in "${ADD_DIRS[@]}"; do
  CMD+=(--add-dir "$d")
done
CMD+=("${PROMPT_ARGS[@]}")

exec "${CMD[@]}"
