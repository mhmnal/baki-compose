package app.baki

import androidx.compose.foundation.border

import androidx.compose.material3.Surface

import androidx.compose.foundation.shape.CircleShape

import androidx.compose.ui.text.font.FontWeight

import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.unit.sp
import androidx.compose.material3.toShape
import androidx.compose.material3.MaterialShapes
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Distinct, readable line colours for a few shifts on the same day. */
fun routeColorFor(scheme: androidx.compose.material3.ColorScheme, index: Int): Color = when (index % 5) {
    0 -> scheme.primary
    1 -> scheme.tertiary
    2 -> scheme.secondary
    3 -> scheme.error
    else -> scheme.onSurface
}

/** Every path of [day]: finished shifts first, then the live shift when it is happening today. */
private suspend fun loadDayRoutes(
    store: Store,
    day: String,
    live: LiveShift?,
    today: String,
    scheme: androidx.compose.material3.ColorScheme,
): List<MapRoute> {
    val out = ArrayList<MapRoute>(4)
    store.shifts.filter { it.date == day }.sortedBy { it.start }.forEach { shift ->
        val route = RouteStore.route(shift.id) ?: return@forEach
        if (route.points.size < 2) return@forEach
        out += MapRoute(route, routeColorFor(scheme, out.size), "Shift ${out.size + 1} · ${shift.start}")
    }
    if (live != null && day == today) {
        val route = RouteStore.route(live.id)
        if (route != null && route.points.size >= 2) {
            out += MapRoute(route, scheme.tertiary, "Live now")
        }
    }
    return out
}

/**
 * The day's movement, on Today. Refreshes every 30 s while a shift is running so the path grows as
 * you drive; otherwise it loads once. Read-only, like every map in the app.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TodayRouteCard(store: Store, day: String, live: LiveShift?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val today = todayIso()
    var routes by remember { mutableStateOf<List<MapRoute>>(emptyList()) }
    var expanded by remember { mutableStateOf(false) }

    LaunchedEffect(store, day, live?.id) {
        routes = loadDayRoutes(store, day, live, today, scheme)
        if (live != null && day == today) {
            while (true) {
                delay(30_000)
                routes = loadDayRoutes(store, day, live, today, scheme)
            }
        }
    }

    if (routes.isEmpty()) {
        // Stay quiet on finished/idle days — only show the placeholder while a live shift is active.
        if (live == null || day != today) return
        Surface(
            color = scheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.extraLarge,
            border = androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.65f)),
            modifier = modifier.fillMaxWidth().padding(vertical = Space.s),
        ) {
            Row(Modifier.padding(Space.ml), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(InstrumentStampShape)
                        .background(scheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("·", color = scheme.onTertiaryContainer, style = MaterialTheme.typography.headlineMedium)
                }
                Spacer(Modifier.width(Space.m))
                Column {
                    Text(
                        if (live != null && day == today) "Where you've been" else "Where you went",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        "No breadcrumbs yet. Keep location on during a live shift and the map draws itself.",
                        color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        return
    }

    val km = routes.sumOf { routeMetres(it.route.points) } / 1000.0
    val liveHere = live != null && day == today

    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(scheme.surfaceContainerLow)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.65f), MaterialTheme.shapes.extraLarge),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    if (liveHere) "Where you've been" else "Where you went",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    buildString {
                        append(if (routes.size == 1) "1 path" else "${routes.size} paths")
                        append(" · %.1f km".format(km))
                        if (liveHere) append(" · live")
                    },
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
            }
            Box(
                modifier = Modifier
                    .heightIn(min = Control.primary)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .clickable { expanded = true }
                    .padding(horizontal = Space.m),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Open",
                    color = scheme.primary,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
        RouteMap(
            routes = routes,
            modifier = Modifier.fillMaxWidth().height(150.dp).padding(horizontal = 0.dp),
            showAttribution = true,
        )
        val combinedMotion = remember(routes, live?.pauses) {
            val stats = routes.mapNotNull { mr ->
                val pauses = if (live != null && mr.route.shiftId == live.id) live.pauses else emptyList()
                analyzeRouteMotion(mr.route, pauses)
            }
            if (stats.isEmpty()) null else {
                val mMs = stats.sumOf { it.movingMs }
                val wMs = stats.sumOf { it.waitingMs }
                val totalMs = (mMs + wMs).coerceAtLeast(1L)
                val distKm = stats.sumOf { it.distanceKm }
                val avgKmh = if (mMs > 0L) distKm / (mMs / 3_600_000.0) else 0.0
                RouteMotionStats(
                    movingMs = mMs,
                    waitingMs = wMs,
                    movingPct = ((mMs * 100.0) / totalMs).toInt().coerceIn(0, 100),
                    avgMovingKmh = avgKmh,
                    distanceKm = distKm,
                )
            }
        }
        if (combinedMotion != null) {
            Box(Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s)) {
                MotionBreakdownBar(stats = combinedMotion)
            }
        }
    }

    if (expanded) {
        DayMapFullScreen(date = day, routes = routes) { expanded = false }
    }
}

/**
 * 30-day multi-shift trail overlay card for Stats, color-graded by each shift's true net RM/hr
 * relative to the driver's target hourly floor. Stays hidden when no recent GPS traces exist.
 */
