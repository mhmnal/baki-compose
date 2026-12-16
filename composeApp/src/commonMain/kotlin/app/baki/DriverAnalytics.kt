package app.baki

import kotlinx.datetime.LocalDate
import kotlin.math.ceil
import kotlin.math.roundToLong

data class DayRhythm(
    /** ISO day of week 1=Mon .. 7=Sun */
    val dayOfWeek: Int,
    val label: String,
    val shifts: Int,
    val avgNetPerHourCents: Long,
    val avgNetCents: Long,
)

data class WindowRhythm(
    val id: String,
    val label: String,
    val range: String,
    val shifts: Int,
    val avgNetPerHourCents: Long,
)

data class DriverRhythmReport(
    val days: List<DayRhythm>,
    val windows: List<WindowRhythm>,
    val bestDay: DayRhythm?,
    val bestWindow: WindowRhythm?,
    val sampleShifts: Int,
) {
    /** Short human takeaway when enough shifts exist (>= 3). */
    fun headline(): String? {
        if (sampleShifts < 3) return null
        val d = bestDay
        val w = bestWindow
        return when {
            d != null && w != null -> "Best rhythm: ${d.label} & ${w.label.lowercase()} · RM ${rmCompact(w.avgNetPerHourCents)}/hr"
            d != null -> "Best day: ${d.label} · RM ${rmCompact(d.avgNetPerHourCents)}/hr"
            w != null -> "Best window: ${w.label} · RM ${rmCompact(w.avgNetPerHourCents)}/hr"
            else -> null
        }
    }
}

data class BillsMilestone(
    val unpaidObligationsCents: Long,
    val avgShiftNetCents: Long,
    val shiftsLeft: Int?,
    val allCovered: Boolean,
)

private val WEEKDAY_LABELS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

private data class ShiftWindowSpec(val id: String, val label: String, val range: String, val hours: IntRange)

private val WINDOW_SPECS = listOf(
    ShiftWindowSpec("morning", "Morning", "05–11", 5..10),
    ShiftWindowSpec("midday", "Midday", "11–17", 11..16),
    ShiftWindowSpec("evening", "Evening", "17–23", 17..22),
    ShiftWindowSpec("late", "Late", "23–05", 23..23),
)

private fun windowForHour(hour: Int): String = when (hour) {
    in 5..10 -> "morning"
    in 11..16 -> "midday"
    in 17..22 -> "evening"
    else -> "late"
}

/**
 * Computes weekday (Mon–Sun) and time-of-day window average true net RM/hr from recent completed
 * shifts (>= 0.5h) using the canonical [operatingMetrics] profit definition.
 */
