# Backlog & QA Checklist — 2026-12-23

Current shipped baseline: **0.158.0** (`2c91b89`, 387 tests green — 361 app + 26 server; Desktop `0.158.0` installed, R8 APK published on `/dl`). Branch `feat/0.159-pure-cents-cleanup-docs` queued for **0.159.0**.

## Fast dev commands

- Targeted unit test: `./scripts/fastcheck.sh app.baki.PureCentsPrecisionTest`
- Full JVM suite (capped): `./scripts/test-safe.sh :composeApp:desktopTest --offline`
- Filtered dark/light/HC preview: `./scripts/preview.sh dark,light today,summary,more,overview,audit`
- Clear corrupt Kotlin test IC cache if `source-to-classes.tab` fails: `rm -rf composeApp/build/kotlin/compileTestKotlinDesktop`
- Server unit tests (26 tests): `node --test server/server.test.mjs`
- Real-device Android instrumentation: `./scripts/android-test.sh`
- Real-device cold-start & gfxinfo benchmark: `./scripts/perf-device.sh`
- Optional side-by-side debug phone install (Neon): `./scripts/install-debug-device.sh <serial>`

## Completed in 0.149–0.158

- Unified `ReservedFund` (`auto_km`, `sinking`, `monthly_cap`) + Safe-to-Spend deduction toggle (`0.149.0`).
- Android 17 QS AOSP `BackgroundBlurDrawable` frost, Compose GPU sheet blur, Dynamic Color adaptive icon & splash (`0.150–0.153`).
- Speed & Lightness overhaul: dropped `kyant:backdrop`, `AnalyticsCache`, `RouteOverlayCache`, `RepoPreloader`, 90 ms tabs (`0.154.0`).
- Sync & Server hardening: `explicitNulls` wire contract, field-level `Settings.fieldUpdated` merge, `OperationLog` snapshot coalescing, HTTPS→HTTP downgrade guard, timestamped `TOMB_MAX`, route-bundled encrypted backups, 26 server tests, clean-install SQLite restore drill (`0.155.0`).
- Desktop companion upgrade: `Ctrl+K` command palette, global search, persisted workspace & window placement, truthful sync status, `ReservedFund` + `DriverAnalytics`/`CoPilot` overview cards, `DeskAudit` `All`/`Closed`/`Open` filter, and accessible `100%`/`115%`/`130%` text scaling (`0.156.0`).
- Architecture & Pure-Cents phase 1: exact integer-cent properties on `ShiftMetrics` & `Statement`, split `DeskScreens.kt` (→ 5 files), `SummaryScreen.kt` (→ 3 files), and `App.kt` (→ 2 files), refreshed `BUGS.md` & `ACCESSIBILITY.md` (`0.157.0`).
- Verification, Benchmarks & Polish: self-contained Android instrumented tests (`BakiSmokeTest`, `EncryptedDatabaseAndroidTest`), 3 new `PerformanceTest` scale gates, `scripts/perf-device.sh`, `ShiftDebriefSheet` / `RouteCards` `360dp` + `1.6×` overflow fixes, and dual-agent 100-point re-audit (`73.5 → 78.0 / 100`) (`0.158.0`).

## Active / Next Work

### 1. Pure-Cents Caller Migration, Dead-Code Cleanup & Doc Refresh (`0.159.0` — in progress)
- Migrate remaining aggregate/UI callers (`Totals.kt`, `ReservedFunds.kt`, `WeekClose.kt`, `StatementIncome.kt`, `DriverAnalytics.kt`, `ShiftDebriefSheet.kt`, `SummaryScreen.kt`, `DeskShiftsAndRoutesScreens.kt`) onto `ShiftMetrics.*Cents`, `Statement.*Cents`, and `Fund.*Cents`.
- Align `PureCentsPrecisionTest` with Grab's negative-deduction parser convention (`incomeCents + deductionsCents == weeklyCents`) and verify multi-caller exact-cent parity.
- Remove dead retired Week Close UI/model stubs (`SummaryScreen.kt` unused `WeekCloseCard` / `WeekPickerSheet` / `StatementCover`; `DataHealth.kt` retired `openWeek` / `weekVariances`).
- Split `MoreScreen.kt` (1,718 LOC) into `MoreScreen.kt` + `MoreMoneySection.kt` + `MoreWorkAndAppSections.kt`.
- Refresh `README.md` and `PERFORMANCE.md` with live `2026-12-23` JVM benchmark numbers.

### 2. Historical 7-Week Grab Statement Audit (`2026-W44`–`W50`)
- Compare the 7 uploaded Grab weekly statement PDFs against the live ledger (`~/.local/share/baki-server/data.json`), accounting for standalone income entries without shift records and auto-posted statement extras, and produce an actionable gap-closure checklist.

### 3. Real-Hardware Proof & Benchmarks (when Pixel 8a or Nothing Phone 3a connects via ADB)
- Install `0.159.0` signed APK via ADB, run `./scripts/android-test.sh` and `./scripts/perf-device.sh`.
- Record real cold-start ms & `dumpsys gfxinfo` frame timings in `PERFORMANCE.md`.
- Run a fresh blind dual-agent 100-point audit (Gemini + DeepSeek) targeting **85+/100**.

### 4. Deferred / Watchlist
- Retire legacy JSON runtime storage engine once real-device clean-install encrypted SQLite restore is also confirmed on hardware.
- Automate off-laptop Google Drive mirror (`BAKI_BACKUP_MIRROR_DIR` or scheduled upload).
- Split remaining large files (`Repo.kt`, `App.kt`, `server/server.mjs`) incrementally when touching those domains (note `DurabilityTest.kt` reads `Repo.kt` by filename).

## Post-`ship` Hardware Smoke Checklist

Previews prove layout and palette; verify these on real hardware after installing from `/dl`:

- [ ] **Nothing Phone (3a) (API 37) Live Shift notification:** start a shift, verify Live Update chip + `+ Fare` opens payout sheet, `Pause`/`Resume` and `+ Expense` work.
- [ ] **Android widgets (dark & light):** check `BakiLiveWidget` expanded sizing, 1-tap Start Shift / Grab Cover, and `BakiPebbleWidget` proportions.
- [ ] **Quick Settings tile (`BakiTile`):** tap while locked (prompts unlock) and unlocked.
- [ ] **GPS (`DistanceTracker`):** short drive verifies distance accumulation and HD route trace save.
- [ ] **Pixel 8a:** verify AOSP `BackgroundBlurDrawable` frost, GPU sheet blur, Dynamic Color icon/splash, and Tailscale 5G sync (`http://100.76.195.59:8787`).
- [ ] **Desktop (`0.158.0+`):** verify `Ctrl+K` palette, `DeskOverview` Reserved Funds & Driver Intelligence cards, `DeskAudit` `All`/`Closed`/`Open` filter, and `Settings → Text size` (`100%`/`115%`/`130%`).
- [ ] **Hardware perf & instrumentation:** run `./scripts/android-test.sh` and `./scripts/perf-device.sh` via USB ADB and log numbers into `PERFORMANCE.md`.
