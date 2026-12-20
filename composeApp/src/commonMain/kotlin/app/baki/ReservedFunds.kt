package app.baki

import kotlin.math.roundToLong

const val FUND_MODE_AUTO_KM = "auto_km"
const val FUND_MODE_MONTHLY_CAP = "monthly_cap"
const val FUND_MODE_SINKING = "sinking"

private val VALID_FUND_ID = Regex("^[a-zA-Z0-9_-]{1,64}$")
private val ISO_DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")

fun isValidFundId(id: String): Boolean = VALID_FUND_ID.matches(id)

fun isCoreAutoFund(id: String): Boolean = id == "fuel" || id == "wear"

/** Computed state for a single [ReservedFund] in a given month. */
data class ReservedFundBalance(
    val fund: ReservedFund,
    val balanceCents: Long,
    val limitCents: Long? = null,
    val accruedCents: Long = 0L,
    val spentCents: Long = 0L,
    val manualCents: Long = 0L,
    val warning: Boolean = false,
)

/**
 * Deterministic, idempotent one-time synthesis of [Settings.reservedFunds] from legacy
 * `budgets`, `envelopeCarry`, `envelopeMoves`, and `reserveTargets`.
 *
 * - Never mutates or erases `entries`, `shifts`, or existing `reserveTxns`.
 * - Preserves legacy wire fields intact so older clients never drop data on sync.
 * - Re-running is a no-op (no duplicate funds or `mig-env-*` transactions).
 */
fun migrateEnvelopesToFunds(
    store: Store,
    migrationDate: String = todayIso(),
    now: String = nowIso(),
): Store {
    val currentMonth = migrationDate.take(7)
    val deadIds = store.tomb.ids.toSet()
    val byId = LinkedHashMap<String, ReservedFund>()
    store.settings.reservedFunds.forEach { if (it.id !in deadIds) byId[it.id] = it }

    var changed = false

    fun seedAutoFund(id: String, name: String, linkedCats: List<String>) {
        if (id in byId || id in deadIds) return
        val targetRm = store.settings.reserveTargets[id] ?: 0.0
        byId[id] = ReservedFund(
            id = id,
            name = name,
            mode = FUND_MODE_AUTO_KM,
            linkedCats = linkedCats,
            targetCents = (targetRm.coerceAtLeast(0.0) * 100.0).roundToLong(),
            carryOver = true,
            active = true,
            updated = now,
        )
        changed = true
    }

    seedAutoFund("fuel", "Fuel", listOf("fuel", "petrol"))
    seedAutoFund("wear", "Wear & tear", listOf("maintenance", "carwash", "roadtax"))

    val legacyUsage = budgetUsage(store, currentMonth).associateBy { it.cat }
    val newTxns = store.reserveTxns.toMutableList()
    val existingTxnIds = store.reserveTxns.map { it.id }.toMutableSet()

    val legacyBudgetCats = (store.settings.budgets.keys + store.envelopeMoves[currentMonth].orEmpty().keys)
        .distinct()
        .sorted()

    for (catId in legacyBudgetCats) {
        val baseRm = store.settings.budgets[catId] ?: 0.0
        val use = legacyUsage[catId]
        if (baseRm <= 0.0 && (use == null || use.limit <= 0.0)) continue
        val fundId = "env-$catId"
        if (!isValidFundId(fundId) || fundId in byId || fundId in deadIds) continue

        val carry = store.settings.envelopeCarry
        val label = store.settings.cats.catsOut.firstOrNull { it.id == catId }?.name
            ?: catId.replaceFirstChar { it.uppercase() }
        val baseCents = (baseRm.coerceAtLeast(0.0) * 100.0).roundToLong()

        byId[fundId] = ReservedFund(
            id = fundId,
            name = label,
            mode = if (carry) FUND_MODE_SINKING else FUND_MODE_MONTHLY_CAP,
            linkedCats = listOf(catId),
            targetCents = baseCents,
            carryOver = carry,
            active = true,
            updated = now,
        )
        changed = true

        // For carrying envelopes migrated to persistent sinking funds, bake the full current-month
        // allocation (base + carried + moved) into one idempotent opening txn dated YYYY-MM-01 so
        // balance = txns - spend(from YYYY-MM-01) matches legacy use.remaining to the exact cent.
        // For non-carrying monthly caps, only carry explicit current-month envelopeMoves (zero phantom carry).
        val openingCents = when {
            use == null -> 0L
            carry -> ((use.base + use.carried + use.moved) * 100.0).roundToLong()
            else -> (use.moved * 100.0).roundToLong()
        }
        val migId = "mig-env-$catId-$currentMonth"
        if (openingCents != 0L && migId !in existingTxnIds && migId !in deadIds) {
            newTxns += ReserveTxn(
                id = migId,
                fund = fundId,
                amount = openingCents,
                date = "$currentMonth-01",
                note = "Migrated envelope carry",
                updated = now,
            )
            existingTxnIds += migId
            changed = true
        }
    }

    if (!changed) return store
    return store.copy(
        settings = store.settings.copy(reservedFunds = byId.values.toList()),
        reserveTxns = newTxns,
        updatedAt = maxOf(store.updatedAt, now),
    )
}

