package app.baki

import kotlin.test.Test
import kotlin.test.assertEquals

class ObligationsTimelineTest {
    @Test
    fun sortsBillsAndCommitmentsByHorizonAndDate() {
        val store = Store(
            bills = listOf(
                Bill(id = "b1", name = "Phone", amount = 5000, category = "bills", dueDay = 16),
                Bill(id = "b2", name = "Internet", amount = 9900, category = "bills", dueDay = 28),
                Bill(id = "b3", name = "Optional Car", amount = 30000, category = "bills", optional = true, dueDay = 15),
            ),
            commitments = listOf(
                Commitment(id = "c1", name = "Past Helmet", amount = 12000, dueDate = "2026-12-10"),
                Commitment(id = "c2", name = "Next Month Instalment", amount = 25000, dueDate = "2027-01-15"),
                Commitment(id = "c3", name = "Paid Item", amount = 8000, dueDate = "2026-12-15", paidAt = "2026-12-14"),
            ),
        )

        val timeline = buildObligationsTimeline(store, todayIso = "2026-12-14")
        assertEquals(listOf("Past Helmet", "Phone", "Internet", "Next Month Instalment"), timeline.map { it.name })
        assertEquals(
            listOf(
                ObligationHorizon.OVERDUE,
                ObligationHorizon.DUE_SOON,
                ObligationHorizon.THIS_MONTH,
                ObligationHorizon.UPCOMING,
            ),
            timeline.map { it.horizon },
        )
    }

    @Test
    fun buildsPaidObligationsForCurrentMonth() {
        val store = Store(
            entries = listOf(
                Entry(id = "e1", type = "expense", amount = 5200, cat = "bills", date = "2026-12-09"),
                Entry(id = "e2", type = "expense", amount = 12000, cat = "other", date = "2026-12-10"),
                Entry(id = "e3", type = "expense", amount = 4000, cat = "other", date = "2026-11-10"),
            ),
            bills = listOf(
                Bill(id = "b1", name = "Phone", amount = 5000, category = "bills", dueDay = 10),
                Bill(id = "b2", name = "Unpaid Wifi", amount = 9900, category = "bills", dueDay = 25),
            ),
            billPayments = listOf(
                BillPayment(billId = "b1", period = "2026-12", amount = 5200, entryId = "e1", paidAt = "2026-12-09"),
            ),
            commitments = listOf(
                Commitment(id = "c1", name = "Paid Helmet", amount = 12000, dueDate = "2026-12-10", paidAt = "2026-12-10", entryId = "e2"),
                Commitment(id = "c2", name = "Unpaid Gear", amount = 8000, dueDate = "2026-12-20"),
                Commitment(id = "c3", name = "Old Paid", amount = 4000, dueDate = "2026-11-10", paidAt = "2026-11-10", entryId = "e3"),
            ),
        )
        val paid = buildPaidObligations(store, month = "2026-12")
        assertEquals(listOf("Phone", "Paid Helmet"), paid.map { it.name })
        assertEquals(listOf("Paid · RM 52.00", "Paid"), paid.map { it.paidLabel })
        assertEquals(listOf(ObligationKind.BILL, ObligationKind.COMMITMENT), paid.map { it.kind })
    }

    @Test
    fun generatesInstallmentScheduleWithMonthEndClamping() {
        val single = generateInstallmentSchedule("Service", 15000, "2026-12-15", 1, "maintenance")
        assertEquals(1, single.size)
        assertEquals("Service", single.first().name)
        assertEquals("2026-12-15", single.first().dueDate)

        val multi = generateInstallmentSchedule("Tyres", 12000, "2027-01-31", 3, "maintenance")
        assertEquals(listOf("Tyres (1/3)", "Tyres (2/3)", "Tyres (3/3)"), multi.map { it.name })
        assertEquals(listOf("2027-01-31", "2027-02-28", "2027-03-31"), multi.map { it.dueDate })

        val leap = generateInstallmentSchedule("Phone", 10000, "2028-01-31", 2, "other")
        assertEquals(listOf("2028-01-31", "2028-02-29"), leap.map { it.dueDate })
    }

