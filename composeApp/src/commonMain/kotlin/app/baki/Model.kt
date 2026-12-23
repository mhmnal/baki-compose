package app.baki

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Mirror of the JSON the tracker server stores. Field names and units are unchanged:
 * money is integer cents, distance is km, hours is decimal hours.
 */
@Serializable
data class Entry(
    val id: String,
    val date: String,
    val type: String = "expense",
    val cat: String = "other",
    val amount: Long,
    val note: String = "",
    /** last edit, used by sync */
    val updated: String = "",
    /** immutable creation time; blank on rows imported before this field existed */
    val loggedAt: String = "",
    val odo: Int? = null,
    val sample: Boolean? = null,
)

/** A page note is keyed by ISO date; `updated` makes sync last-writer-wins. */
@Serializable
data class DayNote(
    val text: String = "",
    val updated: String = "",
)

/** A reviewed day page. Closing is a stamp, not a lock: edits remain allowed. */
@Serializable
data class DayClose(
    val closed: Boolean = true,
    val updated: String = "",
)

/** A week-level statement reconciliation mark, separate from the imported statement itself. */
@Serializable
data class StatementMark(
    val reconciled: Boolean = true,
    val updated: String = "",
)

/** Review state for one Monday–Sunday week. Not a ledger lock. */
@Serializable
data class WeekClose(
    @SerialName("week_start") val weekStart: String,
    @SerialName("received_cents") val receivedCents: Long = 0,
    @SerialName("closed_at") val closedAt: String = "",
    val updated: String = "",
    val note: String = "",
)

/** A virtual movement in or out of a reserve. Positive is a top-up; negative is a withdrawal. */
@Serializable
data class ReserveTxn(
    val id: String,
    val fund: String,
    /** cents; signed */
    val amount: Long,
    val date: String,
    val note: String = "",
    val updated: String = "",
)

@Serializable
data class Payout(
    val c: Long,
    val at: Long,
    /** Empty for observed payouts; "statement:YYYY-MM-DD" for an allocation from a statement. */
    val source: String = "",
)

@Serializable
data class Shift(
    val id: String,
    val date: String,
    val start: String = "",
    val hours: Double = 0.0,
    /** Break time excluded from [hours], kept so cover uses the real wall-clock end. */
    val breakMinutes: Int = 0,
    val odoStart: Double? = null,
    val odoEnd: Double? = null,
    val km: Double = 0.0,
    val gross: Long = 0,
    val incentive: Long = 0,
    val extra: Long = 0,
    /** Grab paid these tolls back; the amount stays recorded but is not an operating cost. */
    val reimbursedTolls: Boolean = false,
    @SerialName("kmPerLitre") val kmPerLitre: Double? = null,
    val grabFee: Long? = null,
    val note: String = "",
    val updated: String = "",
    val payouts: List<Payout> = emptyList(),
    val sample: Boolean? = null,
)

/** A recurring commitment. Its payment is an ordinary expense plus a [BillPayment] link. */
@Serializable data class Bill(
    val id: String,
    val name: String,
    /** cents */
    val amount: Long,
    /** "monthly" or "annual" */
    val cadence: String = "monthly",
    val category: String,
    /** a leftover goal, never a due bill (e.g. the car loan the family covers) */
    val optional: Boolean = false,
    /** annual bills renew in this month (1..12) */
    val anchorMonth: Int? = null,
    /** optional day of month the bill is due (1..31) */
    val dueDay: Int? = null,
    val updated: String = "",
    /** soft delete: bills have no tombstone, so removal is a flag the server keeps */
    val active: Boolean = true,
)

/** A one-off dated commitment such as a phone instalment. */
@Serializable data class Commitment(
    val id: String,
    val name: String,
    /** cents */
    val amount: Long,
    /** ISO date (YYYY-MM-DD); this is a real due date, not a billing period. */
    val dueDate: String,
    val category: String = "other",
    val note: String = "",
    val updated: String = "",
    /** Set when paid; the linked expense is the cash movement. */
    val paidAt: String = "",
    val entryId: String = "",
    /** soft delete, so removal syncs without deleting an expense */
    val active: Boolean = true,
)

