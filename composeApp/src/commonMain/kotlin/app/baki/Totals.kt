package app.baki

import kotlin.math.roundToLong

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/** Day and month roll-ups, same rules as dayTotals()/monthTotals() in index.html. */
data class Totals(val income: Long, val expense: Long, val entryCount: Int, val shiftCount: Int) {
    val net: Long get() = income - expense
}

/** The operating truth: shift earnings after accrued running costs, never ledger fee entries. */
data class OperatingTotals(
    val earnings: Long,
    val costs: Long,
    val net: Long,
    val hours: Double,
    val shiftCount: Int,
) {
    val perHour: Double? get() = if (hours > 0.01) net / 100.0 / hours else null
}

private fun operatingFor(store: Store, shifts: List<Shift>): OperatingTotals {
    val cfg = store.settings.profit
    val rows = shifts.map { shiftMetrics(it, cfg, overheadPerHour(store, it.date.take(7))) }
    val earnings = rows.sumOf { it.grossCents }
    val net = rows.sumOf { it.netCents }
    return OperatingTotals(earnings, earnings - net, net, rows.sumOf { it.hrs }, rows.size)
}

fun dayOperating(store: Store, date: String): OperatingTotals =
    operatingFor(store, store.shifts.filter { it.date == date })

fun monthOperating(store: Store, month: String): OperatingTotals =
    operatingFor(store, store.shifts.filter { it.date.startsWith(month) })

fun entriesOn(store: Store, date: String): List<Entry> = store.entries.filter { it.date == date }
fun shiftsOn(store: Store, date: String): List<Shift> = store.shifts.filter { it.date == date }

fun dayTotals(store: Store, date: String): Totals {
    val list = entriesOn(store, date)
    val shifts = shiftsOn(store, date)
    val income = list.filter { it.type == "income" }.sumOf { it.amount } +
        shifts.sumOf { it.gross + it.incentive }
    val expense = list.filter { it.type != "income" }.sumOf { it.amount } +
        shifts.sumOf { if (it.reimbursedTolls) 0L else it.extra }
    return Totals(income, expense, list.size, shifts.size)
}

fun monthTotals(store: Store, month: String): Totals {
    val list = store.entries.filter { it.date.startsWith(month) }
    val shifts = store.shifts.filter { it.date.startsWith(month) }
    val income = list.filter { it.type == "income" }.sumOf { it.amount } +
        shifts.sumOf { it.gross + it.incentive }
    val expense = list.filter { it.type != "income" }.sumOf { it.amount } +
        shifts.sumOf { if (it.reimbursedTolls) 0L else it.extra }
    return Totals(income, expense, list.size, shifts.size)
}

/** Raw money formatting for files and tax output. */
fun rmRaw(cents: Long): String {
    if (cents == Long.MIN_VALUE) return "-92,233,720,368,547,758.08"
    val neg = cents < 0
    val abs = if (neg) -cents else cents
    val whole = abs / 100
    val frac = (abs % 100).toString().padStart(2, '0')
    val grouped = whole.toString().reversed().chunked(3).joinToString(",").reversed()
    return (if (neg) "-" else "") + grouped + "." + frac
}

fun rmRaw(ringgit: Double): String = rmRaw(Math.round(ringgit * 100).toLong())

/** Human label for a category id, falling back to the stored id only when unknown. */
fun categoryLabel(store: Store, id: String): String =
    (store.settings.cats.catsOut + store.settings.cats.catsIn)
        .firstOrNull { it.id == id }?.name
        ?: when (id) {
            "grabfee" -> "Grab fee"
            "cover" -> "Insurance"
            else -> id.replaceFirstChar { it.uppercase() }
        }

/** RM formatting without locale surprises; uses typographic minus. */
fun rm(cents: Long): String {
    val raw = rmRaw(cents)
    return if (raw.startsWith("-")) "\u2212" + raw.drop(1) else raw
}

fun rm(ringgit: Double): String = rm(Math.round(ringgit * 100).toLong())

/** Ringgit (Double) to integer cents, for the hero numbers. */
fun cents(ringgit: Double): Long = Math.round(ringgit * 100)

/**
 * A rolling provision, not a monthly envelope.
 *
 * [accrued] and [spent] are lifetime totals: a big service in November does not reset the reserve
 * to zero on 1 December. [monthAccrued] and [monthSpent] show only the selected calendar month's
 * contribution and withdrawal, so the UI can explain why the reserve moved.
 */
