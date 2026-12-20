package app.baki

import kotlinx.serialization.Serializable

/** Device-local workspace state for the Desktop shell. Never synced. */
@Serializable
data class DeskWorkspace(
    val screen: String = "OVERVIEW",
    val month: String = "",
    val year: Int = 0,
    val yearSubTab: String = "year",
    val auditWeek: String = "",
    val railCollapsed: Boolean = false,
    val lastShiftId: String? = null,
    val lastRouteId: String? = null,
) {
    fun normalized(today: String = todayIso()): DeskWorkspace {
        val validScreens = DeskScreen.entries.map { it.name }.toSet()
        val validMonth = Regex("""\d{4}-(0[1-9]|1[0-2])""")
        val month = month.takeIf { validMonth.matches(it) } ?: today.take(7)
        val validAuditWeek = Regex("""\d{4}-\d{2}-\d{2}""")
        return DeskWorkspace(
            screen = screen.uppercase().takeIf { it in validScreens } ?: DeskScreen.OVERVIEW.name,
            month = month,
            year = year.takeIf { it in 2000..2100 } ?: (month.take(4).toIntOrNull() ?: 2026),
            yearSubTab = yearSubTab.takeIf { it == "year" || it == "compare" } ?: "year",
            auditWeek = auditWeek.takeIf { validAuditWeek.matches(it) } ?: weekStartOf(today),
            railCollapsed = railCollapsed,
            lastShiftId = lastShiftId?.takeIf { it.isNotBlank() },
            lastRouteId = lastRouteId?.takeIf { it.isNotBlank() },
        )
    }
}

internal fun deskScreenFromName(name: String): DeskScreen =
    DeskScreen.entries.firstOrNull { it.name == name } ?: DeskScreen.OVERVIEW