/** "This bill's 2026-12 (or 2026) period was paid by this entry." */
@Serializable data class BillPayment(
    val billId: String,
    /** "YYYY-MM" for monthly, "YYYY" for annual */
    val period: String,
    val amount: Long,
    val entryId: String,
    val paidAt: String,
    val updated: String = "",
    /** unlinking clears the flag instead of deleting the row, so the removal syncs */
    val active: Boolean = true,
)

@Serializable
data class OdometerReading(
    val id: String,
    val date: String,
    val km: Int,
    val note: String = "",
    val updated: String = "",
)

/** One-off dated commitments, scoped exactly like bills: only the selected month affects cash. */
object Commitments {
    fun active(store: Store): List<Commitment> = store.commitments.filter { it.active }

    /** A payment only counts while its linked expense still exists. */
    fun isPaid(store: Store, c: Commitment): Boolean =
        c.paidAt.isNotBlank() && c.entryId.isNotBlank() && store.entries.any { it.id == c.entryId }

    /** Commitments due in this month or earlier. Future months are excluded. */
    fun unpaidIn(store: Store, month: String): List<Commitment> =
        active(store)
            .filter { it.dueDate.take(7) <= month && !isPaid(store, it) }
            .sortedBy { it.dueDate }

    fun unpaidTotal(store: Store, month: String): Long = unpaidIn(store, month).sumOf { it.amount }
}

@Serializable data class Cat(val id: String, val name: String, val icon: String)

@Serializable
data class Cats(
    @SerialName("in") val catsIn: List<Cat> = emptyList(),
    @SerialName("out") val catsOut: List<Cat> = emptyList(),
)

@Serializable
data class Profit(
    val fuelPrice: Double = 1.99,
    val kmPerLitre: Double = 11.0,
    val wearPerKm: Double = 0.09,
    val targetRate: Double = 18.0,
    val avgSpeed: Double = 30.0,
    val grabInsurance: Double = 7.5,
    /** fixed costs that exist whether you drive or not, spread over the hours you did drive */
    val loanMonthly: Double = 0.0,
    val roadTaxYearly: Double = 0.0,
    val carInsuranceYearly: Double = 0.0,
)

@Serializable
data class Settings(
    val name: String = "",
    val cats: Cats = Cats(),
    val profit: Profit = Profit(),
    /**
     * Multiplier applied to GPS-tracked distance when a live shift ends. Chords under-measure a
     * curving route, so the raw track usually reads short; this is calibrated against the odometer.
     */
    val gpsCorrection: Double = 1.0,
    /** Monthly spending caps in ringgit, keyed by category id. Empty = no budgets set. */
    val budgets: Map<String, Double> = emptyMap(),
    /** Optional daily food cap in cents; null means no daily guardrail. */
    val dailyFoodCapCents: Long? = null,
    /** Optional service target. Deliberately user-set; Baki must not invent an interval. */
    val nextServiceKm: Int? = null,
    /** ISO date for the next service, or null. */
    val nextServiceOn: String? = null,
    /** Carry positive envelope remainder into the next month. */
    val envelopeCarry: Boolean = false,
    /** Explicit reserve target in RM, keyed by fuel/wear. Empty = one-month default. */
    val reserveTargets: Map<String, Double> = emptyMap(),
    /** Service odometer baseline for a new car / reset; synced like the rest of the ledger. */
    val serviceOdoBase: Int? = null,
    val serviceOdoBaseOn: String? = null,
    /** Planned share of a weekly payout kept back for tax/insurance; planning only. */
    val setAsidePercent: Int = 0,
    /** Forward savings goals (e.g. car buffer, phone fund); planning only. */
    val goals: List<SavingsGoal> = emptyList(),
    /** Optional ISO date baseline for Fuel & Wear reserves; ignores older history. */
    val reserveBaseOn: String? = null,
    /** Optional offset in cents so Plan's Safe to Spend aligns with real-world cash on hand. */
    val cashOffsetCents: Long = 0L,
    /** ISO date when cashOffsetCents was last anchored, or null when unanchored. */
    val cashAnchoredOn: String? = null,
    /** Epoch ms when Grab Driver actually deducted the current 24h cover (when driver went online). */
    val coverAnchorMs: Long? = null,
    /** Optional Stage-2 daily net take-home target in cents; null auto-derives from bills & goals. */
    val dailyNetTargetCents: Long? = null,
    /** User-activated vehicle maintenance & renewal trackers (Oil, CVT, Tyres, Road Tax, EVP, Puspakom). */
    val vehicleTrackers: List<VehicleTracker> = emptyList(),
    /** Unified reserved funds (auto_km, monthly_cap, sinking). Empty means legacy dual-read fallback. */
    val reservedFunds: List<ReservedFund> = emptyList(),
    /** Opt-in: subtract positive reserved fund balances from Plan's Safe to Spend hero. */
    val deductReservesFromSafeToSpend: Boolean = false,
    /** Per-field ISO timestamps so concurrent offline settings edits merge cleanly instead of whole-object LWW. */
    val fieldUpdated: Map<String, String> = emptyMap(),
)