fun computeDriverRhythm(
    store: Store,
    today: String = todayIso(),
    recentDays: Int = 90,
): DriverRhythmReport {
    val cutoff = addDays(today, -recentDays)
    val recent = store.shifts.filter { sh ->
        sh.date >= cutoff && sh.date <= today && sh.hours >= 0.5
    }
    if (recent.isEmpty()) {
        return DriverRhythmReport(
            days = (1..7).map { DayRhythm(it, WEEKDAY_LABELS[it - 1], 0, 0L, 0L) },
            windows = WINDOW_SPECS.map { WindowRhythm(it.id, it.label, it.range, 0, 0L) },
            bestDay = null,
            bestWindow = null,
            sampleShifts = 0,
        )
    }

    val dayRates = Array(7) { mutableListOf<Pair<Long, Long>>() } // (netHrCents, netCents)
    val windowRates = mutableMapOf<String, MutableList<Long>>()
    WINDOW_SPECS.forEach { windowRates[it.id] = mutableListOf() }

    for (sh in recent) {
        val m = operatingMetrics(store, sh)
        val netHrCents = ((m.netHr ?: 0.0) * 100.0).roundToLong()
        val netCents = (m.net * 100.0).roundToLong()
        val dow = runCatching { LocalDate.parse(sh.date).dayOfWeek.ordinal + 1 }.getOrNull() // 1..7
        if (dow != null && dow in 1..7) {
            dayRates[dow - 1].add(netHrCents to netCents)
        }
        val startHour = sh.start.take(2).toIntOrNull()
        if (startHour != null && startHour in 0..23) {
            windowRates[windowForHour(startHour)]?.add(netHrCents)
        }
    }

    val days = (1..7).map { dow ->
        val list = dayRates[dow - 1]
        DayRhythm(
            dayOfWeek = dow,
            label = WEEKDAY_LABELS[dow - 1],
            shifts = list.size,
            avgNetPerHourCents = if (list.isEmpty()) 0L else list.sumOf { it.first } / list.size,
            avgNetCents = if (list.isEmpty()) 0L else list.sumOf { it.second } / list.size,
        )
    }
    val windows = WINDOW_SPECS.map { spec ->
        val list = windowRates[spec.id].orEmpty()
        WindowRhythm(
            id = spec.id,
            label = spec.label,
            range = spec.range,
            shifts = list.size,
            avgNetPerHourCents = if (list.isEmpty()) 0L else list.sum() / list.size,
        )
    }

    val bestDay = days.filter { it.shifts >= 1 && it.avgNetPerHourCents > 0L }
        .maxByOrNull { it.avgNetPerHourCents }
    val bestWindow = windows.filter { it.shifts >= 1 && it.avgNetPerHourCents > 0L }
        .maxByOrNull { it.avgNetPerHourCents }

    return DriverRhythmReport(
        days = days,
        windows = windows,
        bestDay = bestDay,
        bestWindow = bestWindow,
        sampleShifts = recent.size,
    )
}

/**
 * Estimates how many typical shifts remain to clear this month's unpaid bills + commitments,
 * using the median positive net profit of up to the last 15 completed shifts.
 */
fun computeBillsMilestone(store: Store, month: String): BillsMilestone {
    val dueBills = Bills.due(store, month)
    val unpaidBills = dueBills.sumOf { b ->
        if (Bills.isCovered(store, b, Bills.periodOf(b, month))) 0L else b.amount
    }
    val unpaidCommitments = Commitments.unpaidTotal(store, month)
    val totalUnpaid = (unpaidBills + unpaidCommitments).coerceAtLeast(0L)
    val hasAnyObligation = dueBills.isNotEmpty() || Commitments.active(store).any { it.dueDate.take(7) <= month }

    val recentNets = store.shifts
        .sortedWith(compareByDescending<Shift> { it.date }.thenByDescending { it.start })
        .take(15)
        .map { (operatingMetrics(store, it).net * 100.0).roundToLong() }
        .filter { it > 0L }
        .sorted()

    val medianShiftNet = if (recentNets.isEmpty()) 0L else {
        val mid = recentNets.size / 2
        if (recentNets.size % 2 == 1) recentNets[mid]
        else (recentNets[mid - 1] + recentNets[mid]) / 2L
    }

    if (totalUnpaid == 0L) {
        return BillsMilestone(
            unpaidObligationsCents = 0L,
            avgShiftNetCents = medianShiftNet,
            shiftsLeft = 0,
            allCovered = hasAnyObligation,
        )
    }

    val shiftsLeft = if (medianShiftNet > 0L) {
        ceil(totalUnpaid.toDouble() / medianShiftNet.toDouble()).toInt().coerceAtLeast(1)
    } else null

    return BillsMilestone(
        unpaidObligationsCents = totalUnpaid,
        avgShiftNetCents = medianShiftNet,
        shiftsLeft = shiftsLeft,
        allCovered = false,
    )
}

fun formatBillsMilestoneTag(milestone: BillsMilestone): String? = when {
    milestone.allCovered -> "All bills covered"
    milestone.shiftsLeft != null && milestone.shiftsLeft == 1 -> "~1 shift left"
    milestone.shiftsLeft != null && milestone.shiftsLeft > 1 -> "~${milestone.shiftsLeft} shifts left"
    else -> null
}
