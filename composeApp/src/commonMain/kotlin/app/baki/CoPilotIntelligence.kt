package app.baki

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

enum class HotspotKind { FARE_YIELD, WAIT_TRAP }

/** A ~600m spatial cell aggregated across recent shifts: either a high-fare zone or a zero-fare wait trap. */
data class SpatialHotspot(
    val lat: Double,
    val lon: Double,
    val kind: HotspotKind,
    val fareCount: Int,
    val totalFareCents: Long,
    val waitMinutes: Int,
    val intensity: Float,
)

/** Inter-fare empty distance and idle drought metrics for a single shift. */
data class ShiftDeadheadStats(
    val fareCount: Int,
    val avgGapMinutes: Int,
    val longestDroughtMinutes: Int,
    val avgEmptyKmPerFare: Double,
    val totalEmptyKm: Double,
)

data class FatigueBand(
    val label: String,
    val avgNetPerHourCents: Long,
    val sampleHours: Double,
)

data class FatigueCurveReport(
    val bands: List<FatigueBand>,
    val fatigueDropPct: Int?,
    val sampleShifts: Int,
)

data class CoverSpilloverEvent(
    val shiftId: String,
    val date: String,
    val extraMinutesPast24h: Int,
    val extraFeeCents: Long,
    val tailGrossCents: Long,
)

data class CoverSpilloverAudit(
    val totalWindows: Int,
    val totalHours: Double,
    val hoursPerWindow: Double,
    val spillovers: List<CoverSpilloverEvent>,
    val wastedCoverCents: Long,
)

data class VehicleRunwayReport(
    val trailingKmPerDay: Double,
    val isEstimatedPace: Boolean,
    val allTimeKml: Double?,
    val rolling5FillKml: Double?,
    val kmlDriftPct: Int?,
    val actualWearPerKm: Double?,
    val configuredWearPerKm: Double,
    val wearDriftPct: Int?,
)

data class StatementWeekTrend(
    val weekStart: String,
    val gsfRatePct: Double,
    val promoSharePct: Double,
    val allInNetPerHour: Double?,
)

data class StatementTrendReport(
    val weeks: List<StatementWeekTrend>,
    val latestGsfRatePct: Double,
    val avgGsfRatePct: Double,
    val latestPromoSharePct: Double,
    val avgPromoSharePct: Double,
    val latestAllInHr: Double?,
)

private const val GRID_DEG = 0.0055 // ~610 m at Malaysian latitudes (~3° N)
private const val PAYOUT_MATCH_MAX_MS = 15 * 60_000L

private fun coPilotDistMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
        sin(dLon / 2) * sin(dLon / 2)
    return r * 2 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
}

private fun isObservedLivePayout(p: Payout): Boolean =
    p.c > 0L && p.at > 0L && !p.source.startsWith("statement:")

/**
 * Joins observed [Payout] timestamps with recorded GPS [ShiftRoute] fixes across recent shifts
 * to uncover high-yield fare cells and zero-fare wait traps.
 */