/** Stamp [fieldUpdated] for every [Settings] field that differs between [prev] and [next]. */
fun stampChangedSettingsFields(prev: Settings, next: Settings, at: String = nowIso()): Settings {
    if (prev == next) return next
    val stamps = LinkedHashMap<String, String>(prev.fieldUpdated)
    stamps.putAll(next.fieldUpdated)
    fun check(key: String, a: Any?, b: Any?) {
        if (a != b) stamps[key] = at
    }
    check("name", prev.name, next.name)
    check("cats", prev.cats, next.cats)
    check("profit", prev.profit, next.profit)
    check("gpsCorrection", prev.gpsCorrection, next.gpsCorrection)
    check("budgets", prev.budgets, next.budgets)
    check("dailyFoodCapCents", prev.dailyFoodCapCents, next.dailyFoodCapCents)
    check("nextServiceKm", prev.nextServiceKm, next.nextServiceKm)
    check("nextServiceOn", prev.nextServiceOn, next.nextServiceOn)
    check("envelopeCarry", prev.envelopeCarry, next.envelopeCarry)
    check("reserveTargets", prev.reserveTargets, next.reserveTargets)
    check("serviceOdoBase", prev.serviceOdoBase, next.serviceOdoBase)
    check("serviceOdoBaseOn", prev.serviceOdoBaseOn, next.serviceOdoBaseOn)
    check("setAsidePercent", prev.setAsidePercent, next.setAsidePercent)
    check("goals", prev.goals, next.goals)
    check("reserveBaseOn", prev.reserveBaseOn, next.reserveBaseOn)
    check("cashOffsetCents", prev.cashOffsetCents, next.cashOffsetCents)
    check("cashAnchoredOn", prev.cashAnchoredOn, next.cashAnchoredOn)
    check("coverAnchorMs", prev.coverAnchorMs, next.coverAnchorMs)
    check("dailyNetTargetCents", prev.dailyNetTargetCents, next.dailyNetTargetCents)
    check("vehicleTrackers", prev.vehicleTrackers, next.vehicleTrackers)
    check("reservedFunds", prev.reservedFunds, next.reservedFunds)
    check("deductReservesFromSafeToSpend", prev.deductReservesFromSafeToSpend, next.deductReservesFromSafeToSpend)
    return if (stamps == next.fieldUpdated) next else next.copy(fieldUpdated = stamps)
}

/** Unified set-aside fund stored inside Settings (zero SQLite schema version bump). */
@Serializable
data class ReservedFund(
    val id: String,
    val name: String,
    /** "auto_km" | "monthly_cap" | "sinking" */
    val mode: String,
    val linkedCats: List<String> = emptyList(),
    val targetCents: Long = 0L,
    val carryOver: Boolean = true,
    val active: Boolean = true,
    val updated: String = "",
)

/** A km-interval or date-renewal vehicle tracker stored inside Settings (no schema bump). */
@Serializable
data class VehicleTracker(
    val id: String,
    val name: String,
    /** "km" or "date" */
    val kind: String,
    val targetKm: Int? = null,
    val intervalKm: Int? = null,
    val targetDate: String? = null,
    val intervalMonths: Int? = null,
    val updated: String = "",
)

@Serializable
data class SavingsGoal(
    val id: String,
    val name: String,
    val targetCents: Long,
    val savedCents: Long = 0L,
    val perShiftCents: Long = 3000L,
)

