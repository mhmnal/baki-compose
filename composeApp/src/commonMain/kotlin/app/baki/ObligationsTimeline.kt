package app.baki

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

internal enum class ObligationHorizon { OVERDUE, DUE_SOON, THIS_MONTH, UPCOMING }

internal enum class ObligationKind { BILL, COMMITMENT }

internal data class ObligationItem(
    val id: String,
    val sourceId: String,
    val name: String,
    val amountCents: Long,
    val dueIso: String?,
    val daysUntil: Int?,
    val horizon: ObligationHorizon,
    val kind: ObligationKind,
)

internal data class PaidObligationItem(
    val id: String,
    val sourceId: String,
    val name: String,
    val amountCents: Long,
    val paidLabel: String,
    val kind: ObligationKind,
)

internal fun buildPaidObligations(store: Store, month: String): List<PaidObligationItem> {
    val paidBills = Bills.due(store, month)
        .sortedBy { it.dueDay ?: 99 }
        .mapNotNull { bill ->
            val period = Bills.periodOf(bill, month)
            val payment = Bills.payment(store, bill, period) ?: return@mapNotNull null
            val label = if (payment.amount != bill.amount) "Paid · RM ${rm(payment.amount)}" else "Paid"
            PaidObligationItem(
                id = "paid-bill:${bill.id}",
                sourceId = bill.id,
                name = bill.name,
                amountCents = payment.amount,
                paidLabel = label,
                kind = ObligationKind.BILL,
            )
        }
    val paidCommitments = Commitments.active(store)
        .filter { Commitments.isPaid(store, it) && (it.dueDate.startsWith(month) || it.paidAt.startsWith(month)) }
        .sortedBy { it.dueDate }
        .map { c ->
            PaidObligationItem(
                id = "paid-commitment:${c.id}",
                sourceId = c.id,
                name = c.name,
                amountCents = c.amount,
                paidLabel = "Paid",
                kind = ObligationKind.COMMITMENT,
            )
        }
    return paidBills + paidCommitments
}

internal fun buildObligationsTimeline(store: Store, todayIso: String): List<ObligationItem> {
    val today = runCatching { LocalDate.parse(todayIso) }.getOrNull() ?: return emptyList()
    val thisMonth = todayIso.take(7)
    val year = today.year
    val month = today.monthNumber
    val maxDayInMonth = when (month) {
        2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }

    fun classify(dueIso: String?): Pair<Int?, ObligationHorizon> {
        if (dueIso.isNullOrBlank()) return null to ObligationHorizon.THIS_MONTH
        val due = runCatching { LocalDate.parse(dueIso) }.getOrNull() ?: return null to ObligationHorizon.UPCOMING
        val diff = today.daysUntil(due)
        val horizon = when {
            diff < 0 -> ObligationHorizon.OVERDUE
            diff <= 7 -> ObligationHorizon.DUE_SOON
            dueIso.startsWith(thisMonth) -> ObligationHorizon.THIS_MONTH
            else -> ObligationHorizon.UPCOMING
        }
        return diff to horizon
    }

    val billItems = Bills.unpaid(store, thisMonth)
        .filter { !it.optional }
        .map { b ->
            val dueIso = b.dueDay?.let { d ->
                val clamped = d.coerceIn(1, maxDayInMonth)
                "$thisMonth-${clamped.toString().padStart(2, '0')}"
            }
            val (diff, horizon) = classify(dueIso)
            ObligationItem(
                id = "bill:${b.id}",
                sourceId = b.id,
                name = b.name,
                amountCents = b.amount,
                dueIso = dueIso,
                daysUntil = diff,
                horizon = horizon,
                kind = ObligationKind.BILL,
            )
        }

    val commitmentItems = store.commitments
        .filter { it.active && it.paidAt.isBlank() }
        .map { c ->
            val (diff, horizon) = classify(c.dueDate)
            ObligationItem(
                id = "commitment:${c.id}",
                sourceId = c.id,
                name = c.name,
                amountCents = c.amount,
                dueIso = c.dueDate,
                daysUntil = diff,
                horizon = horizon,
                kind = ObligationKind.COMMITMENT,
            )
        }

    return (billItems + commitmentItems).sortedWith(
        compareBy<ObligationItem> { it.horizon.ordinal }
            .thenBy { it.dueIso ?: "9999-99-99" }
            .thenByDescending { it.amountCents },
    )
}