fun buildSpatialHotspots(
    store: Store,
    routesByShiftId: Map<String, ShiftRoute>,
    today: String = todayIso(),
    days: Int = 30,
): List<SpatialHotspot> {
    val cutoff = addDays(today, -days)
    data class CellAcc(
        var latSum: Double = 0.0,
        var lonSum: Double = 0.0,
        var weight: Int = 0,
        var fareCount: Int = 0,
        var fareCents: Long = 0L,
        var waitMs: Long = 0L,
    )
    val cells = HashMap<Long, CellAcc>()
    fun keyOf(lat: Double, lon: Double): Long {
        val la = (lat / GRID_DEG).roundToLong()
        val lo = (lon / GRID_DEG).roundToLong()
        return (la shl 32) xor (lo and 0xFFFFFFFFL)
    }

    val candidates = store.shifts.filter { it.date >= cutoff && it.date <= today }
    for (shift in candidates) {
        val route = routesByShiftId[shift.id] ?: continue
        val pts = route.points
        if (pts.size < 2) continue

        // 1. Anchor each observed payout to its closest GPS fix within ±15 min
        for (p in shift.payouts.filter(::isObservedLivePayout)) {
            var best: RoutePoint? = null
            var bestDt = Long.MAX_VALUE
            for (pt in pts) {
                val dt = abs(pt.t - p.at)
                if (dt < bestDt) {
                    bestDt = dt
                    best = pt
                }
            }
            if (best != null && bestDt <= PAYOUT_MATCH_MAX_MS) {
                val cell = cells.getOrPut(keyOf(best.lat, best.lon)) { CellAcc() }
                cell.latSum += best.lat
                cell.lonSum += best.lon
                cell.weight++
                cell.fareCount++
                cell.fareCents += p.c
            }
        }

        // 2. Accumulate stationary waiting time per cell
        for (i in 1 until pts.size) {
            val prev = pts[i - 1]
            val curr = pts[i]
            val dt = curr.t - prev.t
            if (dt <= 0L || dt > 45 * 60_000L) continue
            val dist = coPilotDistMeters(prev.lat, prev.lon, curr.lat, curr.lon)
            val derivedMps = dist / (dt / 1000.0)
            val stationary = (dist < 60.0 && dt > 180_000L) ||
                (dt <= 180_000L && derivedMps < 1.4 && prev.speed < 1.4 && curr.speed < 1.4)
            if (stationary) {
                val cell = cells.getOrPut(keyOf(curr.lat, curr.lon)) { CellAcc() }
                cell.latSum += curr.lat
                cell.lonSum += curr.lon
                cell.weight++
                cell.waitMs += dt
            }
        }
    }

    val fareCells = cells.values
        .filter { it.weight > 0 && (it.fareCount >= 2 || it.fareCents >= 2_500L) }
        .sortedByDescending { it.fareCents }
        .take(12)
    val maxFare = fareCells.maxOfOrNull { it.fareCents }?.coerceAtLeast(1L) ?: 1L

    val trapCells = cells.values
        .filter { it.weight > 0 && it.fareCount == 0 && it.waitMs >= 15 * 60_000L }
        .sortedByDescending { it.waitMs }
        .take(8)
    val maxWait = trapCells.maxOfOrNull { it.waitMs }?.coerceAtLeast(1L) ?: 1L

    val out = ArrayList<SpatialHotspot>(fareCells.size + trapCells.size)
    for (c in fareCells) {
        out += SpatialHotspot(
            lat = c.latSum / c.weight,
            lon = c.lonSum / c.weight,
            kind = HotspotKind.FARE_YIELD,
            fareCount = c.fareCount,
            totalFareCents = c.fareCents,
            waitMinutes = (c.waitMs / 60_000L).toInt(),
            intensity = (c.fareCents.toFloat() / maxFare.toFloat()).coerceIn(0.25f, 1f),
        )
    }
    for (c in trapCells) {
        out += SpatialHotspot(
            lat = c.latSum / c.weight,
            lon = c.lonSum / c.weight,
            kind = HotspotKind.WAIT_TRAP,
            fareCount = 0,
            totalFareCents = 0L,
            waitMinutes = (c.waitMs / 60_000L).toInt(),
            intensity = (c.waitMs.toFloat() / maxWait.toFloat()).coerceIn(0.25f, 1f),
        )
    }
    return out
}

/**
 * Computes inter-fare empty distance and drought minutes between consecutive live payouts
 * recorded on a single shift's GPS route.
 */
