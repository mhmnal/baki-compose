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
}