data class Fund(
    val accrued: Double,
    val spent: Double,
    val monthAccrued: Double = accrued,
    val monthSpent: Double = spent,
    val manual: Double = 0.0,
    val monthManual: Double = 0.0,
    val accruedCents: Long = cents(accrued),
    val spentCents: Long = cents(spent),
    val monthAccruedCents: Long = cents(monthAccrued),
    val monthSpentCents: Long = cents(monthSpent),
    val manualCents: Long = cents(manual),
    val monthManualCents: Long = cents(monthManual),
) {
    val balanceCents: Long get() = accruedCents - spentCents + manualCents
    val monthNetCents: Long get() = monthAccruedCents - monthSpentCents + monthManualCents
    val balance: Double get() = balanceCents / 100.0
    val monthNet: Double get() = monthNetCents / 100.0
}

data class Funds(val fuel: Fund, val wear: Fund)

fun fundStats(store: Store, month: String? = null): Funds {
    val cfg = store.settings.profit
    var fuelAccCents = 0L
    var wearAccCents = 0L
    var monthFuelAccCents = 0L
    var monthWearAccCents = 0L
    val base = store.settings.reserveBaseOn
    // The reserve is as-of the selected month and optional baseline date.
    fun throughSelected(date: String) = (month == null || date.take(7) <= month) && (base == null || date >= base)
    for (s in store.shifts) {
        if (!throughSelected(s.date)) continue
        val m = shiftMetrics(s, cfg)
        fuelAccCents += m.fuelCents
        wearAccCents += m.wearCents
        if (month == null || s.date.startsWith(month)) {
            monthFuelAccCents += m.fuelCents
            monthWearAccCents += m.wearCents
        }
    }
    val expenses = store.entries.filter { it.type != "income" && throughSelected(it.date) }
    val fuelSpentCents = expenses.filter { isFuelCat(it.cat) }.sumOf { it.amount }
    val wearSpentCents = expenses.filter { it.cat == "maintenance" || it.cat == "carwash" || it.cat == "roadtax" }
        .sumOf { it.amount }
    val monthExpenses = expenses.filter { month == null || it.date.startsWith(month) }
    val monthFuelSpentCents = monthExpenses.filter { isFuelCat(it.cat) }.sumOf { it.amount }
    val monthWearSpentCents = monthExpenses.filter { it.cat == "maintenance" || it.cat == "carwash" || it.cat == "roadtax" }
        .sumOf { it.amount }
    var fuelManualCents = 0L
    var wearManualCents = 0L
    var monthFuelManualCents = 0L
    var monthWearManualCents = 0L
    for (tx in store.reserveTxns) {
        if (!throughSelected(tx.date)) continue
        when (tx.fund) {
            "fuel" -> {
                fuelManualCents += tx.amount
                if (month == null || tx.date.startsWith(month)) monthFuelManualCents += tx.amount
            }
            "wear" -> {
                wearManualCents += tx.amount
                if (month == null || tx.date.startsWith(month)) monthWearManualCents += tx.amount
            }
        }
    }
    return Funds(
        Fund(
            accrued = fuelAccCents / 100.0,
            spent = fuelSpentCents / 100.0,
            monthAccrued = monthFuelAccCents / 100.0,
            monthSpent = monthFuelSpentCents / 100.0,
            manual = fuelManualCents / 100.0,
            monthManual = monthFuelManualCents / 100.0,
            accruedCents = fuelAccCents,
            spentCents = fuelSpentCents,
            monthAccruedCents = monthFuelAccCents,
            monthSpentCents = monthFuelSpentCents,
            manualCents = fuelManualCents,
            monthManualCents = monthFuelManualCents,
        ),
        Fund(
            accrued = wearAccCents / 100.0,
            spent = wearSpentCents / 100.0,
            monthAccrued = monthWearAccCents / 100.0,
            monthSpent = monthWearSpentCents / 100.0,
            manual = wearManualCents / 100.0,
            monthManual = monthWearManualCents / 100.0,
            accruedCents = wearAccCents,
            spentCents = wearSpentCents,
            monthAccruedCents = monthWearAccCents,
            monthSpentCents = monthWearSpentCents,
            manualCents = wearManualCents,
            monthManualCents = monthWearManualCents,
        ),
    )
}

/** Expense totals per category, biggest first. */
fun expensesByCategory(store: Store, month: String): List<Pair<String, Long>> =
    store.entries
        .filter { it.type != "income" && it.date.startsWith(month) }
        .groupBy { it.cat }
        .mapValues { (_, rows) -> rows.sumOf { it.amount } }
        .toList()
        .sortedByDescending { it.second }

