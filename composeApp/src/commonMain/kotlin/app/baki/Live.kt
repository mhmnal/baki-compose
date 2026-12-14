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
)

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

/** One compact line for the live-shift notification: worked time, corrected distance and net rate. */
fun liveNotificationLine(store: Store?, live: LiveShift, now: Long = nowMillis()): String {
    val worked = liveClock(liveWorkedMs(live, now))
    val corr = store?.settings?.gpsCorrection ?: 1.0
    val distance = "%.1f".format(live.km * corr)
    val rate = store?.let { liveBreakEven(it, live, now).netPerHour }
    return "$worked worked · $distance km" + (rate?.let { " · RM ${rm(it)}/h net" } ?: "")
}

/** Fast notification line from [WidgetSummary] without opening SQLCipher on the Main Looper. */
fun liveNotificationLineFromSummary(summary: WidgetSummary?, live: LiveShift, now: Long = nowMillis()): String {
    val workedMs = liveWorkedMs(live, now)
    val worked = liveClock(workedMs)
    val corr = summary?.gpsCorrection ?: 1.0
    val km = live.km * corr
    val distance = "%.1f".format(km)
    val workedHours = workedMs / 3_600_000.0
    if (summary == null || workedHours <= 0.01) return "$worked worked · $distance km"
    val rates = costRates(summary.profit)
    val running = km * (rates.fuel + rates.wear)
    val coverWindows = if (summary.paidUntilMs != null && live.start < summary.paidUntilMs) {
        if (now > summary.paidUntilMs) 1 else 0
    } else 1
    val cover = (coverWindows * kotlin.math.round(summary.profit.grabInsurance * 100.0).toLong()) / 100.0
    val overheadPerHr = if (summary.monthHours > 0.0) monthlyOverhead(summary.profit) / summary.monthHours else 0.0
    val costs = running + cover + overheadPerHr * workedHours
    val earned = liveTotalCents(live) / 100.0
    val netPerHour = (earned - costs) / workedHours
    return "$worked worked · $distance km · RM ${rm(netPerHour)}/h net"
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

/** What a shift in progress has cost so far, and how long until the payouts cover it. */
data class LiveBreakEven(
    val costs: Double,
    val earned: Double,
    val perHour: Double,
    /** null once covered, or when there is no rate to project with. */
    val minutesToGo: Double?,
    val km: Double = 0.0,
    val grossPerKm: Double? = null,
    val netPerHour: Double? = null,
) { val covered: Boolean get() = earned >= costs }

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
    return LiveBreakEven(costs, earned, perHour, minutes, correctedKm, grossPerKm, netPerHour)
}
