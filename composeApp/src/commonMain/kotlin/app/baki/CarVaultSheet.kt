package app.baki

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** Instant fuel-fill calculation preview shown inside QuickCaptureSheet. */
data class FuelFillPreview(
    val litres: Double,
    val distanceKm: Int?,
    val instantKml: Double?,
)

fun computeFuelFillPreview(
    amountCents: Long,
    pricePerLitre: Double,
    odoKm: Int?,
    lastFuelOdoKm: Int?,
): FuelFillPreview? {
    if (amountCents <= 0L || pricePerLitre <= 0.05) return null
    val litres = (amountCents / 100.0) / pricePerLitre
    if (litres <= 0.05) return null
    val dist = if (odoKm != null && lastFuelOdoKm != null && odoKm > lastFuelOdoKm) {
        odoKm - lastFuelOdoKm
    } else null
    val kml = dist?.let { d -> (d / litres).takeIf { it in 2.0..45.0 } }
    return FuelFillPreview(litres = litres, distanceKm = dist, instantKml = kml)
}

/** 1-tap Malaysian e-hailing driver starter presets for Car Vault. */
data class VehicleTrackerPreset(
    val id: String,
    val name: String,
    val kind: String,
    val intervalKm: Int? = null,
    val intervalMonths: Int? = null,
)

val MALAYSIAN_VEHICLE_PRESETS = listOf(
    VehicleTrackerPreset("oil", "Engine oil", "km", intervalKm = 10_000),
    VehicleTrackerPreset("cvt", "CVT / ATF fluid", "km", intervalKm = 40_000),
    VehicleTrackerPreset("tyres", "Tyres", "km", intervalKm = 50_000),
    VehicleTrackerPreset("roadtax", "Road tax", "date", intervalMonths = 12),
    VehicleTrackerPreset("insurance", "Car insurance", "date", intervalMonths = 12),
    VehicleTrackerPreset("evp", "E-hailing EVP", "date", intervalMonths = 12),
    VehicleTrackerPreset("puspakom", "Puspakom", "date", intervalMonths = 6),
)

/** Calendar-safe month addition (clamping day to the target month's max day). */
fun addMonthsIso(dateIso: String, months: Int): String {
    val parsed = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return dateIso
    val totalMonths = (parsed.year * 12 + (parsed.monthNumber - 1)) + months
    val newYear = totalMonths / 12
    val newMonth = (totalMonths % 12) + 1
    val maxDay = when (newMonth) {
        2 -> if ((newYear % 4 == 0 && newYear % 100 != 0) || newYear % 400 == 0) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }
    val newDay = parsed.dayOfMonth.coerceAtMost(maxDay)
    return "%04d-%02d-%02d".format(newYear, newMonth, newDay)
}

/** Advances a tracker on completion (+intervalKm for km trackers, +intervalMonths for date trackers). */
fun advanceVehicleTracker(
    tracker: VehicleTracker,
    currentOdoKm: Int?,
    today: String,
    updatedIso: String,
): VehicleTracker = when (tracker.kind) {
    "km" -> {
        val base = currentOdoKm?.takeIf { it > 0 } ?: tracker.targetKm ?: 0
        val step = tracker.intervalKm?.takeIf { it > 0 } ?: 10_000
        tracker.copy(targetKm = base + step, updated = updatedIso)
    }
    else -> {
        val step = tracker.intervalMonths?.takeIf { it > 0 } ?: 12
        val baseDate = tracker.targetDate?.takeIf { isValidIsoDate(it) && it >= today } ?: today
        tracker.copy(targetDate = addMonthsIso(baseDate, step), updated = updatedIso)
    }
}