fun analyzeShiftDeadhead(shift: Shift, route: ShiftRoute?): ShiftDeadheadStats? {
    val livePayouts = shift.payouts.filter(::isObservedLivePayout).sortedBy { it.at }
    if (livePayouts.size < 2) return null

    var totalGapMs = 0L
    var maxGapMs = 0L
    var gapCount = 0
    var totalEmptyMeters = 0.0
    val pts = route?.points.orEmpty()

    for (i in 1 until livePayouts.size) {
        val t0 = livePayouts[i - 1].at
        val t1 = livePayouts[i].at
        val dt = t1 - t0
        if (dt <= 0L || dt > 6 * 3_600_000L) continue
        totalGapMs += dt
        if (dt > maxGapMs) maxGapMs = dt
        gapCount++

        if (pts.size >= 2) {
            var segMeters = 0.0
            for (j in 1 until pts.size) {
                val p0 = pts[j - 1]
                val p1 = pts[j]
                if (p1.t < t0) continue
                if (p0.t > t1) break
                val d = coPilotDistMeters(p0.lat, p0.lon, p1.lat, p1.lon)
                val segDt = (p1.t - p0.t).coerceAtLeast(1L)
                if (d / (segDt / 1000.0) <= 55.0) segMeters += d
            }
            totalEmptyMeters += segMeters
        }
    }
    if (gapCount == 0) return null
    val totalKm = totalEmptyMeters / 1000.0
    return ShiftDeadheadStats(
        fareCount = livePayouts.size,
        avgGapMinutes = (totalGapMs / gapCount / 60_000L).toInt(),
        longestDroughtMinutes = (maxGapMs / 60_000L).toInt(),
        avgEmptyKmPerFare = totalKm / gapCount,
        totalEmptyKm = totalKm,
    )
}

/**
 * Measures intra-shift yield across Hour 1-2, Hour 3-4, and Hour 5+ using observed payout timestamps
 * so drivers see when fatigue or off-peak hours cause diminishing returns.
 */
fun computeFatigueCurve(
    store: Store,
    today: String = todayIso(),
    days: Int = 90,
    tz: TimeZone = TimeZone.currentSystemDefault(),
): FatigueCurveReport? {
    val cutoff = addDays(today, -days)
    val bandNetCents = LongArray(3)
    val bandHours = DoubleArray(3)
    var sampleShifts = 0

    for (sh in store.shifts) {
        if (sh.date < cutoff || sh.date > today || sh.hours < 2.0) continue
        val livePayouts = sh.payouts.filter(::isObservedLivePayout)
        if (livePayouts.size < 2) continue
        val startMs = shiftStartMs(sh, tz)
        if (startMs <= 0L) continue
        val m = operatingMetrics(store, sh)
        val costPerHr = if (sh.hours > 0.05) (m.gross - m.net) / sh.hours else 0.0
        val shiftGrossByBand = LongArray(3)
        var matched = 0
        val h0 = sh.hours.coerceAtMost(2.0)
        val h1 = (sh.hours - 2.0).coerceIn(0.0, 2.0)
        val h2 = (sh.hours - 4.0).coerceAtLeast(0.0)
        val hs = doubleArrayOf(h0, h1, h2)
        val maxActiveBand = when {
            hs[2] > 0.1 -> 2
            hs[1] > 0.1 -> 1
            else -> 0
        }
        for (p in livePayouts) {
            val offsetHrs = (p.at - startMs) / 3_600_000.0
            if (offsetHrs < -0.25 || offsetHrs > sh.hours + 2.0) continue
            val rawBand = when {
                offsetHrs < 2.0 -> 0
                offsetHrs < 4.0 -> 1
                else -> 2
            }
            val b = rawBand.coerceAtMost(maxActiveBand)
            shiftGrossByBand[b] += p.c
            matched++
        }
        if (matched < 2) continue
        sampleShifts++
        for (b in 0..2) {
            if (hs[b] > 0.1) {
                bandHours[b] += hs[b]
                bandNetCents[b] += shiftGrossByBand[b] - (costPerHr * hs[b] * 100.0).roundToLong()
            }
        }
    }
    if (sampleShifts < 2) return null
    val labels = listOf("Hr 1–2", "Hr 3–4", "Hr 5+")
    val bands = (0..2).mapNotNull { b ->
        if (bandHours[b] < 0.5) null
        else FatigueBand(
            label = labels[b],
            avgNetPerHourCents = (bandNetCents[b].toDouble() / bandHours[b]).roundToLong(),
            sampleHours = bandHours[b],
        )
    }
    if (bands.size < 2) return null
    val earlyRate = bands.filter { it.label != "Hr 5+" }.map { it.avgNetPerHourCents }.average()
    val lateBand = bands.firstOrNull { it.label == "Hr 5+" }
    val dropPct = if (lateBand != null && earlyRate > 100.0) {
        (((earlyRate - lateBand.avgNetPerHourCents) / earlyRate) * 100.0).roundToInt()
    } else null
    return FatigueCurveReport(bands = bands, fatigueDropPct = dropPct, sampleShifts = sampleShifts)
}

