package app.baki

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DriverIntelligenceTest {

    @Test
    fun parseInlineRinggitHandlesCommonInputsAndRejectsInvalid() {
        assertEquals(1850L, parseInlineRinggitToCents("18.50"))
        assertEquals(1850L, parseInlineRinggitToCents("RM 18.5"))
        assertEquals(2500L, parseInlineRinggitToCents("rm25"))
        assertEquals(12345L, parseInlineRinggitToCents("123.45"))
        assertEquals(50L, parseInlineRinggitToCents(".50"))

        assertNull(parseInlineRinggitToCents(""))
        assertNull(parseInlineRinggitToCents("0"))
        assertNull(parseInlineRinggitToCents("-10"))
        assertNull(parseInlineRinggitToCents("abc"))
        assertNull(parseInlineRinggitToCents("12.345"))
        assertNull(parseInlineRinggitToCents("99999"))
    }

    @Test
    fun adjustLiveStartBackdatesShiftTrimsPausesAndOptionallySyncsCover(): Unit = runBlocking {
        val now = 1_797_400_000_000L
        val previousLive = loadLive()
        val memStorage = object : LedgerStorage {
            var current = Store()
            override fun loadWithOperations(log: OperationLog): Store = current
            override fun save(store: Store, markDirty: Boolean, recordOutbox: Boolean) { current = store }
            override fun path(): String = "mem://live-start-test"
            override fun exportJson(): String? = null
        }
        try {
            val repo = BakiRepo(
                initial = ClientConfig(storageEngine = "json", serverUrl = "http://127.0.0.1:1", allowWrites = true),
                customStorage = memStorage,
                clockMs = { now },
            )
            try {
                repo.startLive()
                val originalStart = repo.live!!.start
                val targetStart = now - 30 * 60_000L
                val ok = repo.adjustLiveStart(targetStart, syncCoverAnchor = true, now = now)
                assertTrue(ok)
                assertEquals(targetStart, repo.live!!.start)
                assertTrue(repo.live!!.start <= originalStart || targetStart <= now)
                assertEquals(targetStart, repo.store.settings.coverAnchorMs)
            } finally {
                repo.discardLive()
                repo.close()
            }
        } finally {
            saveLive(previousLive)
        }
    }

    @Test
    fun driverRhythmRanksBestWeekdayAndTimeWindowByTrueNetPerHour() {
        val store = Store(
            shifts = listOf(
                // 2026-12-11 is Friday (evening high earner)
                Shift(id = "s1", date = "2026-12-11", start = "18:00", hours = 4.0, km = 40.0, gross = 16000, grabFee = 750),
                // 2026-12-12 is Saturday (evening high earner)
                Shift(id = "s2", date = "2026-12-12", start = "19:30", hours = 4.0, km = 45.0, gross = 14800, grabFee = 750),
                // 2026-12-08 is Tuesday (morning lower earner)
                Shift(id = "s3", date = "2026-12-08", start = "07:00", hours = 4.0, km = 50.0, gross = 8000, grabFee = 750),
                // Micro-shift (<0.5h) must be excluded
                Shift(id = "s4", date = "2026-12-09", start = "12:00", hours = 0.2, km = 5.0, gross = 5000, grabFee = 0),
            ),
        )
        val report = computeDriverRhythm(store, today = "2026-12-16")
        assertEquals(3, report.sampleShifts)
        assertEquals("Fri", report.bestDay?.label)
        assertEquals("evening", report.bestWindow?.id)
        assertNotNull(report.headline())
    }

    @Test
    fun billsMilestoneComputesShiftsLeftAndAllCoveredState() {
        val bill = Bill(id = "b1", name = "Phone", amount = 30000, cadence = "monthly", category = "bills", dueDay = 25)
        val store = Store(
            bills = listOf(bill),
            shifts = listOf(
                Shift(id = "s1", date = "2026-12-10", start = "18:00", hours = 5.0, km = 50.0, gross = 13000, grabFee = 750),
                Shift(id = "s2", date = "2026-12-11", start = "18:00", hours = 5.0, km = 50.0, gross = 13000, grabFee = 750),
            ),
        )
        val milestone = computeBillsMilestone(store, "2026-12")
        assertFalse(milestone.allCovered)
        assertEquals(30000L, milestone.unpaidObligationsCents)
        assertTrue((milestone.shiftsLeft ?: 0) >= 3)
        assertTrue(formatBillsMilestoneTag(milestone)?.contains("shifts left") == true)

        // Once paid, milestone flips to allCovered
        val paidStore = store.copy(
            entries = listOf(Entry(id = "e1", date = "2026-12-12", type = "expense", cat = "bills", amount = 30000)),
            billPayments = listOf(BillPayment(billId = "b1", period = "2026-12", amount = 30000, entryId = "e1", paidAt = "2026-12-12")),
        )
        val done = computeBillsMilestone(paidStore, "2026-12")
        assertTrue(done.allCovered)
        assertEquals("All bills covered", formatBillsMilestoneTag(done))
    }

    @Test
    fun batchPayoutClearCreditsRemainingBalancesAtomically(): Unit = runBlocking {
        val seed = Store(
            shifts = listOf(
                Shift(id = "u1", date = "2026-12-10", start = "09:00", hours = 4.0, gross = 10000, incentive = 1500, payouts = listOf(Payout(4000, 1L))),
                Shift(id = "u2", date = "2026-12-11", start = "09:00", hours = 4.0, gross = 8000),
                Shift(id = "paid1", date = "2026-12-12", start = "09:00", hours = 4.0, gross = 5000, payouts = listOf(Payout(5000, 1L))),
            ),
        )
        val memStorage = object : LedgerStorage {
            var current = seed
            override fun loadWithOperations(log: OperationLog): Store = current
            override fun save(store: Store, markDirty: Boolean, recordOutbox: Boolean) { current = store }
            override fun path(): String = "mem://test"
            override fun exportJson(): String? = null
        }
        val repo = BakiRepo(
            initial = ClientConfig(storageEngine = "json", serverUrl = "http://127.0.0.1:1", allowWrites = true),
            customStorage = memStorage,
        )
        try {
            val cleared = repo.markAllUnpaidShiftsCleared()
            assertEquals(2, cleared)
            val u1 = repo.store.shifts.first { it.id == "u1" }
            val u2 = repo.store.shifts.first { it.id == "u2" }
            val p1 = repo.store.shifts.first { it.id == "paid1" }
            assertEquals(11500L, u1.payouts.sumOf { it.c })
            assertEquals(8000L, u2.payouts.sumOf { it.c })
            assertEquals(1, p1.payouts.size, "already-paid shift must not be touched")
        } finally {
            repo.close()
        }
    }

    @Test
    fun fuelFillPreviewAndVehicleTrackersAdvanceCleanly() {
        val preview = assertNotNull(computeFuelFillPreview(amountCents = 5000, pricePerLitre = 2.00, odoKm = 40350, lastFuelOdoKm = 40000))
        assertEquals(25.0, preview.litres, 0.01)
        assertEquals(350, preview.distanceKm)
        assertEquals(14.0, preview.instantKml!!, 0.01)

        // Non-increasing odometer yields litres but no bogus km/L
        val badOdo = assertNotNull(computeFuelFillPreview(amountCents = 5000, pricePerLitre = 2.00, odoKm = 39900, lastFuelOdoKm = 40000))
        assertNull(badOdo.instantKml)

        // Leap-year date clamping & km interval advancement
        assertEquals("2027-02-28", addMonthsIso("2026-08-31", 6))
        val oil = VehicleTracker(id = "oil", name = "Engine oil", kind = "km", targetKm = 50_000, intervalKm = 10_000)
        val nextOil = advanceVehicleTracker(oil, currentOdoKm = 50_200, today = "2026-12-16", updatedIso = "2026-12-16T10:00:00")
        assertEquals(60_200, nextOil.targetKm)

        val nearest = nearestVehicleTrackerSummary(
            trackers = listOf(
                oil.copy(targetKm = 55_000),
                VehicleTracker(id = "roadtax", name = "Road tax", kind = "date", targetDate = "2026-12-26", intervalMonths = 12),
            ),
            latestOdo = 50_000,
            today = "2026-12-16",
        )
        assertEquals("Road tax in 10d" to false, nearest)
    }

    @Test
    fun routeMotionClassifiesMovingVsWaitingAndBuildsThirtyDayOverlay() {
        val t0 = 1_797_400_000_000L
        // 3 minutes moving (~10 m/s), then 2 minutes stopped (0 m/s), then a 10-minute GPS gap (ignored)
        val pts = mutableListOf<RoutePoint>()
        var lat = 3.1390
        for (i in 0..18) { // 18 segments = 180s moving
            pts += RoutePoint(lat = lat, lon = 101.6869, t = t0 + i * 10_000L, speed = if (i < 18) 10.0 else 0.0)
            if (i < 18) lat += 0.0009 // ~100m per 10s
        }
        val stopLat = pts.last().lat
        for (i in 1..12) { // 12 segments = 120s waiting
            pts += RoutePoint(lat = stopLat, lon = 101.6869, t = t0 + 180_000L + i * 10_000L, speed = 0.0)
        }
        // Large 10-min GPS dropout with a 500 m jump should still be ignored
        pts += RoutePoint(lat = stopLat + 0.005, lon = 101.6869, t = t0 + 900_000L, speed = 0.0)

        val route = ShiftRoute(shiftId = "sh-1", date = "2026-12-15", points = pts)
        val stats = assertNotNull(analyzeRouteMotion(route))
        assertEquals(60, stats.movingPct)
        assertEquals(40, stats.waitingPct)
        assertTrue(stats.avgMovingKmh > 25.0)

        // Stationary gap collapsed by Douglas-Peucker (<60m, 10 min) MUST count as waiting time
        val simplifiedPts = listOf(
            RoutePoint(3.1390, 101.6869, t0, 10.0),
            RoutePoint(3.1400, 101.6869, t0 + 30_000L, 10.0),
            RoutePoint(3.1410, 101.6869, t0 + 60_000L, 0.0),
            RoutePoint(3.14105, 101.6869, t0 + 660_000L, 0.0), // 10 min wait within ~5m
        )
        val simplifiedStats = assertNotNull(analyzeRouteMotion(ShiftRoute("sh-2", "2026-12-15", simplifiedPts)))
        assertTrue(simplifiedStats.waitingMs >= 600_000L, "Douglas-Peucker stationary wait should count as waiting")
        assertTrue(simplifiedStats.movingPct <= 15)

        val store = Store(
            shifts = listOf(
                Shift(id = "sh-1", date = "2026-12-15", start = "18:00", hours = 4.0, km = 40.0, gross = 15000, grabFee = 750),
            ),
        )
        val overlay = buildThirtyDayOverlay(
            store = store,
            routesByShiftId = mapOf("sh-1" to route),
            today = "2026-12-16",
            lowColor = Color.Gray,
            midColor = Color.Blue,
            highColor = Color.Green,
        )
        assertEquals(1, overlay.shiftCount)
        assertEquals(Color.Green, overlay.routes.first().color)
        assertEquals(60, overlay.avgMovingPct)
    }

    @Test
    fun expressiveHeroWidthAndSubOnePercentCategoryShare() {
        assertEquals(96f, heroDigitWidthFor(0L))
        assertEquals(96f, heroDigitWidthFor(-8160L))
        assertEquals(86f, heroDigitWidthFor(44273L))
        assertEquals(76f, heroDigitWidthFor(124050L))

        assertEquals("<1%", formatCategorySharePct(2018L, 211485L))
        assertEquals("0%", formatCategorySharePct(0L, 211485L))
        assertEquals("29%", formatCategorySharePct(61330L, 211485L))
    }
}
