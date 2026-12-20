package app.baki

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.abs
import kotlin.math.roundToLong

/** A read-first audit of one week; actions sit outside the paper record. */
@Composable
fun WeeklyAuditPage(
    repo: BakiRepo,
    weekStart: String,
    onDismiss: () -> Unit,
    onQuickClose: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val store = repo.store
    val view = remember(store, weekStart) { weekCloseView(store, weekStart) }
    val cfg = store.settings.profit
    val end = addDays(weekStart, 7)
    val shifts = remember(store, weekStart) {
        store.shifts.filter { it.date >= weekStart && it.date < end }
            .sortedBy { it.date + it.start }
    }
    val rows = remember(store, weekStart) {
        shifts.map { it to operatingMetrics(store, it) }
    }
    val hours = rows.sumOf { it.second.hrs }
    val km = rows.sumOf { it.second.km }
    val net = rows.sumOf { it.second.net * 100 }.roundToLong()
    val netHr = if (hours > 0) net / 100.0 / hours else 0.0
    val floorBreaches = rows.count { it.second.netHr?.let { hr -> hr < cfg.targetRate } == true }
    val payoutRows = shifts.map(::payoutTruth)
    val payoutRecorded = payoutRows.sumOf { it.recorded }
    val payoutReceived = payoutRows.sumOf { it.received }
    val payoutOutstanding = payoutRows.sumOf { it.outstanding }
    val measuredKml = rows.mapNotNull { it.first.kmPerLitre?.takeIf { v -> v > 0 } }
        .takeIf { it.isNotEmpty() }?.average()
    val statement = view.statement

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = scheme.surface) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = Space.l),
                verticalArrangement = Arrangement.spacedBy(Space.s),
                contentPadding = PaddingValues(top = Space.s, bottom = Space.xxl),
            ) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onDismiss, contentPadding = PaddingValues(horizontal = 0.dp)) {
                            Text("Back", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.weight(1f))
                        PhoneSectionLabel("weekly audit", color = scheme.primary)
                    }
                }
                item {
                    ReceiptCard(reduceMotion = LocalReducedMotion.current) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                PhoneSectionLabel("week close", color = scheme.primary)
                                Text(
                                    "${prettyDate(view.weekStart)} – ${prettyDate(view.weekEnd)}",
                                    color = scheme.onSurface,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                            }
                            BakiStamp(
                                if (view.isClosed) "CLOSED" else "OPEN",
                                tone = if (view.isClosed) StampTone.Lime else StampTone.Outline,
                            )
                        }
                        Spacer(Modifier.height(Space.s))
                        val largeType = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f
                        if (largeType) {
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                                AuditMetric("Operating net", "RM ${rm(view.recordedNet)}", Modifier.fillMaxWidth(), emphasis = true)
                                AuditMetric("Received", if (view.received == 0L && !view.isClosed) "Not entered" else "RM ${rm(view.received)}", Modifier.fillMaxWidth())
                                AuditMetric(
                                    "Gross variance",
                                    if (view.received == 0L && !view.isClosed) "—" else signedMoney(view.received - view.recordedGross),
                                    Modifier.fillMaxWidth(),
                                )
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                                AuditMetric("Operating net", "RM ${rm(view.recordedNet)}", Modifier.weight(1.2f), emphasis = true)
                                AuditMetric("Received", if (view.received == 0L && !view.isClosed) "Not entered" else "RM ${rm(view.received)}", Modifier.weight(1f))
                                AuditMetric(
                                    "Gross variance",
                                    if (view.received == 0L && !view.isClosed) "—" else signedMoney(view.received - view.recordedGross),
                                    Modifier.weight(0.9f),
                                )
                            }
                        }
                        Spacer(Modifier.height(Space.s))
                        Text(
                            if (view.isClosed) "Closed ${view.closeDate?.take(10) ?: "—"}" else "Open · Monday–Sunday",
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                item {
                    val breaching = rows.filter { it.second.netHr?.let { hr -> hr < cfg.targetRate } == true }
                    AuditPlate("Shifts", "${rows.size} ${if (rows.size == 1) "shift" else "shifts"}") {
                        AuditLine("Hours", "${"%.1f".format(hours)}h")
                        AuditLine("Distance", "${"%.0f".format(km)} km")
                        AuditLine("Operating net", "RM ${rm(net)}")
                        AuditLine("Net per hour", "RM ${rm((netHr * 100.0).roundToLong())}/hr")
                        AuditLine("Floor breaches", if (floorBreaches == 0) "none below RM ${"%.0f".format(cfg.targetRate)}/hr" else "$floorBreaches below RM ${"%.0f".format(cfg.targetRate)}/hr")
                        breaching.forEach { (sh, m) ->
                            Text(
                                "· ${prettyDateShort(sh.date)} ${sh.start} — RM ${rm(m.netHr ?: 0.0)}/hr",
                                color = scheme.error,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                }
                item {
                    AuditPlate("Statement", if (statement == null) "missing" else if (view.statementReconciled) "reconciled" else "not reconciled") {
                        if (statement == null) {
                            AuditLine("Weekly statement", "not imported")
                            AuditLine("Insurance", "app estimate only")
                        } else {
                            AuditLine("Week", statement.rangeText.ifBlank { statement.weekStart })
                            AuditLine("Gross", "RM ${rm((statement.income * 100).roundToLong())}")
                            AuditLine("Deductions", "RM ${rm((abs(statement.deductions) * 100).roundToLong())}")
                            AuditLine("Weekly payout", "RM ${rm((statement.weekly * 100).roundToLong())}")
                            if (view.standaloneEarnings > 0L) {
                                AuditLine("Standalone earnings (${view.standaloneEarningsCount})", "RM ${rm(view.standaloneEarnings)}")
                            }
                            if (view.statementAutoIncome > 0L) {
                                AuditLine("Statement extras posted", "RM ${rm(view.statementAutoIncome)}")
                            }
                            view.grossGap?.let { AuditLine("Gross gap", signedMoney(it)) }
                            AuditLine("Insurance", "${statement.insuranceCount ?: "—"}")
                        }
                    }
                }
                item {
                    AuditPlate("Payouts", if (payoutOutstanding == 0L) "settled" else "RM ${rm(payoutOutstanding)} open") {
                        AuditLine("Recorded", "RM ${rm(payoutRecorded)}")
                        AuditLine("Received", "RM ${rm(payoutReceived)}")
                        AuditLine("Outstanding", if (payoutOutstanding == 0L) "none" else "RM ${rm(payoutOutstanding)}")
                        AuditLine("Payout lines", "${payoutRows.sumOf { it.count }}")
                    }
                }
                item {
                    val runPerKmCents = if (km > 0.01) ((rows.sumOf { it.second.running } / km) * 100.0).roundToLong() else 0L
                    AuditPlate("Running cost", if (km > 0.01) "RM ${rm(runPerKmCents)}/km" else "—") {
                        AuditLine("Measured km/L", measuredKml?.let { "%.1f".format(it) } ?: "not measured")
                        AuditLine("Default km/L", "%.1f".format(cfg.kmPerLitre))
                        AuditLine("Grab cover", "RM ${rm(rows.sumOf { cents(it.second.grabFee) })}")
                        AuditLine("Statement variance", if (view.received == 0L && !view.isClosed) "—" else view.cashVariance?.let(::signedMoney) ?: "—")
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().padding(top = Space.s)) {
                        Button(
                            onClick = onQuickClose,
                            enabled = !repo.readOnly,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                            shape = CircleShape,
                        ) {
                            Text(if (view.isClosed) "Review close" else "Close week", style = MaterialTheme.typography.labelLargeEmphasized)
                        }
                        TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                            Text("Done", color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditPlate(
    title: String,
    trailing: String,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = scheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = scheme.onSurface, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f).semantics { heading() })
                Text(trailing, color = scheme.onSurfaceVariant, fontFamily = LocalBakiMono.current, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"))
            }
            HorizontalDivider(color = scheme.outlineVariant)
            content()
        }
    }
}

@Composable
private fun AuditLine(label: String, value: String) {
    val stack = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f
    if (stack) {
        Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Text(value, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(value, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
        }
    }
}

@Composable
private fun AuditMetric(label: String, value: String, modifier: Modifier, emphasis: Boolean = false) {
    Column(modifier) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        Text(
            value,
            color = MaterialTheme.colorScheme.onSurface,
            style = (if (emphasis) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge).copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

internal fun signedMoney(cents: Long): String = (if (cents >= 0) "+" else "−") + "RM " + rm(abs(cents))