/** Compact status string + overdue flag for one [VehicleTracker], forecasting km dates via real driving pace. */
fun vehicleTrackerStatus(
    tracker: VehicleTracker,
    latestOdo: Int?,
    today: String,
    kmPerDay: Double = 100.0,
): Pair<String, Boolean> {
    if (tracker.kind == "km") {
        val target = tracker.targetKm ?: return "Set target km" to false
        if (latestOdo == null) return "Due at $target km" to false
        val rem = target - latestOdo
        if (rem <= 0) return "${-rem} km overdue" to true
        val pace = kmPerDay.coerceIn(20.0, 350.0)
        val estDays = (rem / pace).toInt().coerceAtLeast(1)
        val estDate = addDays(today, estDays)
        return "$rem km left (~${prettyDate(estDate)})" to false
    }
    val target = tracker.targetDate?.takeIf { isValidIsoDate(it) } ?: return "Set renewal date" to false
    val diff = runCatching { LocalDate.parse(today).daysUntil(LocalDate.parse(target)) }.getOrNull()
        ?: return prettyDate(target) to false
    return when {
        diff < 0 -> "${-diff}d overdue" to true
        diff == 0 -> "Due today" to true
        diff <= 30 -> "In ${diff}d (${prettyDate(target)})" to false
        else -> prettyDate(target) to false
    }
}

