package app.baki

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CoPilotIntelligenceTest {

    @Test
    fun spatialHotspotsSeparatesFareYieldCellsFromWaitTraps() {
        val t0 = 1_797_400_000_000L
        val shift = Shift(
            id = "s-hot",
            date = "2026-12-16",
            start = "09:00",
            hours = 3.0,
            gross = 6_000L,
            payouts = listOf(
                Payout(1_800L, t0 + 10 * 60_000L),
                Payout(2_200L, t0 + 25 * 60_000L),
            ),
        )
        val route = ShiftRoute(
            shiftId = "s-hot",
            date = "2026-12-16",
            points = listOf(
                // Cluster A (KL Sentral): 2 fares land here
                RoutePoint(3.1340, 101.6860, t0 + 10 * 60_000L, speed = 4.0),
                RoutePoint(3.1342, 101.6861, t0 + 25 * 60_000L, speed = 3.0),
                // Cluster B (far away wait trap): 25 min stationary with 0 fares
                RoutePoint(3.1800, 101.7200, t0 + 40 * 60_000L, speed = 0.0),
                RoutePoint(3.1801, 101.7201, t0 + 65 * 60_000L, speed = 0.0),
            ),
        )
        val hotspots = buildSpatialHotspots(
            store = Store(shifts = listOf(shift)),
            routesByShiftId = mapOf("s-hot" to route),
            today = "2026-12-17",
            days = 30,
        )
        val yields = hotspots.filter { it.kind == HotspotKind.FARE_YIELD }
        val traps = hotspots.filter { it.kind == HotspotKind.WAIT_TRAP }
        assertEquals(1, yields.size)
        assertEquals(2, yields.first().fareCount)
        assertEquals(4_000L, yields.first().totalFareCents)
        assertEquals(1, traps.size)
        assertTrue(traps.first().waitMinutes >= 25)
    }

    @Test
    fun shiftDeadheadAndFatigueCurveComputeFromObservedPayoutTimestamps() {
        val tz = TimeZone.UTC
        val start1 = shiftStartMs(Shift(id = "s1", date = "2026-12-14", start = "08:00"), tz)
        val start2 = shiftStartMs(Shift(id = "s2", date = "2026-12-15", start = "08:00"), tz)

        val sh1 = Shift(
            id = "s1",
            date = "2026-12-14",
            start = "08:00",
            hours = 6.0,
            km = 90.0,
            gross = 14_000L,
            payouts = listOf(
                Payout(4_000L, start1 + 30 * 60_000L),      // Hr 1-2 strong
                Payout(4_000L, start1 + 90 * 60_000L),      // Hr 1-2 strong
                Payout(4_000L, start1 + 180 * 60_000L),     // Hr 3-4 solid
                Payout(2_000L, start1 + 300 * 60_000L),     // Hr 5+ tired drop
            ),
        )
        val sh2 = sh1.copy(
            id = "s2",
            date = "2026-12-15",
            payouts = listOf(
                Payout(4_500L, start2 + 40 * 60_000L),
                Payout(3_500L, start2 + 100 * 60_000L),
                Payout(4_000L, start2 + 190 * 60_000L),
                Payout(1_500L, start2 + 310 * 60_000L),
            ),
        )
        val route1 = ShiftRoute(
            shiftId = "s1",
            date = "2026-12-14",
            points = listOf(
                RoutePoint(3.1300, 101.6800, start1 + 30 * 60_000L, speed = 10.0),
                RoutePoint(3.1500, 101.6800, start1 + 90 * 60_000L, speed = 10.0), // ~2.2 km
                RoutePoint(3.1700, 101.6800, start1 + 180 * 60_000L, speed = 10.0), // ~2.2 km
                RoutePoint(3.1800, 101.6800, start1 + 300 * 60_000L, speed = 10.0), // ~1.1 km
            ),
        )

        val dh = assertNotNull(analyzeShiftDeadhead(sh1, route1))
        assertEquals(4, dh.fareCount)
        assertEquals(120, dh.longestDroughtMinutes)
        assertTrue(dh.totalEmptyKm > 4.0)

        val fatigue = assertNotNull(computeFatigueCurve(Store(shifts = listOf(sh1, sh2)), today = "2026-12-17", tz = tz))
        assertEquals(3, fatigue.bands.size)
        assertTrue((fatigue.fatigueDropPct ?: 0) >= 20, "Hr 5+ should show clear drop vs Hr 1-4")
    }

    @Test
    fun coverSpilloverAuditDetectsShortPast24hRenewalAndDataHealthCatchesMismatch() {
        val tz = TimeZone.UTC
        // Shift 1 starts Dec 15 08:00 (paid until Dec 16 08:00).
        // Shift 2 starts Dec 16 05:00 and runs 3.5h -> ends 08:30 (30m spillover past 08:00!).
        val s1 = Shift(id = "c1", date = "2026-12-15", start = "08:00", hours = 4.0, gross = 10_000L)
        val s2 = Shift(id = "c2", date = "2026-12-16", start = "05:00", hours = 3.5, gross = 9_000L)
        val store = Store(
            shifts = listOf(s1, s2),
            statements = mapOf(
                "2026-12-14" to Statement(
                    weekStart = "2026-12-14",
                    income = 500.0,
                    deductions = -100.0,
                    weekly = 400.0,
                    netGsfRate = 0.20,
                    incentives = 50.0,
                    tips = 25.0,
                    insuranceCount = 5, // mismatches app's 2 windows -> caught by DataHealth
                ),
            ),
        )
        val audit = assertNotNull(auditCoverSpillover(store, today = "2026-12-17", tz = tz))
        assertEquals(2, audit.totalWindows)
        assertEquals(1, audit.spillovers.size)
        assertEquals(30, audit.spillovers.first().extraMinutesPast24h)
        assertEquals(750L, audit.wastedCoverCents)

        val trends = assertNotNull(computeStatementTrends(store))
        assertEquals(20.0, trends.latestGsfRatePct, 0.1)
        assertEquals(15.0, trends.latestPromoSharePct, 0.1)

        val health = dataHealth(store, lastBackupAt = 1L, lastBackupEntries = 0, today = "2026-12-17")
        assertEquals(1, health.coverMismatches.size)
    }

    @Test
    fun vehicleRunwayComputesRealTrailingPaceRolling5FillKmlAndWearDrift() {
        val store = Store(
            settings = Settings(profit = Profit(fuelPrice = 2.0, wearPerKm = 0.09)),
            entries = listOf(
                Entry(id = "f1", date = "2026-11-20", type = "expense", cat = "fuel", amount = 5_000L, odo = 50_000),
                Entry(id = "f2", date = "2026-11-28", type = "expense", cat = "fuel", amount = 5_000L, odo = 50_300), // 12 km/L
                Entry(id = "f3", date = "2026-12-06", type = "expense", cat = "fuel", amount = 5_000L, odo = 50_650), // 14 km/L
                Entry(id = "f4", date = "2026-12-14", type = "expense", cat = "fuel", amount = 5_000L, odo = 51_000), // 14 km/L
                Entry(id = "m1", date = "2026-12-10", type = "expense", cat = "maintenance", amount = 18_000L),       // RM 180 over 1000 km = RM 0.18/km
            ),
        )
        val runway = computeVehicleRunway(store, today = "2026-12-17")
        assertTrue(!runway.isEstimatedPace)
        assertEquals(1000.0 / 24.0, runway.trailingKmPerDay, 1.0) // ~41.7 km/day over 24d
        assertNotNull(runway.rolling5FillKml)
        assertEquals(0.18, assertNotNull(runway.actualWearPerKm), 0.01)
        assertEquals(100, runway.wearDriftPct) // +100% vs RM 0.09/km

        // Tracker status uses real pace rather than hardcoded 120 km/day
        val oil = VehicleTracker(id = "oil", name = "Engine oil", kind = "km", targetKm = 52_000, intervalKm = 5_000)
        val (status, overdue) = vehicleTrackerStatus(oil, latestOdo = 51_000, today = "2026-12-17", kmPerDay = 50.0)
        assertTrue(!overdue)
        assertTrue(status.contains("1000 km left"))
        assertTrue(status.contains("~"))
    }
}