/**
 * Audits rolling 24h Grab Cover efficiency: hours worked per RM 7.50 window and accidental spillovers
 * where staying <= 60 min past 24h triggered an extra window for minimal marginal fare.
 */
fun auditCoverSpillover(
    store: Store,
    today: String = todayIso(),
    days: Int = 60,
    tz: TimeZone = TimeZone.currentSystemDefault(),
): CoverSpilloverAudit? {
    val cutoff = addDays(today, -days)
    val recentShifts = store.shifts.filter { it.date >= cutoff && it.date <= today }.sortedBy { shiftStartMs(it, tz) }
    if (recentShifts.isEmpty()) return null
    val feeCents = (store.settings.profit.grabInsurance * 100.0).roundToLong().coerceAtLeast(100L)
    val windowsMap = coverWindows(store.shifts, tz, anchorMs = store.settings.coverAnchorMs)

    var totalWindows = 0
    var totalHours = 0.0
    val spillovers = mutableListOf<CoverSpilloverEvent>()

    // Walk full timeline to know exact boundary when each 24h window expired
    var paidUntil = Long.MIN_VALUE
    var anchorApplied = store.settings.coverAnchorMs == null
    val anchor = store.settings.coverAnchorMs
    for (sh in store.shifts.sortedBy { shiftStartMs(it, tz) }) {
        val start = shiftStartMs(sh, tz)
        val end = shiftEndMs(sh, tz)
        if (!anchorApplied && anchor != null && start >= anchor) {
            if (paidUntil == Long.MIN_VALUE || anchor >= paidUntil) paidUntil = anchor + DAY_MS
            anchorApplied = true
        }
        val boundaryBeforeShift = paidUntil
        if (paidUntil == Long.MIN_VALUE || start >= paidUntil) {
            paidUntil = start + DAY_MS
        }
        var renewedBoundary: Long? = null
        while (paidUntil < end) {
            if (renewedBoundary == null) renewedBoundary = paidUntil
            paidUntil += DAY_MS
        }
        if (sh.date < cutoff || sh.date > today) continue
        val w = windowsMap[sh.id] ?: 0
        totalWindows += w
        totalHours += sh.hours

        // Check spillover: shift crossed an existing 24h window boundary mid-shift
        val crossAt = renewedBoundary ?: if (boundaryBeforeShift in (start + 1)..<end) boundaryBeforeShift else null
        if (crossAt != null && end > crossAt) {
            val extraMin = ((end - crossAt) / 60_000L).toInt().coerceAtLeast(1)
            val tailGross = sh.payouts.filter { isObservedLivePayout(it) && it.at >= crossAt }.sumOf { it.c }
            if (extraMin <= 60 || (sh.payouts.any(::isObservedLivePayout) && tailGross < feeCents * 2)) {
                spillovers += CoverSpilloverEvent(
                    shiftId = sh.id,
                    date = sh.date,
                    extraMinutesPast24h = extraMin,
                    extraFeeCents = feeCents,
                    tailGrossCents = tailGross,
                )
            }
        }
    }
    if (totalWindows <= 0) return null
    return CoverSpilloverAudit(
        totalWindows = totalWindows,
        totalHours = totalHours,
        hoursPerWindow = totalHours / totalWindows.toDouble(),
        spillovers = spillovers,
        wastedCoverCents = spillovers.size * feeCents,
    )
}

/**
 * Computes real trailing driving pace (km/day), rolling 5-fill fuel economy vs all-time km/L,
 * and actual maintenance/wear spend per km vs configured [Profit.wearPerKm].
 */
