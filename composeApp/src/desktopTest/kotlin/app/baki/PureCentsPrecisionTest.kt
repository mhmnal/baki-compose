package app.baki

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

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
    fun statementCentAccessorsConvertWireDoublesWithoutFloatDrift() {
        val st = Statement(
            weekStart = "2026-12-14",
            income = 812.40,
            deductions = 45.30,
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
        )
        assertEquals(81_240L, st.incomeCents)
        assertEquals(4_530L, st.deductionsCents)
        assertEquals(76_710L, st.weeklyCents)
        assertEquals(st.incomeCents - st.deductionsCents, st.weeklyCents)
        assertEquals(st.transportNetCents + st.deliveryNetCents, st.weeklyCents)
        assertEquals(1_450L, st.pickupFaresCents)
        assertEquals(68_540L, st.tripFaresCents)
        assertEquals(1_210L, st.otherIncomeCents)
        assertEquals(895L, st.otherPaymentsCents)
        assertEquals(4_500L, st.incentivesCents)
        assertEquals(1_855L, st.tipsCents)
        assertEquals(14_285L, st.netGsfCents)
        assertEquals(1_500L, st.deliveryIncentiveCents)
    }
}
