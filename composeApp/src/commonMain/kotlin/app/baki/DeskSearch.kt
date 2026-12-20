package app.baki

internal enum class DeskSearchKind { SECTION, ENTRY, SHIFT, ROUTE, STATEMENT, SETTING, ACTION }

internal data class DeskSearchHit(
    val id: String,
    val kind: DeskSearchKind,
    val title: String,
    val subtitle: String,
    val keywords: String = "",
    val screen: DeskScreen? = null,
    val month: String? = null,
    val entryId: String? = null,
    val shiftId: String? = null,
    val routeId: String? = null,
    val auditWeek: String? = null,
    val action: String? = null,
)

private fun actionHit(id: String, title: String, subtitle: String, keywords: String) = DeskSearchHit(
    id = "action-$id", kind = DeskSearchKind.ACTION, title = title, subtitle = subtitle,
    keywords = "action command $keywords", action = id,
)

internal fun deskSearchBase(store: Store, routes: List<ShiftRoute>): List<DeskSearchHit> {
    val hits = mutableListOf<DeskSearchHit>()
    DeskScreen.entries.forEach { screen ->
        hits += DeskSearchHit(
            id = "section-${screen.name}", kind = DeskSearchKind.SECTION,
            title = "Go to ${screen.label}", subtitle = screen.subtitle,
            keywords = "section ${screen.name} ${screen.label} ${screen.subtitle}",
            screen = screen,
        )
    }
    hits += actionHit("sync", "Sync now", "Pull the latest ledger from the server", "sync refresh server pull")
    hits += actionHit("export_csv", "Export ledger CSV", "All entries and shifts as CSV", "export csv spreadsheet")
    hits += actionHit("export_gpx", "Export routes GPX", "Every recorded route as GPX", "export gpx gps routes")
    hits += actionHit("month_prev", "Previous month", "Step the selected month back", "date month back previous")
    hits += actionHit("month_next", "Next month", "Step the selected month forward", "date month next forward")
    hits += actionHit("month_today", "This month", "Return the selected month to today", "date month today current")
    hits += actionHit("audit_prev", "Previous audit week", "Step the weekly reconciliation back", "week audit previous")
    hits += actionHit("audit_next", "Next audit week", "Step the weekly reconciliation forward", "week audit next")
    hits += actionHit("year_prev", "Previous year", "Step the annual view back", "year annual previous")
    hits += actionHit("year_next", "Next year", "Step the annual view forward", "year annual next")
    hits += actionHit("shortcuts", "Keyboard shortcuts", "Show the desktop shortcut guide", "help keys keyboard")

    listOf(
        Triple("connection", "Sync & connection", "Server address, token, pairing and server health"),
        Triple("appearance", "Appearance", "Theme, high contrast and reduced motion"),
        Triple("health", "Server health", "Uptime, storage, connected devices and backups"),
        Triple("pair", "Pair phone", "Show the desktop QR and API token"),
    ).forEach { (id, title, subtitle) ->
        hits += DeskSearchHit(
            id = "setting-$id", kind = DeskSearchKind.SETTING, title = title, subtitle = subtitle,
            keywords = "setting settings $id $title $subtitle", screen = DeskScreen.SETTINGS,
        )
    }

    store.entries.forEach { e ->
        val amount = (if (e.type == "income") "+" else "−") + "RM " + rm(e.amount)
        hits += DeskSearchHit(
            id = "entry-${e.id}", kind = DeskSearchKind.ENTRY,
            title = "${categoryLabel(store, e.cat)} · $amount",
            subtitle = "${prettyDate(e.date)}" + if (e.note.isNotBlank()) " · ${e.note}" else "",
            keywords = "entry ${e.date} ${e.type} ${e.cat} ${categoryLabel(store, e.cat)} ${e.note} ${e.amount / 100.0}",
            screen = DeskScreen.LEDGER, month = e.date.take(7), entryId = e.id,
        )
    }
    store.shifts.forEach { sh ->
        val metrics = operatingMetrics(store, sh)
        hits += DeskSearchHit(
            id = "shift-${sh.id}", kind = DeskSearchKind.SHIFT,
            title = "Shift · ${prettyDate(sh.date)}",
            subtitle = "${sh.start} · ${"%.1f".format(sh.hours)}h · ${"%.0f".format(metrics.km)} km · RM ${rm(metrics.net)} net",
            keywords = "shift ${sh.date} ${sh.start} ${sh.note} schedule work",
            screen = DeskScreen.SHIFTS, month = sh.date.take(7), shiftId = sh.id,
        )
    }
    routes.forEach { route ->
        hits += DeskSearchHit(
            id = "route-${route.shiftId}", kind = DeskSearchKind.ROUTE,
            title = "Route · ${prettyDate(route.date)}",
            subtitle = "${route.points.size} GPS points · ${route.shiftId.take(8)}",
            keywords = "route gps trace map ${route.date} ${route.shiftId}",
            screen = DeskScreen.ROUTES, month = route.date.take(7), routeId = route.shiftId,
        )
    }
    store.statements.values.forEach { statement ->
        val range = statement.rangeText.ifBlank { statement.weekStart }
        hits += DeskSearchHit(
            id = "statement-${statement.weekStart}", kind = DeskSearchKind.STATEMENT,
            title = "Statement · $range",
            subtitle = "Income RM ${rm(cents(statement.income))} · weekly RM ${rm(cents(statement.weekly))}",
            keywords = "statement weekly week ${statement.weekStart} $range earnings",
            screen = DeskScreen.AUDIT, month = statement.weekStart.take(7), auditWeek = statement.weekStart,
        )
    }
    return hits
}

internal fun deskSearchHits(
    store: Store,
    routes: List<ShiftRoute>,
    query: String,
    limit: Int = 80,
): List<DeskSearchHit> {
    val base = deskSearchBase(store, routes)
    val q = query.trim().lowercase()
    if (q.isEmpty()) {
        return base.filter { it.kind == DeskSearchKind.SECTION || it.kind == DeskSearchKind.ACTION }.take(limit)
    }
    val terms = q.split(Regex("\\s+")).filter { it.isNotBlank() }
    return base.mapNotNull { hit ->
        val title = hit.title.lowercase()
        val subtitle = hit.subtitle.lowercase()
        val keywords = hit.keywords.lowercase()
        val haystack = "$title $subtitle $keywords"
        if (terms.any { it !in haystack }) return@mapNotNull null
        var score = 0
        terms.forEach { term ->
            score += when {
                title.startsWith(term) -> 12
                title.contains(term) -> 8
                subtitle.contains(term) -> 4
                else -> 1
            }
        }
        when (hit.kind) {
            DeskSearchKind.SECTION -> score += 1
            DeskSearchKind.ACTION -> score += 1
            else -> Unit
        }
        hit to score
    }.sortedWith(
        compareByDescending<Pair<DeskSearchHit, Int>> { it.second }
            .thenBy { it.first.kind.ordinal },
    ).map { it.first }.take(limit)
}
