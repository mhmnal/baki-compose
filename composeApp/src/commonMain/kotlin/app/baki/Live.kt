package app.baki

import kotlin.time.ExperimentalTime
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.roundToLong

/** A shift in progress: device-local until you end it, exactly like the web app. */
@Serializable
data class LivePause(val from: Long, val to: Long? = null)

@Serializable
data class LiveShift(
    /** route key for this shift; also what the recorded path is filed under */
    val id: String = "",
    val start: Long,
    val payouts: List<Payout> = emptyList(),
    val note: String = "",
    /** metres actually travelled, measured by the GPS tracker while the shift runs */
    val km: Double = 0.0,
    /** breaks taken during the shift; time parked at lunch is not working time */
    val pauses: List<LivePause> = emptyList(),
    /** Grab pass-through tolls logged mid-shift; pre-filled at wrap-up without penalising net. */
    val tollPassThroughCents: Long = 0L,
)

private const val LIVE_FILE = "live.json"

fun loadLive(): LiveShift? {
    val raw = try {
        LocalStore.readText(LIVE_FILE)
    } catch (e: Exception) {
        // A keystore invalidation or damaged live snapshot must not take the whole app down.
        runCatching { LocalStore.quarantine(LIVE_FILE) }
        StoreHealth.loadError = "Live shift snapshot could not be opened (${e.message ?: "decrypt failed"})."
        return null
    } ?: return null
    val decoded = runCatching { BakiJson.decodeFromString<LiveShift>(raw) }.getOrNull() ?: return null
    // a live shift without an id cannot have its path filed against it; heal it on load so
    // files written by older builds (or by a path that forgot to mint one) still record a route
    if (decoded.id.isBlank()) {
        val healed = decoded.copy(id = newId("r"))
        saveLive(healed)
        return healed
    }
    return decoded
}
fun saveLive(l: LiveShift?) {
    if (l == null) LocalStore.writeText(LIVE_FILE, "") else
        LocalStore.writeText(LIVE_FILE, BakiJson.encodeToString(LiveShift.serializer(), l))
}

/**
 * Atomic read-modify-write for `live.json` under the per-filename lock so GPS km writes,
 * notification/widget pauses, and payouts never overwrite each other with stale snapshots.
 */
fun updateLive(transform: (LiveShift?) -> LiveShift?): LiveShift? {
    var result: LiveShift? = null
    runCatching {
        LocalStore.updateText(LIVE_FILE) { raw ->
            val current = raw?.takeIf { it.isNotBlank() }?.let {
                runCatching { BakiJson.decodeFromString<LiveShift>(it) }.getOrNull()
            }
            val next = transform(current)
            result = next
            when {
                next == current -> null
                next == null -> ""
                else -> BakiJson.encodeToString(LiveShift.serializer(), next)
            }
        }
    }
    return result
}

private const val WIDGET_SUMMARY_FILE = "widget-summary.json"

/**
 * Lightweight sealed summary written alongside every SQLite save so home-screen widgets and the
 * foreground live-shift notification read live SQLite totals without opening SQLCipher on Main.
 */
@kotlinx.serialization.Serializable
data class WidgetSummary(
    val date: String = "",
    val todayNetCents: Long = 0L,
    val todayEntries: Int = 0,
    val todayShifts: Int = 0,
    val profit: Profit = Profit(),
    val gpsCorrection: Double = 1.0,
    val monthHours: Double = 0.0,
    val paidUntilMs: Long? = null,
    val safeToSpendCents: Long = 0L,
    val foodLeftCents: Long = 0L,
    val foodCapCents: Long = 0L,
    val nextObligationName: String = "",
    val nextObligationCents: Long = 0L,
    val nextObligationDue: String = "",
    val dailyNetTargetCents: Long = 0L,
    val overheadPerHour: Double? = null,
)

/**
 * Effective Stage-2 daily take-home net target in cents:
 * uses the driver's explicit [Settings.dailyNetTargetCents] when set, otherwise derives a realistic
 * target from monthly obligations pace + per-shift goal split + daily food cap (floored at 6h x targetRate).
 */
