package app.baki

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Regression suite for every Wave 2 P0/P1 reliability, sync, accounting, and widget bug fix.
 */
class Wave2ReliabilityTest {

    private fun testRepo(): BakiRepo = BakiRepo(
        ClientConfig(
            storageEngine = "json",
            serverUrl = "http://127.0.0.1:1",
            allowWrites = true,
            reducedMotion = true,
        ),
    )

    @Test
    fun resetLocalDoesNotDeadlockOnMutex() = runBlocking {
        val repo = testRepo()
        withTimeout(5_000L) {
            repo.resetLocal()
        }
        assertTrue(repo.store.entries.isEmpty())
    }

    @Test
    fun liveCoverNeverPersistsProvisionalFeeToStore() = runBlocking {
        val repo = testRepo()
        repo.startLive()
        repo.ensureLiveCover(nowMillis() + 26 * 3_600_000L)
        assertTrue(repo.store.entries.none { it.id.startsWith("fee-live-") })
        repo.discardLive()
    }

    @Test
    fun annualBillsMatchAnchorMonthNotYear() {
        val bill = Bill(
            id = "b-annual", name = "Road tax", amount = 12_000,
            cadence = "annual", category = "roadtax", anchorMonth = 5, dueDay = 15, active = true,
        )
        val store = Store(bills = listOf(bill))
        assertEquals(1, cashFlowDay(store, "2026-05-15").bills.size)
        assertEquals(0, cashFlowDay(store, "2026-06-15").bills.size)
    }

    @Test
    fun compareRelativeChangeHandlesNegativePriorNet() {
        val (label, pos) = relativeChange(20_000L, -10_000L)
        assertEquals("+300%", label)
        assertEquals(true, pos)
        val (worseLabel, worsePos) = relativeChange(-20_000L, -10_000L)
        assertEquals("-100%", worseLabel)
        assertEquals(false, worsePos)
    }

    @Test
    fun serviceInfoIncludesManualOdometerAndShiftOdoEnd() {
        val store = Store(
            settings = Settings(nextServiceKm = 50_000),
            entries = listOf(Entry(id = "e1", date = "2026-11-01", type = "expense", cat = "fuel", amount = 5_000, odo = 45_000)),
            odometerReadings = listOf(OdometerReading(id = "o1", date = "2026-11-10", km = 48_500)),
            shifts = listOf(Shift(id = "s1", date = "2026-11-12", start = "09:00", hours = 2.0, km = 40.0, gross = 5_000, odoEnd = 49_200.0)),
        )
        val info = serviceInfo(store)
        assertEquals(49_200, info.latestOdo)
        assertEquals(800, info.remainingKm)
    }

    @Test
    fun mergeStoresAllowsDisablingSettingsWhenRemoteIsNewer() {
        val local = Store(
            updatedAt = "2026-12-01T10:00:00Z",
            settings = Settings(envelopeCarry = true, setAsidePercent = 20, budgets = mapOf("food" to 200.0)),
        )
        val remoteCleared = Store(
            updatedAt = "2026-12-02T10:00:00Z",
            settings = Settings(envelopeCarry = false, setAsidePercent = 0, budgets = emptyMap()),
        )
        val merged = mergeStores(local, remoteCleared)
        assertFalse(merged.settings.envelopeCarry)
        assertEquals(0, merged.settings.setAsidePercent)
        assertTrue(merged.settings.budgets.isEmpty())
    }

    @Test
    fun removeCategoryAddsCategoryTombstone() = runBlocking {
        val repo = testRepo()
        repo.addCategory("Parking")
        assertTrue(repo.store.settings.cats.catsOut.any { it.id == "parking" })
        repo.removeCategory("parking")
        assertTrue("parking" in repo.store.tomb.cats)
        assertFalse(repo.store.settings.cats.catsOut.any { it.id == "parking" })
    }

