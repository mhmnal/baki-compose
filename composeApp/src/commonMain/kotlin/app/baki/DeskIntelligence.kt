package app.baki

/** Filter mode for Desktop's Weekly Audit week picker. */
internal enum class AuditWeekFilter(val label: String) {
    ALL("All"),
    CLOSED("Closed"),
    OPEN("Open"),
}

/** Filters candidate Monday ISO weeks according to [Store.weekCloses]. */
internal fun filterAuditWeeks(
    store: Store,
    allWeeks: List<String>,
    filter: AuditWeekFilter,
): List<String> = when (filter) {
    AuditWeekFilter.ALL -> allWeeks
    AuditWeekFilter.CLOSED -> allWeeks.filter { it in store.weekCloses }
    AuditWeekFilter.OPEN -> allWeeks.filter { it !in store.weekCloses }
}

/** Supported Desktop typography scale multipliers (`100%`, `115%`, `130%`). */
internal val DESK_FONT_SCALE_OPTIONS = listOf(
    "100%" to 1.0f,
    "115%" to 1.15f,
    "130%" to 1.30f,
)

internal fun clampDeskFontScale(scale: Float): Float =
    if (scale.isFinite()) scale.coerceIn(0.90f, 1.40f) else 1.0f

internal fun deskFontScaleLabel(scale: Float): String = when {
    scale >= 1.25f -> "130%"
    scale >= 1.08f -> "115%"
    else -> "100%"
}

/** Unified Desktop Overview summary bringing phone ReservedFund & CoPilot parity to Desk. */
internal data class DeskOverviewIntel(
    val reservedBalances: List<ReservedFundBalance>,
    val reservedSavingsCents: Long,
    val deductReservesFromSafeToSpend: Boolean,
    val rhythmHeadline: String?,
    val billsMilestoneTag: String?,
    val fatigueDropPct: Int?,
    val statementTrend: StatementTrendReport?,
    val vehicleRunway: VehicleRunwayReport,
) {
    val reservedDeductionCents: Long
        get() = if (deductReservesFromSafeToSpend) reservedSavingsCents else 0L
}

internal fun computeDeskOverviewIntel(
    store: Store,
    month: String,
    today: String = todayIso(),
): DeskOverviewIntel {
    val balances = reservedFundBalances(store, month)
    val savings = balances
        .filter { it.fund.mode != FUND_MODE_MONTHLY_CAP && it.balanceCents > 0L }
        .sumOf { it.balanceCents }
    val rhythm = computeDriverRhythm(store, today)
    val milestone = computeBillsMilestone(store, month)
    val fatigue = computeFatigueCurve(store, today)
    val trends = computeStatementTrends(store)
    val runway = computeVehicleRunway(store, today)
    return DeskOverviewIntel(
        reservedBalances = balances,
        reservedSavingsCents = savings,
        deductReservesFromSafeToSpend = store.settings.deductReservesFromSafeToSpend,
        rhythmHeadline = rhythm.headline(),
        billsMilestoneTag = formatBillsMilestoneTag(milestone),
        fatigueDropPct = fatigue?.fatigueDropPct,
        statementTrend = trends,
        vehicleRunway = runway,
    )
}