fun computeVehicleRunway(store: Store, today: String = todayIso()): VehicleRunwayReport {
    // 1. Real trailing km/day from last 60 days of shifts or odometer deltas
    val cutoff60 = addDays(today, -60)
    val recentShifts = store.shifts.filter { it.date >= cutoff60 && it.date <= today }
    val odoPoints = buildList {
        store.entries.filter { it.odo != null && it.odo > 0 }.forEach { add(it.date to it.odo!!) }
        store.odometerReadings.filter { it.km > 0 }.forEach { add(it.date to it.km) }
        store.shifts.filter { (it.odoEnd ?: 0.0) > 0.0 }.forEach { add(it.date to it.odoEnd!!.toInt()) }
    }.filter { it.first >= cutoff60 && it.first <= today }
        .sortedWith(compareBy<Pair<String, Int>> { it.first }.thenBy { it.second })

    val odoKmPerDay = if (odoPoints.size >= 2) {
        val spanDays = runCatching {
            LocalDate.parse(odoPoints.first().first).daysUntil(LocalDate.parse(odoPoints.last().first))
        }.getOrNull() ?: 0
        val deltaKm = odoPoints.last().second - odoPoints.first().second
        if (spanDays >= 7 && deltaKm >= 100) deltaKm.toDouble() / spanDays.toDouble() else null
    } else null

    val shiftKmPerDay = if (recentShifts.size >= 3) {
        val totalShiftKm = recentShifts.sumOf { shiftKm(it, store.settings.profit) }
        val firstDate = recentShifts.minOf { it.date }
        val spanDays = runCatching { LocalDate.parse(firstDate).daysUntil(LocalDate.parse(today)) }
            .getOrNull()?.coerceAtLeast(7) ?: 30
        if (totalShiftKm >= 100.0) totalShiftKm / spanDays.toDouble() else null
    } else null

    val paceRaw = odoKmPerDay ?: shiftKmPerDay
    val trailingKmPerDay = (paceRaw ?: 100.0).coerceIn(20.0, 350.0)
    val isEstimated = paceRaw == null

    // 2. All-time vs rolling 5-fill km/L from odometer-tagged fuel entries (including intermediate unanchored fills)
    val allTime = measuredEconomy(store)?.kml
    val price = store.settings.profit.fuelPrice.coerceAtLeast(0.5)
    val fuelWithOdo = store.entries
        .filter { it.type != "income" && isFuelCat(it.cat) && (it.odo ?: 0) > 0 && it.amount > 0L }
        .sortedWith(compareBy<Entry> { it.date }.thenBy { it.odo!! }.thenBy { it.loggedAt.ifBlank { it.updated } })
    val rolling5 = if (fuelWithOdo.size >= 3) {
        val window = fuelWithOdo.takeLast(6) // 5 intervals = 6 anchor fills (or fewer if 3..5 exist)
        val firstAnchor = window.first()
        val lastAnchor = window.last()
        val deltaKm = lastAnchor.odo!! - firstAnchor.odo!!
        val firstStamp = firstAnchor.loggedAt.ifBlank { firstAnchor.updated }
        val lastStamp = lastAnchor.loggedAt.ifBlank { lastAnchor.updated }
        val fillsInWindow = store.entries.filter { e ->
            if (e.type == "income" || !isFuelCat(e.cat) || e.amount <= 0L || e.id == firstAnchor.id) return@filter false
            if (e.id == lastAnchor.id) return@filter true
            if (e.date < firstAnchor.date || e.date > lastAnchor.date) return@filter false
            val stamp = e.loggedAt.ifBlank { e.updated }
            val afterStart = e.date > firstAnchor.date || (firstStamp.isNotEmpty() && stamp.isNotEmpty() && stamp >= firstStamp)
            val beforeEnd = e.date < lastAnchor.date || lastStamp.isEmpty() || stamp.isEmpty() || stamp <= lastStamp
            afterStart && beforeEnd
        }
        val litres = fillsInWindow.sumOf { (it.amount / 100.0) / price }
        if (deltaKm >= 50 && litres > 2.0) deltaKm / litres else null
    } else null
    val kmlDrift = if (allTime != null && rolling5 != null && allTime > 1.0) {
        (((rolling5 - allTime) / allTime) * 100.0).roundToInt()
    } else null

    // 3. Actual maintenance/wear spend per covered km vs Profit.wearPerKm (bracketed to odo span)
    val allOdoDated = buildList {
        store.entries.filter { (it.odo ?: 0) > 0 }.forEach { add(it.date to it.odo!!) }
        store.odometerReadings.filter { it.km > 0 }.forEach { add(it.date to it.km) }
        store.shifts.filter { (it.odoEnd ?: 0.0) > 0.0 }.forEach { add(it.date to it.odoEnd!!.toInt()) }
    }.sortedWith(compareBy<Pair<String, Int>> { it.first }.thenBy { it.second })
    val firstOdoDate = allOdoDated.firstOrNull()?.first
    val lastOdoDate = allOdoDated.lastOrNull()?.first
    val coveredKm = if (allOdoDated.size >= 2) (allOdoDated.last().second - allOdoDated.first().second).toDouble() else 0.0
    val wearSpendRm = if (firstOdoDate != null && lastOdoDate != null) {
        store.entries
            .filter {
                it.type == "expense" &&
                    it.cat in setOf("maintenance", "service", "repair", "tyre", "tyres") &&
                    it.date >= firstOdoDate && it.date <= lastOdoDate
            }
            .sumOf { it.amount } / 100.0
    } else 0.0
    val actualWear = if (coveredKm >= 500.0 && wearSpendRm > 0.0) wearSpendRm / coveredKm else null
    val cfgWear = store.settings.profit.wearPerKm.coerceAtLeast(0.01)
    val wearDrift = actualWear?.let { (((it - cfgWear) / cfgWear) * 100.0).roundToInt() }

    return VehicleRunwayReport(
        trailingKmPerDay = trailingKmPerDay,
        isEstimatedPace = isEstimated,
        allTimeKml = allTime,
        rolling5FillKml = rolling5,
        kmlDriftPct = kmlDrift,
        actualWearPerKm = actualWear,
        configuredWearPerKm = cfgWear,
        wearDriftPct = wearDrift,
    )
}

