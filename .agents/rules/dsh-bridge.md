# Neon <-> DeepSeek Harness (`dsh`) Bridge

Use `./scripts/ask-dsh.sh` for one-way delegation from Neon (Antigravity/Gemini) to DeepSeek Harness (`dsh`).

## Guardrails

- **Dedicated bridge session only:** `./scripts/ask-dsh.sh` stores its private `SESSION_ID` in `~/.config/baki/dsh-bridge` (`chmod 600`, outside git). Never commit, print, or log the session ID, and never target the user's live interactive `dsh web` thread concurrently. If `dsh web` holds an active write handle on the saved bridge session after viewing it, pass `--fresh` to run in a clean new bridge session (still visible in `dsh web`).
- **One-way delegation:** Neon calls DeepSeek for a single bounded task and reads the result. DeepSeek never autonomously calls Neon back.
- **Global lock:** `scripts/ask-dsh.sh` holds `/tmp/baki-agent.lock` (`flock`) so Neon and DeepSeek never run overlapping git, Gradle, or R8 operations.
- **Scoped permissions:**
  - `--mode read-only` (default): audits, statement/data verification, `ship.sh --dry-run`.
  - `--mode workspace-write`: data repairs or workspace tests.
  - `--mode release --authorize-release`: **only** when the user explicitly authorizes shipping a clean, committed feature branch with a complete handoff block.
- **Respect the `AGENTS.md` role split:** Neon owns feature/design implementation; DeepSeek owns full test gates, version bumps, R8, signing, publishing, installs, and release docs.
