# Backlog triage — 2026-12-05

Status after the 0.100.0 release.

## Shipped in 0.99.0–0.100.0

- Today target moved into Shift pay; duplicate Operating caption removed
- Phone Preview gated behind `BAKI_DEV=1` / `-Dbaki.dev=true`
- repeated disclaimer/read-only subtitles trimmed
- Vehicle blocks unified; duplicate desktop wear removed
- desktop Compare folded into Year with seven rail tabs
- Botanical Prism extended to desktop Overview and Year; hover tilt added
- Today pay uses `RollingMoneyText`; five-digit Shifts hero remains legible

## Still deferred

### Envelope + Reserve consolidation

Do not delete envelopes. They cover sinking funds such as tyres, registration
and road tax, which auto reserves do not replace. The next step is product/UX
research and a migration design, not a code deletion:

1. inventory existing envelope balances and movements
2. define one `Reserved` model covering manual envelopes and automatic reserves
3. write migration tests before touching storage
4. keep all existing balances after migration

### JSON runtime-engine removal

The JSON engine is still used by tests, fixtures and rollback paths. Removing it
is a reliability project, not a cohesion win. Exit criteria:

- encrypted clean-install restore proven
- JSON → SQLite migration tested from a real snapshot
- rollback documented and dated

### Desktop live interaction coverage

0.100.0 previews and the installed desktop binary are present, but Year/Compare,
Settings and hover tilt have not all been exercised interactively. This is a QA
task for the next desktop session, not a release blocker from the current evidence.

## Release engineering

Preflight was manually rechecked and passed. `release-and-publish.sh` uses
`set -euo pipefail` and calls its own preflight before R8; the earlier 5.5 GB
warning came from a manual check in a non-`set -e` shell, not from the release
script. No script change is needed.

## Next sequence

1. Keep `master` and `handoff/0.94-seal` aligned; no unreleased source left.
2. Ask Gemini for envelope/reserve research and migration shape.
3. Ask DeepSeek to review the migration/test plan before implementation.
4. Leave JSON removal deferred until restore proof exists.
