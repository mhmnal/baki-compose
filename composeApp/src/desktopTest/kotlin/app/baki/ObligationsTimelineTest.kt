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
}
