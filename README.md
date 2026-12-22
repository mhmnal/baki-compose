# Baki

A shift logbook and financial cockpit for e-hailing drivers in Malaysia: what a shift actually pays after fuel, wear, fixed overhead, and daily Grab insurance — plus unified reserved funds, recurring bills, driver analytics, and weekly Grab statement reconciliation.

Two surfaces, one encrypted ledger:

| | Phone (Android) | Desktop (Linux JVM) |
|---|---|---|
| Role | capture and decide in the moment | review, compare, audit, export, print |
| Design | Material 3 Expressive · Braun Chalk & Carbon + Pixel Dynamic Color & Android 17 Wallpaper Atmosphere | Read-only companion with command palette (`Ctrl+K`), global search, and `100%`/`115%`/`130%` text scaling |
| Writes | yes (authoritative writer) | no — read-only by design |

See [STATUS.md](STATUS.md) for the exact shipped release version, `versionCode`, test counts, and pending installs. The phone carries the working ledger; the desktop reads the same store through the LAN/Tailscale sync server.

## What it does

**Shift economics & live driving**
- live shift with foreground GPS distance, pause/break, live payouts, Android 17 `Notification.ProgressStyle` promoted ongoing chip, and rolling 24h Grab cover countdown
- 1-tap `BakiLiveWidget` (start shift / log Grab cover directly from home screen) and compact `BakiPebbleWidget`
- exact integer-cent shift accounting (`ShiftMetrics.netCents`) after fuel, wear, cover, unreimbursed tolls, and monthly fixed overhead apportionment
- post-shift debrief receipt (`ShiftDebriefSheet`) with true net, RM/hr vs target floor, RM/km, moving vs waiting road-time breakdown, and next-shift cues
- odometer-based measured fuel economy (`km/L`), odometer-anchored vehicle wear, and Car Vault maintenance/renewal trackers (Oil, CVT, Tyres, Road Tax, EVP, Puspakom)
- Grab insurance (`grabfee`) is shift-generated only: one charge per rolling 24h wall-clock cover window (`shiftEndMs()`), excluded from Quick Add and `Repo.addEntry`

**Money, bills & unified reserved funds**
- entries in and out, categories, search, day/month totals, Safe-to-Spend hero, and optional daily food guardrail
- unified **Reserved Funds** (`auto_km` Fuel & Wear reserves, persistent `sinking` funds, and `monthly_cap` category caps) with opt-in Safe-to-Spend reserve deduction
- recurring bills tracked by **period** (`YYYY-MM` / `YYYY`): settle ahead, link an existing expense, unlink without touching the ledger, optional leftovers goals, and dated one-off commitments
- Cash Truth breakdown: recorded net vs operating net vs actual cash received/spent vs unpaid payouts

**Driver intelligence & weekly Grab statements**
- Driver Rhythm (90-day weekday + time-of-day true net RM/hr), Fatigue Curve, Cover Cliff renewal advice, Bills Milestone (`~N shifts left`), and Co-Pilot cover/statement trend insights
- import weekly Grab statement PDFs (Bahasa Malaysia or English, sorted or split-column PDFBox layouts): income, deductions, weekly payout, fare breakdown, incentives, tips, other payments, and daily insurance count
- auto-posting of statement incentives, tips, delivery incentives, and other payments via `postStatementIncome` (subtracting explicit `Shift.incentive` to prevent double counting; Net GSF stays informational only)
- Data Health review card & sheet covering payout gaps, missing due days, overdue commitments, odometer coverage, backup health, and Grab cover mismatches

**Desktop companion (read-only)**
- `Ctrl+K` command palette, instant global search across entries/shifts/bills/statements, persisted workspace tab & window bounds
- Overview with Reserved Funds & Driver Intelligence cards, Ledger, Shifts + sealed E2E Route Maps, Month Compare, Year at a Glance, Weekly Audit (`All` / `Closed` / `Open` filter + PDF breakdown), and accessible `100%` / `115%` / `130%` text scaling

**Storage, sync & disaster recovery**
- normalized, encrypted SQLite is authoritative on Android (SQLCipher) and Desktop (SQLite3MultipleCiphers); schema version 4, single persistent handle, diff-only row writes
- `BakiSyncJson` (`explicitNulls = true`) sync wire contract with per-field `Settings.fieldUpdated` merge, durable `OperationLog` outbox with snapshot coalescing, and HTTPS→HTTP LAN auto-heal downgrade guard
- Node sync server (`server/server.mjs`) running under `baki-sync.service` (LAN + Tailscale) with ETag/304, gzip, timestamped tombstone retention, 30 rotating backups, and route-bundled encrypted backups
- portable JSON / passphrase-encrypted `.bak` backup & merge-only restore, plus local encrypted recovery snapshots and storage recovery banner if SQLite ever fails to load

