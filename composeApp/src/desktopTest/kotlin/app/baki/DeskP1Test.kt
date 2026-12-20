package app.baki

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeskP1Test {
    @Test
    fun workspaceNormalizesLegacyAndInvalidValues() {
        val fallback = DeskWorkspace(
            screen = "nope", month = "2026-99", year = 0, yearSubTab = "bogus",
            auditWeek = "not-a-week", railCollapsed = true, lastShiftId = " ", lastRouteId = "r1",
        ).normalized("2026-12-20")
        assertEquals("OVERVIEW", fallback.screen)
        assertEquals("2026-12", fallback.month)
        assertEquals(2026, fallback.year)
        assertEquals("year", fallback.yearSubTab)
        assertEquals(weekStartOf("2026-12-20"), fallback.auditWeek)
        assertEquals(true, fallback.railCollapsed)
        assertNull(fallback.lastShiftId)
        assertEquals("r1", fallback.lastRouteId)
    }

    @Test
    fun workspaceRoundTripsThroughClientConfig() {
        val decoded = BakiJson.decodeFromString(ClientConfig.serializer(), """{"serverUrl":"http://127.0.0.1:1"}""")
        assertEquals(DeskWorkspace(), decoded.deskWorkspace)
        val saved = decoded.copy(
            deskWorkspace = DeskWorkspace(
                screen = "LEDGER", month = "2026-11", year = 2025, yearSubTab = "compare",
                auditWeek = "2026-11-30", railCollapsed = true, lastShiftId = "sh-1", lastRouteId = "rt-2",
            ),
        )
        val round = BakiJson.decodeFromString(ClientConfig.serializer(), BakiJson.encodeToString(ClientConfig.serializer(), saved))
        assertEquals(saved.deskWorkspace, round.deskWorkspace)
    }

    @Test
    fun syncStateIsUnambiguous() {
        fun state(status: String, last: Long? = null, error: String? = null, pending: Boolean = false,
                  outbox: Int = 0, paused: Boolean = false, server: Boolean = true, writable: Boolean = true) =
            deskSyncState(status, last, error, pending, outbox, paused, server, writable)

        assertEquals(DeskSyncKind.NOT_SYNCED, state("local", server = false).kind)
        assertEquals(DeskSyncKind.SYNCING, state("syncing").kind)
        assertEquals(DeskSyncKind.CACHED, state("cached", paused = true).kind)
        assertEquals(DeskSyncKind.CACHED, state("offline", error = "no route").kind)
        assertEquals(DeskSyncKind.ERROR, state("synced", error = "401").kind)
        assertEquals(DeskSyncKind.PENDING_PUSH, state("synced", pending = true).kind)
        assertEquals(DeskSyncKind.SYNCED, state("synced", pending = true, writable = false).kind)
        assertEquals("Synced · ", state("synced", last = 0).label.take(9))
    }

    @Test
    fun ctrlKSearchCoversEverySectionAndAllDates() {
        val oldEntry = Entry("e1", "2025-01-05", cat = "food", amount = 1_900, note = "Coffee beans")
        val shift = Shift("s1", "2025-01-06", start = "08:00", hours = 2.0, km = 30.0, gross = 10_000, note = "Airport run")
        val statement = Statement(weekStart = "2025-01-06", rangeText = "6–12 Jan 2025", income = 100.0, weekly = 92.5)
        val store = Store(entries = listOf(oldEntry), shifts = listOf(shift), statements = mapOf(statement.weekStart to statement))
        val route = ShiftRoute("s1", "2025-01-06", listOf(RoutePoint(3.0, 101.0, 1L), RoutePoint(3.1, 101.1, 2L)))

        val blank = deskSearchHits(store, listOf(route), "")
        assertTrue(blank.isNotEmpty() && blank.all { it.kind == DeskSearchKind.SECTION || it.kind == DeskSearchKind.ACTION })

        val coffee = deskSearchHits(store, listOf(route), "coffee")
        assertEquals(DeskSearchKind.ENTRY, coffee.first().kind)
        assertEquals("2025-01", coffee.first().month)
        assertEquals("e1", coffee.first().entryId)

        assertTrue(deskSearchHits(store, listOf(route), "airport").any { it.kind == DeskSearchKind.SHIFT && it.shiftId == "s1" })
        assertTrue(deskSearchHits(store, listOf(route), "2025-01-06").any { it.kind == DeskSearchKind.STATEMENT })
        assertTrue(deskSearchHits(store, listOf(route), "route").any { it.kind == DeskSearchKind.ROUTE && it.routeId == "s1" })
        assertTrue(deskSearchHits(store, listOf(route), "sync").any { it.action == "sync" })
        val safe = deskSearchHits(store, listOf(route), "export").mapNotNull { it.action?.lowercase() }.toSet()
        assertTrue(safe.none { it.contains("delete") || it.contains("edit") })
    }

    @Test
    fun windowPositionClampsWhenSavedMonitorIsGone() {
        val screens = listOf(ScreenBounds(0, 0, 1920, 1080), ScreenBounds(1920, 0, 2560, 1440))
        assertEquals(2000 to 100, clampWindowPosition(2000, 100, 1200, 800, screens))
        assertEquals(0 to 0, clampWindowPosition(-4000, -4000, 1200, 800, screens))
        assertNull(clampWindowPosition(0, 0, 1200, 800, emptyList()))
    }
}
