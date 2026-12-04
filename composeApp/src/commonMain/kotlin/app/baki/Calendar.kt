package app.baki

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Month heat map: green when the day kept money, coral when it cost you. */
@Composable
fun CalendarHeat(
    store: Store,
    month: String,
    compact: Boolean = false,
    onOpenDay: ((String) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val cells = remember(month) { monthGrid(month) }
    val flowMap = remember(store, month) { cashFlowMonth(store, month) }
    val today = todayIso()
    var selectedIso by remember(month) { mutableStateOf<String?>(null) }

    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(
                    it,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Spacer(Modifier.height(if (compact) Space.xxs else Space.xs))
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                week.forEach { iso ->
                    Box(
                        Modifier.weight(1f).then(if (compact) Modifier.height(36.dp) else Modifier.aspectRatio(1f)),
                    ) {
                        if (iso != null) {
                            val flow = flowMap[iso] ?: CashFlowDay(iso, 0L, emptyList(), 0L, 0, 0)
                            DayCell(
                                iso = iso,
                                store = store,
                                flow = flow,
                                today = today,
                                selected = iso == selectedIso,
                                scheme = scheme,
                                onSelect = {
                                    PlatformEffects.haptic(Haptic.Tick)
                                    selectedIso = if (selectedIso == iso) null else iso
                                },
                            )
                        }
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(if (compact) Space.xxs else Space.xs))
        }
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.xxs),
        ) {
            CalendarLegendDot(scheme.primary, "profit")
            CalendarLegendDot(scheme.error, "loss")
            CalendarLegendDot(scheme.surfaceContainerHigh, "not driven")
            CalendarLegendDot(scheme.tertiary, "bill due")
            CalendarLegendDot(scheme.secondary, "payout")
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = selectedIso != null && flowMap[selectedIso] != null,
            enter = androidx.compose.animation.fadeIn(BakiMotion.tweenOrSnap(BakiMotion.TabFadeMs)) +
                androidx.compose.animation.expandVertically(BakiMotion.tweenOrSnap(180)),
            exit = androidx.compose.animation.fadeOut(BakiMotion.tweenOrSnap(120)) +
                androidx.compose.animation.shrinkVertically(BakiMotion.tweenOrSnap(150)),
        ) {
        selectedIso?.let { iso ->
            val flow = flowMap[iso]
            if (flow != null) {
                Spacer(Modifier.height(Space.xs))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(scheme.surfaceContainerHigh)
                        .padding(horizontal = Space.s, vertical = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        buildString {
                            append(prettyDate(iso))
                            append(" · ")
                            append(if (flow.shiftCount == 0 && flow.entryCount == 0) "no entries" else "Net RM ${rm(flow.net)}")
                            if (flow.shiftCount > 0) append(" · ${flow.shiftCount}s")
                            if (flow.payoutCents > 0) append(" · payout RM ${rm(flow.payoutCents)}")
                            if (flow.bills.isNotEmpty()) append(" · ${flow.bills.joinToString { it.name }}")
                        },
                        color = scheme.onSurface,
                        fontFamily = LocalBakiMono.current,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f),
                    )
                    if (onOpenDay != null) {
                        TextButton(
                            onClick = { onOpenDay(iso) },
                            contentPadding = PaddingValues(horizontal = Space.xs, vertical = 0.dp),
                        ) {
                            Text("Open day →", color = scheme.primary, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun DayCell(
    iso: String,
    store: Store,
    flow: CashFlowDay,
    today: String,
    selected: Boolean,
    scheme: androidx.compose.material3.ColorScheme,
    onSelect: () -> Unit,
) {
    val t = dayTotals(store, iso)
    val future = iso > today
    val magnitude = when {
        t.entryCount == 0 && t.shiftCount == 0 -> 0
        kotlin.math.abs(t.net) >= 15000 -> 3
        kotlin.math.abs(t.net) >= 5000 -> 2
        else -> 1
    }
    val positive = t.net >= 0
    val base = if (positive) scheme.primary else scheme.error
    val fill = when {
        iso == today -> scheme.primaryContainer
        magnitude == 0 -> scheme.surfaceContainerHigh
        magnitude == 1 -> base.copy(alpha = 0.22f)
        magnitude == 2 -> base.copy(alpha = 0.45f)
        else -> base.copy(alpha = 0.75f)
    }
    val isToday = iso == today

    val description = buildString {
        append(prettyDate(iso))
        when {
            future -> append(", future day")
            t.entryCount == 0 && t.shiftCount == 0 -> append(", no entries")
            else -> append(", net RM ${rm(t.net)}")
        }
        if (flow.bills.isNotEmpty()) append(", bills: ${flow.bills.joinToString { it.name }}")
        if (flow.payoutCents > 0) append(", payout RM ${rm(flow.payoutCents)}")
    }
    Box(
        Modifier.fillMaxSize()
            .clip(CircleShape)
            .background(fill)
            .then(
                when {
                    selected -> Modifier.border(2.dp, scheme.onSurface, CircleShape)
                    isToday -> Modifier.border(2.dp, scheme.primary, CircleShape)
                    else -> Modifier
                },
            )
            .clickable(onClick = onSelect)
            .semantics(mergeDescendants = true) { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            iso.takeLast(2),
            color = when {
                future -> scheme.onSurfaceVariant.copy(alpha = 0.4f)
                isToday -> scheme.onPrimaryContainer
                positive && magnitude >= 2 -> scheme.onPrimary
                else -> scheme.onSurface
            },
            fontWeight = if (isToday || selected) FontWeight.Bold else FontWeight.Normal, style = MaterialTheme.typography.bodyMedium )
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!future && !positive && magnitude > 0) {
                Box(Modifier.width(5.dp).height(2.dp).background(scheme.onSurface))
            }
            if (flow.bills.isNotEmpty()) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(scheme.surface).padding(1.dp).clip(CircleShape).background(scheme.tertiary))
            }
            if (flow.payoutCents > 0) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(scheme.surface).padding(1.dp).clip(CircleShape).background(scheme.secondary))
            }
        }
    }
}

@Composable
private fun CalendarLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
    }
}
