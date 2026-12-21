package app.baki

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Heavy whole-store analytics computed once per store mutation off the UI thread. */
data class StatsHeavyBundle(
    val hourBlocks: List<HourBlock>,
    val rhythm: DriverRhythmReport,
    val fatigue: FatigueCurveReport?,
    val coverAudit: CoverSpilloverAudit?,
    val statementTrends: StatementTrendReport?,
    val runway: VehicleRunwayReport,
    val economy: MeasuredEconomy?,
    val service: ServiceInfo,
)

/**
 * Lightweight, process-wide memoization cache for heavy Stats analytics and 30-day route overlays.
 *
 * Switching tabs away from Stats and back hits the cache in < 1 ms with zero disk reads and zero
 * main-thread stall until a ledger mutation changes the store fingerprint.
 */
internal object AnalyticsCache {
    private data class StoreKey(
        val updatedAt: String,
        val entries: Int,
        val shifts: Int,
        val statements: Int,
        val odometers: Int,
        val today: String,
        val serviceOdoBase: Int?,
        val serviceOdoBaseOn: String?,
        val targetRate: Double,
        val fuelPrice: Double,
        val kmPerLitre: Double,
        val wearPerKm: Double,
    )

    private data class RouteKey(
        val updatedAt: String,
        val shifts: Int,
        val today: String,
        val lowArgb: Int,
        val midArgb: Int,
        val highArgb: Int,
    )

    @Volatile
    private var cachedStatsKey: StoreKey? = null

    @Volatile
    private var cachedStatsValue: StatsHeavyBundle? = null

    @Volatile
    private var cachedRouteKey: RouteKey? = null

    @Volatile
    private var cachedRouteValue: Pair<OverlaySummary, List<SpatialHotspot>>? = null

    private fun statsKey(store: Store, today: String): StoreKey = StoreKey(
        updatedAt = store.updatedAt,
        entries = store.entries.size,
        shifts = store.shifts.size,
        statements = store.statements.size,
        odometers = store.odometerReadings.size,
        today = today,
        serviceOdoBase = store.settings.serviceOdoBase,
        serviceOdoBaseOn = store.settings.serviceOdoBaseOn,
        targetRate = store.settings.profit.targetRate,
        fuelPrice = store.settings.profit.fuelPrice,
        kmPerLitre = store.settings.profit.kmPerLitre,
        wearPerKm = store.settings.profit.wearPerKm,
    )

    fun peekStats(store: Store, today: String = todayIso()): StatsHeavyBundle? {
        val k = statsKey(store, today)
        return if (cachedStatsKey == k) cachedStatsValue else null
    }

    fun computeStats(store: Store, today: String = todayIso()): StatsHeavyBundle {
        val k = statsKey(store, today)
        if (cachedStatsKey == k) cachedStatsValue?.let { return it }
        val bundle = StatsHeavyBundle(
            hourBlocks = hourHeatmap(store),
            rhythm = computeDriverRhythm(store, today = today),
            fatigue = computeFatigueCurve(store, today = today),
            coverAudit = auditCoverSpillover(store, today = today),
            statementTrends = computeStatementTrends(store),
            runway = computeVehicleRunway(store, today = today),
            economy = measuredEconomy(store),
            service = serviceInfo(store, store.settings.serviceOdoBase, store.settings.serviceOdoBaseOn),
        )
        cachedStatsKey = k
        cachedStatsValue = bundle
        return bundle
    }

    fun peekRouteOverlay(
        store: Store,
        today: String,
        lowArgb: Int,
        midArgb: Int,
        highArgb: Int,
    ): Pair<OverlaySummary, List<SpatialHotspot>>? {
        val k = RouteKey(store.updatedAt, store.shifts.size, today, lowArgb, midArgb, highArgb)
        return if (cachedRouteKey == k) cachedRouteValue else null
    }

    fun putRouteOverlay(
        store: Store,
        today: String,
        lowArgb: Int,
        midArgb: Int,
        highArgb: Int,
        value: Pair<OverlaySummary, List<SpatialHotspot>>,
    ) {
        cachedRouteKey = RouteKey(store.updatedAt, store.shifts.size, today, lowArgb, midArgb, highArgb)
        cachedRouteValue = value
    }

    fun clear() {
        cachedStatsKey = null
        cachedStatsValue = null
        cachedRouteKey = null
        cachedRouteValue = null
    }
}

/**
 * Returns the cached [StatsHeavyBundle] immediately on hit (0 ms, no flicker), or computes it on
 * [Dispatchers.Default] on miss so switching to the Stats tab never blocks the UI thread.
 */
@Composable
internal fun rememberAsyncStatsBundle(store: Store, today: String = todayIso()): StatsHeavyBundle? {
    var bundle by remember(store, today) { mutableStateOf(AnalyticsCache.peekStats(store, today)) }
    LaunchedEffect(store, today) {
        val cached = AnalyticsCache.peekStats(store, today)
        if (cached != null) {
            bundle = cached
        } else {
            bundle = withContext(Dispatchers.Default) {
                AnalyticsCache.computeStats(store, today)
            }
        }
    }
    return bundle
}
