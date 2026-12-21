package app.baki

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.toShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.launch

/** The four-number reconciliation. Cash is a flow through Baki, not a bank balance. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CashTruthCard(t: CashTruth, month: String, compact: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = Space.s)) {
        CashLine("Recorded net", t.recordedNet, scheme.onSurface, scheme)
        if (t.cashNet != t.recordedNet) {
            CashLine("Net cash", t.cashNet, if (t.cashNet >= 0) scheme.tertiary else scheme.error, scheme)
        }
        Text("cash in RM ${rm(t.cashReceived)} · cash out RM ${rm(t.cashSpent)}", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
        if (t.unpaid > 0) {
            Text(
                "RM ${rm(t.unpaid)} still unpaid" + (t.payoutAnchor?.let { " after $it" } ?: ""),
                color = scheme.secondary, style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (!compact) {
            if (t.prepaidBills > 0) Text("RM ${rm(t.prepaidBills)} paid ahead for bills", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Text(
                "Operating RM ${rm(t.operatingNet)} after estimated running costs.",
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall,
            )
        }
        Spacer(Modifier.height(Space.xs))
    }
}

@Composable
internal fun CashLine(label: String, cents: Long, color: Color, scheme: androidx.compose.material3.ColorScheme) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(label, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.weight(1f))
        Text("RM ${rm(cents)}", color = color, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
    }
}




@Composable
internal fun DriverRhythmCardBody(
    rhythm: DriverRhythmReport,
    fatigue: FatigueCurveReport? = null,
    targetRate: Double,
) {
    val scheme = MaterialTheme.colorScheme
    val maxDayRate = rhythm.days.maxOfOrNull { it.avgNetPerHourCents }?.coerceAtLeast(100L) ?: 100L
    val targetCents = (targetRate * 100.0).roundToLong()
    var inspectedDay by remember(rhythm) { mutableStateOf<Int?>(null) }
    var inspectedWindow by remember(rhythm) { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
        val selectedDayObj = inspectedDay?.let { dow -> rhythm.days.firstOrNull { it.dayOfWeek == dow } }
        val selectedWinObj = inspectedWindow?.let { wid -> rhythm.windows.firstOrNull { it.id == wid } }
        val headline = when {
            selectedDayObj != null -> if (selectedDayObj.shifts > 0) {
                "${selectedDayObj.label}: RM ${rm(selectedDayObj.avgNetPerHourCents)}/hr avg · ${selectedDayObj.shifts} ${if (selectedDayObj.shifts == 1) "shift" else "shifts"} · RM ${rm(selectedDayObj.avgNetCents)}/shift"
            } else {
                "${selectedDayObj.label}: no shifts logged in last 90d"
            }
            selectedWinObj != null -> if (selectedWinObj.shifts > 0) {
                "${selectedWinObj.label} (${selectedWinObj.range}): RM ${rm(selectedWinObj.avgNetPerHourCents)}/hr avg · ${selectedWinObj.shifts} ${if (selectedWinObj.shifts == 1) "shift" else "shifts"}"
            } else {
                "${selectedWinObj.label} (${selectedWinObj.range}): no shifts logged"
            }
            else -> rhythm.headline()
        }
        Text(
            headline ?: "Log ${3 - rhythm.sampleShifts} more shift(s) to unlock your best earning window.",
            color = if (headline != null) scheme.onSurface else scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (headline != null) FontWeight.SemiBold else FontWeight.Normal,
                fontFeatureSettings = "tnum",
            ),
        )

        // 7-day Mon–Sun true net RM/hr pill bar strip (tappable to inspect)
        Row(
            modifier = Modifier.fillMaxWidth().height(84.dp),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
            verticalAlignment = Alignment.Bottom,
        ) {
            rhythm.days.forEach { d ->
                val isBest = rhythm.bestDay?.dayOfWeek == d.dayOfWeek && d.shifts > 0
                val isSel = inspectedDay == d.dayOfWeek
                val frac = if (d.shifts > 0 && d.avgNetPerHourCents > 0L) {
                    (d.avgNetPerHourCents.toFloat() / maxDayRate.toFloat()).coerceIn(0.14f, 1f)
                } else 0.08f
                val barColor = when {
                    d.shifts == 0 -> scheme.surfaceContainerHighest
                    isSel -> scheme.secondary
                    isBest -> scheme.tertiary
                    d.avgNetPerHourCents >= targetCents -> scheme.primary
                    else -> scheme.outlineVariant
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.small)
                        .clickable {
                            PlatformEffects.haptic(Haptic.SegmentTick)
                            inspectedWindow = null
                            inspectedDay = if (isSel) null else d.dayOfWeek
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    if (d.shifts > 0) {
                        Text(
                            "${(d.avgNetPerHourCents / 100L)}",
                            color = if (isSel) scheme.secondary else if (isBest) scheme.tertiary else scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isBest || isSel) FontWeight.Bold else FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height((6f + frac * 40f).dp)
                            .clip(CircleShape)
                            .background(barColor),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        d.label.take(2),
                        color = if (isBest || isSel) scheme.onSurface else scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isBest || isSel) FontWeight.Bold else FontWeight.Normal,
                        ),
                    )
                }
            }
        }

        // 4 time-of-day windows strip (tappable to inspect)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            rhythm.windows.forEach { w ->
                val isBest = rhythm.bestWindow?.id == w.id && w.shifts > 0
                val isSel = inspectedWindow == w.id
                Surface(
                    onClick = {
                        PlatformEffects.haptic(Haptic.SegmentTick)
                        inspectedDay = null
                        inspectedWindow = if (isSel) null else w.id
                    },
                    shape = MaterialTheme.shapes.medium,
                    color = when {
                        isSel -> scheme.secondaryContainer
                        isBest -> scheme.tertiaryContainer
                        else -> scheme.surfaceContainerHigh
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = Space.s, vertical = Space.xs),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            w.label,
                            color = when {
                                isSel -> scheme.onSecondaryContainer
                                isBest -> scheme.onTertiaryContainer
                                else -> scheme.onSurfaceVariant
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                        Text(
                            if (w.shifts > 0) "RM ${w.avgNetPerHourCents / 100L}/h" else "—",
                            color = when {
                                isSel -> scheme.onSecondaryContainer
                                isBest -> scheme.onTertiaryContainer
                                else -> scheme.onSurface
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Intra-shift fatigue curve when live payout timestamps exist
        if (fatigue != null) {
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "SHIFT STAMINA",
                        color = scheme.onSurfaceVariant,
                        fontFamily = LocalBakiMono.current,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    fatigue.fatigueDropPct?.let { drop ->
                        if (drop >= 20) {
                            Text(
                                "−$drop% after Hr 4",
                                color = scheme.error,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    fatigue.bands.forEach { band ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                Modifier.padding(horizontal = Space.s, vertical = Space.xs),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(band.label, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                Text(
                                    "RM ${band.avgNetPerHourCents / 100L}/h",
                                    color = if (band.avgNetPerHourCents >= targetCents) scheme.primary else scheme.onSurface,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CoPilotInsightsCard(
    coverAudit: CoverSpilloverAudit?,
    statementTrends: StatementTrendReport?,
) {
    val scheme = MaterialTheme.colorScheme
    InstrumentPlate(title = "Co-pilot audit", trailing = "60d") {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
            if (coverAudit != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "24h Grab cover efficiency",
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            buildString {
                                append("${"%.1f".format(coverAudit.hoursPerWindow)}h avg per cover window")
                                if (coverAudit.spillovers.isNotEmpty()) {
                                    append(" · ${coverAudit.spillovers.size} short spillover${if (coverAudit.spillovers.size == 1) "" else "s"} (RM ${rm(coverAudit.wastedCoverCents)})")
                                }
                            },
                            color = if (coverAudit.spillovers.isNotEmpty()) scheme.error else scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
            if (coverAudit != null && statementTrends != null) {
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))
            }
            if (statementTrends != null) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Grab take-rate & promos (${statementTrends.weeks.size}w)",
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        buildString {
                            append("GSF ${"%.1f".format(statementTrends.latestGsfRatePct)}% (avg ${"%.1f".format(statementTrends.avgGsfRatePct)}%)")
                            append(" · Promos/tips ${"%.0f".format(statementTrends.latestPromoSharePct)}%")
                            statementTrends.latestAllInHr?.let { append(" · RM ${"%.1f".format(it)}/h all-in") }
                        },
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
    }
}
