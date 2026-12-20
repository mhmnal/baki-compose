# Envelope + Reserve Consolidation — Design & Migration Spec (Draft)

Date: 2026-12-20
Baseline: `0.144.0` (`6b41b1e`, SQLite schema v4, JSON snapshot rollback)
Status: **Design ready for review** — do not touch storage until migration tests are green.

## 1. Current State Inventory

Baki currently tracks two parallel "set-aside / budget" systems across `Model.kt`, `Totals.kt`, `NormalizedSqliteStorage.kt`, `Merge.kt`, `Repo.kt`, `SummaryScreen.kt`, and `server/server.mjs`:

| System | Storage & Sync Fields | Semantics | UI Entry Point |
|---|---|---|---|
| **Monthly Envelopes (Budgets)** | `Settings.budgets: Map<String, Double>` (RM/month per category), `Settings.envelopeCarry: Boolean`, `Store.envelopeMoves: Map<String, Map<String, Double>>` (`month -> cat -> RM delta`, persisted in `StoreAux` blob) | Soft spending caps per category with optional 6-month carry-over (`budgetUsage()` in `Totals.kt:496`) and manual month-scoped transfers (`moveEnvelope()`). Also used for manual sinking funds (tyres, registration, road tax). | `SummaryScreen.kt` / `App.kt` Budget editor |
| **Auto Vehicle Reserves** | `Settings.reserveTargets: Map<String, Double>` (`"fuel"`, `"wear"`), `Settings.reserveBaseOn: String?`, `Store.reserveTxns: List<ReserveTxn>` (cents, persisted in dedicated SQLite `reserve_txns` table + merged by `id` + `updated`) | Accrues automatically from shift km × `fuelPerKm` / `wearPerKm` since `reserveBaseOn`, minus matching expenses (`fuel` / `wear`), plus manual top-up/withdraw `ReserveTxn` rows (`fundStats()` in `Totals.kt:122`). | `PlanScreen` / `SummaryScreen.kt` Reserves & Fund management |

### Why they currently clash
1. **Split mental model:** A driver asking *"how much have I set aside for car upkeep?"* sees Fuel/Wear in Reserves (auto-accrued from km, integer cents in `ReserveTxn`) while tyres/road tax/service sinking funds live in Envelopes (floating-point RM maps in `budgets` + `envelopeMoves`, capped at 6 months of carry).
2. **Float vs. integer cents:** `budgets`, `envelopeMoves`, and `reserveTargets` still store `Double` RM instead of integer cents (violating the Reliability Contract for new money models).
3. **Opaque deletion/sync:** `envelopeMoves` is an untimestamped nested map (last-store-wins at month/key granularity), whereas `reserveTxns` has per-row `id`, `updated`, and `tomb.ids` (just hardened on `server.mjs` in `0.145`).

## 2. Target Unified Model: `ReservedFund`

**Standing invariant:** Do **not** delete envelopes or lose any existing sinking-fund balance. Unify both into one concept — **Reserved Funds** — with two funding modes:

```kotlin
@Serializable
data class ReservedFund(
    val id: String,                      // "fuel", "wear", or category/sinking id e.g. "env-tyres"
    val name: String,
    val mode: String,                    // "auto_km" | "monthly_cap" | "sinking"
    val linkedCats: List<String> = emptyList(), // expense categories that draw from this fund
    val targetCents: Long = 0L,          // target balance (sinking/auto_km) or monthly base (monthly_cap)
    val carryOver: Boolean = true,       // false for non-carrying monthly caps; always true for auto_km/sinking
    val active: Boolean = true,
    val updated: String = "",
)
```

- **Movements stay unified in `reserveTxns: List<ReserveTxn>`** (already integer cents, per-row `id`, `updated`, `date`, `note`, tombstoned on delete, already has a normalized SQLite table — **zero SQLite schema version bump required** if `reservedFunds` sits in `Settings` / `StoreAux`!).
- **`auto_km` funds (`"fuel"`, `"wear"`):** balance = `accruedFromShifts(since = reserveBaseOn) + manualTxns - linkedSpend`, identical to `fundStats()` today.
- **`monthly_cap` funds (e.g. `"food"`, `"tolls"`):** monthly allowance = `targetCents + (if (carryOver) carriedCents else 0L) + monthManualTxns - monthSpend`.
- **`sinking` funds (tyres, road tax, insurance, registration):** persistent balance = `sum(manualTxns) - sum(linkedSpend)` (never silently expires after 6 months!).

