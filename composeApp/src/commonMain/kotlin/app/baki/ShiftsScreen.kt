package app.baki

import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.ui.platform.testTag

import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll

import androidx.compose.ui.layout.onSizeChanged

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape

import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.animateColorAsState
import kotlin.math.abs
import kotlin.math.roundToLong
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


@Composable
private fun ShiftWeekReceipt(
    week: String,
    rows: List<Pair<Shift, ShiftMetrics>>,
    reduceMotion: Boolean,
    onEditShift: (Shift) -> Unit,
    onPayouts: (Shift) -> Unit,
    onDeleteShift: (Shift) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val linesIn = true
    val weekNet = rows.sumOf { it.second.net }
    ReceiptCard(reduceMotion = reduceMotion) {
        ConnectedGroup(
            header = "Week of ${prettyDateShort(week)}",
            itemSpacing = GroupTokens.DefaultGap,
            headerSubtext = "${rows.size} ${if (rows.size == 1) "shift" else "shifts"} · ${"%.1f".format(rows.sumOf { it.first.hours })}h · ${"%.0f".format(rows.sumOf { it.first.km })} km",
            trailingHeaderText = "RM ${rm(weekNet)} NET",
        ) {
        rows.forEachIndexed { index, row ->
            val sh = row.first
            val m = row.second
            val truth = payoutTruth(sh)
            val hrStr = m.netHr?.let { "\nRM\u00A0${rm(it)}/hr" } ?: ""
            key(sh.id) {
                ReceiptLine(index, reduceMotion, linesIn, onDelete = { onDeleteShift(sh) }) { requestDelete ->
                    RowCard(
                        sh.start.ifBlank { "Shift" },
                        "${weekdayShort(sh.date)} ${prettyDateShort(sh.date)} · ${"%.0f".format(m.km)} km · ${"%.1f".format(m.hrs)}h$hrStr",
                        "RM ${rm(m.net)}",
                        scheme.onSurface,
                        actionLabel = if (!truth.isSettled && truth.outstanding > 0L) "RM ${rm(truth.outstanding)} due" else null,
                        onAction = if (!truth.isSettled && truth.outstanding > 0L) { { onPayouts(sh) } } else null,
                        onClick = { onEditShift(sh) },
                        onLongPress = { onEditShift(sh) },
                        onDelete = requestDelete,
                        receipt = true,
                        shape = m3eGroupShape(index, rows.size),
                    )
                }
            }
        }
    }
        }
}

@Composable
internal fun ShiftsScreen(
    repo: BakiRepo,
    onAddShift: () -> Unit,
    onEditShift: (Shift) -> Unit,
    onPayouts: (Shift) -> Unit,
    onDeleteShift: (Shift) -> Unit,
    onOpenVehicle: () -> Unit = {},
    bottomInset: androidx.compose.ui.unit.Dp = 188.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val store = repo.store
    val cfg = store.settings.profit
    val economy = remember(store) { measuredEconomy(store) }
    val svc = remember(store) { serviceInfo(store, store.settings.serviceOdoBase, store.settings.serviceOdoBaseOn) }
    val thisMonthCost = remember(store) { monthCost(store, todayIso().take(7)) }
    val rows = remember(store) {
        val overheadByMonth = store.shifts.groupBy { it.date.take(7) }
            .mapValues { (m, _) -> overheadPerHour(store, m) }
        store.shifts.sortedByDescending { it.date }.map { it to shiftMetrics(it, cfg, overheadByMonth[it.date.take(7)] ?: 0.0) }
    }
    val hours = remember(store) { rows.sumOf { it.first.hours } }
    val net = remember(store) { rows.sumOf { it.second.net } }
    val rowsByWeek = remember(rows) {
        rows.groupBy { weekStartOf(it.first.date) }.toSortedMap(compareByDescending { it })
    }

    M3eContractingHeroScaffold(
        listState = listState,
        resetKey = rows.size,
        compactLabel = "All-time shift net",
        compactCents = cents(net),
        expandedHero = { Hero("All-time shift net", cents(net), BloomKind.SHIFTS) },
    ) { heroScrollMod ->
    LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f).fillMaxWidth().then(heroScrollMod).padding(horizontal = Space.l),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = Space.xs, bottom = bottomInset),
    ) {
        item {
            Column {
                Text(
                    "all time · tap a shift to edit or add payout",
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(Space.s))
                TextButton(
                    onClick = onAddShift,
                    contentPadding = PaddingValues(horizontal = Space.s, vertical = 0.dp),
                ) { Text("+ Add shift", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
                val hasVehiclePulse = economy != null || svc.remainingKm != null || svc.targetOn != null
                if (hasVehiclePulse) {
                    Spacer(Modifier.height(Space.s))
                    Surface(
                        onClick = {
                            PlatformEffects.haptic(Haptic.SegmentTick)
                            onOpenVehicle()
                        },
                        shape = MaterialTheme.shapes.large,
                        color = scheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Vehicle pulse",
                                    color = scheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "Settings",
                                    color = scheme.primary,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Space.m),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (economy != null) {
                                    val costSuffix = if (thisMonthCost.perKm > 0.005) {
                                        " · RM ${"%.2f".format(thisMonthCost.perKm)}/km"
                                    } else ""
                                    Text(
                                        "${"%.1f".format(economy.kml)} km/L$costSuffix",
                                        color = scheme.onSurface,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                    )
                                }
                                val svcText = when {
                                    svc.remainingKm != null && svc.remainingKm!! <= 0 -> "Service due (${-svc.remainingKm!!} km over)"
                                    svc.remainingKm != null -> "${svc.remainingKm} km to service"
                                    svc.targetOn != null -> "Service ${prettyDate(svc.targetOn)}"
                                    else -> null
                                }
                                if (svcText != null) {
                                    Text(
                                        svcText,
                                        color = if (svc.overdue) scheme.error else scheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (svc.overdue) FontWeight.Bold else FontWeight.Medium,
                                            fontFeatureSettings = "tnum",
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(Space.xs))
            }
        }
        if (rows.isEmpty()) item {
            EmptyState("No shifts yet", "The road is waiting. Add a shift and see what it really paid.", stamp = "no shifts")
        }
        rowsByWeek.forEach { (week, weekRows) ->
            item(key = "week-$week") {
                ShiftWeekReceipt(
                    week = week,
                    rows = weekRows,
                    reduceMotion = repo.config.reducedMotion,
                    onEditShift = onEditShift,
                    onPayouts = onPayouts,
                    onDeleteShift = onDeleteShift,
                )
            }
        }
        if (rows.isNotEmpty()) item {
            val totalKm = rows.sumOf { it.first.km }
            Column(Modifier.fillMaxWidth().padding(top = Space.l)) {
                PhoneSectionLabel("all time")
                Spacer(Modifier.height(Space.xs))
                Text(
                    "${rows.size} ${if (rows.size == 1) "shift" else "shifts"} · ${"%.1f".format(hours)}h · ${"%.0f".format(totalKm)} km · RM ${rm(if (hours > 0) net / hours else 0.0)}/hr",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                )
            }
        }
    }
    }
}