/** Every day in the month that has activity, with its totals. */
fun monthDays(store: Store, month: String): List<Pair<String, Totals>> =
    (store.entries.map { it.date } + store.shifts.map { it.date })
        .filter { it.startsWith(month) }
        .distinct().sorted()
        .map { it to dayTotals(store, it) }

/** Shift a date by whole days. */
fun addDays(date: String, days: Int): String = LocalDate.parse(date).plus(DatePeriod(days = days)).toString()

/** Monday of the week containing [date]. */
fun weekStartOf(date: String): String {
    val d = LocalDate.parse(date)
    return addDays(date, -d.dayOfWeek.ordinal)   // Monday = 0 in kotlinx-datetime
}

fun weekTotals(store: Store, startIso: String): Totals {
    val days = (0 until 7).map { addDays(startIso, it) }
    val entries = store.entries.filter { it.date in days }
    val shifts = store.shifts.filter { it.date in days }
    val income = entries.filter { it.type == "income" }.sumOf { it.amount } +
        shifts.sumOf { it.gross + it.incentive }
    val expense = entries.filter { it.type != "income" }.sumOf { it.amount } +
        shifts.sumOf { if (it.reimbursedTolls) 0L else it.extra }
    return Totals(income, expense, entries.size, shifts.size)
}

/** Month grid: one entry per day, null for padding before the 1st. */
fun monthGrid(month: String): List<String?> {
    val first = LocalDate.parse("$month-01")
    val next = if (first.monthNumber == 12) LocalDate(first.year + 1, 1, 1)
    else LocalDate(first.year, first.monthNumber + 1, 1)
    val length = first.daysUntil(next)
    val lead = first.dayOfWeek.ordinal
    return List(lead) { null } + (1..length).map { "$month-${it.toString().padStart(2, '0')}" }
}

/** "5 November" — the way the web app labels a day. */
fun prettyDate(iso: String): String {
    val d = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
    val month = d.month.name.lowercase().replaceFirstChar { it.uppercase() }
    return "${d.dayOfMonth} $month"
}

/** "24 Nov" — compact companion date for dense rows. */
fun prettyDateShort(iso: String): String {
    val parts = prettyDate(iso).split(" ")
    return if (parts.size >= 2) "${parts[0]} ${parts[1].take(3)}" else prettyDate(iso)
}

/** Local HH:mm for a creation timestamp; null for rows that predate the field. */
fun loggedTime(iso: String): String? {
    if (iso.isBlank()) return null
    return runCatching {
        val t = Instant.parse(iso).toLocalDateTime(TimeZone.currentSystemDefault())
        "%02d:%02d".format(t.hour, t.minute)
    }.getOrNull()
}

/** "MON", "TUE" … */
fun weekdayShort(iso: String): String {
    val d = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return ""
    return d.dayOfWeek.name.take(3)
}


/**
 * The honest money model. These are deliberately different numbers:
 *
 * - recorded: everything the ledger says was earned/spent, including payouts that have not arrived
 * - operating: shift economics after estimated running/cover/overhead, not a cash figure
 * - cash: money actually received minus money actually spent
 * - unpaid: the part of shift earnings with a payout breakdown that has not been received yet
 * - prepaid: active bill payments whose period is after the month being viewed
 *
 * Baki has no opening balance, so cashNet is a cash flow, never a bank balance.
 */
data class CashTruth(
    val recordedNet: Long,
    val operatingNet: Long,
    val cashReceived: Long,
    val cashSpent: Long,
    val cashNet: Long,
    val unpaid: Long,
    val prepaidBills: Long,
    /** The newest statement's last covered day, or null when there is no payout anchor. */
    val payoutAnchor: String?,
)

private fun shiftCashSpent(sh: Shift): Long = if (sh.reimbursedTolls) 0L else sh.extra

private fun isPrepaid(period: String, month: String): Boolean =
    if (period.length == 4) period > month.take(4) else period > month

