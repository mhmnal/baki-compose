package app.baki

import androidx.compose.ui.graphics.Color
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Ringgit parser used by inline notification RemoteInput ("18.50", "RM 25", "18") → cents.
 * Returns null for blank, negative, zero, malformed, or absurdly large (> RM 5,000) values.
 */
fun parseInlineRinggitToCents(raw: String): Long? {
    val cleaned = raw.trim()
        .removePrefix("RM").removePrefix("rm").removePrefix("Rm")
        .replace(",", "")
        .trim()
    if (cleaned.isEmpty()) return null
    val parts = cleaned.split('.')
    if (parts.size > 2) return null
    val wholeStr = parts[0].ifEmpty { "0" }
    if (!wholeStr.all { it.isDigit() }) return null
    val fracStr = if (parts.size == 2) parts[1] else ""
    if (!fracStr.all { it.isDigit() } || fracStr.length > 2) return null
    val whole = wholeStr.toLongOrNull() ?: return null
    if (whole > 5_000L) return null
    val frac = when (fracStr.length) {
        0 -> 0L
        1 -> fracStr.toLong() * 10L
        else -> fracStr.toLong()
    }
    val cents = whole * 100L + frac
    if (cents <= 0L || cents > 500_000L) return null
    return cents
}

/** Motion summary derived from a shift's recorded GPS trace. */
data class RouteMotionStats(
    val movingMs: Long,
    val waitingMs: Long,
    val movingPct: Int,
    val avgMovingKmh: Double,
    val distanceKm: Double,
) {
    val waitingPct: Int get() = (100 - movingPct).coerceIn(0, 100)
}

/** Summary for the 30-day multi-shift route trail overlay in Stats. */
data class OverlaySummary(
    val routes: List<MapRoute>,
    val shiftCount: Int,
    val totalKm: Double,
    val avgMovingPct: Int?,
)

private const val MOVING_SPEED_MPS = 1.4          // ~5 km/h
private const val MAX_MOVING_GAP_MS = 180_000L    // ignore >3 min GPS dropouts while moving
private const val MAX_STATIONARY_WAIT_MS = 2_700_000L // up to 45 min parked wait collapsed by Douglas-Peucker
private const val STATIONARY_RADIUS_M = 60.0      // <= 60 m displacement across a gap = parked/waiting
private const val MIN_CLASSIFIED_MS = 60_000L     // need >=1 min of classified trace

private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
        sin(dLon / 2) * sin(dLon / 2)
    val c = 2 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
    return r * c
}

private fun isDuringPause(t1: Long, t2: Long, pauses: List<LivePause>): Boolean {
    if (pauses.isEmpty()) return false
    val mid = (t1 + t2) / 2L
    return pauses.any { p -> mid >= p.from && (p.to == null || mid <= p.to) }
}

/**
 * Classifies consecutive GPS fixes into moving vs waiting/idle time (excluding pauses and >3 min
 * GPS gaps). Uses provider speed when present, falling back to segment displacement / dt.
 */
fun analyzeRouteMotion(route: ShiftRoute, pauses: List<LivePause> = emptyList()): RouteMotionStats? {
    val pts = route.points
    if (pts.size < 4) return null
    var movingMs = 0L
    var waitingMs = 0L
    var movingMeters = 0.0
    var totalMeters = 0.0

    for (i in 1 until pts.size) {
        val prev = pts[i - 1]
        val curr = pts[i]
        val dt = curr.t - prev.t
        if (dt <= 0L) continue
        if (isDuringPause(prev.t, curr.t, pauses)) continue

        val dist = haversineMeters(prev.lat, prev.lon, curr.lat, curr.lon)
        if (dt > MAX_MOVING_GAP_MS) {
            // Finalized routes run Douglas-Peucker simplification which collapses parked waiting
            // bursts into two nearby points separated by several minutes. Count nearby waits up to
            // 45 min as waiting time; only ignore long gaps where the vehicle jumped >= 60 m.
            if (dist < STATIONARY_RADIUS_M && dt <= MAX_STATIONARY_WAIT_MS) {
                waitingMs += dt
            }
            continue
        }
        // Filter single-fix GPS teleport glitches (> 55 m/s ≈ 200 km/h)
        val derivedMps = dist / (dt / 1000.0)
        if (derivedMps > 55.0) continue

        totalMeters += dist
        val reportedMps = when {
            prev.speed > 0.0 && curr.speed > 0.0 -> (prev.speed + curr.speed) / 2.0
            curr.speed > 0.0 -> curr.speed
            prev.speed > 0.0 -> prev.speed
            else -> 0.0
        }
        val moving = reportedMps >= MOVING_SPEED_MPS || derivedMps >= MOVING_SPEED_MPS
        if (moving) {
            movingMs += dt
            movingMeters += dist
        } else {
            waitingMs += dt
        }
    }

    val classifiedMs = movingMs + waitingMs
    if (classifiedMs < MIN_CLASSIFIED_MS) return null
    val movingPct = ((movingMs * 100.0) / classifiedMs).roundToInt().coerceIn(0, 100)
    val avgMovingKmh = if (movingMs > 0L) (movingMeters / 1000.0) / (movingMs / 3_600_000.0) else 0.0
    return RouteMotionStats(
        movingMs = movingMs,
        waitingMs = waitingMs,
        movingPct = movingPct,
        avgMovingKmh = avgMovingKmh,
        distanceKm = totalMeters / 1000.0,
    )
}

