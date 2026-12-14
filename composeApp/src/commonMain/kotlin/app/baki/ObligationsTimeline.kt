package app.baki

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    onSelect: ((ObligationItem) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val items = remember(store, todayIso) { buildObligationsTimeline(store, todayIso) }
    val trailing = if (items.isEmpty()) "all clear" else "${items.size} upcoming"

    InstrumentPlate(
        title = "Obligations timeline",
        trailing = trailing,
        modifier = modifier,
    ) {
        if (items.isEmpty()) {
            Text(
                "No unpaid bills or dated commitments.",
                color = scheme.onSurfaceVariant,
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
                    if (onSelect != null) {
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
    }
}
