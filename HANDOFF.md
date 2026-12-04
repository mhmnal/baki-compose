# Baki — cold handoff

Baki is a personal delivery ledger built with Kotlin Multiplatform and Compose for
Android and desktop. Current release: **0.98.0 / code 306**.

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

- Tests: **275 recorded green**
- APK: `dist/baki-compose-0.98.0.apk`, published to `/dl`, installed on phone
- Desktop: **0.98.0 installed**
- No known release-blocking issue

## First task

**Merge `handoff/0.94-seal` into `master`, then verify the branch is clean and no
unreleased source is left behind.**
