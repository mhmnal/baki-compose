# Backlog & QA Checklist — 2026-12-23

Current shipped baseline: **0.159.0** (`da07186`, 388 tests green — 362 app + 26 server; Desktop `0.159.0` + Nothing Phone (3a) `0.159.0` R8 installed, APK published on `/dl`). Branch `feat/0.159-hardware-proof-benchmarks` verified **6/6** Android instrumentation tests & real hardware perf benchmarks on Nothing Phone (3a) (`A059`, API 37).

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

### 1. Real-Hardware Proof & Benchmarks (completed on Nothing Phone 3a — ready for patch/minor ship)
- Fixed `MainActivity.onCreate` intent reset stripping `CATEGORY_LAUNCHER`/`component` (broke AndroidX `ActivityScenario`), fixed `scripts/android-test.sh` `.verify.debug` package ID, fixed `scripts/perf-device.sh` `app.baki.MainActivity` + wake + 10-fling scroll `gfxinfo`, and updated `BakiSmokeTest` top-bar `"Settings"` matcher.
- Ran full Android instrumentation suite on Nothing Phone (3a) (`A059`, API 37): **6 / 6 PASS** (`11.20 s`, 0 skipped) including live Compose tab navigation & clean-install Android SQLCipher backup-restore drill.
- Measured real `0.159.0` R8 performance on `A059`: **932 ms median cold start** (`914–973 ms`), **1.10% scroll jank** (`9/815` frames; `p50 11 ms`, `p90 13 ms`, `p95 14 ms`, `p99 18 ms`); recorded in `PERFORMANCE.md`.

### 2. Historical 7-Week Grab Statement Audit (`2026-W44`–`W50` — audit complete)
- Forensic audit complete: re-importing 5 pre-`0.146` PDFs (`W45`, `W46`, `W48`, `W49`, `W50`) recovers RM 248.01 of missing auto-posted extras; recategorizing 2 standalone `otherin` jobs in W50 (`12-09`, `12-10`) + cleaning W49's manual gap entry & W48's baked-in shift tips closes almost every gap. Ready to apply whenever the user confirms.

### 3. Next Engineering Opportunities
- **Trim Android cold-start time (`932 ms → <550 ms`)**: regenerate `baseline-prof.txt` on API 37 hardware and profile SQLCipher open + initial Compose layout on startup.
- **Pixel 8a visual & Dynamic Color hardware smoke** (when Pixel 8a is connected): verify AOSP `BackgroundBlurDrawable` frost, GPU sheet blur, Dynamic Color adaptive icon/splash, and Tailscale 5G sync.
- **Retire legacy JSON runtime storage engine** (now that clean-install Android SQLCipher restore is proven on real hardware — confirm on one final production-size restore drill before removing JSON engine).
- **Automate off-laptop Google Drive mirror** (`BAKI_BACKUP_MIRROR_DIR` or scheduled upload).
- **Split remaining large files** (`Repo.kt`, `App.kt`, `server/server.mjs`) incrementally when touching those domains (note `DurabilityTest.kt` reads `Repo.kt` by filename).

## Post-`ship` Hardware Smoke Checklist

Previews prove layout and palette; verify these on real hardware after installing from `/dl`:

- [ ] **Nothing Phone (3a) (API 37) Live Shift notification:** start a shift, verify Live Update chip + `+ Fare` opens payout sheet, `Pause`/`Resume` and `+ Expense` work.
- [ ] **Android widgets (dark & light):** check `BakiLiveWidget` expanded sizing, 1-tap Start Shift / Grab Cover, and `BakiPebbleWidget` proportions.
- [ ] **Quick Settings tile (`BakiTile`):** tap while locked (prompts unlock) and unlocked.
- [ ] **GPS (`DistanceTracker`):** short drive verifies distance accumulation and HD route trace save.
- [ ] **Pixel 8a:** verify AOSP `BackgroundBlurDrawable` frost, GPU sheet blur, Dynamic Color icon/splash, and Tailscale 5G sync (`http://100.76.195.59:8787`).
- [ ] **Desktop (`0.158.0+`):** verify `Ctrl+K` palette, `DeskOverview` Reserved Funds & Driver Intelligence cards, `DeskAudit` `All`/`Closed`/`Open` filter, and `Settings → Text size` (`100%`/`115%`/`130%`).
- [x] **Hardware perf & instrumentation (`Nothing Phone 3a`, API 37):** `6/6` Android tests passed (`11.20 s`), `0.159.0` R8 measured at `932 ms` median cold start and `1.10%` scroll jank (`p95 14 ms`, `p99 18 ms`) in `PERFORMANCE.md`.