## 3. Lossless Migration Shape (Backward-Compatible, Zero Schema Bump)

### Phase 1 — Dual-read + deterministic migration (keeps legacy fields readable)
1. **Preserve legacy fields on the wire** (`budgets`, `envelopeCarry`, `envelopeMoves`, `reserveTargets`, `reserveBaseOn`) for at least 2 releases so `0.144` / desktop clients never drop data on sync.
2. **Deterministic one-time synthesis (`migrateEnvelopesToFunds(store, migrationDate)`):**
   - Seed `"fuel"` and `"wear"` as `ReservedFund(mode = "auto_km", linkedCats = listOf(id), targetCents = cents(reserveTargets[id] ?: 0.0))`.
   - For every `(catId, baseRm)` in `settings.budgets`:
     - Compute exact carry-over balance up to `migrationDate` using existing `budgetUsage(store, currentMonth)` (so `openingCents = cents(use.carried + use.moved)`).
     - Create `ReservedFund(id = "env-$catId", name = categoryLabel(store, catId), mode = if (envelopeCarry) "sinking" else "monthly_cap", linkedCats = listOf(catId), targetCents = cents(baseRm), carryOver = envelopeCarry)`.
     - If `openingCents != 0L`, emit one idempotent `ReserveTxn(id = "mig-env-$catId-$currentMonth", fund = "env-$catId", amount = openingCents, date = "$currentMonth-01", note = "Migrated envelope carry")`.
   - **Never mutate or erase `entries`, `shifts`, or existing `reserveTxns`.**
3. **Sync merge (`Merge.kt` + `server/server.mjs`):**
   - Merge `settings.reservedFunds` by `id` (newest `updated` wins, tombstone-safe) — never wipe local funds when a legacy client pushes without `reservedFunds`.
   - `reserveTxns` already merges by `id` + `updated` and respects `tomb.ids` on both client and server.

### Phase 2 — UI consolidation on `Plan` tab
- Replace separate "Budgets" + "Reserves" cards with one **Reserved** section on `Plan`:
  - Top strip: total reserved balance (`Fuel`, `Wear`, + any active sinking funds) and how it feeds into `Safe to spend` (opt-in deduction toggle clearly surfaced, never hidden).
  - Tap any fund → single sheet to top up, withdraw, adjust monthly target, or view recent `ReserveTxn` ledger.
- Keep `Today` food-cap bar (`dailyFoodCapCents`) independent (daily operational guardrail, not a reserve fund).

### Phase 3 — Legacy deprecation (only after clean-install restore proof)
- Once desktop + phone are on the unified build and encrypted backup restore is proven, stop writing new `envelopeMoves` maps while keeping read-only fallback for old backups.

## 4. Required Test Matrix (Write Before Editing Storage)

1. **`EnvelopeReserveMigrationTest`:**
   - Existing `fuel`/`wear` `reserveTargets` + `reserveTxns` + `reserveBaseOn` produce **bit-for-bit identical balances** before and after migration.
   - Multi-month carrying envelope (`envelopeCarry = true`, `envelopeMoves` across 3 months) preserves exact RM balance to the cent via idempotent `mig-env-*` `ReserveTxn`.
   - Non-carrying monthly budget (`envelopeCarry = false`) migrates as `monthly_cap` with zero phantom carry.
   - Re-running migration is 100% idempotent (no duplicate `mig-env-*` rows).
2. **`MergeTest` / `PhaseThreeDataTest`:**
   - Legacy remote store without `reservedFunds` never wipes local `reservedFunds`.
   - Deleted `ReserveTxn` stays deleted across client + `server.mjs` merge.
3. **`BackupRestoreTest`:**
   - Pre-migration backup JSON restores cleanly and runs deterministic migration on load.
   - Post-migration encrypted backup restores all `reservedFunds` + `reserveTxns` on a clean SQLite install.