fun cashTruth(store: Store, month: String? = null): CashTruth {
    val entries = store.entries.filter { month == null || it.date.startsWith(month) }
    val shifts = store.shifts.filter { month == null || it.date.startsWith(month) }
    val incomeEntries = entries.filter { it.type == "income" }.sumOf { it.amount }
    val expenseEntries = entries.filter { it.type != "income" }.sumOf { it.amount }
    val earned = shifts.sumOf { it.gross + it.incentive }
    val tolls = shifts.sumOf { shiftCashSpent(it) }
    val recorded = incomeEntries + earned - expenseEntries - tolls

    val operating = shifts.sumOf {
        shiftMetrics(it, store.settings.profit, overheadPerHour(store, it.date.take(7))).netCents
    }

    // A statement is the only honest settlement anchor. Before its last covered day, a shift is
    // treated as paid; after it, only the payout breakdown counts as cash, and the rest is unpaid.
    // Without a statement we cannot claim settlement, so leave the gap explicit.
    val anchor = statementCoveredUntil(store)
    val receivedShifts = shifts.sumOf { sh ->
        if (anchor != null && sh.date <= anchor) sh.gross + sh.incentive
        else sh.payouts.sumOf { it.c }
    }
    val received = incomeEntries + receivedShifts
    val spent = expenseEntries + tolls
    val unpaid = shifts.sumOf { sh ->
        if (anchor != null && sh.date <= anchor) 0L
        else (sh.gross + sh.incentive - sh.payouts.sumOf { it.c }).coerceAtLeast(0L)
    }

    val prepaid = if (month == null) 0L else store.billPayments
        .filter { it.active && isPrepaid(it.period, month) && entries.any { e -> e.id == it.entryId } }
        .sumOf { it.amount }

    return CashTruth(
        recordedNet = recorded,
        operatingNet = operating,
        cashReceived = received,
        cashSpent = spent,
        cashNet = received - spent,
        unpaid = unpaid,
        prepaidBills = prepaid,
        payoutAnchor = anchor,
    )
}

/** The last day the newest imported statement already accounts for. */
fun statementCoveredUntil(store: Store): String? {
    val st = store.statements.values.maxByOrNull { it.weekStart } ?: return null
    return addDays(st.weekStart, 6)
}

/**
 * Money earned after the last statement period: Grab has not settled it yet.
 * Returns null when there is no statement to anchor against.
 */
fun payoutDue(store: Store): Double? {
    val covered = statementCoveredUntil(store) ?: return null
    val pending = store.shifts.filter { it.date > covered }
    if (pending.isEmpty()) return 0.0
    return pending.sumOf { it.gross + it.incentive } / 100.0
}

/** A fuel purchase that carries an odometer reading. */
data class MeasuredEconomy(val km: Double, val litres: Double, val kml: Double, val fills: Int, val from: String, val to: String)

/**
 * Fuel economy from fill-ups that carry an odometer reading. Partial fills make tank-to-tank
 * unreliable, so this spans first reading to last and counts every litre bought in between —
 * same rule as the web app.
 */
fun measuredEconomy(store: Store): MeasuredEconomy? {
    val price = store.settings.profit.fuelPrice.takeIf { it > 0 } ?: 1.99
    val anchored = store.entries
        .filter { it.type != "income" && isFuelCat(it.cat) && (it.odo ?: 0) > 0 }
        .sortedWith(compareBy<Entry> { it.date }.thenBy { it.odo ?: 0 }.thenBy { it.loggedAt.ifBlank { it.updated } })
    if (anchored.size < 2) return null
    val first = anchored.first()
    val last = anchored.last()
    val km = (last.odo!! - first.odo!!).toDouble()
    // Count every fuel fill strictly after the first anchor up to and including the last anchor
    // (including intermediate fills without an odometer reading so km/L isn't inflated).
    val firstStamp = first.loggedAt.ifBlank { first.updated }
    val lastStamp = last.loggedAt.ifBlank { last.updated }
    val inWindow = store.entries.filter { e ->
        if (e.type == "income" || !isFuelCat(e.cat) || e.id == first.id) return@filter false
        if (e.id == last.id) return@filter true
        if (e.date < first.date || e.date > last.date) return@filter false
        val stamp = e.loggedAt.ifBlank { e.updated }
        val afterFirst = e.date > first.date || (firstStamp.isNotEmpty() && stamp.isNotEmpty() && stamp >= firstStamp)
        val beforeLast = e.date < last.date || lastStamp.isEmpty() || stamp.isEmpty() || stamp <= lastStamp
        afterFirst && beforeLast
    }
    val litres = inWindow.sumOf { (it.amount / 100.0) / price }
    if (km <= 0 || litres <= 0) return null
    return MeasuredEconomy(km, litres, km / litres, anchored.size, first.date, last.date)
}

/** One 4-hour block of a weekday, with the hours spent there and the money earned. */
data class HourBlock(val day: Int, val block: Int, val hours: Double, val net: Double) {
    val rate: Double get() = if (hours > 0) net / hours else 0.0
}