fun effectiveDailyNetTargetCents(store: Store, today: String = todayIso()): Long {
    val explicit = store.settings.dailyNetTargetCents
    if (explicit != null && explicit > 0L) return explicit
    val month = today.take(7)
    val dayOfMonth = today.takeLast(2).toIntOrNull()?.coerceIn(1, 31) ?: 15
    val daysLeft = (30 - dayOfMonth + 1).coerceIn(5, 30)
    val unpaidBills = Bills.due(store, month).sumOf { b ->
        if (Bills.isCovered(store, b, Bills.periodOf(b, month))) 0L else b.amount
    }
    val unpaidCommitments = Commitments.unpaidTotal(store, month)
    val dailyObligations = (unpaidBills + unpaidCommitments) / daysLeft
    val goalPerShift = store.settings.goals
        .filter { it.savedCents < it.targetCents }
        .sumOf { it.perShiftCents }
    val foodCap = store.settings.dailyFoodCapCents ?: 0L
    val floorCents = (store.settings.profit.targetRate.coerceAtLeast(15.0) * 6.0 * 100.0).roundToLong()
    val raw = maxOf(floorCents, dailyObligations + goalPerShift + foodCap, 8_000L)
    return ((raw + 500L) / 1_000L) * 1_000L
}

fun buildWidgetSummary(store: Store, today: String = todayIso()): WidgetSummary {
    val totals = dayTotals(store, today)
    val month = today.take(7)
    val monthHours = store.shifts.filter { it.date.startsWith(month) }.sumOf { it.hours }
    val allTimeCash = cashTruth(store, null)
    val anchoredCash = allTimeCash.cashNet + store.settings.cashOffsetCents
    val unpaidBills = Bills.due(store, month).sumOf { bill ->
        if (Bills.isCovered(store, bill, Bills.periodOf(bill, month))) 0L else bill.amount
    }
    val goalsSaved = store.settings.goals.sumOf { it.savedCents }
    val unpaidCommitments = Commitments.unpaidTotal(store, month)
    val safeToSpend = anchoredCash - unpaidBills - goalsSaved - unpaidCommitments
    val food = dailyFood(store, today)
    val nextObl = buildObligationsTimeline(store, today).firstOrNull()
    return WidgetSummary(
        date = today,
        todayNetCents = totals.net,
        todayEntries = totals.entryCount,
        todayShifts = totals.shiftCount,
        profit = store.settings.profit,
        gpsCorrection = store.settings.gpsCorrection,
        monthHours = monthHours,
        paidUntilMs = coverPaidUntil(store),
        safeToSpendCents = safeToSpend,
        foodLeftCents = food?.remaining ?: 0L,
        foodCapCents = food?.cap ?: 0L,
        nextObligationName = nextObl?.name ?: "",
        nextObligationCents = nextObl?.amountCents ?: 0L,
        nextObligationDue = nextObl?.dueIso?.takeLast(5) ?: "",
        dailyNetTargetCents = effectiveDailyNetTargetCents(store, today),
        overheadPerHour = overheadPerHour(store, month),
    )
}

fun saveWidgetSummary(store: Store, today: String = todayIso()) {
    runCatching {
        val summary = buildWidgetSummary(store, today)
        LocalStore.writeText(WIDGET_SUMMARY_FILE, BakiJson.encodeToString(WidgetSummary.serializer(), summary))
    }
}

fun loadWidgetSummary(): WidgetSummary? = runCatching {
    val text = LocalStore.readText(WIDGET_SUMMARY_FILE)
    if (text.isNullOrBlank()) null else BakiJson.decodeFromString(WidgetSummary.serializer(), text)
}.getOrNull()

/** Optimistically updates the cached widget cover expiry so 1-tap widget Cover flips instantaneously. */
fun updateWidgetCoverPaidUntil(paidUntilMs: Long, today: String = todayIso()) {
    runCatching {
        val current = loadWidgetSummary() ?: WidgetSummary(date = today)
        val next = current.copy(paidUntilMs = paidUntilMs)
        LocalStore.writeText(WIDGET_SUMMARY_FILE, BakiJson.encodeToString(WidgetSummary.serializer(), next))
    }
}

