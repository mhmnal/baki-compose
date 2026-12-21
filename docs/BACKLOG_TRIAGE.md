# Backlog & QA Checklist — 2026-12-21

Current release baseline: **0.156.0** (`17e80a8`, 382 tests green — 356 app + 26 server; Desktop `0.156.0` installed, R8 APK published on `/dl`).

## Fast dev commands

- Targeted unit test: `./scripts/fastcheck.sh app.baki.SyncHardeningAndRestoreTest`
- Filtered dark/light/HC preview: `./scripts/preview.sh dark,light overview,audit,settings`
- Clear corrupt Kotlin test IC cache if `source-to-classes.tab` fails: `rm -rf composeApp/build/kotlin/compileTestKotlinDesktop`
- Server unit tests (26 tests): `node --test server/server.test.mjs`
- Optional side-by-side debug phone install (Neon): `./scripts/install-debug-device.sh <serial>`

## Completed in 0.149–0.156

- Unified `ReservedFund` (`auto_km`, `sinking`, `monthly_cap`) + Safe-to-Spend deduction toggle (`0.149.0`).
- Android 17 QS AOSP `BackgroundBlurDrawable` frost, Compose GPU sheet blur, Dynamic Color adaptive icon & splash (`0.150–0.153`).
- Speed & Lightness overhaul: dropped `kyant:backdrop`, `AnalyticsCache`, `RouteOverlayCache`, `RepoPreloader`, 90ms tabs (`0.154.0`).
- Sync & Server hardening: `explicitNulls` wire contract, field-level `Settings.fieldUpdated` merge, `OperationLog` snapshot coalescing, HTTPS→HTTP downgrade guard, timestamped `TOMB_MAX`, route-bundled encrypted backups, 26 server tests, clean-install SQLite restore drill (`0.155.0`).
- Desktop companion upgrade: `Ctrl+K` command palette, global search, persisted workspace & window placement, truthful sync status, `ReservedFund` + `DriverAnalytics`/`CoPilot` overview cards, `DeskAudit` `All`/`Closed`/`Open` week filter, and accessible `100%`/`115%`/`130%` text scaling (`0.156.0`).

## Active / Next Work

### 1. Wave 3 (`0.157.0`) — Architecture & Pure-Cents Cleanup (in progress)
- Split monolithic UI files (`DeskScreens.kt`, `SummaryScreen.kt`, `App.kt`, `MoreScreen.kt`) into focused single-responsibility modules.
- Add exact integer-cent accounting fields on `ShiftMetrics` and `Statement` (`PureCentsPrecisionTest`).
- Refresh `BUGS.md`, `ACCESSIBILITY.md`, and `docs/BACKLOG_TRIAGE.md`.

### 2. Wave 4 (`0.158.0`) — Verification, Perf Benchmarks & Android Polish
- Un-gate fixture-dependent Android instrumented tests (`BakiSmokeTest`, `EncryptedDatabaseAndroidTest`) so all Android tests run self-contained.
- Add real-hardware cold-start & frame-jank benchmark script (`scripts/perf-device.sh`) and tighter `PerformanceTest` assertions.
- Fix `360dp` + `1.6×` wrapping in `ShiftDebriefSheet`, `RouteMap`, and `RouteCards`.
- Run blind dual-agent 100-point re-audit vs `0.154.0` baseline (`73.5 / 100`).

### 3. Deferred / Watchlist
- Retire legacy JSON runtime storage engine once real-device clean-install encrypted restore is also confirmed on hardware.
- Automate off-laptop Google Drive mirror (`BAKI_BACKUP_MIRROR_DIR` or scheduled upload).
- Close historical 7-week Grab statement reconciliation gaps when ready.

## Post-`ship` Hardware Smoke Checklist

Previews prove layout and palette; verify these on real hardware after installing from `/dl`:

- [ ] **Nothing Phone (3a) (API 37) Live Shift notification:** start a shift, verify Live Update chip + `+ Fare` opens payout sheet, `Pause`/`Resume` and `+ Expense` work.
- [ ] **Android widgets (dark & light):** check `BakiLiveWidget` expanded sizing, 1-tap Start Shift / Grab Cover, and `BakiPebbleWidget` proportions.
- [ ] **Quick Settings tile (`BakiTile`):** tap while locked (prompts unlock) and unlocked.
- [ ] **GPS (`DistanceTracker`):** short drive verifies distance accumulation and HD route trace save.
- [ ] **Pixel 8a:** verify AOSP `BackgroundBlurDrawable` frost, GPU sheet blur, Dynamic Color icon/splash, and Tailscale 5G sync (`http://100.76.195.59:8787`).
- [ ] **Desktop (`0.156.0+`):** verify `Ctrl+K` palette, `DeskOverview` Reserved Funds & Driver Intelligence cards, `DeskAudit` `All`/`Closed`/`Open` filter, and `Settings → Text size` (`100%`/`115%`/`130%`).
