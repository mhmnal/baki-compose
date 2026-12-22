package app.baki

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PureCentsPrecisionTest {

    @Test
    fun shiftMetricsSatisfiesExactIntegerCentAccountingIdentity() {
        val cfg = Profit(fuelPrice = 1.99, kmPerLitre = 13.2, wearPerKm = 0.09, grabInsurance = 7.50)
        val shift = Shift(
            id = "sh-exact",
            date = "2026-12-21",
            start = "08:00",
            hours = 5.5,
            km = 113.7,
            gross = 18_435L,
            incentive = 2_000L,
            extra = 1_180L,
            reimbursedTolls = false,
            grabFee = 750L,
        )
        val m = shiftMetrics(shift, cfg, overheadPerHour = 4.25)
        assertEquals(20_435L, m.grossCents)
        assertEquals(1_180L, m.extraCostCents)
        assertEquals(750L, m.grabFeeCents)
        assertEquals(m.fuelCents + m.wearCents, m.runningCents)
        assertEquals(
            m.grossCents - m.runningCents - m.extraCostCents - m.grabFeeCents - m.overheadCents,
            m.netCents,
            "Integer-cent shift net must satisfy exact accounting identity without float drift",
        )
        assertNotNull(m.netPerHourCents)

        val reimbursed = shiftMetrics(shift.copy(reimbursedTolls = true), cfg, overheadPerHour = 4.25)
        assertEquals(0L, reimbursed.extraCostCents)
        assertEquals(m.netCents + 1_180L, reimbursed.netCents)
    }

    @Test
    fun statementCentAccessorsMatchGrabNegativeDeductionConvention() {
        // Real Grab weekly PDFs store deductions as a negative figure (income + deductions == weekly).
        val st = Statement(
            weekStart = "2026-12-14",
            income = 812.40,
            deductions = -45.30,
            weekly = 767.10,
            transportNet = 699.90,
            deliveryNet = 67.20,
            pickupFares = 14.50,
            tripFares = 685.40,
            otherIncome = 12.10,
            otherPayments = 8.95,
            incentives = 45.00,
            tips = 18.55,
            netGsf = 142.85,
            deliveryIncentive = 15.00,
            consistent = true,
        )
        assertEquals(81_240L, st.incomeCents)
        assertEquals(-4_530L, st.deductionsCents)
        assertEquals(76_710L, st.weeklyCents)
        assertEquals(st.incomeCents + st.deductionsCents, st.weeklyCents)
        assertEquals(st.transportNetCents + st.deliveryNetCents, st.weeklyCents)
        assertEquals(1_450L, st.pickupFaresCents)
        assertEquals(68_540L, st.tripFaresCents)
        assertEquals(1_210L, st.otherIncomeCents)
        assertEquals(895L, st.otherPaymentsCents)
        assertEquals(4_500L, st.incentivesCents)
        assertEquals(1_855L, st.tipsCents)
        assertEquals(14_285L, st.netGsfCents)
        assertEquals(1_500L, st.deliveryIncentiveCents)

        val parsed = StatementParse.parse(
            """
            14 Disember, 2026 - 20 Disember, 2026
            Jumlah Pendapatan RM 812.40
            Jumlah Penolakan -RM 45.30
            Jumlah Mingguan RM 767.10
            Insentif RM 45.00
            Tip RM 18.55
            Bayaran lain-lain RM 8.95
            """.trimIndent(),
        )
        assertNotNull(parsed)
        assertTrue(parsed.consistent)
        assertEquals(81_240L, parsed.incomeCents)
        assertEquals(-4_530L, parsed.deductionsCents)
        assertEquals(76_710L, parsed.weeklyCents)
        assertEquals(parsed.incomeCents + parsed.deductionsCents, parsed.weeklyCents)
        assertEquals(4_500L, parsed.incentivesCents)
        assertEquals(1_855L, parsed.tipsCents)
        assertEquals(895L, parsed.otherPaymentsCents)
    }

    @Test
    fun aggregateCallersAgreeOnExactIntegerCentTotalsAcrossMultiShiftWeek() {
        val cfg = Profit(
            fuelPrice = 1.99,
            kmPerLitre = 13.7,
            wearPerKm = 0.09,
            grabInsurance = 7.50,
            loanMonthly = 650.0,
        )
        val shifts = (0 until 7).map { i ->
            Shift(
                id = "sh-$i",
                date = "2026-12-${14 + i}",
                start = "09:00",
                hours = 4.3,
                km = 87.3,
                gross = 14_375L + i * 111L,
                incentive = 350L,
                extra = 420L,
                grabFee = 750L,
            )
        }
        val st = Statement(
            weekStart = "2026-12-14",
            income = 1120.50,
            deductions = -52.50,
            weekly = 1068.00,
            incentives = 40.00,
            tips = 12.35,
            otherPayments = 7.65,
        )
        val baseStore = Store(
            settings = Settings(profit = cfg),
            shifts = shifts,
            statements = mapOf("2026-12-14" to st),
        )
        val store = postStatementIncome(baseStore, st, now = "2026-12-21T00:00:00Z")

        val expectedNet = shifts.sumOf { operatingMetrics(store, it).netCents }
        val expectedFuel = shifts.sumOf { shiftMetrics(it, cfg).fuelCents }
        val expectedWear = shifts.sumOf { shiftMetrics(it, cfg).wearCents }

        assertEquals(expectedNet, monthOperating(store, "2026-12").net)
        assertEquals(expectedNet, cashTruth(store, "2026-12").operatingNet)
        assertEquals(expectedNet, weeklyReview(store, "2026-12-14")!!.net)
        assertEquals(expectedNet, weekCloseView(store, "2026-12-14").recordedNet)

        val funds = fundStats(store, "2026-12")
        assertEquals(expectedFuel, funds.fuel.accruedCents)
        assertEquals(expectedWear, funds.wear.accruedCents)
        assertEquals(expectedFuel, funds.fuel.balanceCents)
        assertEquals(expectedWear, funds.wear.balanceCents)

        // Statement auto-postings use exact integer cents (incentives 40.00 - 7*3.50 = 15.50 -> 1550c).
        assertEquals(1_550L, store.entries.first { it.id == "statement-auto-2026-12-14-incentive" }.amount)
        assertEquals(1_235L, store.entries.first { it.id == "statement-auto-2026-12-14-tips" }.amount)
        assertEquals(765L, store.entries.first { it.id == "statement-auto-2026-12-14-other" }.amount)
    }
}
