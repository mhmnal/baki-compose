package app.baki

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DeskWave2Test {

    @Test
    fun filterAuditWeeksSeparatesClosedAndOpenWeeksCleanly() {
        val store = Store(
            weekCloses = mapOf(
                "2026-12-07" to WeekClose("2026-12-07", 52_000, "2026-12-14", "2026-12-14T10:00:00Z"),
            ),
        )
        val all = listOf("2026-12-14", "2026-12-07", "2026-11-30")
        assertEquals(all, filterAuditWeeks(store, all, AuditWeekFilter.ALL))
        assertEquals(listOf("2026-12-07"), filterAuditWeeks(store, all, AuditWeekFilter.CLOSED))
        assertEquals(listOf("2026-12-14", "2026-11-30"), filterAuditWeeks(store, all, AuditWeekFilter.OPEN))
    }

    @Test
    fun deskOverviewIntelComputesReservedFundDeductionAndDriverRhythm() {
        val store = Store(
            shifts = listOf(
                Shift(id = "s1", date = "2026-12-15", start = "08:00", hours = 5.0, km = 90.0, gross = 18_000, updated = "2026-12-15T13:00:00Z"),
                Shift(id = "s2", date = "2026-12-16", start = "08:00", hours = 5.0, km = 95.0, gross = 19_000, updated = "2026-12-16T13:00:00Z"),
                Shift(id = "s3", date = "2026-12-17", start = "08:00", hours = 5.0, km = 85.0, gross = 17_500, updated = "2026-12-17T13:00:00Z"),
            ),
            reserveTxns = listOf(
                ReserveTxn(id = "tx1", fund = "fund-tyres", amount = 25_000, date = "2026-12-10", updated = "2026-12-10T10:00:00Z"),
            ),
            settings = Settings(
                deductReservesFromSafeToSpend = true,
                reservedFunds = listOf(
                    ReservedFund(id = "fund-tyres", name = "Tyres", mode = FUND_MODE_SINKING, targetCents = 80_000, updated = "2026-12-10T10:00:00Z"),
                    ReservedFund(id = "env-food", name = "Food cap", mode = FUND_MODE_MONTHLY_CAP, linkedCats = listOf("food"), targetCents = 30_000, updated = "2026-12-10T10:00:00Z"),
                ),
            ),
        )
        val intel = computeDeskOverviewIntel(store, month = "2026-12", today = "2026-12-21")
        assertEquals(2, intel.reservedBalances.size)
        // Only sinking/auto_km funds deduct from Safe to Spend; monthly_cap does not double-deduct.
        assertEquals(25_000L, intel.reservedSavingsCents)
        assertEquals(25_000L, intel.reservedDeductionCents)
        assertNotNull(intel.rhythmHeadline)
        assertTrue(intel.rhythmHeadline!!.contains("morning", ignoreCase = true))

        val optOut = computeDeskOverviewIntel(
            store.copy(settings = store.settings.copy(deductReservesFromSafeToSpend = false)),
            month = "2026-12",
            today = "2026-12-21",
        )
        assertEquals(25_000L, optOut.reservedSavingsCents)
        assertEquals(0L, optOut.reservedDeductionCents)
    }

    @Test
    fun deskFontScaleClampsAndPersistsInClientConfig() {
        assertEquals(1.0f, clampDeskFontScale(1.0f))
        assertEquals(1.15f, clampDeskFontScale(1.15f))
        assertEquals(1.40f, clampDeskFontScale(9.0f))
        assertEquals(0.90f, clampDeskFontScale(0.1f))
        assertEquals("100%", deskFontScaleLabel(1.0f))
        assertEquals("115%", deskFontScaleLabel(1.15f))
        assertEquals("130%", deskFontScaleLabel(1.30f))

        val cfg = ClientConfig(deskFontScale = 1.15f)
        val json = BakiJson.encodeToString(ClientConfig.serializer(), cfg)
        assertEquals(cfg, BakiJson.decodeFromString(ClientConfig.serializer(), json))
    }
}