/** Compact remaining Grab daily cover label ("23h 59m", "42m") or null when uncovered/expired. */
fun formatCoverRemaining(paidUntilMs: Long?, nowMs: Long = nowMillis(), compact: Boolean = false): String? {
    val until = paidUntilMs ?: return null
    val remMin = ((until - nowMs) / 60_000L).toInt()
    if (remMin <= 0) return null
    val h = remMin / 60
    val m = remMin % 60
    return when {
        compact && h > 0 -> "${h}h"
        compact -> "${m}m"
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

/** One compact line for the live-shift notification: worked time, corrected distance and net rate. */
fun liveNotificationLine(store: Store?, live: LiveShift, now: Long = nowMillis()): String {
    val worked = liveClock(liveWorkedMs(live, now))
    val corr = store?.settings?.gpsCorrection ?: 1.0
    val distance = "%.1f".format(live.km * corr)
    val rate = store?.let { liveBreakEven(it, live, now).netPerHour }
    return "$worked worked · $distance km" + (rate?.let { " · RM ${rm(it)}/h net" } ?: "")
}

/** Fast live metrics computed from [WidgetSummary] without opening SQLCipher on the Main Looper. */
data class LiveSummaryMetrics(
    val workedMs: Long,
    val km: Double,
    val earnedCents: Long,
    val costsCents: Long,
    val netCents: Long,
    val netPerHour: Double?,
    val breakEvenPct: Int,
    val dailyTargetCents: Long,
    val stage2Pct: Int,
    /** 0..50 = Stage 1 break-even, 50..100 = Stage 2 daily take-home target. */
    val combinedPct: Int,
    val breakEvenCovered: Boolean,
    val targetHit: Boolean,
    val coverRemMin: Int?,
)

fun liveMetricsFromSummary(summary: WidgetSummary?, live: LiveShift, now: Long = nowMillis()): LiveSummaryMetrics {
    val workedMs = liveWorkedMs(live, now)
    val corr = summary?.gpsCorrection ?: 1.0
    val km = live.km * corr
    val workedHours = workedMs / 3_600_000.0
    val earnedCents = liveTotalCents(live)
    val targetCents = (summary?.dailyNetTargetCents ?: 0L).takeIf { it > 0L } ?: 12_000L
    if (summary == null) {
        return LiveSummaryMetrics(
            workedMs = workedMs, km = km, earnedCents = earnedCents, costsCents = 0L,
            netCents = earnedCents, netPerHour = null, breakEvenPct = if (earnedCents > 0L) 100 else 0,
            dailyTargetCents = targetCents, stage2Pct = ((earnedCents * 100L) / targetCents).toInt().coerceIn(0, 100),
            combinedPct = if (earnedCents > 0L) 50 + ((earnedCents * 50L) / targetCents).toInt().coerceIn(0, 50) else 0,
            breakEvenCovered = earnedCents > 0L, targetHit = earnedCents >= targetCents, coverRemMin = null,
        )
    }
    val rates = costRates(summary.profit)
    val running = km * (rates.fuel + rates.wear)
    val coverWindows = run {
        val prior = summary.paidUntilMs
        var paidUntil = if (prior == null || live.start >= prior) live.start + DAY_MS else prior
        var count = if (prior == null || live.start >= prior) 1 else 0
        while (paidUntil < now) {
            count++
            paidUntil += DAY_MS
        }
        count
    }
    val cover = (coverWindows * kotlin.math.round(summary.profit.grabInsurance * 100.0).toLong()) / 100.0
    val overheadPerHr = summary.overheadPerHour
        ?: if (summary.monthHours > 0.0) monthlyOverhead(summary.profit) / summary.monthHours else 0.0
    val costs = running + cover + overheadPerHr * workedHours
    val costsCents = (costs * 100.0).roundToLong()
    val netCents = earnedCents - costsCents
    val netPerHour = if (workedHours > 0.01) (netCents / 100.0) / workedHours else null
    val covered = earnedCents >= costsCents
    val bePct = when {
        costsCents <= 0L -> if (earnedCents > 0L) 100 else 0
        else -> ((earnedCents * 100L) / costsCents).toInt().coerceIn(0, 100)
    }
    val stage2Pct = if (!covered || targetCents <= 0L) 0 else ((netCents.coerceAtLeast(0L) * 100L) / targetCents).toInt().coerceIn(0, 100)
    val combinedPct = if (!covered) (bePct / 2).coerceIn(0, 50) else (50 + stage2Pct / 2).coerceIn(50, 100)
    val coverRemMin = summary.paidUntilMs?.let { ((it - now) / 60_000L).toInt() }?.takeIf { it in 1..180 }
    return LiveSummaryMetrics(
        workedMs = workedMs,
        km = km,
        earnedCents = earnedCents,
        costsCents = costsCents,
        netCents = netCents,
        netPerHour = netPerHour,
        breakEvenPct = bePct,
        dailyTargetCents = targetCents,
        stage2Pct = stage2Pct,
        combinedPct = combinedPct,
        breakEvenCovered = covered,
        targetHit = covered && netCents >= targetCents,
        coverRemMin = coverRemMin,
    )
}

/** Fast notification line from [WidgetSummary] without opening SQLCipher on the Main Looper. */
fun liveNotificationLineFromSummary(summary: WidgetSummary?, live: LiveShift, now: Long = nowMillis()): String {
    val m = liveMetricsFromSummary(summary, live, now)
    val worked = liveClock(m.workedMs)
    val distance = "%.1f".format(m.km)
    return if (m.netPerHour == null) {
        "$worked worked · $distance km"
    } else {
        "$worked worked · $distance km · RM ${rm(m.netPerHour)}/h net"
    }
}

fun liveTotalCents(l: LiveShift): Long = l.payouts.sumOf { it.c }
/** Wall-clock time since the shift started, breaks included. */
fun liveElapsedMs(l: LiveShift, now: Long = nowMillis()): Long = max(0L, now - l.start)

/** True while a break is open (no `to` yet). */
fun isPaused(l: LiveShift): Boolean = l.pauses.lastOrNull()?.to == null && l.pauses.isNotEmpty()

/** Total break time so far, counting the open break up to [now]. */
fun pausedMs(l: LiveShift, now: Long = nowMillis()): Long =
    l.pauses.sumOf { max(0L, (it.to ?: now) - it.from) }

/** Time actually on the clock: elapsed minus breaks. */
fun liveWorkedMs(l: LiveShift, now: Long = nowMillis()): Long =
    max(0L, liveElapsedMs(l, now) - pausedMs(l, now))

/** "3h 12m" — the same shape the web app's clock uses. */
fun liveClock(elapsedMs: Long): String {
    val totalMinutes = elapsedMs / 60_000
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return "${h}h ${m.toString().padStart(2, '0')}m"
}

/** Local wall-clock of the live start, e.g. "14:37". */
@OptIn(ExperimentalTime::class)
fun startClock(startMs: Long): String {
    val dt = Instant.fromEpochMilliseconds(startMs).toLocalDateTime(TimeZone.currentSystemDefault())
    return "${dt.hour.toString().padStart(2, '0')}:${dt.minute.toString().padStart(2, '0')}"
}

/** Local date of the live start, e.g. "2026-11-05". */
@OptIn(ExperimentalTime::class)
fun startDate(startMs: Long): String =
    Instant.fromEpochMilliseconds(startMs).toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()

/** What a shift in progress has cost so far, break-even ETA, and Stage-2 daily net target progress. */
data class LiveBreakEven(
    val costs: Double,
    val earned: Double,
    val perHour: Double,
    /** null once covered, or when there is no rate to project with. */
    val minutesToGo: Double?,
    val km: Double = 0.0,
    val grossPerKm: Double? = null,
    val netPerHour: Double? = null,
    val dailyTargetCents: Long = 0L,
) {
    val covered: Boolean get() = earned >= costs
    val netCents: Long get() = ((earned - costs) * 100.0).roundToLong()
    val stage1Fraction: Float get() = if (costs <= 0.01) (if (earned > 0.0) 1f else 0f) else (earned / costs).toFloat().coerceIn(0f, 1f)
    val stage2Fraction: Float get() = if (!covered || dailyTargetCents <= 0L) 0f else (netCents.coerceAtLeast(0L).toFloat() / dailyTargetCents.toFloat()).coerceIn(0f, 1f)
    val combinedProgressPct: Int get() = if (!covered) (stage1Fraction * 50f).toInt().coerceIn(0, 50) else (50 + (stage2Fraction * 50f).toInt()).coerceIn(50, 100)
    val targetHit: Boolean get() = covered && dailyTargetCents > 0L && netCents >= dailyTargetCents
    val remainingToTargetCents: Long get() = (dailyTargetCents - netCents).coerceAtLeast(0L)
}

fun liveBreakEven(store: Store, live: LiveShift, now: Long = nowMillis()): LiveBreakEven {
    val cfg = store.settings.profit
    val rates = costRates(cfg)
    val correctedKm = live.km * store.settings.gpsCorrection
    val running = correctedKm * (rates.fuel + rates.wear)
    val date = startDate(live.start)
    val coverCents = liveCoverWindows(store, live.start, now) * kotlin.math.round(store.settings.profit.grabInsurance * 100.0).toLong()
    val cover = coverCents / 100.0
    val workedHours = liveWorkedMs(live, now) / 3_600_000.0
    val overhead = overheadPerHour(store, date.take(7)) * workedHours
    val costs = running + cover + overhead
    val earned = liveTotalCents(live) / 100.0
    val perHour = if (workedHours > 0.01) earned / workedHours else 0.0
    val netPerHour = if (workedHours > 0.01) (earned - costs) / workedHours else null
    val grossPerKm = if (correctedKm > 0.01) earned / correctedKm else null
    val minutes = when {
        earned >= costs -> null
        perHour <= 0.01 -> null
        else -> (costs - earned) / perHour * 60.0
    }
    val targetCents = effectiveDailyNetTargetCents(store, date)
    return LiveBreakEven(costs, earned, perHour, minutes, correctedKm, grossPerKm, netPerHour, targetCents)
}