/**
 * Spreads each shift's net across the clock so you can see which windows actually pay.
 * Day 0 = Monday, block 0 = 00:00-04:00.
 */
fun hourHeatmap(store: Store): List<HourBlock> {
    if (store.shifts.isEmpty()) return emptyList()
    val cfg = store.settings.profit

    // One pass to total the hours per month, so the overhead lookup is a map read instead of
    // scanning every shift once per shift (this was O(n^2): 12.7 ms for 520 shifts).
    val hoursByMonth = HashMap<String, Double>(16)
    for (sh in store.shifts) {
        if (sh.hours > 0) {
            val m = sh.date.take(7)
            hoursByMonth[m] = (hoursByMonth[m] ?: 0.0) + sh.hours
        }
    }
    val monthly = monthlyOverhead(cfg)

    val overheadCache = HashMap<String, Double>(16)

    // date parsing and string splitting are the real cost per shift, so memoise both
    val dowCache = HashMap<String, Int>(64)
    val acc = HashMap<Int, DoubleArray>(64)   // key = day * 6 + block
    for (sh in store.shifts) {
        if (sh.hours <= 0) continue
        val month = sh.date.take(7)
        val overheadd = overheadCache.getOrPut(month) { overheadPerHour(store, month) }
        val m = shiftMetrics(sh, cfg, overheadd)
        var dow = dowCache.getOrPut(sh.date) {
            runCatching { LocalDate.parse(sh.date).dayOfWeek.ordinal }.getOrDefault(0)
        }
        // "HH:MM" — slicing avoids allocating a list per shift
        val startHour = if (sh.start.length >= 2) {
            (sh.start.substring(0, 2).toIntOrNull() ?: 0) +
                (if (sh.start.length >= 5) (sh.start.substring(3, 5).toIntOrNull() ?: 0) / 60.0 else 0.0)
        } else 0.0
        var remaining = sh.hours
        var cursor = startHour
        val perHour = m.net / sh.hours
        while (remaining > 0.001) {
            val block = (cursor.toInt() / 4).coerceIn(0, 5)
            val blockEnd = (block + 1) * 4.0
            val take = minOf(remaining, blockEnd - cursor)
            if (take <= 0) break
            val arr = acc.getOrPut(dow * 6 + block) { DoubleArray(2) }
            arr[0] += take
            arr[1] += perHour * take
            cursor += take
            remaining -= take
            if (cursor >= 24.0) {
                cursor -= 24.0
                dow = (dow + 1) % 7
            }
        }
    }
    return acc.entries.map { (k, v) -> HourBlock(k / 6, k % 6, v[0], v[1]) }
}

/** The block with the best rate, once it has a believable sample. */
fun bestHourBlock(store: Store): HourBlock? =
    hourHeatmap(store).filter { it.hours >= 0.5 }.maxByOrNull { it.rate }

// ---------------------------------------------------------------- cost per km

data class MonthCost(val month: String, val km: Double, val running: Double, val upkeep: Double) {
    val total: Double get() = running + upkeep
    val perKm: Double get() = if (km > 0.01) total / km else 0.0
}

/**
 * What a kilometre cost that month: fuel + wear from the distance actually driven, plus real
 * spending on upkeep (service, wash, road tax). Running cost is derived from km so a month with no
 * fill-up does not look artificially cheap.
 */
fun monthCost(store: Store, month: String): MonthCost {
    val cfg = store.settings.profit
    val shifts = store.shifts.filter { it.date.startsWith(month) }
    var km = 0.0
    var running = 0.0
    for (sh in shifts) {
        val m = shiftMetrics(sh, cfg)
        km += m.km
        running += m.fuel + m.wear
    }
    val upkeepCats = setOf("maintenance", "carwash", "roadtax")
    val upkeep = store.entries
        .filter { it.type != "income" && it.cat in upkeepCats && it.date.startsWith(month) }
        .sumOf { it.amount } / 100.0
    return MonthCost(month, km, running, upkeep)
}

/** The last [count] months ending at [endMonth], oldest first. */
fun monthCostSeries(store: Store, endMonth: String, count: Int = 4): List<MonthCost> {
    val endDate = runCatching { LocalDate.parse("$endMonth-01") }.getOrNull()
    return (count - 1 downTo 0).map { back ->
        val m = if (endDate != null) {
            endDate.minus(DatePeriod(months = back)).toString().take(7)
        } else {
            addDays("$endMonth-01", -back * 30).take(7)
        }
        monthCost(store, m)
    }.distinctBy { it.month }
}

