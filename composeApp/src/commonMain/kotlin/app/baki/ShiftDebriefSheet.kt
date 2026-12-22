package app.baki

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

/**
 * Post-shift debrief receipt shown immediately after ending a live shift:
 * true net profit, real RM/hr vs target floor, RM/km, GPS moving/waiting breakdown,
 * and a 1-tap shortcut to log fuel before heading home.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShiftDebriefSheet(
    store: Store,
    shift: Shift,
    onLogFuel: () -> Unit,
    onEditShift: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val metrics = remember(store, shift) { operatingMetrics(store, shift) }
    val targetRate = store.settings.profit.targetRate
    val netCents = metrics.netCents
    val grossCents = metrics.grossCents
    val fuelCents = metrics.fuelCents
    val wearCents = metrics.wearCents
    val coverCents = metrics.grabFeeCents
    val rate = (metrics.netPerHourCents ?: 0L) / 100.0
    val beatFloor = rate >= targetRate
    val rmPerKm = if (metrics.km > 0.1) (netCents / 100.0) / metrics.km else null

    var motion by remember(shift.id) { mutableStateOf<RouteMotionStats?>(null) }
    var deadhead by remember(shift.id) { mutableStateOf<ShiftDeadheadStats?>(null) }
    LaunchedEffect(shift.id) {
        val loaded = withContext(Dispatchers.Default) {
            val route = RouteStore.route(shift.id)
            (route?.let { analyzeRouteMotion(it) }) to analyzeShiftDeadhead(shift, route)
        }
        motion = loaded.first
        deadhead = loaded.second
    }

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                ) {
                    FilledTonalButton(
                        onClick = onLogFuel,
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.secondaryContainer,
                            contentColor = scheme.onSecondaryContainer,
                        ),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("Log fuel", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onDismiss,
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary,
                        ),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
                if (onEditShift != null) {
                    TextButton(
                        onClick = onEditShift,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text("Edit shift details", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        },
    ) {
        Text(
            "SHIFT DEBRIEF · ${prettyDate(shift.date).uppercase()}",
            color = scheme.primary,
            fontFamily = LocalBakiMono.current,
            letterSpacing = 1.1.sp,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            "RM ${rm(netCents)}",
            color = if (netCents < 0L) scheme.error else scheme.onSurface,
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.Black,
                fontFeatureSettings = "tnum",
            ),
        )
        Text(
            if (beatFloor) "True net profit · beat RM ${"%.0f".format(targetRate)}/hr floor"
            else "True net profit · below RM ${"%.0f".format(targetRate)}/hr floor",
            color = if (beatFloor) scheme.tertiary else scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        )

        Spacer(Modifier.height(Space.m))

        Surface(
            shape = MaterialTheme.shapes.large,
            color = scheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.m),
                horizontalArrangement = Arrangement.spacedBy(Space.l),
                verticalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                DebriefStat(
                    label = "RATE",
                    value = "RM ${"%.1f".format(rate)}/hr",
                    accent = if (beatFloor) scheme.tertiary else scheme.secondary,
                )
                DebriefStat(
                    label = "PER KM",
                    value = rmPerKm?.let { "RM ${"%.2f".format(it)}" } ?: "—",
                    accent = scheme.onSurface,
                )
                DebriefStat(
                    label = "WORKED",
                    value = "${"%.1f".format(metrics.hrs)} hr",
                    accent = scheme.onSurface,
                )
                DebriefStat(
                    label = "DISTANCE",
                    value = if (metrics.km > 0.1) "${"%.1f".format(metrics.km)} km" else "—",
                    accent = scheme.onSurface,
                )
            }
        }

        Spacer(Modifier.height(Space.s))

        Surface(
            shape = MaterialTheme.shapes.large,
            color = scheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.m),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                DebriefLine("Gross fares & incentives", "RM ${rm(grossCents)}", scheme.onSurface)
                DebriefLine("Est. fuel", "−RM ${rm(fuelCents)}", scheme.onSurfaceVariant)
                DebriefLine("Car wear", "−RM ${rm(wearCents)}", scheme.onSurfaceVariant)
                if (coverCents > 0L) {
                    DebriefLine("Grab cover", "−RM ${rm(coverCents)}", scheme.onSurfaceVariant)
                }
                val extraCents = metrics.extraCostCents
                if (extraCents > 0L) {
                    DebriefLine("Tolls / extra", "−RM ${rm(extraCents)}", scheme.onSurfaceVariant)
                }
                if (metrics.overheadCents > 0L) {
                    DebriefLine("Fixed overhead", "−RM ${rm(metrics.overheadCents)}", scheme.onSurfaceVariant)
                }
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
                DebriefLine("True net", "RM ${rm(netCents)}", if (netCents < 0L) scheme.error else scheme.tertiary, bold = true)
            }
        }

        if (motion != null || deadhead != null) {
            Spacer(Modifier.height(Space.s))
            Surface(
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.m),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    Text(
                        "ROAD TIME & FARE PACE",
                        color = scheme.onSurfaceVariant,
                        fontFamily = LocalBakiMono.current,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    motion?.let { stats ->
                        MotionBreakdownBar(stats = stats)
                    }
                    deadhead?.let { dh ->
                        val kmText = if (dh.avgEmptyKmPerFare >= 0.1) " · ${"%.1f".format(dh.avgEmptyKmPerFare)} km" else ""
                        Text(
                            "Avg ${dh.avgGapMinutes}m$kmText between fares · longest drought ${dh.longestDroughtMinutes}m (${dh.fareCount} fares)",
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }

        // Next-shift & wrap-up cues: free 24h cover window, bills milestone, and due Car Vault alert.
        val nowMs = remember { nowMillis() }
        val paidUntilMs = remember(store) { coverPaidUntil(store) }
        val billsTag = remember(store, shift.date) { formatBillsMilestoneTag(computeBillsMilestone(store, shift.date.take(7))) }
        val latestOdo = remember(store) {
            listOfNotNull(
                store.entries.mapNotNull { it.odo?.takeIf { o -> o > 0 } }.maxOrNull(),
                store.odometerReadings.map { it.km }.filter { it > 0 }.maxOrNull(),
                store.shifts.mapNotNull { it.odoEnd?.toInt()?.takeIf { o -> o > 0 } }.maxOrNull(),
            ).maxOrNull()
        }
        val vehicleAlert = remember(store, latestOdo) {
            nearestVehicleTrackerSummary(store.settings.vehicleTrackers, latestOdo, shift.date)
        }
        val hasFreeCover = paidUntilMs != null && paidUntilMs > nowMs + 30 * 60_000L
        if (hasFreeCover || billsTag != null || vehicleAlert != null) {
            Spacer(Modifier.height(Space.s))
            Surface(
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.m),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    Text(
                        "NEXT SHIFT CUES",
                        color = scheme.onSurfaceVariant,
                        fontFamily = LocalBakiMono.current,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    if (hasFreeCover && paidUntilMs != null) {
                        Text(
                            "Free of RM ${rm(store.settings.profit.grabInsurance)} cover if you start before ${startClock(paidUntilMs)}",
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        )
                    }
                    if (billsTag != null) {
                        Text(
                            "Bills pace: $billsTag",
                            color = scheme.primary,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                    if (vehicleAlert != null) {
                        val (label, overdue) = vehicleAlert
                        Text(
                            "Car Vault: $label",
                            color = if (overdue) scheme.error else scheme.tertiary,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DebriefStat(label: String, value: String, accent: androidx.compose.ui.graphics.Color) {
    val scheme = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            label,
            color = scheme.onSurfaceVariant,
            fontFamily = LocalBakiMono.current,
            style = MaterialTheme.typography.labelSmall,
        )
        Text(
            value,
            color = accent,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

@Composable
private fun DebriefLine(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    bold: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            color = if (bold) scheme.onSurface else scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal),
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            color = valueColor,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

/** Compact 2-segment moving vs waiting bar reused in ShiftDebriefSheet and RouteCards. */
@Composable
fun MotionBreakdownBar(stats: RouteMotionStats, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val movingFrac = (stats.movingPct / 100f).coerceIn(0.05f, 0.95f)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Row(
            Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
                .background(scheme.surfaceContainerHighest),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(
                Modifier.weight(movingFrac).height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.tertiary),
            )
            Box(
                Modifier.weight(1f - movingFrac).height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.outlineVariant.copy(alpha = 0.7f)),
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${stats.movingPct}% moving · ${stats.waitingPct}% waiting",
                color = scheme.onSurface,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                modifier = Modifier.weight(1f),
            )
            if (stats.avgMovingKmh >= 1.0) {
                Text(
                    "avg ${"%.0f".format(stats.avgMovingKmh)} km/h",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                )
            }
        }
    }
}
