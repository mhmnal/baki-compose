package app.baki

import kotlin.time.ExperimentalTime
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToLong

/**
 * Grab bills the daily insurance once per rolling 24h window. A shift is charged only when
 * no earlier shift started within the previous 24 hours.
 *
 * Ported from coverChargedIds()/recomputeCover()/syncShiftFee() in index.html, including the
 * linked `fee-<shiftId>` expense entry, because the cash total depends on it.
 */
const val DAY_MS: Long = 86_400_000L

@OptIn(ExperimentalTime::class)
fun shiftStartMs(sh: Shift, tz: TimeZone = TimeZone.currentSystemDefault()): Long {
    val date = runCatching { LocalDate.parse(sh.date) }.getOrNull() ?: return 0L
    val midnight = date.atStartOfDayIn(tz).toEpochMilliseconds()
    val parts = sh.start.split(":")
    val minutes = if (parts.size == 2) {
        (parts[0].toIntOrNull() ?: 0) * 60 + (parts[1].toIntOrNull() ?: 0)
    } else 0
    return midnight + minutes * 60_000L
}

/** Wall-clock end: worked hours plus saved break time. */
fun shiftEndMs(sh: Shift, tz: TimeZone = TimeZone.currentSystemDefault()): Long =
    shiftStartMs(sh, tz) +
        (sh.hours.coerceAtLeast(0.0) * 3_600_000.0).roundToLong() +
        (sh.breakMinutes.coerceAtLeast(0) * 60_000L)

/**
 * How many insurance windows each shift consumes.
 *
 * Grab bills a rolling 24h window. A shift that starts inside an already-paid window costs nothing
 * up front, but if it is still running when that window ends, a new one starts immediately — the
 * renewal belongs to the shift that is happening, not to the next shift. The end is wall-clock:
 * worked hours plus any saved break time.
 */
fun coverWindows(
    shifts: List<Shift>,
    tz: TimeZone = TimeZone.currentSystemDefault(),
    anchorMs: Long? = null,
): Map<String, Int> {
    val sorted = shifts.sortedBy { shiftStartMs(it, tz) }
    val windows = mutableMapOf<String, Int>()
    var paidUntil = Long.MIN_VALUE
    var anchorApplied = anchorMs == null
    for (sh in sorted) {
        val start = shiftStartMs(sh, tz)
        val end = shiftEndMs(sh, tz)
        var count = 0
        if (!anchorApplied && anchorMs != null && start >= anchorMs) {
            if (paidUntil == Long.MIN_VALUE || anchorMs >= paidUntil) {
                // Driver went online in Grab Driver at anchorMs before starting this shift.
                count++
                paidUntil = anchorMs + DAY_MS
            }
            anchorApplied = true
        }
        if (paidUntil == Long.MIN_VALUE || start >= paidUntil) {
            count++
            paidUntil = start + DAY_MS
        }
        // still working when the paid window ends: renew, and keep renewing for very long shifts
        while (paidUntil < end) {
            count++
            paidUntil += DAY_MS
        }
        windows[sh.id] = count
    }
    return windows
}

/** Ids of shifts that pay at least one window. */
fun coverChargedIds(
    shifts: List<Shift>,
    tz: TimeZone = TimeZone.currentSystemDefault(),
    anchorMs: Long? = null,
): Set<String> = coverWindows(shifts, tz, anchorMs).filterValues { it > 0 }.keys

/** Windows the live shift has consumed by [now], including the one it will be charged at its start. */
fun liveCoverWindows(
    store: Store,
    startMs: Long,
    nowMs: Long,
    tz: TimeZone = TimeZone.currentSystemDefault(),
): Int {
    val prior = coverPaidUntil(store, tz)
    var paidUntil = if (prior == null || startMs >= prior) startMs + DAY_MS else prior
    var count = if (prior == null || startMs >= prior) 1 else 0
    while (paidUntil < nowMs) {
        count++
        paidUntil += DAY_MS
    }
    return count
}

/** The part of the live insurance that has already renewed beyond the shift's up-front window. */
fun liveRenewedWindows(store: Store, startMs: Long, nowMs: Long): Int {
    val atStart = liveCoverWindows(store, startMs, startMs)
    return (liveCoverWindows(store, startMs, nowMs) - atStart).coerceAtLeast(0)
}

/** How much cover this (unsaved) shift would be charged, honouring duration, breaks, and coverAnchorMs. */
fun draftCoverCharge(
    store: Store,
    date: String,
    start: String,
    hours: Double = 0.0,
    breakMinutes: Int = 0,
): Long {
    val fee = (store.settings.profit.grabInsurance * 100).roundToLong()
    val pseudo = Shift(id = "__draft", date = date, start = start, hours = hours, breakMinutes = breakMinutes)
    val others = store.shifts.filter { it.id != pseudo.id }
    val count = coverWindows(others + pseudo, anchorMs = store.settings.coverAnchorMs)[pseudo.id] ?: 0
    return count * fee
}

