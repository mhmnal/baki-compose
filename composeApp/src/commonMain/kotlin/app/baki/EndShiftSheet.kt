package app.baki

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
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
    ) -> Unit,
    onDiscard: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val now = nowMillis()
    val workedMs = liveWorkedMs(live, now)
    val workedHours = max(0.05, workedMs / 3_600_000.0)
    val breakMin = ((pausedMs(live, now) + 30_000L) / 60_000L).toInt().coerceIn(0, 24 * 60)
    val correctedKm = live.km * store.settings.gpsCorrection
    val payoutsCents = liveTotalCents(live)
    val coverCents = draftCoverCharge(store, startDate(live.start), startClock(live.start))

    var grossDigits by remember(live.id) { mutableStateOf(if (payoutsCents > 0L) payoutsCents.toString() else "") }
    var incentiveDigits by remember(live.id) { mutableStateOf("") }
    var extraDigits by remember(live.id) { mutableStateOf("") }
    var reimbursedTolls by remember(live.id) { mutableStateOf(false) }
    var note by remember(live.id) { mutableStateOf("") }
    var odoEndText by remember(live.id) { mutableStateOf("") }
    var confirmDiscard by remember { mutableStateOf(false) }
    val goalSplit = remember(store.settings.goals) { computeShiftGoalSplit(store.settings.goals) }
    var splitGoals by remember(live.id, goalSplit.totalCents > 0L) { mutableStateOf(goalSplit.totalCents > 0L) }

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
                                onConfirmEnd(grossCents, incentiveCents, extraCents, reimbursedTolls, note, odoEnd, splitGoals && goalSplit.totalCents > 0L)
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
            subtitle = "since ${startClock(live.start)} · review before saving",
            symbol = "■",
            background = scheme.primaryContainer,
            ink = scheme.onPrimaryContainer,
        )
        Surface(shape = MaterialTheme.shapes.extraLarge, color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                WrapUpRow("Worked", "${liveClock(workedMs)} (${"%.1f".format(workedHours)}h)")
                if (breakMin > 0) WrapUpRow("Breaks", "${breakMin}m")
                WrapUpRow("Corrected GPS", "${"%.1f".format(correctedKm)} km")
                WrapUpRow("Logged payouts", "${live.payouts.size} · RM ${rm(payoutsCents)}")
                WrapUpRow("Grab cover", if (coverCents > 0L) "RM ${rm(coverCents)}" else "already covered")
                if (grossCents > 0L) {
                    val previewShift = Shift(
                        id = "__end_preview",
                        date = startDate(live.start),
                        start = startClock(live.start),
                        hours = workedHours,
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
