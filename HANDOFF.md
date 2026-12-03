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

- Source: **0.94.0 / code 301**, committed on `handoff/0.94-seal`
- Full JVM suite: **261 tests, 0 failures**
- Signed R8 APK: `dist/baki-compose-0.94.0.apk` (16.92 MB), built via `./scripts/release-r8-safe.sh` and published to `/dl` & `/apk`
- `BakiSeal` animation restored in `CoverBoard.kt` via `drawWithCache` (no `graphicsLayer`)
- Real AGSL verified on-device (`app.baki.compose.verify`) across Today, Spend, Shifts, entrance, and multi-frame motion with no rectangular artifact
- Desktop remains on 0.93.0; 0.94 Canvas fallback verified in dark/light `PhoneShot` previews

Read `STATUS.md` → `DESIGN_LAW.md` before touching visuals. Read `AGENTS.md` for
build safety and the ban on committing ledger data.

## Next work

- Install signed `baki-compose-0.94.0.apk` onto `app.baki.compose` (from `/dl` or via ADB once reconnected) and verify live-shift seal breathing/stamp on R8.
- Keep R8 and packaging inside the capped services.