@Composable
fun ThirtyDayRoutesCard(store: Store, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val today = remember { todayIso() }
    val lowColor = scheme.onSurfaceVariant.copy(alpha = 0.45f)
    val midColor = scheme.primary.copy(alpha = 0.72f)
    val highColor = scheme.tertiary
    var overlay by remember { mutableStateOf<OverlaySummary?>(null) }
    var expanded by remember { mutableStateOf(false) }

    LaunchedEffect(store.shifts.size, today) {
        val loaded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val cutoff = addDays(today, -30)
            val map = LinkedHashMap<String, ShiftRoute>()
            store.shifts
                .filter { it.date >= cutoff && it.date <= today }
                .takeLast(30)
                .forEach { sh ->
                    RouteStore.route(sh.id)?.takeIf { it.points.size >= 2 }?.let { map[sh.id] = it }
                }
            buildThirtyDayOverlay(
                store = store,
                routesByShiftId = map,
                today = today,
                lowColor = lowColor,
                midColor = midColor,
                highColor = highColor,
            )
        }
        overlay = loaded
    }

    val summary = overlay ?: return
    if (summary.routes.isEmpty()) return

    val target = store.settings.profit.targetRate
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(scheme.surfaceContainerLow)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.65f), MaterialTheme.shapes.extraLarge),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Last 30 days routes",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    buildString {
                        append(if (summary.shiftCount == 1) "1 shift" else "${summary.shiftCount} shifts")
                        append(" · %.0f km".format(summary.totalKm))
                        summary.avgMovingPct?.let { append(" · $it% moving") }
                    },
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
            }
            Box(
                modifier = Modifier
                    .heightIn(min = Control.primary)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .clickable { expanded = true }
                    .padding(horizontal = Space.m),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Open",
                    color = scheme.primary,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
        RouteMap(
            routes = summary.routes,
            showPins = false,
            modifier = Modifier.fillMaxWidth().height(168.dp),
            showAttribution = true,
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s),
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OverlayLegendDot(highColor, "≥ RM ${"%.0f".format(target * 1.25)}/hr")
            OverlayLegendDot(midColor, "≥ RM ${"%.0f".format(target)}/hr")
            OverlayLegendDot(lowColor, "Below floor")
        }
    }

    if (expanded) {
        DayMapFullScreen(date = "Last 30 days", routes = summary.routes, showPins = false) { expanded = false }
    }
}

@Composable
private fun OverlayLegendDot(color: Color, label: String) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(
            label,
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
        )
    }
}
