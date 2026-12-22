# Performance audit

> **Last refreshed:** 2026-12-23 (`0.159.0` R8, code `385`).
> Both JVM algorithmic benchmarks (HP Victus 16, JDK 21) and real Android hardware benchmarks
> (**Nothing Phone (3a)** `A059`, Android 17 / API 37, signed R8 `0.159.0`) were measured live on `2026-12-23`.

## How to run

```bash
# 1. Synthetic-year JVM hot-path yardstick (2,400 entries, 520 shifts, 20-run average)
./scripts/test-safe.sh :composeApp:desktopTest --tests app.baki.Benchmark --offline --rerun-tasks

# 2. Regression scale gates (asserts strict upper bounds on 2,400 entries / 520 shifts)
./scripts/test-safe.sh :composeApp:desktopTest --tests app.baki.PerformanceTest --offline

# 3. Real Android hardware cold-start + scroll gfxinfo benchmark (requires USB/wireless ADB)
./scripts/perf-device.sh
```

## Live JVM benchmark baseline (`2026-12-23`)

Measured via `composeApp/src/desktopTest/kotlin/app/baki/Benchmark.kt` on a synthetic full year of driving
(**2,400 entries, 520 shifts**, 3 warmup runs + 20 timed runs per hot path):

| Hot path | Measured (`2026-12-23`) | Complexity / notes |
|---|---:|---|
| `all shifts metrics` (520 shifts) | **0.08 ms/run** | Pure integer-cent `shiftMetrics` pass |
| `monthCost` | **0.15 ms/run** | Single-month filter + running/upkeep sum |
| `monthTotals` | **0.28 ms/run** | Integer-cent income/expense roll-up |
| `measuredEconomy` | **0.30 ms/run** | Odometer-anchored fuel scan |
| `expensesByCategory(month)` | **0.31 ms/run** | Month category group + sort |
| `budgetUsage` | **0.38 ms/run** | Bounded 6-month carry walk |
| `fundStats(all)` | **1.00 ms/run** | Exact-cent Fuel & Wear reserve roll-up |
| `monthCostSeries(4)` | **1.03 ms/run** | 4-month trailing cost series |
| `mergeStores` (full year + `fieldUpdated`) | **1.27 ms/run** | Per-record LWW + per-field settings merge |
| `json encode` (`Store`) | **2.26 ms/run** | `kotlinx.serialization` full store encode |
| `json decode` (`Store`) | **2.45 ms/run** | `kotlinx.serialization` full store decode |
| `hourHeatmap` (520 shifts) | **2.98 ms/run** | O(n) single-pass month-hours + memoised DOW (down from 12.71 ms O(n²)) |

## Automated scale regression gates (`PerformanceTest.kt`)

Every release gate (`./scripts/test-safe.sh :composeApp:desktopTest`) enforces 7 non-regression latency floors
on 2,400 entries / 520 shifts (catching accidental O(n²) regressions or cache misses):

- 20× `monthTotals` < 200 ms
- 12-month grid (`monthTotals` × 12) < 300 ms
- 10× `latestWeekWithData` + `targetStreak` < 300 ms
- Full-store JSON decode < 500 ms
- 100× cached `AnalyticsCache.computeStats` reads < 25 ms
- 1,500-entry + 300-shift `mergeStores` with per-field `Settings.fieldUpdated` < 250 ms
- `computeDeskOverviewIntel` with unified `ReservedFund`s on 2,400 entries < 250 ms

## Architecture optimizations shipped (`0.18 → 0.158`)

1. **Zero-jank UI & rendering (`0.151–0.154`):**
   - Removed heavy third-party `kyant:backdrop` runtime blur pipeline; replaced with native Android 17 AOSP `BackgroundBlurDrawable` window frost and GPU sheet blur (zero per-frame software blur stalls).
   - Added `AnalyticsCache` (asynchronous off-main computation + structural cache keyed on store/date) so `Today`, `Summary`, and `DeskOverview` never recompute `hourHeatmap`, `DriverRhythm`, `FatigueCurve`, or `CoPilot` insights during scroll frames.
   - Added `RouteOverlayCache` so HD route polylines & bounds stay cached across recompositions.
   - Added `RepoPreloader` + fast `90 ms` tab crossfades (`BakiMotion.TabFadeMs`).
   - Scoped `repo.status` reads to header pills and keyed all `LazyColumn` items by stable record IDs.
