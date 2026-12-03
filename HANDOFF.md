# Baki — cold handoff

Baki is a personal delivery ledger: Kotlin Multiplatform + Compose for Android and
desktop. The visual system uses four materials — Cover, Paper, Instrument, Action.
The current work is a cover-only AGSL bloom experiment, **not a released design**.

## Allowed commands only

```bash
./scripts/test-safe.sh <gradle test args>
./scripts/release-r8-safe.sh --check
./scripts/gradle-capped.sh <gradle build args>
```

**Never run unbounded R8. Use `release-r8-safe.sh` only; it must stay inside its 6 GB cage.**
Never commit `../grab-tracker/data.json`, `backups/`, `tls/`, `ops.json`, `routes.json`,
`server.log`, `*.key`, `*.crt`, or `*.srl`.

## Current state

- Source: **0.94.0 / code 301**, uncommitted when this handoff was written
- Last green suite: **261 tests at 0.93**; 0.94 shader work is not tested
- No 0.94 R8 APK, no 0.94 release, no signed install
- AGSL is active on the test phone; the desktop uses the Canvas fallback
- Phone currently runs an unminified 0.94 shader test build
- Disk freed to ~13 GB available on 2026-12-03

Read `STATUS.md` → `DESIGN_LAW.md` before touching visuals. Read `AGENTS.md` for
build safety and the ban on committing ledger data.

## First task

**Restore the cover seal animation in `CoverBoard.kt` without the removed
`graphicsLayer`, then run the full test suite and inspect Today, Spend and Shifts.**
