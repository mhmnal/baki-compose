# Baki — cold handoff

Baki is a personal delivery ledger built with Kotlin Multiplatform and Compose for
Android and desktop. Current release: **0.101.0 / code 312**.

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

- Tests: **274 green**
- APK: `dist/baki-compose-0.101.0.apk`, published to `/dl`, installed on phone
- Desktop: **0.101.0 installed**
- Phone: **0.100.1 installed**; 0.101.0 install pending
- Separate unmerged branches: A4 icon and 0.101 craft polish
- No known release-blocking issue

## First task

**No release is pending. `master` and `handoff/0.94-seal` are aligned at the 0.101.0
release. Next is envelope/reserve research and migration design; do not remove the
JSON engine or existing envelope balances.**