// ---------------------------------------------------------------- budgets

data class BudgetUse(
    val cat: String,
    val base: Double,
    val carried: Double,
    val moved: Double,
    val spent: Double,
) {
    val limit: Double get() = base + carried + moved
    val remaining: Double get() = limit - spent
    val fraction: Double get() = if (limit > 0) (spent / limit).coerceIn(0.0, 1.5) else 0.0
    val over: Boolean get() = spent > limit
}

/**
 * Envelopes are a base monthly allocation plus optional carry from the previous month and explicit
 * month moves. Carry is recursive but bounded, so an old unspent envelope can roll forward without
 * an accidental infinite history walk.
 */
fun budgetUsage(store: Store, month: String): List<BudgetUse> {
    val base = store.settings.budgets
    val moves = store.envelopeMoves
    fun spentIn(cat: String, m: String): Double = store.entries
        .filter { it.type != "income" && it.cat == cat && it.date.startsWith(m) }
        .sumOf { it.amount } / 100.0
    fun carryFor(cat: String, m: String, depth: Int = 0): Double {
        if (!store.settings.envelopeCarry || depth >= 6) return 0.0
        val prev = addDays("$m-01", -1).take(7)
        val prevMoved = moves[prev]?.get(cat) ?: 0.0
        val prevSpent = spentIn(cat, prev)
        val priorCarry = carryFor(cat, prev, depth + 1)
        // Do not invent a carry for months with no envelope activity at all.
        if (prevMoved == 0.0 && prevSpent <= 0.0 && priorCarry <= 0.0) return 0.0
        val prevAllocated = (base[cat] ?: 0.0) + priorCarry + prevMoved
        return (prevAllocated - prevSpent).coerceAtLeast(0.0)
    }
    val cats = (base.keys + moves[month].orEmpty().keys).toSet()
    return cats.map { cat ->
        BudgetUse(
            cat = cat,
            base = base[cat] ?: 0.0,
            carried = carryFor(cat, month),
            moved = moves[month]?.get(cat) ?: 0.0,
            spent = spentIn(cat, month),
        )
    }.filter { it.limit > 0.0 }
        .sortedByDescending { it.fraction }
}

enum class BucketKind { RESERVE, CAP }

data class MoneyBucket(
    val id: String,
    val label: String,
    val kind: BucketKind,
    val balanceCents: Long,
    val limitCents: Long? = null,
    val warning: Boolean = false,
    val mode: String = if (kind == BucketKind.CAP) FUND_MODE_MONTHLY_CAP else FUND_MODE_AUTO_KM,
    val targetCents: Long = 0L,
    val linkedCats: List<String> = emptyList(),
)

/** Unified view of auto-accrued reserves, persistent sinking funds, and monthly category caps. */
fun reservesAndCaps(store: Store, month: String): List<MoneyBucket> {
    if (store.settings.reservedFunds.isNotEmpty()) {
        return reservedFundBalances(store, month).map { state ->
            val f = state.fund
            val isCap = f.mode == FUND_MODE_MONTHLY_CAP
            val label = when {
                f.id == "fuel" && f.name == "Fuel" -> "Fuel reserve"
                f.id == "wear" && f.name == "Wear & tear" -> "Wear reserve"
                else -> f.name
            }
            MoneyBucket(
                id = f.id,
                label = label,
                kind = if (isCap) BucketKind.CAP else BucketKind.RESERVE,
                balanceCents = state.balanceCents,
                limitCents = state.limitCents,
                warning = state.warning,
                mode = f.mode,
                targetCents = f.targetCents,
                linkedCats = f.linkedCats,
            )
        }
    }
    val funds = fundStats(store, month)
    val reserves = listOf(
        MoneyBucket(
            id = "fuel",
            label = "Fuel reserve",
            kind = BucketKind.RESERVE,
            balanceCents = funds.fuel.balanceCents,
            warning = funds.fuel.balanceCents < 0L,
            mode = FUND_MODE_AUTO_KM,
            targetCents = cents(store.settings.reserveTargets["fuel"] ?: 0.0),
            linkedCats = listOf("fuel", "petrol"),
        ),
        MoneyBucket(
            id = "wear",
            label = "Wear reserve",
            kind = BucketKind.RESERVE,
            balanceCents = funds.wear.balanceCents,
            warning = funds.wear.balanceCents < 0L,
            mode = FUND_MODE_AUTO_KM,
            targetCents = cents(store.settings.reserveTargets["wear"] ?: 0.0),
            linkedCats = listOf("maintenance", "carwash", "roadtax"),
        ),
    )
    val caps = budgetUsage(store, month).map { b ->
        val name = store.settings.cats.catsOut.firstOrNull { it.id == b.cat }?.name ?: b.cat
        val limitCents = (b.limit * 100.0).roundToLong()
        MoneyBucket(
            id = "cap-${b.cat}",
            label = name,
            kind = BucketKind.CAP,
            balanceCents = ((b.limit - b.spent) * 100.0).roundToLong(),
            limitCents = limitCents,
            warning = b.over || b.fraction >= 0.8,
            mode = FUND_MODE_MONTHLY_CAP,
            targetCents = (b.base * 100.0).roundToLong(),
            linkedCats = listOf(b.cat),
        )
    }
    return reserves + caps
}

