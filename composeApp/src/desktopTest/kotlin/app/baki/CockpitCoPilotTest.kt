package app.baki

import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CockpitCoPilotTest {

    private class MemoryStorage(private var snapshot: Store) : LedgerStorage {
        override fun loadWithOperations(log: OperationLog): Store = snapshot
        override fun save(store: Store, markDirty: Boolean, recordOutbox: Boolean) { snapshot = store }
        override fun exportJson(): String? = null
        override fun path(): String = "memory://cockpit-test"
    }

    @Test
    fun twoStageGoalTracksBreakEvenThenDailyNetTarget() {
        val store = Store(
            settings = Settings(
                profit = Profit(targetRate = 18.0, kmPerLitre = 12.0, fuelPrice = 2.0, wearPerKm = 0.09, grabInsurance = 7.5),
                dailyNetTargetCents = 10_000L, // RM 100 daily net goal
            ),
        )
        assertEquals(10_000L, effectiveDailyNetTargetCents(store, "2026-12-17"))

        val autoTarget = effectiveDailyNetTargetCents(
            store.copy(settings = store.settings.copy(dailyNetTargetCents = null)),
            "2026-12-17",
        )
        assertTrue(autoTarget >= 10_000L, "auto daily target should be at least 6h x targetRate rounded to RM 10")

        val startMs = 1_797_400_000_000L
        val nowMs = startMs + 2 * 3_600_000L
        // Stage 1: only RM 5 earned against ~RM 15 costs -> below break-even (combined 0..50)
        val stage1Live = LiveShift(id = "r1", start = startMs, km = 25.0, payouts = listOf(Payout(500L, startMs + 30 * 60_000L)))
        val be1 = liveBreakEven(store, stage1Live, nowMs)
        assertFalse(be1.covered)
        assertTrue(be1.combinedProgressPct in 1..49)
        assertEquals(0f, be1.stage2Fraction)

        // Stage 2: RM 65 gross (~RM 50 net) -> break-even covered, ~50% of RM 100 daily goal (combined ~75)
        val stage2Live = LiveShift(id = "r2", start = startMs, km = 25.0, payouts = listOf(Payout(6_500L, startMs + 60 * 60_000L)))
        val be2 = liveBreakEven(store, stage2Live, nowMs)
        assertTrue(be2.covered)
        assertFalse(be2.targetHit)
        assertTrue(be2.combinedProgressPct in 55..95)

        // Goal hit: RM 130 gross (~RM 115 net) -> 100%
        val hitLive = LiveShift(id = "r3", start = startMs, km = 25.0, payouts = listOf(Payout(13_000L, startMs + 90 * 60_000L)))
        val be3 = liveBreakEven(store, hitLive, nowMs)
        assertTrue(be3.targetHit)
        assertEquals(100, be3.combinedProgressPct)

        // WidgetSummary fast-path agrees with Stage-2 & net/hr without touching SQLite
        val summary = buildWidgetSummary(store, "2026-12-17")
        val fast = liveMetricsFromSummary(summary, hitLive, nowMs)
        assertTrue(fast.targetHit)
        assertEquals(100, fast.combinedPct)
        assertNotNull(fast.netPerHour)
        assertTrue(fast.netPerHour!! > 40.0)
    }

    @Test
    fun coverCliffAdviceAdvisesWrapUpOnSlowBlockAndRenewOnPeakBlock() {
        val tz = TimeZone.UTC
        val shiftStart = shiftStartMs(Shift(id = "s0", date = "2026-12-16", start = "08:00", hours = 4.0, gross = 10_000L), tz)
        val paidUntil = shiftStart + DAY_MS // 2026-12-17 08:00 UTC (morning window: 06..11)
        val nowMs = paidUntil - 30 * 60_000L // 30 min left

        // Slow morning history -> advises wrapping up
        val slowShifts = listOf(
            Shift(id = "h1", date = "2026-12-10", start = "08:00", hours = 4.0, km = 40.0, gross = 6_000L),
            Shift(id = "h2", date = "2026-12-12", start = "08:30", hours = 4.0, km = 40.0, gross = 6_400L),
            Shift(id = "s0", date = "2026-12-16", start = "08:00", hours = 4.0, km = 40.0, gross = 6_200L),
        )
        val slowAdvice = computeCoverCliffAdvice(Store(shifts = slowShifts), nowMs, tz)
        assertNotNull(slowAdvice)
        assertEquals(30, slowAdvice.minutesRemaining)
        assertFalse(slowAdvice.worthRenewing)
        assertTrue(slowAdvice.headline.contains("wrap"))

        // Peak morning history -> advises worth renewing
        val peakShifts = listOf(
            Shift(id = "h1", date = "2026-12-10", start = "08:00", hours = 4.0, km = 40.0, gross = 16_000L),
            Shift(id = "h2", date = "2026-12-12", start = "08:30", hours = 4.0, km = 40.0, gross = 16_400L),
            Shift(id = "s0", date = "2026-12-16", start = "08:00", hours = 4.0, km = 40.0, gross = 16_200L),
        )
        val peakAdvice = computeCoverCliffAdvice(Store(shifts = peakShifts), nowMs, tz)
        assertNotNull(peakAdvice)
        assertTrue(peakAdvice.worthRenewing)
        assertTrue(peakAdvice.headline.contains("peak"))

        // Outside 90m window -> null
        assertNull(computeCoverCliffAdvice(Store(shifts = peakShifts), paidUntil - 120 * 60_000L, tz))
    }

    @Test
    fun detectTrailingStationaryStartMsCatchesParkedTailAfterDriving() {
        val t0 = 1_797_400_000_000L
        val drivingAndParked = listOf(
            RoutePoint(3.1390, 101.6869, t0, speed = 8.0),
            RoutePoint(3.1450, 101.6900, t0 + 10 * 60_000L, speed = 10.0),
            RoutePoint(3.1500, 101.6950, t0 + 20 * 60_000L, speed = 0.2), // parked here
            RoutePoint(3.1501, 101.6950, t0 + 35 * 60_000L, speed = 0.0),
            RoutePoint(3.1500, 101.6951, t0 + 50 * 60_000L, speed = 0.0),
        )
        val idle = detectTrailingStationaryStartMs(drivingAndParked, nowMs = t0 + 60 * 60_000L, minIdleMinutes = 15)
        assertNotNull(idle)
        assertEquals(t0 + 20 * 60_000L, idle.idleStartMs)
        assertEquals(40, idle.idleMinutes)

        // Active driving right up to now -> null
        val stillDriving = listOf(
            RoutePoint(3.1390, 101.6869, t0, speed = 8.0),
            RoutePoint(3.1490, 101.6969, t0 + 15 * 60_000L, speed = 9.5),
        )
        assertNull(detectTrailingStationaryStartMs(stillDriving, nowMs = t0 + 16 * 60_000L, minIdleMinutes = 15))
    }

    @Test
    fun coverWindowsAndRecomputeCoverHonorEarlierCoverAnchorMs() {
        val tz = TimeZone.UTC
        val anchor0800 = shiftStartMs(Shift(id = "a", date = "2026-12-16", start = "08:00"), tz)
        // Shift started 09:00 on Dec 16, next short shift is 08:30..08:45 on Dec 17:
        // Without anchor, Dec 17 08:30..08:45 sits completely inside [09:00, +24h] (0 windows).
        // With anchor at 08:00, Dec 16 window ended at Dec 17 08:00 -> Dec 17 08:30 charges a new window!
        val shifts = listOf(
            Shift(id = "s1", date = "2026-12-16", start = "09:00", hours = 4.0, gross = 10_000L),
            Shift(id = "s2", date = "2026-12-17", start = "08:30", hours = 0.25, gross = 1_500L),
        )
        val withoutAnchor = coverWindows(shifts, tz, anchorMs = null)
        assertEquals(1, withoutAnchor["s1"])
        assertEquals(0, withoutAnchor["s2"])

        val withAnchor = coverWindows(shifts, tz, anchorMs = anchor0800)
        assertEquals(1, withAnchor["s1"])
        assertEquals(1, withAnchor["s2"])
    }

    @Test
    fun endLiveSettlesGrossWhenMarkedSettledAndBatchClearSkipsStatementCoveredShifts(): Unit = runBlocking {
        val oldSettledShift = Shift(
            id = "s-old",
            date = "2026-12-01",
            start = "09:00",
            hours = 4.0,
            gross = 10_000L,
            payouts = emptyList(),
        )
        val recentUnpaidShift = Shift(
            id = "s-recent",
            date = "2026-12-16",
            start = "09:00",
            hours = 4.0,
            gross = 12_000L,
            payouts = emptyList(),
        )
        val initialStore = Store(
            shifts = listOf(oldSettledShift, recentUnpaidShift),
            statements = mapOf(
                "2026-11-30" to Statement(weekStart = "2026-11-30", income = 500.0, weekly = 450.0),
            ),
        )
        val repo = BakiRepo(
            initial = ClientConfig(storageEngine = "json", allowWrites = true, serverUrl = "http://127.0.0.1:1"),
            customStorage = MemoryStorage(initialStore),
        )
        try {
            // Batch clear must skip s-old (covered by 2026-11-30..2026-12-06 statement) and only clear s-recent
            val cleared = repo.markAllUnpaidShiftsCleared()
            assertEquals(1, cleared)
            assertTrue(repo.store.shifts.first { it.id == "s-old" }.payouts.isEmpty())
            assertEquals(12_000L, repo.store.shifts.first { it.id == "s-recent" }.payouts.sumOf { it.c })

            // Live shift wrapped up with trimmed end time + markSettled = true has zero unpaid remainder
            repo.startLive()
            val start = assertNotNull(repo.live).start
            repo.addLivePassThroughToll(350L)
            assertEquals(350L, repo.live?.tollPassThroughCents)

            val saved = assertNotNull(
                repo.endLive(
                    now = start + 3 * 3_600_000L,
                    overrideGrossCents = 15_000L,
                    extraCents = 350L,
                    reimbursedTolls = true,
                    overrideBreakMinutes = 30,
                    markSettled = true,
                ),
            )
            assertEquals(30, saved.breakMinutes)
            assertEquals(2.5, saved.hours, 0.01)
            assertTrue(saved.reimbursedTolls)
            assertEquals(15_000L, saved.payouts.sumOf { it.c })
        } finally {
            repo.close()
        }
    }
}
