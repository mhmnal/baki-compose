# Baki — cold handoff

Baki is a personal delivery ledger built with Kotlin Multiplatform and Compose for
Android and desktop. Current release: **0.99.0 / code 309**.

## Allowed commands

```bash
./scripts/test-safe.sh :composeApp:desktopTest --offline
./scripts/gradle-capped.sh :composeApp:assembleRelease -PbakiMinify=false --offline --no-daemon --max-workers=1
./scripts/release-r8-safe.sh --check
./scripts/release-r8-safe.sh
./scripts/release-and-publish.sh --install
```

**R8 must run only through `release-r8-safe.sh` or `release-and-publish.sh`; never unbounded.**
Never commit `../grab-tracker/data.json`, `backups/`, `tls/`, `ops.json`, `routes.json`,
`server.log`, `*.key`, `*.crt` or `*.srl`.

## State

- Tests: **275 green after cohesion merge**
- APK: `dist/baki-compose-0.99.0.apk`, published to `/dl`, installed on phone
- Desktop: **0.99.0 installed**
- Cohesion pass merged: Today cleanup, dev-gated Phone Preview, disclaimer trim,
  unified Vehicle plate, Compare folded into Year
- No known release-blocking issue

## First task

**Merge `handoff/0.94-seal` into `master`, then verify the branch is clean and no
unreleased source is left behind.**