/**
 * Consecutive days whose shift earnings beat the target rate, counting back from today.
 * A day with no shift yet does not break the streak (it is still "alive" until midnight).
 */
fun targetStreak(store: Store, today: String): Int {
    val cfg = store.settings.profit
    val target = cfg.targetRate
    if (target <= 0) return 0
    val byDay = store.shifts.groupBy { it.date }
    var day = if (byDay.containsKey(today)) today else addDays(today, -1)
    var streak = 0
    while (true) {
        val shifts = byDay[day] ?: break
        val hours = shifts.sumOf { it.hours }
        if (hours <= 0.01) break
        val net = shifts.sumOf {
            shiftMetrics(it, cfg, overheadPerHour(store, day.substring(0, 7))).net
        }
        if (net / hours < target) break
        streak++
        day = addDays(day, -1)
    }
    return streak
}

/** Categories whose rows are generated from another record; never add them by hand. */
fun isDerivedCategory(cat: String): Boolean = cat == "grabfee"

/** One remembered shortcut: the same category at the same amount, used more than once. */
data class QuickAdd(val cat: String, val cents: Long, val count: Int)

/** The amounts you keep typing — the fastest possible entry is the one you repeat. */
fun quickAdds(store: Store, limit: Int = 4, sinceDays: Int = 60): List<QuickAdd> {
    val cutoff = addDays(todayIso(), -sinceDays)
    return store.entries
        .filter { it.type != "income" && it.amount > 0 && it.date >= cutoff && !isDerivedCategory(it.cat) }
        .groupBy { it.cat to it.amount }
        .map { (key, rows) -> QuickAdd(key.first, key.second, rows.size) }
        .filter { it.count >= 2 }
        .sortedByDescending { it.count }
        .take(limit)
}


/** What one week of driving actually came to. */
data class WeeklyReview(
    val days: Int,
    val hours: Double,
    val net: Long,
    val perHour: Double,
    val fuelPerKm: Double,
    val bestDay: String,
    val bestNet: Long,
)

/** The week that starts on [weekStart]; null when nothing was driven. */
/**
 * The fuel category is "fuel" in current stores and "petrol" in older ones. Every query that
 * means "fuel" goes through here, so a store with either id reports fuel correctly.
 */
fun isFuelCat(id: String): Boolean = id == "fuel" || id == "petrol"

fun weeklyReview(store: Store, weekStart: String): WeeklyReview? {
    val end = addDays(weekStart, 7)
    val shifts = store.shifts.filter { it.date >= weekStart && it.date < end }
    if (shifts.isEmpty()) return null
    val hours = shifts.sumOf { it.hours }
    val metrics = shifts.associateWith { operatingMetrics(store, it) }
    val netCents = metrics.values.sumOf { it.netCents }
    val perHour = if (hours > 0.01) (netCents / 100.0) / hours else 0.0
    val fuel = store.entries
        .filter { it.date >= weekStart && it.date < end && it.type != "income" && isFuelCat(it.cat) }
        .sumOf { it.amount }
    val km = shifts.sumOf { shiftKm(it, store.settings.profit) }
    val fuelPerKm = if (km > 0.5) fuel / 100.0 / km else 0.0
    val byDay = shifts.groupBy { it.date }
        .mapValues { (_, rows) -> rows.sumOf { metrics.getValue(it).netCents } }
    val best = byDay.maxByOrNull { it.value }
    return WeeklyReview(
        days = byDay.size,
        hours = hours,
        net = netCents,
        perHour = perHour,
        fuelPerKm = fuelPerKm,
        bestDay = best?.key.orEmpty(),
        bestNet = best?.value ?: 0L,
    )
}