/**
 * Compute exact integer-cent balances for all active [Settings.reservedFunds] as of [month].
 *
 * - `auto_km`: exact parity with [fundStats] for `"fuel"` and `"wear"`.
 * - `sinking`: persistent balance = `sum(txns through month) - sum(linkedSpend from startDate through month)`
 *   (never expires after 6 months).
 * - `monthly_cap`: monthly allowance = `targetCents + monthManualTxns - monthSpend`.
 */
fun reservedFundBalances(store: Store, month: String): List<ReservedFundBalance> {
    val activeFunds = store.settings.reservedFunds.filter { it.active }
    if (activeFunds.isEmpty()) return emptyList()

    val autoStats = fundStats(store, month)
    val results = mutableListOf<ReservedFundBalance>()

    for (fund in activeFunds) {
        when (fund.mode) {
            FUND_MODE_AUTO_KM -> {
                val stat = when (fund.id) {
                    "fuel" -> autoStats.fuel
                    "wear" -> autoStats.wear
                    else -> null
                }
                if (stat != null) {
                    val balanceCents = (stat.balance * 100.0).roundToLong()
                    results += ReservedFundBalance(
                        fund = fund,
                        balanceCents = balanceCents,
                        limitCents = fund.targetCents.takeIf { it > 0L },
                        accruedCents = (stat.accrued * 100.0).roundToLong(),
                        spentCents = (stat.spent * 100.0).roundToLong(),
                        manualCents = (stat.manual * 100.0).roundToLong(),
                        warning = balanceCents < 0L,
                    )
                }
            }

            FUND_MODE_SINKING -> {
                val txns = store.reserveTxns.filter { it.fund == fund.id && it.date.take(7) <= month }
                val manualCents = txns.sumOf { it.amount }
                val earliestTxnDate = txns.mapNotNull { it.date.takeIf(ISO_DATE::matches) }.minOrNull()
                val updatedDate = fund.updated.take(10).takeIf(ISO_DATE::matches)
                val startDate = listOfNotNull(earliestTxnDate, updatedDate).minOrNull() ?: "$month-01"
                val linked = fund.linkedCats.toSet()
                val spentCents = if (linked.isEmpty()) 0L else {
                    store.entries
                        .filter {
                            it.type != "income" &&
                                it.cat in linked &&
                                it.date >= startDate &&
                                it.date.take(7) <= month
                        }
                        .sumOf { it.amount }
                }
                val balanceCents = manualCents - spentCents
                results += ReservedFundBalance(
                    fund = fund,
                    balanceCents = balanceCents,
                    limitCents = fund.targetCents.takeIf { it > 0L },
                    spentCents = spentCents,
                    manualCents = manualCents,
                    warning = balanceCents < 0L,
                )
            }

            FUND_MODE_MONTHLY_CAP -> {
                val monthManual = store.reserveTxns
                    .filter { it.fund == fund.id && it.date.startsWith(month) }
                    .sumOf { it.amount }
                val linked = fund.linkedCats.toSet()
                val monthSpent = if (linked.isEmpty()) 0L else {
                    store.entries
                        .filter { it.type != "income" && it.cat in linked && it.date.startsWith(month) }
                        .sumOf { it.amount }
                }
                val limitCents = (fund.targetCents + monthManual).coerceAtLeast(0L)
                val remainingCents = limitCents - monthSpent
                val frac = if (limitCents > 0L) monthSpent.toDouble() / limitCents.toDouble() else 0.0
                results += ReservedFundBalance(
                    fund = fund,
                    balanceCents = remainingCents,
                    limitCents = limitCents,
                    spentCents = monthSpent,
                    manualCents = monthManual,
                    warning = monthSpent > limitCents || frac >= 0.8,
                )
            }
        }
    }

    // Order cleanly: Fuel, Wear, other auto_km, sinking funds, then monthly caps (most strained first).
    return results.sortedWith(
        compareBy<ReservedFundBalance>(
            {
                when {
                    it.fund.id == "fuel" -> 0
                    it.fund.id == "wear" -> 1
                    it.fund.mode == FUND_MODE_AUTO_KM -> 2
                    it.fund.mode == FUND_MODE_SINKING -> 3
                    else -> 4
                }
            },
            {
                if (it.fund.mode == FUND_MODE_MONTHLY_CAP) {
                    val lim = (it.limitCents ?: 0L).coerceAtLeast(1L)
                    -(it.spentCents.toDouble() / lim.toDouble())
                } else 0.0
            },
            { it.fund.name.lowercase() },
        ),
    )
}

/** Total positive set-aside cents across auto_km and sinking funds (excludes soft monthly spending caps). */
fun totalReservedSavingsCents(buckets: List<MoneyBucket>): Long =
    buckets.filter { it.kind == BucketKind.RESERVE && it.balanceCents > 0L }.sumOf { it.balanceCents }