@Composable
internal fun ObligationsTimelineCard(
    store: Store,
    todayIso: String,
    modifier: Modifier = Modifier,
    month: String = todayIso.take(7),
    readOnly: Boolean = false,
    onSelect: ((ObligationItem) -> Unit)? = null,
    onAddCommitment: (() -> Unit)? = null,
    onManageBills: (() -> Unit)? = null,
    onUndoCommitment: ((String) -> Unit)? = null,
    onDeleteCommitment: ((String) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val reducedMotion = LocalReducedMotion.current
    val items = remember(store, todayIso) { buildObligationsTimeline(store, todayIso) }
    val paidItems = remember(store, month) { buildPaidObligations(store, month) }
    val dueBills = remember(store, month) { Bills.due(store, month) }
    val totalBillsCents = remember(dueBills) { dueBills.sumOf { it.amount } }
    val unpaidThisMonthCents = remember(store, dueBills, month) {
        val billsLeft = dueBills.sumOf { b ->
            if (Bills.isCovered(store, b, Bills.periodOf(b, month))) 0L else b.amount
        }
        billsLeft + Commitments.unpaidTotal(store, month)
    }
    var showPaid by remember { mutableStateOf(false) }

    val trailing = when {
        items.isEmpty() && paidItems.isNotEmpty() -> "all paid"
        items.isEmpty() -> "all clear"
        unpaidThisMonthCents > 0L -> "RM ${rm(unpaidThisMonthCents)} left"
        else -> "${items.size} upcoming"
    }

    InstrumentPlate(
        title = "Obligations",
        trailing = trailing,
        modifier = modifier,
    ) {
        if (totalBillsCents > 0L && unpaidThisMonthCents > 0L) {
            val perShiftBills = totalBillsCents / 22L
            Text(
                "Set aside ~RM ${rm(perShiftBills)}/shift (22 shifts/mo) · ${items.size} upcoming",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            )
            Spacer(Modifier.height(Space.s))
        }
        if (items.isEmpty()) {
            Text(
                if (paidItems.isNotEmpty()) "Everything due this month is paid."
                else "No unpaid bills or dated commitments.",
                color = if (paidItems.isNotEmpty()) bakiSuccessColor() else scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            ConnectedGroup(header = null, itemSpacing = GroupTokens.DefaultGap) {
                items.forEachIndexed { idx, item ->
                    val shape = GroupTokens.itemShape(idx, items.size)
                    val (chipBg, chipInk, chipLabel) = when (item.horizon) {
                        ObligationHorizon.OVERDUE -> Triple(
                            scheme.errorContainer,
                            scheme.onErrorContainer,
                            item.daysUntil?.let { "${-it}d late" } ?: "Overdue",
                        )
                        ObligationHorizon.DUE_SOON -> Triple(
                            scheme.tertiaryContainer,
                            scheme.onTertiaryContainer,
                            when (item.daysUntil) {
                                0 -> "Due today"
                                1 -> "Tomorrow"
                                else -> "In ${item.daysUntil}d"
                            },
                        )
                        ObligationHorizon.THIS_MONTH -> Triple(
                            scheme.surfaceContainerHighest,
                            scheme.onSurfaceVariant,
                            item.dueIso?.takeLast(5) ?: "This month",
                        )
                        ObligationHorizon.UPCOMING -> Triple(
                            scheme.surfaceContainerHighest,
                            scheme.onSurfaceVariant,
                            item.dueIso ?: "Upcoming",
                        )
                    }
                    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    val (_, pressScale) = rememberM3ePressFeedback(interaction)
                    val rowContent: @Composable () -> Unit = {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.s),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    item.name,
                                    color = scheme.onSurface,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(
                                    if (item.kind == ObligationKind.BILL) "Monthly bill" else "One-off commitment",
                                    color = scheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "RM ${rm(item.amountCents)}",
                                    color = scheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                                Surface(shape = RoundedCornerShape(50), color = chipBg) {
                                    Text(
                                        chipLabel,
                                        color = chipInk,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = Space.s, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (onSelect != null && !readOnly) {
                        Surface(
                            onClick = {
                                PlatformEffects.haptic(Haptic.SegmentTick)
                                onSelect(item)
                            },
                            interactionSource = interaction,
                            shape = shape,
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer { scaleX = pressScale; scaleY = pressScale },
                        ) {
                            rowContent()
                        }
                    } else {
                        Surface(
                            shape = shape,
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            rowContent()
                        }
                    }
                }
            }
        }

        if (paidItems.isNotEmpty()) {
            Spacer(Modifier.height(Space.s))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable {
                        PlatformEffects.haptic(Haptic.SegmentTick)
                        showPaid = !showPaid
                    }
                    .padding(vertical = Space.xs, horizontal = Space.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "Paid this month (${paidItems.size})",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Icon(
                    BakiIcons.ChevronRight,
                    contentDescription = if (showPaid) "Collapse paid obligations" else "Expand paid obligations",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp).rotate(if (showPaid) 90f else 0f),
                )
            }
            AnimatedVisibility(
                visible = showPaid,
                enter = if (reducedMotion) EnterTransition.None else fadeIn() + expandVertically(),
                exit = if (reducedMotion) ExitTransition.None else fadeOut() + shrinkVertically(),
            ) {
                Column(Modifier.fillMaxWidth().padding(top = Space.xs)) {
                    ConnectedGroup(header = null, itemSpacing = GroupTokens.DefaultGap) {
                        paidItems.forEachIndexed { idx, paid ->
                            Surface(
                                shape = GroupTokens.itemShape(idx, paidItems.size),
                                color = scheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            paid.name,
                                            color = scheme.onSurface,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                        )
                                        Text(
                                            if (paid.kind == ObligationKind.BILL) "Monthly bill" else "One-off commitment",
                                            color = scheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                    Text(
                                        paid.paidLabel,
                                        color = bakiSuccessColor(),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                    )
                                    if (!readOnly && paid.kind == ObligationKind.COMMITMENT) {
                                        if (onUndoCommitment != null) {
                                            TextButton(
                                                onClick = { onUndoCommitment(paid.sourceId) },
                                                contentPadding = PaddingValues(horizontal = Space.xs),
                                            ) {
                                                Text("Undo", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        if (onDeleteCommitment != null) {
                                            TextButton(
                                                onClick = { onDeleteCommitment(paid.sourceId) },
                                                contentPadding = PaddingValues(horizontal = Space.xs),
                                            ) {
                                                Text("Remove", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (onManageBills != null || (onAddCommitment != null && !readOnly)) {
            Spacer(Modifier.height(Space.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onManageBills != null) {
                    TextButton(onClick = onManageBills) {
                        Text("Manage bills", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (onAddCommitment != null && !readOnly) {
                    TextButton(onClick = onAddCommitment) {
                        Text("+ Add commitment", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
    }
}