/** The most recent week that has at least one shift, so the card is never empty. */
fun latestWeekWithData(store: Store, today: String): Pair<String, WeeklyReview>? {
    var start = weekStartOf(today)
    repeat(8) {
        weeklyReview(store, start)?.let { return start to it }
        start = addDays(start, -7)
    }
    return null
}


/**
 * Toll outlay for a month. Grab reimburses tolls instantly from its own trip data, so this is a
 * pass-through: the money returns inside gross earnings. It is shown for route decisions and for the
 * reporting context (where the toll and its reimbursement cancel), never as a cost that reduces net.
 */
data class TollSummary(val paid: Long, val reimbursed: Long) {
    val recordedBack: Boolean get() = reimbursed > 0
}

fun tollSummary(entries: List<Entry>, month: String): TollSummary {
    val inMonth = entries.filter { it.date.startsWith(month) }
    val paid = inMonth.filter { it.cat == "toll" && it.type != "income" }.sumOf { it.amount }
    val back = inMonth.filter { it.cat == "tollback" && it.type == "income" }.sumOf { it.amount }
    return TollSummary(paid, back)
}


/** How the imported statement compares with what the app logged for the same Monday–Sunday week. */
data class StatementCheck(
    val loggedGross: Long,
    val loggedShifts: Int,
    /** insurance windows the app derives for shifts that start in the week */
    val appInsurance: Int,
    /** Null when the import predates insurance-count capture. */
    val statementInsurance: Int?,
    /** Standalone driving income logged under `earnings` outside shifts in the same week. */
    val standaloneEarnings: Long = 0L,
    val standaloneCount: Int = 0,
    /** Statement incentives/tips/other payments already auto-posted for this week. */
    val statementAutoIncome: Long = 0L,
) {
    val totalLoggedGross: Long get() = loggedGross + standaloneEarnings + statementAutoIncome
    val hasLoggedActivity: Boolean get() = loggedShifts > 0 || standaloneCount > 0
    val insuranceKnown: Boolean get() = statementInsurance != null
    val insuranceMatches: Boolean get() = insuranceKnown && appInsurance == statementInsurance
}

fun statementCheck(store: Store, statement: Statement): StatementCheck {
    val start = statement.weekStart
    val end = addDays(start, 7)
    val week = store.shifts.filter { it.date >= start && it.date < end }
    val autoIds = autoStatementEntryIds(start)
    val standalone = store.entries.filter {
        it.date >= start && it.date < end && it.type == "income" &&
            it.cat == "earnings" && it.id !in autoIds
    }
    val statementAuto = store.entries
        .filter { it.id in autoIds && it.type == "income" }
        .sumOf { it.amount }
    val windows = coverWindows(store.shifts, anchorMs = store.settings.coverAnchorMs)
    val appInsurance = week.sumOf { windows[it.id] ?: 0 }
    return StatementCheck(
        loggedGross = week.sumOf { it.gross + it.incentive },
        loggedShifts = week.size,
        appInsurance = appInsurance,
        statementInsurance = statement.insuranceCount,
        standaloneEarnings = standalone.sumOf { it.amount },
        standaloneCount = standalone.size,
        statementAutoIncome = statementAuto,
    )
}

/** Shifts in a Monday-Sunday week whose net rate is below the configured floor. */
fun shiftsBelowTarget(store: Store, weekStart: String, target: Double): List<Shift> {
    if (target <= 0) return emptyList()
    val end = addDays(weekStart, 7)
    return store.shifts.filter { it.date >= weekStart && it.date < end }.filter { sh ->
        if (sh.hours <= 0.01) return@filter false
        val m = shiftMetrics(sh, store.settings.profit, overheadPerHour(store, sh.date.take(7)))
        (m.netHr ?: 0.0) < target
    }
}


/** Per-shift payout reconciliation: recorded earnings versus cash actually received. */
data class PayoutTruth(
    val recorded: Long,
    val received: Long,
    val outstanding: Long,
    val count: Int,
) {
    val isSettled: Boolean get() = outstanding <= 0L
    val overpaid: Long get() = (received - recorded).coerceAtLeast(0L)
}

fun payoutTruth(shift: Shift): PayoutTruth {
    val recorded = (shift.gross + shift.incentive).coerceAtLeast(0L)
    val received = shift.payouts.sumOf { it.c }
    return PayoutTruth(
        recorded = recorded,
        received = received,
        outstanding = (recorded - received).coerceAtLeast(0L),
        count = shift.payouts.size,
    )
}
