package app.baki

import kotlinx.coroutines.runBlocking
import kotlin.math.roundToLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EnvelopeReserveMigrationTest {
    private val profit = Profit(fuelPrice = 2.0, kmPerLitre = 10.0, wearPerKm = 0.1)

    @Test
    fun fuelAndWearBalancesAreBitForBitIdenticalBeforeAndAfterMigrationAndIsolatedFromCustomFunds() {
        val before = Store(
            settings = Settings(
                profit = profit,
                reserveBaseOn = "2026-10-01",
                reserveTargets = mapOf("fuel" to 250.0, "wear" to 180.0),
                budgets = mapOf("tyres" to 100.0),
                envelopeCarry = true,
            ),
            shifts = listOf(
                Shift(id = "s-old", date = "2026-09-20", km = 500.0), // before reserveBaseOn
                Shift(id = "s-oct", date = "2026-10-15", km = 120.0), // +24 fuel, +12 wear
                Shift(id = "s-nov", date = "2026-11-10", km = 150.0), // +30 fuel, +15 wear
            ),
            entries = listOf(
                Entry(id = "e-fuel", date = "2026-11-05", type = "expense", cat = "fuel", amount = 2_500L),
                Entry(id = "e-maint", date = "2026-11-08", type = "expense", cat = "maintenance", amount = 1_000L),
            ),
            reserveTxns = listOf(
                ReserveTxn("tx-fuel", "fuel", 5_000L, "2026-11-02", "top up", "2026-11-02T10:00:00Z"),
                ReserveTxn("tx-wear", "wear", 3_000L, "2026-11-03", "top up", "2026-11-03T10:00:00Z"),
            ),
        )

        val beforeFunds = fundStats(before, "2026-11")
        val beforeFuelCents = (beforeFunds.fuel.balance * 100.0).roundToLong()
        val beforeWearCents = (beforeFunds.wear.balance * 100.0).roundToLong()

        val after = migrateEnvelopesToFunds(before, migrationDate = "2026-11-15", now = "2026-11-15T08:00:00Z")
        // Verify custom sinking fund txn was emitted for env-tyres AND does not leak into wear!
        assertTrue(after.reserveTxns.any { it.fund == "env-tyres" && it.id == "mig-env-tyres-2026-11" })

        val afterFunds = fundStats(after, "2026-11")
        assertEquals(beforeFuelCents, (afterFunds.fuel.balance * 100.0).roundToLong())
        assertEquals(beforeWearCents, (afterFunds.wear.balance * 100.0).roundToLong())

        val buckets = reservesAndCaps(after, "2026-11")
        assertEquals(beforeFuelCents, buckets.first { it.id == "fuel" }.balanceCents)
        assertEquals(beforeWearCents, buckets.first { it.id == "wear" }.balanceCents)
        assertEquals(25_000L, buckets.first { it.id == "fuel" }.targetCents)
        assertEquals(18_000L, buckets.first { it.id == "wear" }.targetCents)
    }

    @Test
    fun carryingEnvelopePreservesExactCentBalanceAcrossMultiMonthHistoryAndNeverExpiresAfterSixMonths() {
        val before = Store(
            settings = Settings(
                profit = profit,
                cats = Cats(catsOut = listOf(Cat("tyres", "Tyres", "🛞"))),
                budgets = mapOf("tyres" to 100.0),
                envelopeCarry = true,
            ),
            entries = listOf(
                Entry(id = "e-sep", date = "2026-09-12", type = "expense", cat = "tyres", amount = 2_550L), // rem 74.50
                Entry(id = "e-oct", date = "2026-10-14", type = "expense", cat = "tyres", amount = 4_025L), // 174.50 + 15.00 - 40.25 = 149.25
                Entry(id = "e-nov", date = "2026-11-05", type = "expense", cat = "tyres", amount = 1_925L), // 149.25 + 100 + 5.00 - 19.25 = 235.00
            ),
            envelopeMoves = mapOf(
                "2026-10" to mapOf("tyres" to 15.0),
                "2026-11" to mapOf("tyres" to 5.0),
            ),
        )

        val legacyUse = budgetUsage(before, "2026-11").single()
        val expectedCents = (legacyUse.remaining * 100.0).roundToLong()
        assertEquals(23_500L, expectedCents)

        val migrated = migrateEnvelopesToFunds(before, migrationDate = "2026-11-20", now = "2026-11-20T09:00:00Z")
        val tyresFund = migrated.settings.reservedFunds.first { it.id == "env-tyres" }
        assertEquals(FUND_MODE_SINKING, tyresFund.mode)
        assertEquals("Tyres", tyresFund.name)
        assertTrue(tyresFund.carryOver)

        val novState = reservedFundBalances(migrated, "2026-11").first { it.fund.id == "env-tyres" }
        assertEquals(expectedCents, novState.balanceCents)

        // 8 months later (beyond legacy 6-month carry cutoff), persistent sinking balance is still intact!
        val julNextYear = reservedFundBalances(migrated, "2027-07").first { it.fund.id == "env-tyres" }
        assertEquals(expectedCents, julNextYear.balanceCents)
    }

    @Test
    fun nonCarryingMonthlyBudgetMigratesWithZeroPhantomCarry() {
        val before = Store(
            settings = Settings(
                cats = Cats(catsOut = listOf(Cat("food", "Food", "🍜"))),
                budgets = mapOf("food" to 300.0),
                envelopeCarry = false,
            ),
            entries = listOf(
                Entry(id = "e-oct", date = "2026-10-10", type = "expense", cat = "food", amount = 5_000L), // unspent RM 250 MUST NOT carry
                Entry(id = "e-nov", date = "2026-11-06", type = "expense", cat = "food", amount = 12_000L),
            ),
        )

        val migrated = migrateEnvelopesToFunds(before, migrationDate = "2026-11-15", now = "2026-11-15T10:00:00Z")
        val foodFund = migrated.settings.reservedFunds.first { it.id == "env-food" }
        assertEquals(FUND_MODE_MONTHLY_CAP, foodFund.mode)
        assertFalse(foodFund.carryOver)
        assertTrue(migrated.reserveTxns.none { it.fund == "env-food" })

        val nov = reservedFundBalances(migrated, "2026-11").first { it.fund.id == "env-food" }
        assertEquals(30_000L, nov.limitCents)
        assertEquals(12_000L, nov.spentCents)
        assertEquals(18_000L, nov.balanceCents)

        val dec = reservedFundBalances(migrated, "2026-12").first { it.fund.id == "env-food" }
        assertEquals(30_000L, dec.limitCents)
        assertEquals(0L, dec.spentCents)
        assertEquals(30_000L, dec.balanceCents)
    }

    @Test
    fun migrationIsIdempotentAcrossRepeatedRuns() {
        val seed = Store(
            settings = Settings(
                budgets = mapOf("tyres" to 100.0, "food" to 250.0),
                envelopeCarry = true,
                reserveTargets = mapOf("fuel" to 200.0),
            ),
            entries = listOf(Entry(id = "e1", date = "2026-10-10", cat = "tyres", amount = 2_000L)),
        )
        val first = migrateEnvelopesToFunds(seed, migrationDate = "2026-11-15", now = "2026-11-15T10:00:00Z")
        val second = migrateEnvelopesToFunds(first, migrationDate = "2026-11-15", now = "2026-11-16T10:00:00Z")
        assertEquals(first, second)
        assertEquals(1, second.reserveTxns.count { it.id == "mig-env-tyres-2026-11" })
    }

    @Test
    fun legacyRemoteMergePreservesLocalReservedFundsAndRespectsTombstones() {
        val tyres = ReservedFund("fund-tyres", "Tyres", FUND_MODE_SINKING, listOf("maintenance"), 60_000L, true, true, "2026-12-01T10:00:00Z")
        val removed = ReservedFund("fund-old", "Old", FUND_MODE_SINKING, emptyList(), 10_000L, true, true, "2026-12-01T10:00:00Z")
        val local = Store(
            updatedAt = "2026-12-01T10:00:00Z",
            settings = Settings(reservedFunds = listOf(tyres)),
            reserveTxns = listOf(ReserveTxn("tx-1", "fund-tyres", 15_000L, "2026-12-01", "save", "2026-12-01T10:00:00Z")),
            tomb = Tomb(ids = listOf("fund-old", "tx-deleted")),
        )
        val legacyRemote = Store(
            updatedAt = "2026-12-02T10:00:00Z", // newer timestamp, but legacy client with empty reservedFunds!
            settings = Settings(reservedFunds = listOf(removed)),
            reserveTxns = listOf(ReserveTxn("tx-deleted", "fund-tyres", 5_000L, "2026-12-01", "stale", "2026-12-01T10:00:00Z")),
        )

        val merged = mergeStores(local, legacyRemote)
        assertEquals(listOf("fund-tyres"), merged.settings.reservedFunds.map { it.id })
        assertEquals(listOf("tx-1"), merged.reserveTxns.map { it.id })
    }

    @Test
    fun backupRestoreMigratesPreMigrationBackupAndRoundTripsUnifiedFunds() = runBlocking {
        // 1. Pre-migration backup restores and auto-migrates
        val preMigrationBackup = Store(
            updatedAt = "2026-11-15T08:00:00Z",
            settings = Settings(
                budgets = mapOf("food" to 350.0),
                envelopeCarry = false,
                reserveTargets = mapOf("fuel" to 190.0),
            ),
        )
        val preJson = BakiJson.encodeToString(Store.serializer(), preMigrationBackup)
        val repo1 = inMemoryRepo(Store())
        repo1.importJson(preJson)
        assertTrue(repo1.store.settings.reservedFunds.any { it.id == "fuel" && it.targetCents == 19_000L })
        assertTrue(repo1.store.settings.reservedFunds.any { it.id == "env-food" && it.mode == FUND_MODE_MONTHLY_CAP })

        // 2. Post-migration backup round-trips unified funds, custom reserveTxns, and Safe-to-Spend toggle
        val tyres = ReservedFund("fund-tyres", "Tyres", FUND_MODE_SINKING, emptyList(), 50_000L, true, true, "2026-12-10T10:00:00Z")
        assertTrue(repo1.saveReservedFund(tyres))
        assertTrue(repo1.addReserveTxn("fund-tyres", 12_500L, "Week 1", "2026-12-10"))
        assertTrue(repo1.setDeductReservesFromSafeToSpend(true))
        val postJson = BakiJson.encodeToString(Store.serializer(), repo1.store)

        val repo2 = inMemoryRepo(Store())
        repo2.importJson(postJson)
        assertTrue(repo2.store.settings.deductReservesFromSafeToSpend)
        assertTrue(repo2.store.settings.reservedFunds.any { it.id == "fund-tyres" && it.targetCents == 50_000L })
        assertTrue(repo2.store.reserveTxns.any { it.fund == "fund-tyres" && it.amount == 12_500L })

        // Deleting core auto funds is refused; deleting custom fund removes & tombstones it + its txns
        assertFalse(repo2.deleteReservedFund("fuel"))
        assertTrue(repo2.deleteReservedFund("fund-tyres"))
        assertTrue(repo2.store.settings.reservedFunds.none { it.id == "fund-tyres" })
        assertTrue(repo2.store.reserveTxns.none { it.fund == "fund-tyres" })
        assertTrue("fund-tyres" in repo2.store.tomb.ids)
    }

    private fun inMemoryRepo(seed: Store): BakiRepo {
        val storage = object : LedgerStorage {
            private var current = seed
            override fun loadWithOperations(log: OperationLog): Store = current
            override fun save(store: Store, markDirty: Boolean, recordOutbox: Boolean) {
                current = store
            }
            override fun path(): String = "memory"
            override fun exportJson(): String? = null
        }
        return BakiRepo(
            initial = ClientConfig(serverUrl = "http://127.0.0.1:1", allowWrites = true),
            customStorage = storage,
        )
    }
}