/** Returns the most urgent tracker summary ("Road tax in 12d" / "Engine oil 300 km overdue") for Stats Vehicle Pulse. */
fun nearestVehicleTrackerSummary(
    trackers: List<VehicleTracker>,
    latestOdo: Int?,
    today: String = todayIso(),
    kmPerDay: Double = 100.0,
): Pair<String, Boolean>? {
    if (trackers.isEmpty()) return null
    val pace = kmPerDay.coerceIn(20.0, 350.0)
    data class Ranked(val urgencyDays: Int, val label: String, val overdue: Boolean)
    val ranked = trackers.mapNotNull { t ->
        if (t.kind == "km") {
            val target = t.targetKm ?: return@mapNotNull null
            val rem = latestOdo?.let { target - it } ?: return@mapNotNull null
            val equivDays = (rem / pace).toInt()
            val label = if (rem <= 0) "${t.name} due" else "${t.name} · $rem km (~${equivDays.coerceAtLeast(1)}d)"
            Ranked(equivDays, label, rem <= 0)
        } else {
            val target = t.targetDate?.takeIf { isValidIsoDate(it) } ?: return@mapNotNull null
            val diff = runCatching { LocalDate.parse(today).daysUntil(LocalDate.parse(target)) }.getOrNull()
                ?: return@mapNotNull null
            val label = when {
                diff < 0 -> "${t.name} overdue"
                diff == 0 -> "${t.name} today"
                else -> "${t.name} in ${diff}d"
            }
            Ranked(diff, label, diff <= 0)
        }
    }
    val best = ranked.minByOrNull { it.urgencyDays } ?: return null
    return best.label to best.overdue
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CarVaultSheet(
    repo: BakiRepo,
    store: Store,
    month: String,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val today = remember { todayIso() }
    val svc = remember(store) { serviceInfo(store, store.settings.serviceOdoBase, store.settings.serviceOdoBaseOn) }
    val runway = remember(store, today) { computeVehicleRunway(store, today) }
    val trackers = store.settings.vehicleTrackers
    val history = remember(store) { serviceHistory(store, limit = 8) }
    val activeIds = remember(trackers) { trackers.map { it.id }.toSet() }
    val availablePresets = remember(activeIds) { MALAYSIAN_VEHICLE_PRESETS.filter { it.id !in activeIds } }
    var editingTracker by remember { mutableStateOf<VehicleTracker?>(null) }
    var addingCustom by remember { mutableStateOf(false) }

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Vehicle settings", color = scheme.onSurfaceVariant) }
                Button(
                    onClick = onDismiss,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f),
                ) { Text("Done", fontWeight = FontWeight.Bold) }
            }
        },
    ) {
        Text(
            "CAR VAULT",
            color = scheme.primary,
            fontFamily = LocalBakiMono.current,
            letterSpacing = 1.1.sp,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        )
        Text(
            buildString {
                append(svc.latestOdo?.let { "Latest odometer: $it km" } ?: "Track oil, CVT, tyres, road tax, EVP & Puspakom")
                if (!runway.isEstimatedPace) append(" · ~${"%.0f".format(runway.trailingKmPerDay)} km/day")
            },
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
        )
        if (runway.rolling5FillKml != null || runway.actualWearPerKm != null) {
            Spacer(Modifier.height(Space.s))
            Surface(
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = Space.m, vertical = Space.s), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    runway.rolling5FillKml?.let { recentKml ->
                        val driftText = runway.kmlDriftPct?.let { pct ->
                            if (kotlin.math.abs(pct) >= 5) " (${if (pct > 0) "+" else ""}$pct% vs all-time)" else " (steady)"
                        }.orEmpty()
                        Text(
                            "Recent fuel economy: ${"%.1f".format(recentKml)} km/L$driftText",
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                        )
                    }
                    runway.actualWearPerKm?.let { actual ->
                        val drift = runway.wearDriftPct ?: 0
                        Text(
                            "Actual maintenance: RM ${"%.2f".format(actual)}/km vs est. RM ${"%.2f".format(runway.configuredWearPerKm)}/km",
                            color = if (kotlin.math.abs(drift) >= 20) scheme.tertiary else scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(Space.m))

        // Active vehicle trackers
        Text(
            "TRACKED INTERVALS & RENEWALS",
            color = scheme.onSurfaceVariant,
            fontFamily = LocalBakiMono.current,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        )
        Spacer(Modifier.height(Space.xs))
        if (trackers.isEmpty()) {
            Text(
                "Tap any Malaysian driver preset below to start tracking.",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                trackers.forEach { tracker ->
                    val (statusText, overdue) = vehicleTrackerStatus(tracker, svc.latestOdo, today, runway.trailingKmPerDay)
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = if (overdue) scheme.errorContainer.copy(alpha = 0.45f) else scheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            if (overdue) scheme.error.copy(alpha = 0.5f) else scheme.outlineVariant.copy(alpha = 0.45f),
                        ),
                        modifier = Modifier.fillMaxWidth().clickable(enabled = !repo.readOnly) { editingTracker = tracker },
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    tracker.name,
                                    color = scheme.onSurface,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    statusText,
                                    color = if (overdue) scheme.error else scheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = if (overdue) FontWeight.Bold else FontWeight.Normal,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                            }
                            if (!repo.readOnly) {
                                TextButton(
                                    onClick = {
                                        PlatformEffects.haptic(Haptic.Confirm)
                                        scope.launch { repo.completeVehicleTracker(tracker.id, svc.latestOdo) }
                                    },
                                    contentPadding = PaddingValues(horizontal = Space.s, vertical = 0.dp),
                                ) {
                                    Text(
                                        "Done · next",
                                        color = scheme.primary,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!repo.readOnly) {
            Spacer(Modifier.height(Space.s))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                availablePresets.forEach { preset ->
                    FilledTonalButton(
                        onClick = {
                            PlatformEffects.haptic(Haptic.Tick)
                            val initial = if (preset.kind == "km") {
                                val step = preset.intervalKm ?: 10_000
                                VehicleTracker(
                                    id = preset.id,
                                    name = preset.name,
                                    kind = "km",
                                    targetKm = (svc.latestOdo ?: 0) + step,
                                    intervalKm = step,
                                    updated = nowIso(),
                                )
                            } else {
                                val step = preset.intervalMonths ?: 12
                                VehicleTracker(
                                    id = preset.id,
                                    name = preset.name,
                                    kind = "date",
                                    targetDate = addMonthsIso(today, step),
                                    intervalMonths = step,
                                    updated = nowIso(),
                                )
                            }
                            editingTracker = initial
                        },
                        contentPadding = PaddingValues(horizontal = Space.m, vertical = Space.xs),
                    ) {
                        val suffix = preset.intervalKm?.let { " · ${it / 1000}k" }
                            ?: preset.intervalMonths?.let { " · ${it}m" }
                            ?: ""
                        Text("+ ${preset.name}$suffix", style = MaterialTheme.typography.labelMedium)
                    }
                }
                TextButton(onClick = { addingCustom = true }) {
                    Text("+ Custom tracker", color = scheme.primary, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                }
            }
        }

        Spacer(Modifier.height(Space.m))
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
        Spacer(Modifier.height(Space.m))

        VehicleEconomyCard(
            store = store,
            month = month,
            embedded = true,
            onUseKml = if (repo.readOnly) null else { kml ->
                scope.launch { repo.updateKmPerLitre(kml) }
            },
        )

        if (history.isNotEmpty()) {
            Spacer(Modifier.height(Space.m))
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(Modifier.height(Space.m))
            Text(
                "MAINTENANCE HISTORY",
                color = scheme.onSurfaceVariant,
                fontFamily = LocalBakiMono.current,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            )
            Spacer(Modifier.height(Space.xs))
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                history.forEach { entry ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                entry.note.ifBlank { "Maintenance" },
                                color = scheme.onSurface,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                prettyDate(entry.date) + (entry.odo?.let { " · $it km" } ?: ""),
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                        Text(
                            "RM ${rm(entry.amount)}",
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                }
            }
        }
    }

    val activeEdit = editingTracker ?: if (addingCustom) {
        VehicleTracker(
            id = newId("vt"),
            name = "",
            kind = "km",
            targetKm = svc.latestOdo?.let { it + 10_000 },
            intervalKm = 10_000,
            updated = nowIso(),
        )
    } else null

    if (activeEdit != null) {
        val isExisting = activeIds.contains(activeEdit.id)
        VehicleTrackerEditDialog(
            initial = activeEdit,
            canDelete = isExisting,
            onSave = { updated ->
                editingTracker = null
                addingCustom = false
                scope.launch { repo.upsertVehicleTracker(updated) }
            },
            onDelete = {
                editingTracker = null
                addingCustom = false
                scope.launch { repo.removeVehicleTracker(activeEdit.id) }
            },
            onDismiss = {
                editingTracker = null
                addingCustom = false
            },
        )
    }
}

@Composable
private fun VehicleTrackerEditDialog(
    initial: VehicleTracker,
    canDelete: Boolean,
    onSave: (VehicleTracker) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var kind by remember(initial.id) { mutableStateOf(initial.kind) }
    var targetKmText by remember(initial.id) { mutableStateOf(initial.targetKm?.toString().orEmpty()) }
    var intervalKmText by remember(initial.id) { mutableStateOf(initial.intervalKm?.toString().orEmpty()) }
    var targetDateText by remember(initial.id) { mutableStateOf(initial.targetDate.orEmpty()) }
    var intervalMonthsText by remember(initial.id) { mutableStateOf(initial.intervalMonths?.toString().orEmpty()) }

    val valid = name.trim().isNotEmpty() && (
        (kind == "km" && (targetKmText.toIntOrNull() ?: 0) > 0) ||
            (kind == "date" && isValidIsoDate(targetDateText.trim()))
        )

    BakiAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (canDelete) "Edit tracker" else "Add car tracker") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(32) },
                    label = { Text("Name (e.g. Engine oil, Road tax)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ConnectedChoiceGroup(
                    options = listOf("By km", "By date"),
                    selected = if (kind == "km") "By km" else "By date",
                    onSelect = { kind = if (it == "By km") "km" else "date" },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (kind == "km") {
                    OutlinedTextField(
                        value = targetKmText,
                        onValueChange = { targetKmText = it.filter { c -> c.isDigit() }.take(7) },
                        label = { Text("Next due odometer (km)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = intervalKmText,
                        onValueChange = { intervalKmText = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("Repeat every (km, e.g. 10000)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    OutlinedTextField(
                        value = targetDateText,
                        onValueChange = { targetDateText = it.take(10) },
                        label = { Text("Renewal date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = intervalMonthsText,
                        onValueChange = { intervalMonthsText = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Repeat every (months, e.g. 12)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim(),
                            kind = kind,
                            targetKm = if (kind == "km") targetKmText.toIntOrNull() else null,
                            intervalKm = if (kind == "km") intervalKmText.toIntOrNull()?.takeIf { it > 0 } else null,
                            targetDate = if (kind == "date") targetDateText.trim() else null,
                            intervalMonths = if (kind == "date") intervalMonthsText.toIntOrNull()?.takeIf { it > 0 } else null,
                            updated = nowIso(),
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (canDelete) {
                    TextButton(onClick = onDelete) { Text("Remove", color = scheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