/**
 * Tracks week-over-week Grab effective take-rate (GSF %), promo/incentive dependency %, and
 * all-in weekly RM/hr across imported weekly statements.
 */
fun computeStatementTrends(store: Store): StatementTrendReport? {
    val sorted = store.statements.values
        .filter { it.income > 1.0 }
        .sortedBy { it.weekStart }
        .takeLast(8)
    if (sorted.isEmpty()) return null

    val rows = sorted.map { st ->
        val gsfPct = when {
            st.netGsfRate > 0.0 -> if (st.netGsfRate <= 1.0) st.netGsfRate * 100.0 else st.netGsfRate
            st.netGsf > 0.0 -> (st.netGsf / st.income) * 100.0
            else -> 0.0
        }
        val promoRm = (st.incentives + st.deliveryIncentive + st.tips + st.otherPayments).coerceAtLeast(0.0)
        val promoPct = (promoRm / st.income * 100.0).coerceIn(0.0, 100.0)

        val weekEnd = addDays(st.weekStart, 6)
        val weekShifts = store.shifts.filter { it.date >= st.weekStart && it.date <= weekEnd }
        val weekHours = weekShifts.sumOf { it.hours }
        // Subtract explicit Shift.incentive from statement incentives (standing invariant: avoid double counting).
        val shiftIncentivesRm = weekShifts.sumOf { it.incentive } / 100.0
        val unloggedPromoRm = (st.incentives - shiftIncentivesRm).coerceAtLeast(0.0) +
            st.deliveryIncentive.coerceAtLeast(0.0) +
            st.tips.coerceAtLeast(0.0) +
            st.otherPayments.coerceAtLeast(0.0)
        val allInHr = if (weekHours >= 1.0) {
            val opNet = weekShifts.sumOf { operatingMetrics(store, it).net }
            (opNet + unloggedPromoRm) / weekHours
        } else null

        StatementWeekTrend(
            weekStart = st.weekStart,
            gsfRatePct = gsfPct,
            promoSharePct = promoPct,
            allInNetPerHour = allInHr,
        )
    }
    val latest = rows.last()
    return StatementTrendReport(
        weeks = rows,
        latestGsfRatePct = latest.gsfRatePct,
        avgGsfRatePct = rows.map { it.gsfRatePct }.average(),
        latestPromoSharePct = latest.promoSharePct,
        avgPromoSharePct = rows.map { it.promoSharePct }.average(),
        latestAllInHr = latest.allInNetPerHour,
    )
}