/**
 * Re-derives every shift's fee and keeps the linked expense entries in step.
 * Returns the new store plus whether anything actually changed.
 */
fun recomputeCover(store: Store, now: String = nowIso()): Pair<Store, Boolean> {
    val fee = (store.settings.profit.grabInsurance * 100).roundToLong()
    val windows = coverWindows(store.shifts, anchorMs = store.settings.coverAnchorMs)
    var changed = false

    val shifts = store.shifts.map { sh ->
        val want = (windows[sh.id] ?: 0) * fee
        if ((sh.grabFee ?: 0L) != want) { changed = true; sh.copy(grabFee = want) } else sh
    }

    val byId = store.entries.associateBy { it.id }.toMutableMap()
    val removedFeeIds = mutableSetOf<String>()
    val restoredFeeIds = mutableSetOf<String>()
    for (sh in shifts) {
        val id = "fee-${sh.id}"
        val current = byId[id]
        val want = sh.grabFee ?: 0L
        if (want <= 0) {
            if (current != null) {
                byId.remove(id)
                removedFeeIds += id
                changed = true
            }
            continue
        }
        if (id in store.tomb.ids) {
            restoredFeeIds += id
            changed = true
        }
        val needsUpdate = current == null || current.amount != want || current.date != sh.date
        if (needsUpdate) {
            byId[id] = Entry(
                id = id, date = sh.date, type = "expense", cat = "grabfee", amount = want,
                note = "Grab insurance", updated = now,
                loggedAt = current?.loggedAt ?: now,
            )
            changed = true
        }
    }

    if (!changed) return store to false
    val nextTombIds = (store.tomb.ids.filterNot { it in restoredFeeIds } + removedFeeIds).distinct()
    val updated = store.copy(
        shifts = shifts,
        entries = byId.values.toList(),
        tomb = store.tomb.copy(ids = nextTombIds),
        updatedAt = now,
    )
    return updated to true
}

/**
 * When the paid 24h insurance window ends: derived from shifts, refined by an optional
 * user-set [Settings.coverAnchorMs] (when the driver actually went online in Grab Driver).
 *
 * If [coverAnchorMs] falls earlier inside the latest shift's 24h window (e.g. went online
 * at 08:00, started shift at 08:45), the earlier 08:00 + 24h expiry wins so Baki warns on time.
 * Once a newer shift starts after the anchor expires, the shift timeline takes over naturally.
 */
fun coverPaidUntil(store: Store, tz: TimeZone = TimeZone.currentSystemDefault()): Long? {
    val anchor = store.settings.coverAnchorMs
    val sorted = store.shifts.sortedBy { shiftStartMs(it, tz) }
    var paidUntil = Long.MIN_VALUE
    var anchorApplied = anchor == null
    for (sh in sorted) {
        val start = shiftStartMs(sh, tz)
        val end = shiftEndMs(sh, tz)
        if (!anchorApplied && anchor != null && start >= anchor) {
            // Driver went online in Grab Driver before this shift started: Grab's 24h clock began at `anchor`.
            if (paidUntil == Long.MIN_VALUE || anchor >= paidUntil) {
                paidUntil = anchor + DAY_MS
            }
            anchorApplied = true
        }
        if (paidUntil == Long.MIN_VALUE || start >= paidUntil) {
            paidUntil = start + DAY_MS
        }
        while (paidUntil < end) {
            paidUntil += DAY_MS
        }
    }
    if (!anchorApplied && anchor != null) {
        if (paidUntil == Long.MIN_VALUE || anchor >= paidUntil) {
            paidUntil = anchor + DAY_MS
        }
    }
    return if (paidUntil == Long.MIN_VALUE) null else paidUntil
}

/**
 * Parse a local "HH:mm" clock string into the most recent epoch ms at or before [nowMs].
 * If the typed clock is more than 1 minute in the future today (e.g. typing "23:45" at 00:30),
 * it resolves to yesterday's occurrence.
 */
@OptIn(ExperimentalTime::class)
fun resolveCoverAnchorMs(
    clockHhMm: String,
    nowMs: Long = nowMillis(),
    tz: TimeZone = TimeZone.currentSystemDefault(),
): Long? {
    val parts = clockHhMm.trim().split(":")
    if (parts.size != 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    val today = Instant.fromEpochMilliseconds(nowMs).toLocalDateTime(tz).date
    val candidate = today.atStartOfDayIn(tz).toEpochMilliseconds() + (h * 60L + m) * 60_000L
    return if (candidate > nowMs + 60_000L) candidate - DAY_MS else candidate
}

/** "00:00" / "14:30" local clock for a moment. */
@OptIn(kotlin.time.ExperimentalTime::class)
fun clockOf(ms: Long, tz: TimeZone = TimeZone.currentSystemDefault()): String {
    val ldt = Instant.fromEpochMilliseconds(ms).toLocalDateTime(tz)
    return "%02d:%02d".format(ldt.hour, ldt.minute)
}