    @Test
    fun computesDailyObligationPaceWithoutCountingFutureMonths() {
        val store = Store(
            bills = listOf(
                Bill(id = "b1", name = "Phone", amount = 5000, category = "bills", dueDay = 20),
            ),
            commitments = listOf(
                Commitment(id = "c1", name = "This Month", amount = 5000, dueDate = "2026-12-22"),
                Commitment(id = "c2", name = "Next Month", amount = 90000, dueDate = "2027-01-10"),
            ),
        )
        // Dec 14 -> 18 days remaining inclusive (14..31). 10000 / 18 = 555.55 -> ceil 556 cents
        val pace = dailyObligationPace(store, todayIso = "2026-12-14")
        assertEquals(10000L, pace.unpaidCents)
        assertEquals(18, pace.daysRemaining)
        assertEquals(556L, pace.perDayCents)
        assertEquals(true, pace.hasAnyMonthlyObligations)

        // When everything due this month is paid, unpaidCents == 0 but hasAnyMonthlyObligations stays true
        val paidStore = store.copy(
            entries = listOf(
                Entry(id = "e1", type = "expense", amount = 5000, cat = "bills", date = "2026-12-14"),
                Entry(id = "e2", type = "expense", amount = 5000, cat = "other", date = "2026-12-14"),
            ),
            billPayments = listOf(BillPayment("b1", "2026-12", 5000, "e1", "2026-12-14")),
            commitments = listOf(
                Commitment(id = "c1", name = "This Month", amount = 5000, dueDate = "2026-12-22", paidAt = "2026-12-14", entryId = "e2"),
            ),
        )
        val paidPace = dailyObligationPace(paidStore, todayIso = "2026-12-14")
        assertEquals(0L, paidPace.unpaidCents)
        assertEquals(0L, paidPace.perDayCents)
        assertEquals(true, paidPace.hasAnyMonthlyObligations)
    }

    @Test
    fun extractsDistinctRecentCategoryAmountsAndFormatsCompactRm() {
        val entries = listOf(
            Entry(id = "1", type = "expense", amount = 5000, cat = "fuel", date = "2026-12-10", loggedAt = "2026-12-10T08:00:00Z"),
            Entry(id = "2", type = "expense", amount = 3000, cat = "fuel", date = "2026-12-11", loggedAt = "2026-12-11T08:00:00Z"),
            Entry(id = "3", type = "expense", amount = 5000, cat = "fuel", date = "2026-12-12", loggedAt = "2026-12-12T08:00:00Z"),
            Entry(id = "4", type = "expense", amount = 1250, cat = "food", date = "2026-12-13", loggedAt = "2026-12-13T08:00:00Z"),
            Entry(id = "5", type = "expense", amount = 4500, cat = "fuel", date = "2026-12-14", loggedAt = "2026-12-14T08:00:00Z"),
            Entry(id = "6", type = "expense", amount = 2000, cat = "fuel", date = "2026-12-09", loggedAt = "2026-12-09T08:00:00Z"),
        )
        assertEquals(listOf(4500L, 5000L, 3000L), recentCategoryAmounts(entries, "expense", "fuel", limit = 3))
        assertEquals(listOf(1250L), recentCategoryAmounts(entries, "expense", "food", limit = 3))
        assertEquals(emptyList(), recentCategoryAmounts(entries, "income", "fuel", limit = 3))

        assertEquals("1,240", rmCompact(124000L))
        assertEquals("18.50", rmCompact(1850L))
        assertEquals("0", rmCompact(0L))
        assertEquals("−5", rmCompact(-500L))

        assertEquals(0, foodCapRemainingPct(1000L, 0L))
        assertEquals(0, foodCapRemainingPct(-500L, 2500L))
        assertEquals(26, foodCapRemainingPct(650L, 2500L))
        assertEquals(100, foodCapRemainingPct(3000L, 2500L))
    }

    @Test
    fun computesShiftGoalSplitRespectingRemainingCap() {
        val goals = listOf(
            SavingsGoal(id = "g1", name = "Car buffer", targetCents = 50000, savedCents = 48000, perShiftCents = 3000),
            SavingsGoal(id = "g2", name = "Phone fund", targetCents = 130000, savedCents = 10000, perShiftCents = 3000),
            SavingsGoal(id = "g3", name = "Done goal", targetCents = 10000, savedCents = 10000, perShiftCents = 2000),
            SavingsGoal(id = "g4", name = "Manual goal", targetCents = 20000, savedCents = 0, perShiftCents = 0),
        )
        val split = computeShiftGoalSplit(goals)
        assertEquals(2, split.count)
        assertEquals(5000L, split.totalCents) // 2000 capped + 3000 full
        assertEquals(listOf(50000L, 13000L, 10000L, 0L), split.updatedGoals.map { it.savedCents })

        val empty = computeShiftGoalSplit(emptyList())
        assertEquals(0, empty.count)
        assertEquals(0L, empty.totalCents)
    }