    @Test
    fun recomputeCoverBumpsTimestampWhenAmountChanges() {
        val sh = Shift(id = "s1", date = "2026-11-10", start = "09:00", hours = 3.0, km = 30.0, gross = 8_000)
        val staleFee = Entry(id = "fee-s1", date = "2026-11-10", type = "expense", cat = "grabfee", amount = 500, updated = "2026-11-10T09:00:00Z")
        val store = Store(shifts = listOf(sh), entries = listOf(staleFee))
        val (updated, changed) = recomputeCover(store, now = "2026-12-03T12:00:00Z")
        assertTrue(changed)
        assertEquals("2026-12-03T12:00:00Z", updated.entries.first { it.id == "fee-s1" }.updated)
    }

    @Test
    fun saveStatementPreservesAppEnteredGsfAndDeliveryOnPdfReimport() = runBlocking {
        val repo = testRepo()
        val week = "2026-11-16"
        repo.saveStatement(
            Statement(
                weekStart = week, rangeText = "16–22 Nov 2026",
                income = 500.0, deductions = 30.0, weekly = 470.0,
                netGsf = 42.50, netGsfRate = 8.5, deliveryIncentive = 35.0,
            ),
        )
        // Re-importing the PDF only has PDF fields (app fields are 0.0)
        repo.saveStatement(
            Statement(
                weekStart = week, rangeText = "16–22 Nov 2026",
                income = 510.0, deductions = 30.0, weekly = 480.0,
            ),
        )
        val saved = repo.store.statements[week]
        assertNotNull(saved)
        assertEquals(510.0, saved.income, 0.001)
        assertEquals(42.50, saved.netGsf, 0.001)
        assertEquals(8.5, saved.netGsfRate, 0.001)
        assertEquals(35.0, saved.deliveryIncentive, 0.001)
    }

    @Test
    fun droppedAutoStatementIncomeIsTombstoned() {
        val week = "2026-11-23"
        val st1 = Statement(weekStart = week, income = 400.0, incentives = 25.0, tips = 10.0)
        val s1 = postStatementIncome(Store(statements = mapOf(week to st1)), st1, now = "2026-11-24T00:00:00Z")
        assertTrue(s1.entries.any { it.id == "statement-auto-$week-incentive" })
        val st2 = st1.copy(incentives = 0.0)
        val s2 = postStatementIncome(s1.copy(statements = mapOf(week to st2)), st2, now = "2026-11-25T00:00:00Z")
        assertFalse(s2.entries.any { it.id == "statement-auto-$week-incentive" })
        assertTrue("statement-auto-$week-incentive" in s2.tomb.ids)
    }

    @Test
    fun widgetSummaryBuildsAccuratelyForToday() {
        val today = "2026-12-03"
        val store = Store(
            entries = listOf(Entry(id = "e1", date = today, type = "expense", cat = "food", amount = 1_200)),
            shifts = listOf(Shift(id = "s1", date = today, start = "09:00", hours = 2.0, km = 20.0, gross = 8_000)),
        )
        val summary = buildWidgetSummary(store, today)
        assertEquals(today, summary.date)
        assertEquals(6_800L, summary.todayNetCents)
        assertEquals(1, summary.todayEntries)
        assertEquals(1, summary.todayShifts)
        assertEquals(2.0, summary.monthHours, 0.001)
    }

    @Test
    fun dataHealthIgnoresInProgressCurrentWeek() {
        val today = "2026-11-23" // Monday of week 2026-11-23
        val store = Store(
            shifts = listOf(
                Shift(id = "s1", date = today, start = "09:00", hours = 2.0, km = 20.0, gross = 5_000, payouts = listOf(Payout(5_000, 1L))),
            ),
        )
        val report = dataHealth(store, lastBackupAt = 1_800_000_000_000L, lastBackupEntries = 0, now = 1_800_000_000_000L, today = today)
        assertFalse(report.hasIssues)
        assertEquals(0, report.issueCount)
    }
}