/**
 * Builds up to 30 recent shift trails color-graded by true net RM/hr vs [Store.settings.profit.targetRate]:
 * low (< floor) → [lowColor], mid (floor..1.25×) → [midColor], high (>= 1.25×) → [highColor].
 */
fun buildThirtyDayOverlay(
    store: Store,
    routesByShiftId: Map<String, ShiftRoute>,
    today: String,
    lowColor: Color,
    midColor: Color,
    highColor: Color,
    days: Int = 30,
): OverlaySummary {
    val cutoff = addDays(today, -days)
    val target = store.settings.profit.targetRate.coerceAtLeast(1.0)
    val candidates = store.shifts
        .filter { it.date >= cutoff && it.date <= today }
        .sortedWith(compareBy<Shift> { it.date }.thenBy { it.start })
        .mapNotNull { shift ->
            val route = routesByShiftId[shift.id] ?: return@mapNotNull null
            if (route.points.size < 2) return@mapNotNull null
            shift to route
        }
        .takeLast(30)

    if (candidates.isEmpty()) {
        return OverlaySummary(emptyList(), 0, 0.0, null)
    }

    var totalKm = 0.0
    var movingPctSum = 0
    var movingPctCount = 0
    val mapRoutes = candidates.map { (shift, route) ->
        val m = operatingMetrics(store, shift)
        val rate = m.netHr ?: 0.0
        val color = when {
            rate >= target * 1.25 -> highColor
            rate >= target -> midColor
            else -> lowColor
        }
        totalKm += m.km
        analyzeRouteMotion(route)?.let {
            movingPctSum += it.movingPct
            movingPctCount++
        }
        MapRoute(
            route = route,
            color = color,
            label = "${prettyDate(shift.date)} · RM ${"%.0f".format(rate)}/hr",
        )
    }
    return OverlaySummary(
        routes = mapRoutes,
        shiftCount = candidates.size,
        totalKm = totalKm,
        avgMovingPct = if (movingPctCount > 0) (movingPctSum.toDouble() / movingPctCount).roundToInt() else null,
    )
}

/** Detected stationary tail at the end of a live shift (driver parked and forgot to tap End). */
data class TrailingIdleWindow(
    val idleStartMs: Long,
    val idleMinutes: Int,
)

/**
 * Scans backward from the final GPS fix to detect prolonged stationary time (>= [minIdleMinutes])
 * after real movement — enabling 1-tap "Trim idle since HH:MM" in EndShiftSheet.
 */
fun detectTrailingStationaryStartMs(
    points: List<RoutePoint>,
    nowMs: Long,
    minIdleMinutes: Int = 15,
): TrailingIdleWindow? {
    if (points.size < 2) return null
    val last = points.last()
    var anchor = last
    for (i in points.lastIndex - 1 downTo 0) {
        val pt = points[i]
        val dist = haversineMeters(pt.lat, pt.lon, last.lat, last.lon)
        if (dist <= STATIONARY_RADIUS_M && pt.speed < MOVING_SPEED_MPS) {
            anchor = pt
        } else {
            break
        }
    }
    // Require meaningful prior shift activity before the stationary tail so freshly started parked shifts don't trigger.
    if (anchor.t - points.first().t < 5 * 60_000L) return null
    val idleMs = (nowMs - anchor.t).coerceAtLeast(0L)
    val idleMin = (idleMs / 60_000L).toInt()
    if (idleMin < minIdleMinutes) return null
    return TrailingIdleWindow(idleStartMs = anchor.t, idleMinutes = idleMin)
}