2. **Encrypted SQLite persistence (`0.64 → 0.155`):**
   - Normalized encrypted SQLite (SQLCipher on Android, SQLite3MultipleCiphers on Desktop; schema v4) with a single persistent handle and diff-only row writes off the UI dispatcher.
   - `OperationLog` coalesces redundant `store/replace` snapshots while preserving individual entry ops, keeping outbox replay fast after long offline periods.
3. **Sync & payload efficiency (`server/server.mjs`):**
   - `ETag` + `304 Not Modified` on `GET /api/data` (0-byte body when unchanged).
   - `gzip` response compression on full pulls (~73% wire reduction).
   - Event-driven uploads (`pendingPush` bit): zero idle uploads when nothing changed.
   - GPS `live.json` writes coalesced to every **25 m or 3 s**.
4. **Release packaging (`0.158.0`):**
   - R8 + resource shrinking runs inside a memory-capped systemd cgroup (`./scripts/release-r8-safe.sh`, `MemoryMax=6G`).
   - Current signed R8 APK (`0.158.0`): **8.62 MB** (`8,624,388` bytes, includes SQLCipher native libs + PDFBox + Compose Multiplatform + variable fonts).

## Real-hardware Android benchmarks (`2026-12-23` · Nothing Phone (3a) `A059`, Android 17 / API 37)

Measured on signed R8 **`0.159.0`** (`app.baki.compose`, code `385`, live encrypted SQLCipher ledger) via
`./scripts/perf-device.sh 001511517000957 5`:

| Metric | Historical v0.18 baseline | Measured `0.159.0` R8 (`A059`, API 37) | Notes |
|---|---|---|---|
| Cold start (`TotalTime`, 5 runs) | 352–437 ms *(pre-SQLCipher JSON)* | **914 – 973 ms (median 932 ms)** | Includes native dynamic splash held until SQLCipher opens the encrypted DB & loads the live ledger |
| Interactive scroll (`815` frames, 10 rapid flings) | Not recorded in v0.18 | **9 / 815 janky frames (`1.10%`)** | **98.9% smooth frames**; zero frames > 28 ms |
| Scroll frame percentiles (`dumpsys gfxinfo`) | Not recorded in v0.18 | **p50 `11 ms` · p90 `13 ms` · p95 `14 ms` · p99 `18 ms`** | GPU histogram clustered at **7 ms** (`649/815` frames) |
| Android instrumentation lane (`./scripts/android-test.sh`) | Not run on API 37 | **6 / 6 PASS (`11.20 s`, 0 skipped)** | Compose UI nav + clean-install SQLCipher `.bak` restore + cross-platform Desktop→Android SQLCipher DB read |

### Cold-start run log (`0.159.0` R8 on `A059`)
- Run 1: `973 ms` · Run 2: `932 ms` · Run 3: `925 ms` · Run 4: `963 ms` · Run 5: `914 ms`
- Cold-start splash/first-render burst: `10` frames (`p50 14 ms`, `p90 125 ms`) during initial encrypted DB open + first Compose layout, then settles immediately (`1.10%` jank across 815 interactive scroll frames).

## Remaining optimization opportunities

1. **Fresh Baseline Profile (`baseline-prof.txt`)** — regenerate on API 37 hardware after the `0.154–0.159` UI and pure-cents refactors to trim cold-start JIT time.
2. **Incremental delta sync (`POST /api/data` `{since}`)** — full-store push is fast at ~200 KB/year (2.3 ms encode), only worth adding if history grows past multi-year / 10k+ entries.
3. **Retire legacy JSON runtime storage engine** — once real-device clean-install encrypted SQLite restore is also proven on hardware.
