package app.baki

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Wave34ParityTest {
    @Test
    fun earlyMonthOverheadGuardrailPreventsSpikeInCurrentMonth() {
        val thisMonth = todayIso().take(7)
        val firstDay = "$thisMonth-01"
        val store = Store(
            shifts = listOf(Shift(id = "s1", date = firstDay, start = "09:00", hours = 2.0, km = 20.0, gross = 10_000)),
            settings = Settings(
                profit = Profit(
                    fuelPrice = 0.0,
                    kmPerLitre = 10.0,
                    wearPerKm = 0.0,
                    grabInsurance = 0.0,
                    loanMonthly = 1_000.0,
                    roadTaxYearly = 0.0,
                    carInsuranceYearly = 0.0,
                ),
            ),
        )
        val rate = overheadPerHour(store, thisMonth)
        // 2h driven in current month is below the 20h floor, so overheadPerHour <= 1000 / 20 = 50.0
        assertTrue(rate <= 50.001, "Expected guardrail rate <= 50.0, got $rate")
    }

    @Test
    fun extendedCsvIncludesIncentiveTollsCoverFuelWearAndOdo() {
        val store = Store(
            shifts = listOf(
                Shift(
                    id = "s1",
                    date = "2026-11-10",
                    start = "08:00",
                    hours = 4.0,
                    km = 80.0,
                    gross = 12_000,
                    incentive = 1_500,
                    extra = 600,
                    reimbursedTolls = true,
                    grabFee = 200,
                    odoStart = 10_000.0,
                    odoEnd = 10_080.0,
                    note = "Morning run",
                ),
            ),
        )
        val csv = exportCsv(store)
        val header = csv.lines().first()
        assertTrue(header.contains("incentive_rm,tolls_rm,tolls_reimbursed,grab_fee_rm,fuel_est_rm,wear_est_rm,odo_start,odo_end,overhead_rm"), header)
        val row = csv.lines()[1]
        assertTrue(row.contains(",15.00,6.00,true,2.00,"), row)
        assertTrue(row.contains(",10000.0,10080.0,"), row)
    }

    @Test
    fun annualCsvAndStatementHtmlIncludeOverheadAndCostBreakdown() {
        val store = Store(
            shifts = listOf(
                Shift(id = "s1", date = "2026-11-10", start = "08:00", hours = 4.0, km = 80.0, gross = 12_000),
            ),
            entries = listOf(
                Entry(id = "e1", date = "2026-11-10", type = "expense", cat = "fuel", amount = 3_500),
            ),
            settings = Settings(cats = Cats(catsOut = listOf(Cat("fuel", "Fuel", "gas")))),
        )
        val aCsv = annualCsv(store, 2026)
        assertTrue(aCsv.lines().first().endsWith(",overhead_rm"), aCsv.lines().first())
        val html = statementHtml(store, "2026-11")
        assertTrue(html.contains("SHIFT COST BREAKDOWN"), html)
        assertTrue(html.contains("SPEND BY CATEGORY"), html)
        assertTrue(html.contains("tabular-nums"), html)
    }

    @Test
    fun monthCostScopesToSelectedMonth() {
        val store = Store(
            shifts = listOf(
                Shift(id = "s1", date = "2026-10-10", start = "08:00", hours = 4.0, km = 100.0, gross = 10_000),
                Shift(id = "s2", date = "2026-11-10", start = "08:00", hours = 4.0, km = 50.0, gross = 8_000),
            ),
            entries = listOf(
                Entry(id = "e1", date = "2026-10-12", type = "expense", cat = "fuel", amount = 4_000),
            ),
        )
        val oct = monthCost(store, "2026-10")
        val nov = monthCost(store, "2026-11")
        assertTrue(oct.km > nov.km, "Expected 2026-10 km (${oct.km}) > 2026-11 km (${nov.km})")
        assertTrue(oct.running > nov.running, "Expected running cost scoped to month")
    }

    @Test
    fun statementHtmlUsesHumanCategoryLabel() {
        val store = Store(
            entries = listOf(Entry(id = "e1", date = "2026-11-10", type = "expense", cat = "fuel", amount = 3_500)),
            settings = Settings(cats = Cats(catsOut = listOf(Cat("fuel", "Petrol & RON95", "gas")))),
        )
        val html = statementHtml(store, "2026-11")
        assertTrue(html.contains("Petrol &amp; RON95"), html)
    }

    @Test
    fun entryLegacyReceiptJsonStillDecodesCleanly() {
        val raw = """{"v":4,"entries":[{"id":"e1","date":"2026-11-10","amount":500,"receipt":"legacy-b64"}],"shifts":[],"settings":{"profit":{}}}"""
        val decoded = BakiJson.decodeFromString<Store>(raw)
        assertEquals(500L, decoded.entries.single().amount)
    }
}