    @Test
    fun buildsUnifiedActivityItemsAcrossFiltersAndScopes() {
        val store = Store(
            shifts = listOf(
                Shift(id = "s1", date = "2026-12-14", start = "09:00", hours = 4.0, km = 60.0, gross = 12000, note = "Airport run"),
                Shift(id = "s2", date = "2026-11-20", start = "18:00", hours = 3.0, km = 40.0, gross = 9000, note = "Old shift"),
            ),
            entries = listOf(
                Entry(id = "e1", type = "expense", amount = 3500, cat = "fuel", date = "2026-12-14", note = "Petronas"),
                Entry(id = "e2", type = "income", amount = 5000, cat = "bonus", date = "2026-12-13", note = "Quest bonus"),
                Entry(id = "e3", type = "expense", amount = 8000, cat = "maintenance", date = "2026-11-15", note = "Oil change"),
            ),
        )
        val decAll = buildActivityItems(store, month = "2026-12", allTime = false, filter = ActivityFilter.ALL)
        assertEquals(3, decAll.size)

        val decShifts = buildActivityItems(store, month = "2026-12", allTime = false, filter = ActivityFilter.SHIFTS)
        assertEquals(1, decShifts.size)

        val allTimeShifts = buildActivityItems(store, month = "2026-12", allTime = true, filter = ActivityFilter.SHIFTS)
        assertEquals(2, allTimeShifts.size)

        val allTimeSearch = buildActivityItems(store, month = "2026-12", allTime = true, filter = ActivityFilter.ALL, query = "oil")
        assertEquals(1, allTimeSearch.size)
        assertEquals("e3", (allTimeSearch.first() as ActivityItem.EntryRow).entry.id)

        val decIncome = buildActivityItems(store, month = "2026-12", allTime = false, filter = ActivityFilter.INCOME)
        assertEquals(1, decIncome.size)
    }

    @Test
    fun computesUnpaidPayoutReassuranceAndMergedTodayBillsStrip() {
        assertEquals(null, unpaidPayoutReassurance(safeToSpendCents = 5000L, unpaidCents = 19000L))
        assertEquals(null, unpaidPayoutReassurance(safeToSpendCents = -25000L, unpaidCents = 19000L))
        assertEquals(
            "RM 190 in unpaid Grab payouts covers this",
            unpaidPayoutReassurance(safeToSpendCents = -4500L, unpaidCents = 19000L),
        )

        val pace = DailyObligationPace(unpaidCents = 10000L, daysRemaining = 17, perDayCents = 600L, hasAnyMonthlyObligations = true)
        val phoneBill = Bill(id = "b1", name = "Phone", amount = 5000L, category = "bills", dueDay = 16)
        assertEquals(
            "Phone due in 2d · RM 100 left · ~RM 6/day",
            todayBillsStripText(pace, phoneBill, 2),
        )
        assertEquals(
            "RM 100 left in bills · ~RM 6/day across 17d",
            todayBillsStripText(pace, null, null),
        )
        assertEquals(
            "All bills covered this month",
            todayBillsStripText(DailyObligationPace(0L, 17, 0L, true), null, null),
        )
        assertEquals(
            null,
            todayBillsStripText(DailyObligationPace(0L, 17, 0L, false), null, null),
        )
    }

    @Test
    fun coverAnchorAlignsExpiryEarlierThanDelayedShiftStart() {
        val tz = kotlinx.datetime.TimeZone.UTC
        val day1Online0800 = shiftStartMs(Shift(id = "a", date = "2026-12-15", start = "08:00"), tz)
        val day1Shift0845 = Shift(id = "s1", date = "2026-12-15", start = "08:45", hours = 4.0, km = 60.0, gross = 12000)

        // Case 1: Driver went online at 08:00, no shift logged yet -> covered until 08:00 next day
        val preShiftStore = Store(settings = Settings(coverAnchorMs = day1Online0800))
        assertEquals(day1Online0800 + DAY_MS, coverPaidUntil(preShiftStore, tz))

        // Case 2: Driver went online at 08:00, started shift at 08:45 -> earlier 08:00 + 24h wins!
        val delayedShiftStore = Store(
            shifts = listOf(day1Shift0845),
            settings = Settings(coverAnchorMs = day1Online0800),
        )
        assertEquals(day1Online0800 + DAY_MS, coverPaidUntil(delayedShiftStore, tz))

        // Case 3: Next day shift at 08:15 (after 08:00 anchor expired) -> new shift supersedes old anchor
        val day2Shift0815 = Shift(id = "s2", date = "2026-12-16", start = "08:15", hours = 2.0, km = 30.0, gross = 6000)
        val nextDayStore = Store(
            shifts = listOf(day1Shift0845, day2Shift0815),
            settings = Settings(coverAnchorMs = day1Online0800),
        )
        assertEquals(shiftStartMs(day2Shift0815, tz) + DAY_MS, coverPaidUntil(nextDayStore, tz))

        // resolveCoverAnchorMs: typing "23:45" at 00:30 resolves to yesterday 23:45
        val now0030 = shiftStartMs(Shift(id = "t", date = "2026-12-16", start = "00:30"), tz)
        val resolved = resolveCoverAnchorMs("23:45", nowMs = now0030, tz = tz)
        assertEquals(shiftStartMs(Shift(id = "y", date = "2026-12-15", start = "23:45"), tz), resolved)
    }
}
