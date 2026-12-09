# Baki — cold handoff

Baki is a personal delivery ledger built with Kotlin Multiplatform and Compose for
Android and desktop. Current release: **0.127.2 / code 336**.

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

- Tests: **279 green**
- APK: `dist/baki-compose-0.127.2.apk`, published to `/dl`
- Desktop: **0.127.2 installed**
- Phone: **0.127.2 installed on Nothing**; Pixel remains on **0.126.1** test build
- No known release-blocking issue

## First task

**No release is pending. `master` and `handoff/0.94-seal` are aligned at the 0.127.2
release. Next is envelope/reserve research and migration design; do not remove the
JSON engine or existing envelope balances.**
