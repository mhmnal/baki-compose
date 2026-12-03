package app.baki

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LogicIntegrationTest {
    private fun shift(
        id: String, date: String, hours: Double = 1.0, gross: Long = 10_000,
        km: Double = 100.0, odoStart: Double? = null, odoEnd: Double? = null,
        payouts: List<Payout> = emptyList(),
    ) = Shift(id = id, date = date, start = "09:00", hours = hours, km = km,
        odoStart = odoStart, odoEnd = odoEnd, gross = gross, payouts = payouts)

    private fun store(vararg shifts: Shift) = Store(shifts = shifts.toList(), settings = Settings(
        profit = Profit(fuelPrice = 0.0, kmPerLitre = 10.0, wearPerKm = 0.0,
            grabInsurance = 0.0, loanMonthly = 100.0, targetRate = 18.0),
    ))

    @Test fun operatingMetricsIncludesFixedOverheadButRawMetricsDoNot() {
        val s = store(shift("s1", "2026-11-10"))
        val raw = shiftMetrics(s.shifts.first(), s.settings.profit)
        val operating = operatingMetrics(s, s.shifts.first())
        assertEquals(raw.net, 100.0, 0.001)
        assertEquals(operating.net, 0.0, 0.001)
    }

    @Test fun weekCloseUsesEachShiftsOwnMonthForOverhead() {
        // The week 2025-12-01..12-07 or 2025-11-30..12-06 crosses a month boundary. Each month has one hour,
        // so each shift carries the full RM100 monthly overhead for its own month.
        val s = store(
            shift("nov", "2025-11-30", hours = 1.0, gross = 10_000),
            shift("dec", "2025-12-01", hours = 1.0, gross = 10_000),
        )
        val view = weekCloseView(s, "2025-11-30")
        assertEquals(0, view.recordedNet)
    }

    @Test fun exportUsesResolvedPayoutAndOdometerNet() {
        val s = store(shift("s1", "2026-11-10", km = 5.0, odoStart = 1_000.0, odoEnd = 1_100.0,
            payouts = listOf(Payout(4_000, 1L))))
        val csv = exportCsv(s)
        assertTrue(csv.contains(",100.0,40.0,"), csv)
        assertTrue(csv.contains("100.0"), csv)
    }

    @Test fun equalOdometerFallsBackToEnteredKm() {
        val s = shift("s1", "2026-11-10", km = 42.0, odoStart = 1_000.0, odoEnd = 1_000.0)
        assertEquals(42.0, shiftKm(s), 0.001)
    }

    @Test fun backupBehindShiftsIsNotReportedAsFresh() {
        val s = store(shift("s1", "2026-11-10"))
        val report = dataHealth(s, lastBackupAt = 1_800_000_000_000L,
            lastBackupEntries = 0, lastBackupShifts = 0, lastBackupStatements = 0,
            now = 1_800_000_000_000L, today = "2026-11-23")
        assertTrue(report.backupBehindEntries)
    }
}
