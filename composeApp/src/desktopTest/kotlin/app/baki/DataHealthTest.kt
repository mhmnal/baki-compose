package app.baki

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DataHealthTest {
    @Test
    fun reportFindsIncompleteRecordsWithoutJudgingThem() {
        val day = "2026-11-23"
        val lastWeekDay = "2026-11-18"
        val shift = Shift(
            id = "s1", date = lastWeekDay, start = "09:00", hours = 2.0, km = 20.0,
            gross = 10_000, updated = "2026-11-18T09:00:00",
        )
        val bill = Bill(id = "b1", name = "Phone", amount = 5_000, category = "phone")
        val inactive = BillPayment("b1", "2026-11", 5_000, "e1", day, day, active = false)
        val store = Store(
            entries = listOf(
                Entry(id = "f1", date = day, type = "expense", cat = "fuel", amount = 4_000),
                Entry(id = "f2", date = day, type = "expense", cat = "fuel", amount = 4_500),
            ),
            shifts = listOf(shift),
            bills = listOf(bill, bill.copy(id = "goal", name = "Optional goal", optional = true)),
            billPayments = listOf(inactive),
        )
        val report = dataHealth(
            store = store,
            lastBackupAt = null,
            lastBackupEntries = 0,
            now = 1_800_000_000_000L,
            today = day,
        )
        assertEquals(1, report.payoutGaps.size)
        assertEquals(10_000L, report.payoutGapTotal)
        assertEquals(1, report.missingDueBills.size)
        assertEquals("Phone", report.missingDueBills.first().name)
        assertEquals(1, report.inactiveBills.size)
        assertEquals(0, report.odometerFills)
        assertEquals(2, report.fuelFills)
        assertTrue(report.needsOdometer)
        assertTrue(report.backupStale)
        assertNull(report.openWeek)
        assertTrue(report.hasIssues)

        // When server sync is configured, local phone Downloads backup staleness is suppressed.
        val syncedReport = dataHealth(
            store = store,
            lastBackupAt = null,
            lastBackupEntries = 0,
            now = 1_800_000_000_000L,
            today = day,
            serverSyncConfigured = true,
        )
        assertFalse(syncedReport.backupStale)
    }

    @Test
    fun activeLinkSupersedesInactiveHistory() {
        val bill = Bill(id = "b1", name = "Phone", amount = 5_000, category = "phone", dueDay = 7)
        val store = Store(
            bills = listOf(bill),
            billPayments = listOf(
                BillPayment("b1", "2026-11", 5_000, "e1", "2026-11-20", "2026-11-20", active = true),
                BillPayment("b1", "2026-12", 5_000, "e2", "2026-11-21", "2026-11-21", active = false),
            ),
        )
        val report = dataHealth(store, lastBackupAt = 1_800_000_000_000L, lastBackupEntries = 0, now = 1_800_000_000_000L, today = "2026-11-23")
        assertEquals(0, report.inactiveBills.size)
    }

    @Test
    fun cleanReportHasNoIssues() {
        val report = dataHealth(Store(), lastBackupAt = 1_800_000_000_000L, lastBackupEntries = 0, now = 1_800_000_000_000L, today = "2026-11-23")
        assertFalse(report.hasIssues)
        assertEquals(0, report.issueCount)
    }

    @Test
    fun missingBackupFileNeverReportsARecentAge() {
        val now = 1_800_000_000_000L
        val twoDaysAgo = now - 2 * 86_400_000L
        // The export was moved off-device: the timestamp survives, the file does not.
        val report = dataHealth(
            store = Store(),
            lastBackupAt = twoDaysAgo,
            lastBackupEntries = 0,
            now = now,
            today = "2026-11-23",
            portableBackupExists = false,
        )
        assertTrue(report.backupFileMissing)
        assertNull(report.backupAgeDays)
        assertTrue(report.backupStale)
        assertTrue(report.hasIssues)
    }

    @Test
    fun presentBackupFileReportsItsAge() {
        val now = 1_800_000_000_000L
        val report = dataHealth(
            store = Store(),
            lastBackupAt = now - 3 * 86_400_000L,
            lastBackupEntries = 0,
            now = now,
            today = "2026-11-23",
            portableBackupExists = true,
        )
        assertFalse(report.backupFileMissing)
        assertEquals(3L, report.backupAgeDays)
        assertFalse(report.backupStale)
    }
}
