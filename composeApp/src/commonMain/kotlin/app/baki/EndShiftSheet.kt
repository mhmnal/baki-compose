package app.baki

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToLong

/** Result of applying each active savings goal's per-shift split after wrapping up a shift. */
internal data class ShiftGoalSplit(
    val totalCents: Long,
    val count: Int,
    val updatedGoals: List<SavingsGoal>,
)

internal fun computeShiftGoalSplit(goals: List<SavingsGoal>): ShiftGoalSplit {
    var total = 0L
    var count = 0
    val updated = goals.map { g ->
        val remaining = (g.targetCents - g.savedCents).coerceAtLeast(0L)
        val add = if (remaining > 0L && g.perShiftCents > 0L) remaining.coerceAtMost(g.perShiftCents) else 0L
        if (add > 0L) {
            total += add
            count += 1
            g.copy(savedCents = g.savedCents + add)
        } else {
            g
        }
    }
    return ShiftGoalSplit(total, count, updated)
}

/**
 * Wrap-up sheet shown when ending a live shift: summarizes worked time, break minutes,
 * corrected GPS distance, logged payouts and Grab cover, and lets the driver adjust final
 * gross, incentive, tolls, odometer end, savings-goal split, or explicitly discard an empty shift.
 */
@Composable
fun EndShiftSheet(
    store: Store,
    live: LiveShift,
    lastOdometerKm: Int? = null,
    onDismiss: () -> Unit,
    onConfirmEnd: (
        grossCents: Long,
        incentiveCents: Long,
        extraCents: Long,
        reimbursedTolls: Boolean,
        note: String,
        odoEnd: Double?,
        splitGoals: Boolean,
        endMs: Long,
        breakMinutes: Int,
        markSettled: Boolean,
    ) -> Unit,
    onDiscard: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val openNow = remember(live.id) { nowMillis() }
    var endMs by remember(live.id) { mutableLongStateOf(openNow) }
    val autoBreakMin = remember(live.id, endMs) {
        ((pausedMs(live, endMs) + 30_000L) / 60_000L).toInt().coerceIn(0, 24 * 60)
    }
    var breakOffsetMin by remember(live.id) { mutableIntStateOf(0) }
    val breakMin = (autoBreakMin + breakOffsetMin).coerceIn(0, 24 * 60)
    val elapsedMs = (endMs - live.start).coerceAtLeast(0L)
    val workedMs = (elapsedMs - breakMin * 60_000L).coerceAtLeast(3 * 60_000L)
    val workedHours = max(0.05, workedMs / 3_600_000.0)
    val correctedKm = live.km * store.settings.gpsCorrection
    val payoutsCents = liveTotalCents(live)
    val coverCents = draftCoverCharge(store, startDate(live.start), startClock(live.start), workedHours, breakMin)

    var trailingIdle by remember(live.id) { mutableStateOf<TrailingIdleWindow?>(null) }
    LaunchedEffect(live.id) {
        trailingIdle = withContext(Dispatchers.Default) {
            val pts = RouteStore.route(live.id)?.points.orEmpty()
            detectTrailingStationaryStartMs(pts, openNow)
        }
    }

    var grossDigits by remember(live.id) { mutableStateOf(if (payoutsCents > 0L) payoutsCents.toString() else "") }
    var incentiveDigits by remember(live.id) { mutableStateOf("") }
    var extraDigits by remember(live.id) {
        mutableStateOf(if (live.tollPassThroughCents > 0L) live.tollPassThroughCents.toString() else "")
    }
    var reimbursedTolls by remember(live.id) { mutableStateOf(live.tollPassThroughCents > 0L) }
    var note by remember(live.id) { mutableStateOf("") }
    var odoEndText by remember(live.id) { mutableStateOf("") }
    var confirmDiscard by remember { mutableStateOf(false) }
    val goalSplit = remember(store.settings.goals) { computeShiftGoalSplit(store.settings.goals) }
    var splitGoals by remember(live.id, goalSplit.totalCents > 0L) { mutableStateOf(goalSplit.totalCents > 0L) }
    // Default ON when entering total gross directly at wrap-up so Safe to Spend isn't dragged down by phantom unpaid payouts.
    var markSettled by remember(live.id) { mutableStateOf(payoutsCents == 0L) }

    val grossCents = centsFromDigits(grossDigits)
    val incentiveCents = centsFromDigits(incentiveDigits)
    val extraCents = centsFromDigits(extraDigits)
    val odoEnd = odoEndText.toDoubleOrNull()?.takeIf { it > 0.0 }

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (confirmDiscard) {
                    Text(
                        "Discard this live shift and its GPS trace?",
                        color = scheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        TextButton(onClick = { confirmDiscard = false }, modifier = Modifier.weight(1f)) {
                            Text("Keep shift", color = scheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = onDiscard,
                            colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) { Text("Confirm discard") }
                    }
                } else {
                    Button(
                        onClick = {
                            if (grossCents > 0L) {
                                onConfirmEnd(
                                    grossCents,
                                    incentiveCents,
                                    extraCents,
                                    reimbursedTolls,
                                    note,
                                    odoEnd,
                                    splitGoals && goalSplit.totalCents > 0L,
                                    endMs,
                                    breakMin,
                                    markSettled,
                                )
                            }
                        },
                        enabled = grossCents > 0L,
                        colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Text(
                            if (grossCents > 0L) "Save shift · RM ${rm(grossCents)}" else "Enter shift gross to save",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { confirmDiscard = true }) {
                            Text("Discard shift", color = scheme.error)
                        }
                        TextButton(onClick = onDismiss) {
                            Text("Keep driving", color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
    ) {
        BakiDialogHeader(
            title = "Wrap up shift",
            subtitle = "${startClock(live.start)} – ${startClock(endMs)} · review before saving",
            symbol = "■",
            background = scheme.primaryContainer,
            ink = scheme.onPrimaryContainer,
        )
        trailingIdle?.let { idle ->
            val trimmed = endMs <= idle.idleStartMs + 60_000L
            Surface(
                shape = MaterialTheme.shapes.large,
                color = if (trimmed) scheme.secondaryContainer else scheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (trimmed) "Idle tail trimmed to ${startClock(idle.idleStartMs)}"
                            else "Parked since ${startClock(idle.idleStartMs)} (${idle.idleMinutes}m idle)",
                            color = if (trimmed) scheme.onSecondaryContainer else scheme.onTertiaryContainer,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            "GPS stopped moving — trim so RM/hr and 24h cover stay accurate",
                            color = (if (trimmed) scheme.onSecondaryContainer else scheme.onTertiaryContainer).copy(alpha = 0.8f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            PlatformEffects.haptic(Haptic.Tick)
                            endMs = if (trimmed) openNow else idle.idleStartMs.coerceAtLeast(live.start + 5 * 60_000L)
                        },
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(if (trimmed) "Undo" else "Trim", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
        Surface(shape = MaterialTheme.shapes.extraLarge, color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                WrapUpRow("Worked", "${liveClock(workedMs)} (${"%.1f".format(workedHours)}h)")
                WrapUpRow("End time", startClock(endMs))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    listOf(-15 to "-15m", -30 to "-30m", -60 to "-1h", 0 to "Now").forEach { (deltaMin, label) ->
                        FilledTonalButton(
                            onClick = {
                                PlatformEffects.haptic(Haptic.Tick)
                                endMs = if (deltaMin == 0) openNow else (endMs + deltaMin * 60_000L).coerceAtLeast(live.start + 5 * 60_000L)
                            },
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Breaks · ${breakMin}m", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(
                        enabled = breakMin >= 15,
                        onClick = { PlatformEffects.haptic(Haptic.Tick); breakOffsetMin = (breakMin - 15 - autoBreakMin).coerceAtLeast(-autoBreakMin) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) { Text("-15m", style = MaterialTheme.typography.labelMedium) }
                    TextButton(
                        onClick = { PlatformEffects.haptic(Haptic.Tick); breakOffsetMin = (breakMin + 15 - autoBreakMin).coerceAtLeast(-autoBreakMin) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) { Text("+15m", style = MaterialTheme.typography.labelMedium) }
                }
                WrapUpRow("Corrected GPS", "${"%.1f".format(correctedKm)} km")
                WrapUpRow("Logged payouts", "${live.payouts.size} · RM ${rm(payoutsCents)}")
                WrapUpRow("Grab cover", if (coverCents > 0L) "RM ${rm(coverCents)}" else "already covered")
                if (grossCents > 0L) {
                    val previewShift = Shift(
                        id = "__end_preview",
                        date = startDate(live.start),
                        start = startClock(live.start),
                        hours = workedHours,
                        breakMinutes = breakMin,
                        km = correctedKm,
                        gross = grossCents,
                        incentive = incentiveCents,
                        extra = extraCents,
                        reimbursedTolls = reimbursedTolls,
                        grabFee = coverCents,
                        odoEnd = odoEnd,
                    )
                    val m = shiftMetrics(previewShift, store.settings.profit, overheadPerHour(store, startDate(live.start).take(7)))
                    val hr = m.netHr ?: 0.0
                    Spacer(Modifier.height(Space.xs))
                    FoilSecurityStrip(
                        leading = "EST. OPERATING NET",
                        trailing = "RM ${rm(m.net)} · RM ${rm(hr)}/hr",
                        mood = if (m.net < 0) BloomMood.NEGATIVE else BloomMood.NORMAL,
                    )
                }
            }
        }
        CentsField(
            digits = grossDigits,
            onDigitsChange = { grossDigits = it },
            label = "Final shift gross (RM)",
            textStyle = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold),
            shape = MaterialTheme.shapes.small,
            filled = true,
            colors = androidx.compose.material3.TextFieldDefaults.colors(
                focusedContainerColor = scheme.primaryContainer,
                unfocusedContainerColor = scheme.surfaceContainerHigh,
                focusedTextColor = scheme.onPrimaryContainer,
                unfocusedTextColor = scheme.onSurface,
                focusedLabelColor = scheme.onPrimaryContainer.copy(alpha = 0.72f),
                unfocusedLabelColor = scheme.onSurfaceVariant,
                cursorColor = scheme.onPrimaryContainer,
                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            ),
        )
        PairFields(
            first = { m ->
                CentsField(
                    digits = incentiveDigits,
                    onDigitsChange = { incentiveDigits = it },
                    label = "Incentive (opt)",
                    modifier = m,
                )
            },
            second = { m ->
                CentsField(
                    digits = extraDigits,
                    onDigitsChange = { extraDigits = it },
                    label = "Tolls / extra",
                    modifier = m,
                )
            },
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Tolls reimbursed by Grab", color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            BakiSwitch(checked = reimbursedTolls, onCheckedChange = { reimbursedTolls = it })
        }
        if (grossCents + incentiveCents > payoutsCents) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Mark shift cash/wallet settled", color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (markSettled) "Counts into Safe to Spend immediately" else "Keeps RM ${rm((grossCents + incentiveCents - payoutsCents).coerceAtLeast(0L))} as unpaid in Plan",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                BakiSwitch(checked = markSettled, onCheckedChange = { markSettled = it })
            }
        }
        if (goalSplit.totalCents > 0L) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Split into savings goals",
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            "+RM ${rmCompact(goalSplit.totalCents)} across ${goalSplit.count} ${if (goalSplit.count == 1) "goal" else "goals"}",
                            color = scheme.primary,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium),
                        )
                    }
                    BakiSwitch(checked = splitGoals, onCheckedChange = { splitGoals = it })
                }
            }
        }
        PairFields(
            first = { m ->
                OutlinedTextField(
                    value = odoEndText,
                    onValueChange = { odoEndText = it.filter { c -> c.isDigit() || c == '.' }.take(8) },
                    label = { Text("End odometer (opt)") },
                    placeholder = lastOdometerKm?.let { last -> { Text("last: $last km") } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = m,
                )
            },
            second = { m ->
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (opt)") },
                    singleLine = true,
                    modifier = m,
                )
            },
        )
        Spacer(Modifier.height(Space.xs))
    }
}

@Composable
private fun WrapUpRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(value, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold))
    }
}
