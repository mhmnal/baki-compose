package app.baki

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class StatementParseTest {

    private fun sample(): String =
        StatementParseTest::class.java.classLoader.getResourceAsStream("statement-w44.txt")
            ?.bufferedReader()?.readText() ?: error("missing statement-w44.txt")

    @Test
    fun readsTheRealGrabStatement() {
        val st = assertNotNull(StatementParse.parse(sample()), "parser rejected a real statement")
        assertEquals("2026-10-26", st.weekStart)
        assertEquals(507.34, st.income, 0.001)
        assertEquals(-37.50, st.deductions, 0.001)
        assertEquals(469.84, st.weekly, 0.001)
        assertEquals(488.70, st.transportNet, 0.001)
        assertEquals(101.20, st.pickupFares, 0.001)
        assertEquals(381.50, st.tripFares, 0.001)
        assertEquals(6.00, st.otherIncome, 0.001)
        assertEquals(16.64, st.incentives, 0.001)
        assertEquals(2.00, st.tips, 0.001)
        // five daily charges: three "Grab Daily E-hailing Insurance" + two "ZTM ... DEDUCT"
        assertEquals(5, st.insuranceCount)
        assertTrue(st.consistent, "income + deductions must equal the weekly payout")
    }

    @Test
    fun gsfMetadataRoundTripsWithoutChangingPayout() {
        val st = Statement(
            weekStart = "2026-11-16",
            income = 417.70,
            deductions = -30.00,
            weekly = 387.70,
            incentives = 16.80,
            tips = 4.00,
            netGsf = 101.71,
            netGsfRate = 19.9,
            deliveryIncentive = 1.50,
        )
        val encoded = BakiJson.encodeToString(Statement.serializer(), st)
        val decoded = BakiJson.decodeFromString(Statement.serializer(), encoded)
        assertEquals(387.70, decoded.weekly, 0.001)
        assertEquals(101.71, decoded.netGsf, 0.001)
        assertEquals(19.9, decoded.netGsfRate, 0.001)
        assertEquals(1.50, decoded.deliveryIncentive, 0.001)
        assertEquals(16.80, decoded.incentives, 0.001)
        assertEquals(4.00, decoded.tips, 0.001)
    }

    @Test
    fun rejectsTextThatIsNotAStatement() {
        assertEquals(null, StatementParse.parse("hello, this is a receipt for nasi lemak RM 5.00"))
    }

    @Test
    fun parsesUnsortedSplitColumnGrabLayoutWithDeliveryNetAndOtherPayments() {
        val unsortedText = """
            Jumlah
            520.40
            90.10
            420.30
            10.00
            14.50
            0.00
            14.50
            0.00
            0.00
            0.00
            45.25
            12.00
            3.00
            -30.00
            595.15
            -30.00
            RM565.15
            Butiran pendapatan
            Penerangan
            Pendapatan bersih pengangkutan
            Tambang pengambilan
            Tambang perjalanan
            Pendapatan lain
            Pendapatan bersih penghantaran
            Pendapatan asas makanan
            Pendapatan asas Express
            Bonus add-on express
            Komisen
            Pelarasan Pendapatan
            Insentif
            Tip
            Bayaran lain-lain
            Pelarasan
            Jumlah Pendapatan
            Jumlah Penolakan
            Jumlah Mingguan
            Tip
            Penyata Pemandu
            7 Disember, 2026 - 13 Disember, 2026
            Tarikh / Masa Kod Tempahan Dompet Tunai Dompet Kredit Subtotal
            9 Disember, 2:00PM A-TESTCODE 12.00 - 12.00
            Pelarasan
            Grab Daily E-hailing Insurance-2026-12-07 -7.50
            Grab Daily E-hailing Insurance-2026-12-08 -7.50
            Grab Daily E-hailing Insurance-2026-12-09 -7.50
            ZTM GRAB DAILY INSURANCE DEDUCT 2026/12/10 -7.50
            Ringkasan
            Jumlah Pendapatan 595.15
            Jumlah Penolakan -30.00
            Jumlah Mingguan RM565.15
        """.trimIndent()
        val st = assertNotNull(StatementParse.parse(unsortedText))
        assertEquals("2026-12-07", st.weekStart)
        assertEquals(595.15, st.income, 0.001)
        assertEquals(-30.00, st.deductions, 0.001)
        assertEquals(565.15, st.weekly, 0.001)
        assertEquals(520.40, st.transportNet, 0.001)
        assertEquals(14.50, st.deliveryNet, 0.001)
        assertEquals(90.10, st.pickupFares, 0.001)
        assertEquals(420.30, st.tripFares, 0.001)
        assertEquals(10.00, st.otherIncome, 0.001)
        assertEquals(45.25, st.incentives, 0.001)
        assertEquals(12.00, st.tips, 0.001)
        assertEquals(3.00, st.otherPayments, 0.001)
        assertEquals(4, st.insuranceCount)
        assertTrue(st.consistent)
    }

    @Test
    fun parsesPositionSortedEnglishLayoutWithDeliveryNetAndOtherPayments() {
        val sortedText = """
            Driver Statement
            14 December, 2026 - 20 December, 2026
            Summary
            Total Income 410.00
            Total Deductions -22.50
            Weekly Total RM387.50
            Earnings breakdown
            Description Amount
            Transport Net Income 340.00
            Delivery Net Income 15.00
            Incentives 42.00
            Tips 10.00
            Other payments 3.00
            Adjustments -22.50
            Total Income 410.00
            Total Deductions -22.50
            Weekly Total RM387.50
            Tips
            Date / Time Booking Code Cash Wallet Credit Wallet Subtotal
            15 December, 5:00PM A-SAMPLE 10.00 - 10.00
            Grab Daily E-hailing Insurance-2026-12-14 -7.50
            Grab Daily E-hailing Insurance-2026-12-15 -7.50
            Grab Daily E-hailing Insurance-2026-12-16 -7.50
        """.trimIndent()
        val st = assertNotNull(StatementParse.parse(sortedText))
        assertEquals("2026-12-14", st.weekStart)
        assertEquals(340.00, st.transportNet, 0.001)
        assertEquals(15.00, st.deliveryNet, 0.001)
        assertEquals(42.00, st.incentives, 0.001)
        assertEquals(10.00, st.tips, 0.001)
        assertEquals(3.00, st.otherPayments, 0.001)
        assertEquals(3, st.insuranceCount)
        assertTrue(st.consistent)
    }
}