## Stack

- Kotlin 2.4.21, Compose Multiplatform 1.12.2, Material 3 Expressive (`1.12.0-alpha03`), AGP 9.3.1, Gradle 9.6, `compileSdk 37` / `minSdk 24`
- Desktop runs on JDK 21 (`../.tools/jdk21`)
- SQLDelight 2.4.1; SQLCipher on Android, SQLite3MultipleCiphers on Desktop
- Sync server: Node (`server/server.mjs`) with 26 unit tests (`node --test server/server.test.mjs`)
- PDF extraction: `pdfbox-android` on Android, `pdfbox` on Desktop
- Typography: bundled variable display & tabular monospace typefaces (`Braun Chalk & Carbon` neutral palette + Android 17 Material You Dynamic Color & Wallpaper Atmosphere)

## Layout

```text
composeApp/src/commonMain/   model, exact-cent money maths, cover rule, merge, sync, statements, vehicle wear, shared UI
composeApp/src/androidMain/  activity, live shift service, GPS, Android 17 Live Updates, Glance widgets, Wallpaper blur, PDF picker
composeApp/src/desktopMain/  read-only desktop shell, command palette, PDF, printing, local SQLite
server/                      Node sync server (server.mjs), unit tests (server.test.mjs), systemd service helpers
scripts/                     test-safe.sh, gradle-capped.sh, release-r8-safe.sh, fastcheck.sh, preview.sh,
                             android-test.sh, perf-device.sh, ship.sh, ask-dsh.sh
```

## Running & verification

Always use the memory-capped scripts — **never** run unbounded `./gradlew assembleRelease` or desktop tests directly (R8 can exceed 8 GB RSS without the systemd cgroup cage):

```bash
# Fast targeted JVM test (safe systemd cgroup wrapper)
./scripts/fastcheck.sh app.baki.PureCentsPrecisionTest

# Full JVM suite + Node server tests (safe wrapper)
./scripts/test-safe.sh :composeApp:desktopTest --offline
node --test server/server.test.mjs

# Render dark & light previews for Phone + Desktop (inspect frames in composeApp/build/preview/)
./scripts/preview.sh dark,light today,summary,more,overview,audit

# Capped Android compile check (no R8)
./scripts/gradle-capped.sh :composeApp:compileDebugKotlinAndroid --offline

# Self-contained Android instrumentation tests (requires connected ADB device or AVD)
./scripts/android-test.sh

# Real-hardware cold-start & gfxinfo frame-jank benchmark (requires ADB device)
./scripts/perf-device.sh

# Capped R8 release build (release-owner / DeepSeek gate only)
./scripts/release-r8-safe.sh --check
./scripts/release-r8-safe.sh

# Desktop companion app
./scripts/gradle-capped.sh :composeApp:run

# Sync server (managed via systemd user unit)
systemctl --user status baki-sync
```

After Gradle work, always stop Gradle daemons:

```bash
JAVA_HOME="$PWD/../.tools/jdk21" GRADLE_USER_HOME="$PWD/../.tools/gradle" ./gradlew --stop
```

## Docs

- [STATUS.md](STATUS.md) — current shipped version, data state, test totals, and install status
- [DESIGN_LAW.md](DESIGN_LAW.md) — current visual & Material 3 Expressive canon
- [docs/DESIGN_DOCS.md](docs/DESIGN_DOCS.md) — canon vs historical design notes index
- [docs/BACKLOG_TRIAGE.md](docs/BACKLOG_TRIAGE.md) — active backlog, dev commands, and hardware smoke checklist
- [PERFORMANCE.md](PERFORMANCE.md) — current JVM benchmark baseline, performance architecture, and device benchmark commands
- [ACCESSIBILITY.md](ACCESSIBILITY.md) — enforced contrast/scaling behaviour and known gaps
- [BUGS.md](BUGS.md) — known issues and parked work
- [ANDROID_TESTING.md](ANDROID_TESTING.md) — Android instrumentation lane guide
- [WORKFLOW.md](WORKFLOW.md) — fast loop vs release gate

## Known constraints

- The sync API is open on the LAN unless `BAKI_TOKEN` is set; configure a token via **More → App → API token** whenever exposing beyond trusted home Wi-Fi or Tailscale.
- The desktop companion is read-only by design.
- Dynamic (wallpaper) color follows Android 17 Material You; Atmosphere degrades cleanly to a color wash on devices where wallpaper drawable access is restricted.
- Cover renewal uses the saved wall-clock end (`start + hours + breakMinutes`, via `shiftEndMs()`). Older shifts without `breakMinutes` fall back to worked hours.
- Preview renders verify static layout and palette only; interaction, motion, GPS, widgets, and frame pacing require real Android hardware.
