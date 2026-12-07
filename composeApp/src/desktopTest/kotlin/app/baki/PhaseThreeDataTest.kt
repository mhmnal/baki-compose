package app.baki

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhaseThreeDataTest {
    private val profit = Profit(fuelPrice = 2.0, kmPerLitre = 10.0, wearPerKm = 0.1)

    @Test
    fun carryUsesPreviousMonthAndMovesArePerMonth() {
        val store = Store(
            settings = Settings(
                profit = profit,
                budgets = mapOf("food" to 100.0),
                envelopeCarry = true,
            ),
            entries = listOf(
                Entry(id = "prev", date = "2026-10-10", cat = "food", amount = 6_000),
                Entry(id = "now", date = "2026-11-10", cat = "food", amount = 2_000),
            ),
            envelopeMoves = mapOf("2026-11" to mapOf("food" to 10.0)),
        )
        val use = budgetUsage(store, "2026-11").single()
        assertEquals(100.0, use.base, 0.001)
        assertEquals(40.0, use.carried, 0.001)
        assertEquals(10.0, use.moved, 0.001)
        assertEquals(20.0, use.spent, 0.001)
        assertEquals(130.0, use.remaining, 0.001)
    }

    @Test
    fun manualReserveMovementsChangeBalanceButNotAccrual() {
        val store = Store(
            settings = Settings(profit = profit),
            shifts = listOf(Shift(id = "s", date = "2026-11-02", km = 100.0)),
            reserveTxns = listOf(
                ReserveTxn("a", "fuel", 1_000, "2026-11-03", "top up", "2026-11-03T10:00:00Z"),
                ReserveTxn("b", "fuel", -200, "2026-11-04", "withdraw", "2026-11-04T10:00:00Z"),
            ),
        )
        val fuel = fundStats(store, "2026-11").fuel
        assertEquals(20.0, fuel.accrued, 0.001)
        assertEquals(8.0, fuel.manual, 0.001)
        assertEquals(28.0, fuel.balance, 0.001)
        assertEquals(8.0, fuel.monthManual, 0.001)
    }

    @Test
    fun oldRemoteSettingsDoNotEraseLocalEnvelopeSettings() {
        val local = Store(settings = Settings(budgets = mapOf("food" to 100.0), envelopeCarry = true, reserveTargets = mapOf("fuel" to 250.0)))
        val oldRemote = Store(settings = Settings())
        val merged = mergeStores(local, oldRemote)
        assertEquals(100.0, merged.settings.budgets.getValue("food"), 0.001)
        assertTrue(merged.settings.envelopeCarry)
        assertEquals(250.0, merged.settings.reserveTargets.getValue("fuel"), 0.001)
    }

    @Test
    fun envelopeMovesAndReserveTxnsMergeSafely() {
        val a = Store(
            envelopeMoves = mapOf("2026-11" to mapOf("food" to 10.0)),
            reserveTxns = listOf(ReserveTxn("x", "fuel", 500, "2026-11-01", "", "2026-11-01T10:00:00Z")),
        )
        val b = Store(
            envelopeMoves = mapOf("2026-11" to mapOf("fuel" to -5.0)),
            reserveTxns = listOf(ReserveTxn("x", "fuel", 900, "2026-11-01", "", "2026-11-01T11:00:00Z")),
        )
        val merged = mergeStores(a, b)
        assertEquals(10.0, merged.envelopeMoves.getValue("2026-11").getValue("food"), 0.001)
        assertEquals(-5.0, merged.envelopeMoves.getValue("2026-11").getValue("fuel"), 0.001)
        assertEquals(900, merged.reserveTxns.single().amount)
        assertTrue(merged.settings.envelopeCarry == false)
    }

    @Test
    fun goalsAndReserveBaselineSurviveMergeEvenWhenRemoteIsNewerWithoutFields() {
        val goal = SavingsGoal("g-1", "Car buffer", 50_000, 12_000, 3_000)
        val local = Store(
            updatedAt = "2026-12-07T01:00:00Z",
            settings = Settings(goals = listOf(goal), reserveBaseOn = "2026-12-07"),
        )
        val remote = Store(
            updatedAt = "2026-12-07T02:00:00Z",
            settings = Settings(),
        )
        val merged = mergeStores(local, remote)
        assertEquals(listOf(goal), merged.settings.goals)
        assertEquals("2026-12-07", merged.settings.reserveBaseOn)
    }

    @Test
    fun cashAnchorSurvivesMergeEvenWhenRemoteIsNewerWithoutAnchor() {
        val local = Store(
            updatedAt = "2026-12-07T01:00:00Z",
            settings = Settings(cashOffsetCents = -30_000L, cashAnchoredOn = "2026-12-07"),
        )
        val remote = Store(
            updatedAt = "2026-12-07T02:00:00Z",
            settings = Settings(),
        )
        val merged = mergeStores(local, remote)
        assertEquals(-30_000L, merged.settings.cashOffsetCents)
        assertEquals("2026-12-07", merged.settings.cashAnchoredOn)
    }

    @Test
    fun unlinkedExpensesInPeriodRanksMatchesFirstAndIncludesOtherCategories() {
        val bill = Bill(id = "b1", name = "CelcomDigi", amount = 10_000L, category = "phone")
        val matchCat = Entry(id = "e1", date = "2026-12-05", type = "expense", cat = "phone", amount = 8_500L)
        val otherCat = Entry(id = "e2", date = "2026-12-06", type = "expense", cat = "other", amount = 8_500L)
        val alreadyLinked = Entry(id = "e3", date = "2026-12-07", type = "expense", cat = "phone", amount = 10_000L)
        val derivedFee = Entry(id = "fee-s1", date = "2026-12-07", type = "expense", cat = "grabfee", amount = 750L)
        val store = Store(
            bills = listOf(bill),
            entries = listOf(otherCat, matchCat, alreadyLinked, derivedFee),
            billPayments = listOf(BillPayment(billId = "b2", period = "2026-12", amount = 10_000L, entryId = "e3", paidAt = "2026-12-07")),
        )
        val ranked = Bills.unlinkedExpensesInPeriod(store, bill, "2026-12")
        assertEquals(listOf("e1", "e2"), ranked.map { it.id })
    }

    @Test
    fun payBillWithCustomAmountCreatesMatchingExpenseAndPayment() = runBlocking {
        val bill = Bill(id = "celcom", name = "CelcomDigi", amount = 10_000L, category = "phone")
        val repo = inMemoryRepo(Store(bills = listOf(bill)))
        val ok = repo.payBill("celcom", "2026-12", date = "2026-12-07", amountCents = 8_500L)
        assertTrue(ok)
        assertTrue(Bills.isCovered(repo.store, bill, "2026-12"))
        assertEquals(8_500L, Bills.payment(repo.store, bill, "2026-12")?.amount)
        assertEquals(8_500L, repo.store.entries.single().amount)
    }

    @Test
    fun setCashAnchorComputesOffsetAndClearsCleanly() = runBlocking {
        val repo = inMemoryRepo(
            Store(entries = listOf(Entry(id = "inc", date = "2026-12-01", type = "income", cat = "other", amount = 91_700L))),
        )
        repo.setCashAnchor(61_700L, date = "2026-12-07")
        assertEquals(-30_000L, repo.store.settings.cashOffsetCents)
        assertEquals("2026-12-07", repo.store.settings.cashAnchoredOn)
        repo.setCashAnchor(null)
        assertEquals(0L, repo.store.settings.cashOffsetCents)
        assertNull(repo.store.settings.cashAnchoredOn)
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
