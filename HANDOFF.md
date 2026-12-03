# Baki — cold handoff

Baki is a personal delivery ledger built with Kotlin Multiplatform and Compose for
Android and desktop. Current release: **0.96.0 / code 304**.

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

- Tests: **272 green**
- APK: `dist/baki-compose-0.96.0.apk`, published to `/dl`, installed on phone
- Desktop: **0.96.0 installed** at `~/.local/opt/baki`
- Known issue: **Shifts five-digit all-time hero** crowds `RM` and weakens `.52`

## First task

**Fix the Shifts five-digit all-time hero overlap, then re-run the full suite and
inspect the Shifts cover in dark and light. Do not ship a new release until that passes.**
