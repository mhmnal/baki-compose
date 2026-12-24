package app.baki

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TodayHeroStateTest {

    @Test
    fun offDutySpendDayIsCalmWithUnsignedAmountAndCashCushion() {
        val state = computeTodayHeroState(
            day = "2026-12-24",
            today = "2026-12-24",
            totals = Totals(income = 0L, expense = 2300L, entryCount = 2, shiftCount = 0),
            hasShifts = false,
            liveActive = false,
            livePaused = false,
            targetCents = 0L,
            operatingNetCents = 0L,
            anchoredCashCents = 58592L,
        )
        assertTrue(state.isOffDutySpend)
        assertEquals("spent today", state.sectionLabel)
        assertEquals("Spent today", state.compactLabel)
        assertEquals(2300L, state.displayCents)
        assertEquals(BloomMood.NORMAL, state.mood)
        assertEquals("Cash on hand · RM 585.92", state.cushionCaption)
    }

    @Test
    fun pastOffDutySpendDayUsesDatedSpentLabelAndCalmMood() {
        val state = computeTodayHeroState(
            day = "2026-12-20",
            today = "2026-12-24",
            totals = Totals(income = 0L, expense = 1550L, entryCount = 1, shiftCount = 0),
            hasShifts = false,
            liveActive = false,
            livePaused = false,
            targetCents = 0L,
            operatingNetCents = 0L,
            anchoredCashCents = 58592L,
        )
        assertTrue(state.isOffDutySpend)
        assertTrue(state.sectionLabel.startsWith("spent · "))
        assertEquals(1550L, state.displayCents)
        assertEquals(BloomMood.NORMAL, state.mood)
    }

    @Test
    fun blankMorningStaysCalmTodaysTake() {
        val state = computeTodayHeroState(
            day = "2026-12-24",
            today = "2026-12-24",
            totals = Totals(income = 0L, expense = 0L, entryCount = 0, shiftCount = 0),
            hasShifts = false,
            liveActive = false,
            livePaused = false,
            targetCents = 0L,
            operatingNetCents = 0L,
            anchoredCashCents = 58592L,
        )
        assertFalse(state.isOffDutySpend)
        assertEquals("today's take", state.sectionLabel)
        assertEquals(0L, state.displayCents)
        assertEquals(BloomMood.NORMAL, state.mood)
        assertNull(state.cushionCaption)
    }

    @Test
    fun profitableShiftWithPlannedBillOrFuelDoesNotTurnRed() {
        val state = computeTodayHeroState(
            day = "2026-12-24",
            today = "2026-12-24",
            totals = Totals(income = 8000L, expense = 9000L, entryCount = 2, shiftCount = 1),
            hasShifts = true,
            liveActive = false,
            livePaused = false,
            targetCents = 10000L,
            operatingNetCents = 6500L,
            anchoredCashCents = 58592L,
        )
        assertFalse(state.isOffDutySpend)
        assertEquals("today's take", state.sectionLabel)
        assertEquals(-1000L, state.displayCents)
        assertEquals(BloomMood.NORMAL, state.mood)
        assertNull(state.cushionCaption)
    }

    @Test
    fun actualShiftOperatingLossStillUsesNegativeMood() {
        val state = computeTodayHeroState(
            day = "2026-12-24",
            today = "2026-12-24",
            totals = Totals(income = 1000L, expense = 2500L, entryCount = 1, shiftCount = 1),
            hasShifts = true,
            liveActive = false,
            livePaused = false,
            targetCents = 5000L,
            operatingNetCents = -1200L,
            anchoredCashCents = 58592L,
        )
        assertFalse(state.isOffDutySpend)
        assertEquals(BloomMood.NEGATIVE, state.mood)
    }
}
