package app.baki

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WeekCloseTest {
    @Test
    fun weekCloseUsesMondayToSundayAndRecordedPayouts() {
        val shift = Shift(
            id = "shift-week-close",
            date = "2026-11-16",
            start = "09:00",
            hours = 2.0,
            km = 20.0,
            gross = 10_000,
            payouts = listOf(Payout(5_000, 1)),
        )
        val store = Store(
            shifts = listOf(shift),
            statements = mapOf(
                "2026-11-16" to Statement(
                    weekStart = "2026-11-16",
                    rangeText = "16–22 Nov",
                    income = 100.0,
                    deductions = -10.0,
                    weekly = 90.0,
                    insuranceCount = 2,
                ),
            ),
        )
        val view = weekCloseView(store, "2026-11-16")
        assertEquals("2026-11-22", view.weekEnd)
        assertEquals(1, view.shiftCount)
        assertEquals(10_000, view.recordedGross)
        assertEquals(5_000, view.recordedPayouts)
        assertEquals(5_000, view.received)
        assertEquals(0, view.payoutVariance)
        assertEquals(5_000 - 9_000, view.cashVariance)
        assertTrue(view.hasActivity)
        assertTrue(!view.isClosed)

        val options = weekOptions(store, "2026-11-20")
        assertTrue(options.any { it.weekStart == "2026-11-16" && it.shiftCount == 1 && it.hasStatement })
        assertTrue(options.any { it.weekStart == weekStartOf("2026-11-20") })

        // Week closes must survive the backup JSON round-trip.
        val closed = store.copy(
            weekCloses = mapOf("2026-11-16" to WeekClose("2026-11-16", 5_000, "2026-11-20T10:00:00Z", "2026-11-20T10:00:00Z")),
        )
        val encoded = BakiJson.encodeToString(Store.serializer(), closed)
        val decoded = BakiJson.decodeFromString(Store.serializer(), encoded)
        assertEquals(5_000, decoded.weekCloses["2026-11-16"]?.receivedCents)
    }

    @Test
    fun weekCloseAndStatementCheckIncludeStandaloneEarningsAndAutoPostedExtrasWithoutDoubleCounting() {
        val week = "2026-12-07"
        val st = Statement(
            weekStart = week,
            rangeText = "7–13 Dec",
            income = 900.0,
            deductions = -37.5,
            weekly = 862.5,
            transportNet = 850.0,
            incentives = 35.0,
            tips = 12.0,
            otherPayments = 3.0,
            insuranceCount = 5,
        )
        val shift = Shift(
            id = "s-dec7",
            date = "2026-12-07",
            start = "08:00",
            hours = 6.0,
            km = 120.0,
            gross = 80_000,
            incentive = 1_000,
        )
        val standaloneJob = Entry(id = "e-job", date = "2026-12-09", type = "income", cat = "earnings", amount = 5_000)
        val nonDriving = Entry(id = "e-other", date = "2026-12-08", type = "income", cat = "otherin", amount = 20_000)
        val base = Store(
            shifts = listOf(shift),
            entries = listOf(standaloneJob, nonDriving),
            statements = mapOf(week to st),
        )
        val store = postStatementIncome(base, st, "2026-12-14T00:00:00Z")

        val view = weekCloseView(store, week)
        assertEquals(81_000L, view.recordedGross)
        assertEquals(5_000L, view.standaloneEarnings)
        assertEquals(1, view.standaloneEarningsCount)
        // 35.00 - 10.00 (shift incentive) + 12.00 tips + 3.00 otherPayments = 40.00
        assertEquals(4_000L, view.statementAutoIncome)
        assertEquals(90_000L, view.reconciledGross)
        assertEquals(0L, view.grossGap)

        val check = statementCheck(store, st)
        assertEquals(81_000L, check.loggedGross)
        assertEquals(5_000L, check.standaloneEarnings)
        assertEquals(1, check.standaloneCount)
        assertEquals(4_000L, check.statementAutoIncome)
        assertEquals(90_000L, check.totalLoggedGross)
    }
}