@Serializable
data class Tomb(
    val ids: List<String> = emptyList(),
    val cats: List<String> = emptyList(),
)

@Serializable
data class Statement(
    @SerialName("week_start") val weekStart: String,
    @SerialName("range_text") val rangeText: String = "",
    val income: Double = 0.0,
    val deductions: Double = 0.0,
    val weekly: Double = 0.0,
    @SerialName("transport_net") val transportNet: Double = 0.0,
    @SerialName("delivery_net") val deliveryNet: Double = 0.0,
    @SerialName("pickup_fares") val pickupFares: Double = 0.0,
    @SerialName("trip_fares") val tripFares: Double = 0.0,
    @SerialName("other_income") val otherIncome: Double = 0.0,
    @SerialName("other_payments") val otherPayments: Double = 0.0,
    val incentives: Double = 0.0,
    val tips: Double = 0.0,
    /** Weekly Net Grab Service Fee shown in the new earnings breakdown. Informational only. */
    @SerialName("net_gsf") val netGsf: Double = 0.0,
    @SerialName("net_gsf_rate") val netGsfRate: Double = 0.0,
    @SerialName("delivery_incentive") val deliveryIncentive: Double = 0.0,
    /** Null for old imports that predate insurance-count capture. */
    @SerialName("insurance_count") val insuranceCount: Int? = null,
    val consistent: Boolean = false,
    @SerialName("imported_at") val importedAt: String = "",
) {
    /** Canonical integer-cent accessors over the legacy Double wire fields. */
    val incomeCents: Long get() = cents(income)
    val deductionsCents: Long get() = cents(deductions)
    val weeklyCents: Long get() = cents(weekly)
    val transportNetCents: Long get() = cents(transportNet)
    val deliveryNetCents: Long get() = cents(deliveryNet)
    val pickupFaresCents: Long get() = cents(pickupFares)
    val tripFaresCents: Long get() = cents(tripFares)
    val otherIncomeCents: Long get() = cents(otherIncome)
    val otherPaymentsCents: Long get() = cents(otherPayments)
    val incentivesCents: Long get() = cents(incentives)
    val tipsCents: Long get() = cents(tips)
    val netGsfCents: Long get() = cents(netGsf)
    val deliveryIncentiveCents: Long get() = cents(deliveryIncentive)
}

@Serializable
data class Store(
    val v: Int = 1,
    val updatedAt: String = "",
    val entries: List<Entry> = emptyList(),
    val shifts: List<Shift> = emptyList(),
    val statements: Map<String, Statement> = emptyMap(),
    val settings: Settings = Settings(),
    val tomb: Tomb = Tomb(),
    /** recurring commitments; payments link to ordinary expense entries */
    val bills: List<Bill> = emptyList(),
    val billPayments: List<BillPayment> = emptyList(),
    /** one-off dated commitments; payments link to ordinary expense entries */
    val commitments: List<Commitment> = emptyList(),
    /** Notes written on a day page; absent from older stores. */
    val dayNotes: Map<String, DayNote> = emptyMap(),
    /** Reviewed/closed day pages; absent from older stores. */
    val dayCloses: Map<String, DayClose> = emptyMap(),
    /** Weekly close/reopen state keyed by Monday. */
    val weekCloses: Map<String, WeekClose> = emptyMap(),
    /** Reconciliation marks keyed by statement week. */
    val statementMarks: Map<String, StatementMark> = emptyMap(),
    /** Per-month envelope transfers: month -> category -> signed RM adjustment. */
    val envelopeMoves: Map<String, Map<String, Double>> = emptyMap(),
    /** Virtual reserve top-ups and withdrawals. */
    val reserveTxns: List<ReserveTxn> = emptyList(),
    /** Manual dashboard readings; fuel/shift odometers are derived automatically. */
    val odometerReadings: List<OdometerReading> = emptyList(),
)

val BakiJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

/**
 * Sync wire JSON encoder that emits explicit `null` for cleared nullable fields
 * (e.g. `Entry.odo`, `Settings.dailyFoodCapCents`, `Settings.coverAnchorMs`) while
 * staying 100% decode-compatible with older clients that omit absent fields.
 */
val BakiSyncJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = true
}
