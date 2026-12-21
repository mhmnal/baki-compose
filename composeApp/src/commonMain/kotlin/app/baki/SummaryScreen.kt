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


/** Month at a glance: monthly net hero, month-in-ink above the fold, breakdown, calendar, vehicle pulse. */
@Composable
fun SummaryScreen(
    repo: BakiRepo,
    store: Store,
    month: String,
    onMonth: (String) -> Unit,
    onOpenDay: ((String) -> Unit)? = null,
    onOpenCategory: ((String) -> Unit)? = null,
    onOpenVehicle: () -> Unit = {},
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    bottomInset: Dp = 188.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val t = remember(store, month) { monthTotals(store, month) }
    val days = remember(store, month) { monthDays(store, month) }
    val cats = remember(store, month) { expensesByCategory(store, month) }
    val cost = remember(store, month) { monthCost(store, month) }
    val today = remember { todayIso() }
    val heavy = if (PhonePreview.active) {
        remember(store, today) { AnalyticsCache.computeStats(store, today) }
    } else {
        rememberAsyncStatsBundle(store, today)
    }
    val economy = heavy?.economy
    val svc = heavy?.service ?: remember(store) { serviceInfo(store, store.settings.serviceOdoBase, store.settings.serviceOdoBaseOn) }
    val prevMonth = remember(month) { addDays("$month-01", -1).take(7) }
    val prevNet = remember(store, prevMonth) { monthTotals(store, prevMonth).net }
    val delta = t.net - prevNet
    val dayLabel = if (days.size == 1) "1 active day" else "${days.size} active days"
    var inkRange by remember(month) { mutableStateOf(7) }
    var carVaultOpen by remember { mutableStateOf(false) }

    val largeText = LocalDensity.current.fontScale >= 1.3f
    val reduceMotion = LocalReducedMotion.current
    val netMood = if (t.net < 0L) BloomMood.NEGATIVE else BloomMood.NORMAL

    M3eContractingHeroScaffold(
        listState = listState,
        resetKey = month,
        compactLabel = "${monthLabel(month)} net",
        compactCents = t.net,
        topBar = { MonthHeader(month, onMonth) },
        expandedHero = {
            Column(Modifier.fillMaxWidth()) {
                PhoneSectionLabel("month's net")
                Spacer(Modifier.height(Space.xs))
                BakiCoverBoard(
                    modifier = Modifier.fillMaxWidth(),
                    bloom = BloomKind.VAULT,
                    mood = netMood,
                    sharedKey = "baki-money-hero",
                ) {
                    val board = LocalBakiBoard.current
                    HeroAmount(
                        cents = t.net,
                        reducedMotion = reduceMotion,
                        fontFamily = bakiDisplayVariableFontFamily(800, heroDigitWidthFor(t.net), opticalSize = 96f),
                        currencyFontFamily = bakiDisplayVariableFontFamily(400, 100f, opticalSize = 36f),
                        decimalFontFamily = bakiDisplayVariableFontFamily(550, 100f, opticalSize = 48f),
                        ink = board.ink,
                        decimalInk = board.ink.copy(alpha = 0.94f),
                        largeText = largeText,
                        height = if (largeText) null else 192.dp,
                        description = "${monthLabel(month)} net RM ${rm(t.net)}",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    ) { heroScrollMod ->
    LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f).fillMaxWidth().then(heroScrollMod).padding(horizontal = Space.l).testTag("summary-list"),
        verticalArrangement = Arrangement.spacedBy(Space.s),
        contentPadding = PaddingValues(top = Space.xs, bottom = bottomInset),
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.s),
                    ) {
                        val deltaPositive = delta >= 0L
                        val successBg = bakiSuccessColor()
                        val successInk = if (successBg.luminance() > 0.45f) Color(0xFF0E1B12) else Color.White
                        Surface(
                            shape = CircleShape,
                            color = if (deltaPositive) successBg else scheme.errorContainer,
                            contentColor = if (deltaPositive) successInk else scheme.onErrorContainer,
                        ) {
                            Text(
                                "${if (deltaPositive) "+" else "−"}RM ${rmCompact(abs(delta))} vs last month",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                modifier = Modifier.padding(horizontal = Space.s, vertical = 3.dp),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            dayLabel,
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                    val costSuffix = if (cost.km > 0.01) " · RM ${"%.2f".format(cost.perKm)}/km" else ""
                    Text(
                        "In RM ${rmCompact(t.income)} · Out RM ${rmCompact(t.expense)}$costSuffix",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth()) {
                val largeText = LocalDensity.current.fontScale >= 1.6f
                if (largeText) {
                    PhoneSectionLabel("month in ink")
                    Spacer(Modifier.height(Space.xs))
                    ConnectedChoiceGroup(
                        options = listOf("7D", "30D"),
                        selected = if (inkRange == 7) "7D" else "30D",
                        onSelect = { inkRange = if (it == "7D") 7 else 30 },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PhoneSectionLabel("month in ink", modifier = Modifier.weight(1f))
                        ConnectedChoiceGroup(
                            options = listOf("7D", "30D"),
                            selected = if (inkRange == 7) "7D" else "30D",
                            onSelect = { inkRange = if (it == "7D") 7 else 30 },
                            modifier = Modifier.width(144.dp),
                        )
                    }
                }
                Spacer(Modifier.height(Space.s))
                Md3Card(container = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.extraLarge, padding = Space.ml) {
                    val reduced = LocalReducedMotion.current
                    androidx.compose.animation.AnimatedContent(
                        targetState = inkRange,
                        transitionSpec = {
                            if (reduced) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                            else fadeIn(tween(BakiMotion.TabFadeMs)) togetherWith fadeOut(tween(120))
                        },
                        label = "inkRangeCrossfade",
                    ) { rangeNow ->
                        MonthInkChart(store = store, month = month, range = rangeNow, onOpenDay = onOpenDay)
                    }
                }
            }
        }
        if (cats.isNotEmpty()) item(key = "stats-cats", contentType = "plate") {
            InstrumentPlate("Where it went", "RM ${rm(t.expense)}") {
                WhereItWent(cats = cats, total = t.expense, store = store, onOpenCategory = onOpenCategory)
            }
        }
        item(key = "stats-calendar", contentType = "plate") {
            InstrumentPlate("Calendar", monthLabel(month)) {
                CalendarHeat(store, month, compact = true, onOpenDay = onOpenDay)
            }
        }
        item(key = "stats-rhythm", contentType = "plate") {
            val rhythm = heavy?.rhythm
            val fatigue = heavy?.fatigue
            if (rhythm != null && rhythm.sampleShifts > 0) {
                InstrumentPlate(
                    title = "Driver rhythm",
                    trailing = "${rhythm.sampleShifts} shifts · 90d",
                ) {
                    DriverRhythmCardBody(rhythm = rhythm, fatigue = fatigue, targetRate = store.settings.profit.targetRate)
                }
            }
        }
        item(key = "stats-hours", contentType = "plate") {
            val blocks = heavy?.hourBlocks
            if (!blocks.isNullOrEmpty()) {
                InstrumentPlate("Net by hour", "4h blocks") {
                    HoursHeatmap(store, precomputedBlocks = blocks)
                }
            }
        }
        item(key = "stats-routes", contentType = "routes") {
            ThirtyDayRoutesCard(store = store)
        }
        item(key = "stats-copilot", contentType = "plate") {
            val coverAudit = heavy?.coverAudit
            val statementTrends = heavy?.statementTrends
            if (coverAudit != null || statementTrends != null) {
                CoPilotInsightsCard(coverAudit = coverAudit, statementTrends = statementTrends)
            }
        }
        item(key = "stats-vehicle", contentType = "vehicle") {
            val runway = heavy?.runway
            val nearestTracker = remember(store.settings.vehicleTrackers, svc.latestOdo, runway?.trailingKmPerDay) {
                nearestVehicleTrackerSummary(store.settings.vehicleTrackers, svc.latestOdo, kmPerDay = runway?.trailingKmPerDay ?: 0.0)
            }
            Surface(
                onClick = {
                    PlatformEffects.haptic(Haptic.SegmentTick)
                    carVaultOpen = true
                },
                shape = MaterialTheme.shapes.extraLarge,
                color = scheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(Space.ml),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Vehicle pulse",
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "Car vault ›",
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
                            val kmCost = if (cost.perKm > 0.005) " · RM ${"%.2f".format(cost.perKm)}/km" else ""
                            Text(
                                "${"%.1f".format(economy.kml)} km/L$kmCost",
                                color = scheme.onSurface,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        } else if (nearestTracker == null && svc.remainingKm == null && svc.targetOn == null) {
                            Text(
                                "Track oil, CVT, road tax, EVP & Puspakom",
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        val secondaryText = nearestTracker?.first ?: when {
                            svc.remainingKm != null && svc.remainingKm!! <= 0 -> "Service due (${-svc.remainingKm!!} km over)"
                            svc.remainingKm != null -> "${svc.remainingKm} km to service"
                            svc.targetOn != null -> "Service ${prettyDate(svc.targetOn)}"
                            else -> null
                        }
                        val secondaryOverdue = nearestTracker?.second ?: svc.overdue
                        if (secondaryText != null) {
                            Text(
                                secondaryText,
                                color = if (secondaryOverdue) scheme.error else scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (secondaryOverdue) FontWeight.Bold else FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    }
                }
            }
        }
        if (cats.isEmpty()) item {
            EmptyState("No activity yet.", "Your spending will show up here.", stamp = "no activity")
        }
    }
    if (carVaultOpen) {
        CarVaultSheet(
            repo = repo,
            store = store,
            month = month,
            onOpenSettings = onOpenVehicle,
            onDismiss = { carVaultOpen = false },
        )
    }
    }
}

@Composable
private fun WeekCloseCard(repo: BakiRepo, store: Store, reduceMotion: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val currentWeek = weekStartOf(todayIso())
    val options = remember(store, currentWeek) { weekOptions(store, todayIso()) }
    var selectedWeek by remember { mutableStateOf(currentWeek) }
    val weekStart = selectedWeek
    val view = remember(store, weekStart) { weekCloseView(store, weekStart) }
    var open by remember { mutableStateOf(false) }
    var auditOpen by remember { mutableStateOf(false) }
    var pickerOpen by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth()) {
        ReceiptCard(modifier = Modifier.fillMaxWidth(), reduceMotion = reduceMotion, delayMillis = 80) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    PhoneSectionLabel(
                        "weekly review",
                        color = scheme.primary,
                        style = if (LocalDensity.current.fontScale >= 1.6f) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                    )
                    Text("${prettyDate(view.weekStart)} – ${prettyDate(view.weekEnd)}", color = scheme.onSurface, style = MaterialTheme.typography.titleSmall)
                }
                if (view.statement != null) {
                    BakiStamp(
                        if (view.statementReconciled) "RECONCILED" else "STATEMENT",
                        tone = if (view.statementReconciled) StampTone.Lime else StampTone.Outline,
                    )
                }
            }
            Spacer(Modifier.height(Space.s))
            val stackClose = LocalDensity.current.fontScale >= 1.3f
            val recordedNetStyle = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = archivoVariableFontFamily(850, 82f),
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.Bold,
            )
            val rightLabel = if (view.statement != null) "Statement weekly" else "Logged gross"
            val rightValue = view.statement?.let { "RM ${rm((it.weekly * 100).roundToLong())}" } ?: "RM ${rm(view.reconciledGross)}"
            if (stackClose) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Column {
                        Text("Operating net", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        Text("RM ${rm(view.recordedNet)}", color = scheme.onSurface, style = recordedNetStyle)
                    }
                    Column {
                        Text(rightLabel, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        Text(
                            rightValue,
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text("Operating net", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        Text("RM ${rm(view.recordedNet)}", color = scheme.onSurface, style = recordedNetStyle)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(rightLabel, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        Text(
                            rightValue,
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            }
            Spacer(Modifier.height(Space.xs))
            Text(
                when {
                    view.statement == null -> "${view.shiftCount} shift${if (view.shiftCount == 1) "" else "s"} · no statement imported yet"
                    view.statementReconciled -> "Statement reconciled · gap ${signedMoney(view.grossGap ?: 0L)}"
                    else -> "Statement imported · gap ${signedMoney(view.grossGap ?: 0L)}"
                },
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.height(Space.s))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(
                onClick = { auditOpen = true },
                modifier = Modifier.weight(1f).testTag("week-close-review"),
                enabled = view.hasActivity,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                ),
            ) {
                Text("Review week", style = MaterialTheme.typography.labelLargeEmphasized)
            }
            TextButton(onClick = { pickerOpen = true }, modifier = Modifier.heightIn(min = Control.primary).testTag("week-close-picker")) {
                Text("Weeks", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
        if (weekStart != currentWeek) {
            TextButton(onClick = { selectedWeek = currentWeek }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                Text("Back to this week", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    if (open) WeekCloseSheet(repo = repo, weekStart = weekStart, initial = view, onDismiss = { open = false })
    if (auditOpen) WeeklyAuditPage(
        repo = repo,
        weekStart = weekStart,
        onDismiss = { auditOpen = false },
        onQuickClose = { auditOpen = false; open = true },
    )
    if (pickerOpen) WeekPickerSheet(
        options = options,
        selectedWeek = weekStart,
        currentWeek = currentWeek,
        onSelect = { selectedWeek = it; pickerOpen = false },
        onDismiss = { pickerOpen = false },
    )
}

@Composable
private fun WeekPickerSheet(
    options: List<WeekOption>,
    selectedWeek: String,
    currentWeek: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    BakiSheet(onDismiss = onDismiss) {
        Text("WEEK HISTORY", color = scheme.onSurfaceVariant, letterSpacing = 1.2.sp, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
        Text("Choose a week", color = scheme.onSurface, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
        Text("Weeks with shifts, statements or a saved close.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        options.forEach { option ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (option.weekStart == selectedWeek) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().testTag("week-option-${option.weekStart}").clickable { onSelect(option.weekStart) },
            ) {
                Row(Modifier.padding(horizontal = Space.m, vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${prettyDate(option.weekStart)} – ${prettyDate(option.weekEnd)}" + if (option.weekStart == currentWeek) " · this week" else "",
                            color = if (option.weekStart == selectedWeek) scheme.onPrimaryContainer else scheme.onSurface,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            "${option.shiftCount} shift${if (option.shiftCount == 1) "" else "s"}" +
                                if (option.hasStatement) " · statement" else "",
                            color = if (option.weekStart == selectedWeek) scheme.onPrimaryContainer.copy(alpha = 0.75f) else scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        if (option.hasStatement) "STATEMENT" else "SHIFTS",
                        color = if (option.weekStart == selectedWeek) scheme.onPrimaryContainer else if (option.hasStatement) scheme.tertiary else scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
    }
}

@Composable
internal fun WeekCloseSheet(repo: BakiRepo, weekStart: String, initial: WeekCloseView, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var breakdownOpen by remember { mutableStateOf(initial.statement != null) }
    var bIncentives by remember(weekStart, initial.statement != null) { mutableStateOf(initial.statement?.let { centsDigits((it.incentives * 100).roundToLong()) } ?: "") }
    var bTips by remember(weekStart, initial.statement != null) { mutableStateOf(initial.statement?.let { centsDigits((it.tips * 100).roundToLong()) } ?: "") }
    var bNetGsf by remember(weekStart, initial.statement != null) { mutableStateOf(initial.statement?.let { centsDigits((it.netGsf * 100).roundToLong()) } ?: "") }
    var bRate by remember(weekStart, initial.statement != null) { mutableStateOf(initial.statement?.let { if (it.netGsfRate > 0) "%.1f".format(it.netGsfRate) else "" } ?: "") }
    var bDelivery by remember(weekStart, initial.statement != null) { mutableStateOf(initial.statement?.let { centsDigits((it.deliveryIncentive * 100).roundToLong()) } ?: "") }
    var bOtherPayments by remember(weekStart, initial.statement != null) { mutableStateOf(initial.statement?.let { centsDigits((it.otherPayments * 100).roundToLong()) } ?: "") }
    val view = remember(repo.store, weekStart) { weekCloseView(repo.store, weekStart) }
    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = onDismiss,
                    enabled = !saving,
                    shape = CircleShape,
                ) { Text("Done") }
            }
        },
    ) {
        Text("WEEKLY REVIEW", color = scheme.onSurfaceVariant, letterSpacing = 1.2.sp, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
        Text("${prettyDate(view.weekStart)} – ${prettyDate(view.weekEnd)}", color = scheme.onSurface, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
        Text("Monday–Sunday · read-only summary & statement breakdown", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        WeekCloseRow("Shifts", "${view.shiftCount} · ${"%.1f".format(view.hours)}h")
        WeekCloseRow("Operating net", "RM ${rm(view.recordedNet)}")
        WeekCloseRow("Logged shift gross", "RM ${rm(view.recordedGross)}")
        if (view.standaloneEarnings > 0L) {
            WeekCloseRow("Standalone earnings (${view.standaloneEarningsCount})", "RM ${rm(view.standaloneEarnings)}")
        }
        if (view.statementAutoIncome > 0L) {
            WeekCloseRow("Statement extras posted", "RM ${rm(view.statementAutoIncome)}")
        }
        view.statement?.let { st ->
            Spacer(Modifier.height(Space.xs))
            Text("STATEMENT", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            WeekCloseRow("Gross", "RM ${rm((st.income * 100).roundToLong())}")
            WeekCloseRow("Deductions", "− RM ${rm((kotlin.math.abs(st.deductions) * 100).roundToLong())}")
            WeekCloseRow("Weekly payout", "RM ${rm((st.weekly * 100).roundToLong())}")
            if (st.deliveryNet > 0) WeekCloseRow("Delivery net · PDF", "RM ${rm((st.deliveryNet * 100.0).roundToLong())}")
            if (st.netGsf > 0) WeekCloseRow("Net GSF · informational", "RM ${rm((st.netGsf * 100.0).roundToLong())}")
            if (st.netGsfRate > 0) WeekCloseRow("Net GSF rate", "${"%.1f".format(st.netGsfRate)}%")
            if (st.deliveryIncentive > 0) WeekCloseRow("Delivery incentive · app", "RM ${rm((st.deliveryIncentive * 100.0).roundToLong())}")
            if (st.otherPayments > 0) WeekCloseRow("Other payments · PDF", "RM ${rm((st.otherPayments * 100.0).roundToLong())}")
            if (st.incentives > 0 || st.tips > 0) {
                WeekCloseRow("Incentives / tips", "RM ${rm((st.incentives * 100.0).roundToLong())} / ${rm((st.tips * 100.0).roundToLong())}")
            }
            view.grossGap?.let { WeeklyVarianceRow("Logged gross vs statement gross", it) }
            WeekCloseRow("Reconciled", if (view.statementReconciled) "yes" else "no")
            if (!repo.readOnly) {
                TextButton(
                    onClick = {
                        scope.launch {
                            saving = true
                            val ok = repo.setStatementReconciled(weekStart, !view.statementReconciled)
                            saving = false
                            if (ok) ActionFeedback.show(if (view.statementReconciled) "Statement reopened" else "Statement reconciled")
                        }
                    },
                    enabled = !saving,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                ) { Text(if (view.statementReconciled) "Reopen statement" else "Mark reconciled", color = scheme.primary, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)) }
            }
            TextButton(
                onClick = { breakdownOpen = !breakdownOpen },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                modifier = Modifier.testTag("week-breakdown-toggle"),
            ) { Text(if (breakdownOpen) "Hide earnings breakdown" else "Edit earnings breakdown", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
        } ?: Text("No statement imported for this week.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        if (breakdownOpen && view.statement != null) {
            Text("WEEKLY EARNINGS BREAKDOWN", color = scheme.onSurfaceVariant, letterSpacing = 1.sp, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            Text("Saving posts incentives, tips, delivery incentives and other payments as income entries automatically. Net GSF is informational and is not deducted from total earnings.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            CentsField(digits = bIncentives, onDigitsChange = { bIncentives = it }, label = "Incentives (from PDF)", prefix = "RM", colors = OutlinedTextFieldDefaults.colors(), modifier = Modifier.fillMaxWidth(), enabled = !repo.readOnly)
            CentsField(digits = bTips, onDigitsChange = { bTips = it }, label = "Tips (from PDF)", prefix = "RM", colors = OutlinedTextFieldDefaults.colors(), modifier = Modifier.fillMaxWidth(), enabled = !repo.readOnly)
            CentsField(digits = bDelivery, onDigitsChange = { bDelivery = it }, label = "Delivery incentive (app)", prefix = "RM", colors = OutlinedTextFieldDefaults.colors(), modifier = Modifier.fillMaxWidth(), enabled = !repo.readOnly)
            CentsField(digits = bOtherPayments, onDigitsChange = { bOtherPayments = it }, label = "Other payments (from PDF)", prefix = "RM", colors = OutlinedTextFieldDefaults.colors(), modifier = Modifier.fillMaxWidth(), enabled = !repo.readOnly)
            CentsField(digits = bNetGsf, onDigitsChange = { bNetGsf = it }, label = "Net GSF · not deducted", prefix = "RM", colors = OutlinedTextFieldDefaults.colors(), modifier = Modifier.fillMaxWidth(), enabled = !repo.readOnly)
            OutlinedTextField(
                value = bRate,
                onValueChange = { bRate = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(5) },
                label = { Text("Net GSF rate %") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
                enabled = !repo.readOnly,
            )
            Button(
                onClick = {
                    scope.launch {
                        saving = true
                        val ok = repo.updateStatementBreakdown(
                            weekStart = weekStart,
                            incentivesCents = centsFromDigits(bIncentives),
                            tipsCents = centsFromDigits(bTips),
                            netGsfCents = centsFromDigits(bNetGsf),
                            netGsfRate = (bRate.replace(',', '.').toDoubleOrNull() ?: 0.0),
                            deliveryIncentiveCents = centsFromDigits(bDelivery),
                            otherPaymentsCents = centsFromDigits(bOtherPayments),
                        )
                        saving = false
                        if (ok) {
                            breakdownOpen = false
                            ActionFeedback.show("Weekly breakdown saved")
                        }
                    }
                },
                enabled = !repo.readOnly && !saving,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save breakdown") }
        }
    }
}

@Composable
private fun WeekCloseRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun WeeklyVarianceRow(label: String, cents: Long) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            (if (cents > 0) "+" else if (cents < 0) "−" else "") + "RM ${rm(kotlin.math.abs(cents))}",
            color = if (cents == 0L) scheme.tertiary else scheme.secondary,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SectionMark(tint: Color, size: androidx.compose.ui.unit.Dp = 16.dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(tint),
    )
}


@Composable
internal fun InstrumentPlate(
    title: String,
    trailing: String,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Md3Card(modifier = modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                color = scheme.onSurface,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Text(trailing, color = scheme.onSurfaceVariant, fontFamily = LocalBakiMono.current, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"))
        }
        Spacer(Modifier.height(Space.s))
        content()
    }
}
@Composable
internal fun Md3Card(
    container: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.extraLarge,
    padding: androidx.compose.ui.unit.Dp = Space.l,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val cardScheme = md3CardScheme(
        base = MaterialTheme.colorScheme,
        container = container,
        contentColor = contentColor,
    )
    val frosted = LocalBakiAtmosphereActive.current
    val dark = LocalBakiDark.current
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = container, contentColor = contentColor),
        border = if (frosted) BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = if (dark) 0.28f else 0.35f)) else null,
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (LocalBakiElevated.current && !LocalBakiFlatColor.current) 3.dp else 0.dp,
        ),
    ) {
        MaterialTheme(
            colorScheme = cardScheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
        ) {
            Column(Modifier.padding(padding), content = content)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatementCover(
    month: String,
    t: Totals,
    days: List<Pair<String, Totals>>,
    cost: MonthCost,
    prevNet: Long,
) {
    val scheme = MaterialTheme.colorScheme
    val delta = t.net - prevNet
    val dayLabel = if (days.size == 1) "1 active day" else "${days.size} active days"

    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = Space.s)) {
        PhoneSectionLabel(
            "monthly statement",
            color = scheme.primary,
            style = if (LocalDensity.current.fontScale >= 1.6f) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
        )
        Spacer(Modifier.height(Space.xs))
        EasedMoney(
            t.net,
            scheme.onSurface,
            MaterialTheme.typography.displayMedium.copy(
                fontFamily = archivoVariableFontFamily(850, 82f),
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum",
            ),
        )
        val board = LocalBakiBoard.current
        val dynamic = LocalBakiDynamicColor.current
        val positive = if (dynamic) scheme.secondaryContainer else board.edge
        val positiveInk = if (dynamic) scheme.onSecondaryContainer else board.face
        Surface(
            color = if (delta >= 0) positive else scheme.errorContainer,
            contentColor = if (delta >= 0) positiveInk else scheme.onErrorContainer,
            shape = ReceiptCorner,
        ) {
            Text(
                if (delta >= 0) "+RM ${rm(delta)} vs last month" else "−RM ${rm(-delta)} vs last month",
                modifier = Modifier.padding(horizontal = Space.s, vertical = 3.dp),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            )
        }
        Text(
            "$dayLabel · in RM ${rm(t.income)} · out RM ${rm(t.expense)}",
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge,
        )
        Text(
            if (cost.km > 0.01) "running RM ${rm(cost.running / cost.km)}/km · upkeep RM ${rm(cost.upkeep / cost.km)}/km"
            else "No distance recorded this month.",
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(Space.xs))
        }
    }
}

private data class InkDay(val iso: String, val net: Long, val active: Boolean)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MonthInkChart(store: Store, month: String, range: Int, onOpenDay: ((String) -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    var selected by remember(month, range) { mutableStateOf<Int?>(null) }
    val allDays = remember(store, month) {
        monthGrid(month).filterNotNull().map { iso ->
            val t = dayTotals(store, iso)
            InkDay(iso, t.net, t.entryCount > 0 || t.shiftCount > 0)
        }
    }
    val today = todayIso()
    val visibleDays = if (month == today.take(7)) allDays.filter { it.iso <= today } else allDays
    val shown = if (range == 7) visibleDays.takeLast(7) else visibleDays
    val runningPoints = remember(shown) {
        var total = 0L
        shown.map { day -> total += day.net; total }
    }
    val runningTotal = runningPoints.lastOrNull() ?: 0L
    val active = shown.filter { it.active }
    val cfg = store.settings.profit
    val hours = remember(store, month, range, shown) {
        val shownDates = shown.mapTo(HashSet()) { it.iso }
        store.shifts.filter { if (range == 7) it.date in shownDates else it.date.startsWith(month) }.sumOf { it.hours }
    }
    val targetPerDay = if (range == 7 && active.isNotEmpty()) cfg.targetRate * hours / active.size else 0.0
    val maxAbs = maxOf(1.0, shown.maxOfOrNull { abs(it.net) / 100.0 } ?: 1.0)
    val selectedDay = selected?.let { shown.getOrNull(it) }
    val anyActive = shown.any { it.active }
    val chartSummary = remember(month, range, shown, targetPerDay, runningTotal) {
        buildString {
            append(
                if (range == 7) "Daily net chart for ${monthLabel(month)}, 7 day view. "
                else "Cumulative running net for ${monthLabel(month)}, ${shown.size} days. Current total RM ${rm(runningTotal)}. "
            )
            if (targetPerDay > 0.01) append("Target RM ${rm(targetPerDay)} per day. ")
            append("Data points: ")
            append(shown.joinToString("; ") { day ->
                "${day.iso.takeLast(5)} ${if (day.active) "net RM ${rm(day.net)}" else "no entries"}"
            })
            append(". Activate to select the next day.")
        }
    }

    val sparse = range == 7 && shown.count { it.active } <= 1
    if (sparse) {
        val activeDay = shown.firstOrNull { it.active }
        Column(Modifier.fillMaxWidth().padding(vertical = Space.xs)) {
            if (LocalDensity.current.fontScale >= 1.3f) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    BakiStamp("CHART PENDING", tone = StampTone.Outline)
                    Text("2 active days to plot", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    BakiStamp("CHART PENDING", tone = StampTone.Outline)
                    Text("2 active days to plot", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(Modifier.height(Space.s))
            Text(
                activeDay?.let { "${weekdayShort(it.iso)} ${prettyDateShort(it.iso)} · net RM ${rm(it.net)}" }
                    ?: "Add a second active day and the chart will start here.",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(Space.s))
            ReceiptRule()
        }
        return
    }

    val largeText = LocalDensity.current.fontScale >= 1.6f
    val heroAmount = if (range == 7) {
        selectedDay?.let { if (it.active) it.net else 0L } ?: shown.sumOf { it.net }
    } else {
        selected?.takeIf { it in runningPoints.indices }?.let { runningPoints[it] } ?: runningTotal
    }
    val heroLabel = if (range == 7) {
        selectedDay?.let { it.iso.takeLast(5) } ?: "7-day net"
    } else {
        selectedDay?.let { "Through ${it.iso.takeLast(5)}" } ?: "Running net"
    }
    val activeDays = shown.count { it.active }
    val weekNet = shown.sumOf { it.net }
    val avgActiveDay = if (activeDays > 0) weekNet / activeDays else 0L
    val onPace = range == 7 && targetPerDay > 0.01 && activeDays > 0 && (avgActiveDay / 100.0) >= targetPerDay
    Column(Modifier.fillMaxWidth().padding(vertical = Space.xs)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(heroLabel, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            if (!largeText) {
                val pillBg = when {
                    range == 30 -> scheme.primaryContainer
                    onPace -> bakiSuccessColor().copy(alpha = 0.18f)
                    else -> scheme.surfaceContainerHigh
                }
                val pillInk = when {
                    range == 30 -> scheme.onPrimaryContainer
                    onPace -> bakiSuccessColor()
                    else -> scheme.primary
                }
                val pillText = when {
                    range == 30 -> "30-day curve"
                    onPace -> "On pace"
                    else -> "Target RM ${rm(targetPerDay)}/day"
                }
                Surface(shape = RoundedCornerShape(50), color = pillBg) {
                    Text(
                        pillText,
                        color = pillInk,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = Space.s, vertical = Space.xs),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RollingMoneyText(
                cents = heroAmount,
                color = if (heroAmount < 0) scheme.error else scheme.onSurface,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.weight(1f),
            )
            if (selectedDay != null && onOpenDay != null) {
                TextButton(
                    onClick = { onOpenDay(selectedDay.iso) },
                    contentPadding = PaddingValues(horizontal = Space.s, vertical = 0.dp),
                ) {
                    Text(
                        "Open ${selectedDay.iso.takeLast(5)} →",
                        color = scheme.primary,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
        if (range == 7 && activeDays > 0) {
            Text(
                if (selectedDay != null) "Scrub bars to inspect · tap again to reset"
                else "$activeDays active ${if (activeDays == 1) "day" else "days"} · avg RM ${rm(avgActiveDay)}/day",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(Space.s))
        Box(Modifier.fillMaxWidth()) {
        val axisMeasurer = rememberTextMeasurer()
        val monoFont = LocalBakiMono.current
        val axisStyle = MaterialTheme.typography.labelSmall.copy(
            fontFamily = monoFont,
            color = scheme.onSurfaceVariant.copy(alpha = 0.65f),
        )
        val tooltipStyle = MaterialTheme.typography.labelSmall.copy(
            fontFamily = monoFont,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
        )
        Canvas(
            Modifier.fillMaxWidth().height(150.dp).clipToBounds()
                .pointerInput(shown) {
                    detectTapGestures { point ->
                        if (shown.isNotEmpty()) {
                            val index = (point.x / (size.width.toFloat() / shown.size))
                                .toInt().coerceIn(0, shown.lastIndex)
                            PlatformEffects.haptic(Haptic.SegmentTick)
                            selected = if (selected == index) null else index
                        }
                    }
                }
                .pointerInput(shown) {
                    detectHorizontalDragGestures { change, _ ->
                        if (shown.isNotEmpty()) {
                            change.consume()
                            val index = (change.position.x / (size.width.toFloat() / shown.size))
                                .toInt().coerceIn(0, shown.lastIndex)
                            if (selected != index) {
                                PlatformEffects.haptic(Haptic.SegmentTick)
                                selected = index
                            }
                        }
                    }
                }
                .semantics {
                    contentDescription = chartSummary
                    selectedDay?.let {
                        stateDescription = "${it.iso.takeLast(5)}: " +
                            if (it.active) "net RM ${rm(it.net)}" else "no entries"
                    }
                    onClick(label = "Select next day") {
                        selected = if (shown.isEmpty()) null else ((selected ?: -1) + 1) % shown.size
                        true
                    }
                },
        ) {
            val topPad = 24.dp.toPx()
            val zeroY = size.height * 0.62f
            val usable = minOf(size.height * 0.36f, zeroY - topPad, size.height - zeroY - 8.dp.toPx())
            val dataMax = if (range == 7) {
                shown.maxOfOrNull { abs(it.net) / 100.0 } ?: 1.0
            } else {
                runningPoints.maxOfOrNull { abs(it) / 100.0 } ?: 1.0
            }
            val scaleMax = if (range == 7) {
                if (targetPerDay > 0.01) maxOf(1.0, targetPerDay * 2.0) else maxOf(1.0, dataMax)
            } else maxOf(1.0, dataMax * 1.06)
            val targetY = (zeroY - (targetPerDay / scaleMax * usable).toFloat())
                .coerceIn(topPad, size.height - 8.dp.toPx())
            val step = size.width / shown.size.coerceAtLeast(1)

            // Subtle zero-baseline
            drawLine(scheme.outlineVariant.copy(alpha = 0.5f), Offset(0f, zeroY), Offset(size.width, zeroY), 0.75.dp.toPx())
            if (range == 7 && targetPerDay > 0.01) {
                drawLine(
                    color = scheme.tertiary.copy(alpha = 0.55f),
                    start = Offset(0f, targetY), end = Offset(size.width, targetY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )
            }

            // Vertical crosshair guideline when scrubbing
            val selIdx = selected?.takeIf { it in shown.indices }
            if (selIdx != null) {
                val cx = (selIdx + 0.5f) * step
                drawLine(
                    color = scheme.primary.copy(alpha = 0.55f),
                    start = Offset(cx, topPad - 4.dp.toPx()),
                    end = Offset(cx, size.height - 4.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
                )
            }

            if (range == 7) {
                val barW = minOf(step * 0.52f, 22.dp.toPx())
                val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                shown.forEachIndexed { i, day ->
                    val value = day.net / 100.0
                    val x = (i + 0.5f) * step
                    val y = (zeroY - (value / scaleMax * usable).toFloat()).coerceIn(topPad, size.height - 8.dp.toPx())
                    val isSelected = selected == i
                    if (day.active) {
                        val baseColor = if (value < 0) scheme.error else scheme.primary
                        val color = if (selected == null || isSelected) baseColor else baseColor.copy(alpha = 0.45f)
                        val top = minOf(y, zeroY)
                        val height = maxOf(4.dp.toPx(), kotlin.math.abs(zeroY - y))
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x - barW / 2f, top),
                            size = androidx.compose.ui.geometry.Size(barW, height),
                            cornerRadius = corner,
                        )
                    } else {
                        drawRoundRect(
                            color = scheme.outlineVariant.copy(alpha = 0.35f),
                            topLeft = Offset(x - barW / 2f, zeroY - 2.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(barW, 4.dp.toPx()),
                            cornerRadius = corner,
                        )
                    }
                }
            } else {
                val points = runningPoints.mapIndexed { i, total ->
                    Offset((i + 0.5f) * step, (zeroY - (total / 100.0 / scaleMax * usable).toFloat()).coerceIn(topPad, size.height - 8.dp.toPx()))
                }
                if (points.isNotEmpty()) {
                    val lineColor = if (runningTotal < 0L) scheme.error else scheme.primary
                    // Smooth horizontal-tangent cubic Bezier curve (avoids sharp polyline kinks & overshoot)
                    val path = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        for (i in 1 until points.size) {
                            val p0 = points[i - 1]
                            val p1 = points[i]
                            val midX = (p0.x + p1.x) * 0.5f
                            cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                        }
                    }
                    val fillPath = Path().apply {
                        addPath(path)
                        lineTo(points.last().x, zeroY)
                        lineTo(points.first().x, zeroY)
                        close()
                    }
                    drawPath(
                        fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.24f), lineColor.copy(alpha = 0.0f)),
                            startY = topPad,
                            endY = zeroY,
                        ),
                    )
                    drawPath(path, lineColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

                    val focusPt = selIdx?.takeIf { it in points.indices }?.let { points[it] } ?: points.last()
                    val focusNeg = selIdx?.takeIf { it in runningPoints.indices }?.let { runningPoints[it] < 0 } ?: (runningTotal < 0)
                    drawCircle(
                        color = (if (focusNeg) scheme.error else scheme.primary).copy(alpha = 0.22f),
                        radius = 10.dp.toPx(), center = focusPt,
                    )
                    drawCircle(
                        color = if (focusNeg) scheme.error else scheme.primary,
                        radius = 5.dp.toPx(), center = focusPt,
                    )
                    drawCircle(
                        color = scheme.surface, radius = 2.dp.toPx(), center = focusPt,
                    )
                }
            }
            if (anyActive && selIdx == null) {
                val topLayout = axisMeasurer.measure(AnnotatedString("+RM ${rm((scaleMax * 100.0).roundToLong())}"), axisStyle)
                drawText(topLayout, topLeft = Offset(size.width - topLayout.size.width - 2.dp.toPx(), topPad))
                val zeroLayout = axisMeasurer.measure(AnnotatedString("0"), axisStyle)
                drawText(zeroLayout, topLeft = Offset(size.width - zeroLayout.size.width - 2.dp.toPx(), zeroY - zeroLayout.size.height - 2.dp.toPx()))
            }
            // Floating Canvas callout pill anchored above the scrubbed crosshair (zero layout jump)
            if (selIdx != null) {
                val d = shown[selIdx]
                val valCents = if (range == 7) d.net else runningPoints.getOrElse(selIdx) { d.net }
                val label = if (d.active || range != 7) {
                    "${d.iso.takeLast(5)} · ${if (valCents < 0) "−" else ""}RM ${rm(abs(valCents))}"
                } else {
                    "${d.iso.takeLast(5)} · none"
                }
                val lay = axisMeasurer.measure(AnnotatedString(label), tooltipStyle)
                val padX = 8.dp.toPx()
                val padY = 3.dp.toPx()
                val pillW = lay.size.width + padX * 2f
                val pillH = lay.size.height + padY * 2f
                val cx = (selIdx + 0.5f) * step
                val left = (cx - pillW * 0.5f).coerceIn(2.dp.toPx(), (size.width - pillW - 2.dp.toPx()).coerceAtLeast(2.dp.toPx()))
                drawRoundRect(
                    color = scheme.surfaceContainerHighest,
                    topLeft = Offset(left, 1.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(pillW, pillH),
                    cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f),
                )
                drawRoundRect(
                    color = scheme.outlineVariant.copy(alpha = 0.65f),
                    topLeft = Offset(left, 1.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(pillW, pillH),
                    cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f),
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawText(lay, topLeft = Offset(left + padX, 1.dp.toPx() + padY))
            }
        }
        if (!anyActive) {
            Text(
                "No activity in this range",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        }
        Spacer(Modifier.height(Space.s))
        if (range == 7) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                shown.forEach { day ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(weekdayShort(day.iso), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        Text(day.iso.takeLast(2), color = scheme.onSurfaceVariant.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        } else {
            val ticks = listOf(0, 7, 14, 21, shown.lastIndex).distinct().filter { it in shown.indices }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ticks.forEach { index ->
                    Text(shown[index].iso.takeLast(5), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
internal fun formatCategorySharePct(amountCents: Long, totalCents: Long): String {
    if (totalCents <= 0L || amountCents <= 0L) return "0%"
    val rawPct = (amountCents * 100.0) / totalCents.toDouble()
    return if (rawPct < 1.0) "<1%" else "${kotlin.math.round(rawPct).toInt()}%"
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WhereItWent(
    cats: List<Pair<String, Long>>,
    total: Long,
    store: Store,
    onOpenCategory: ((String) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = Space.s)) {
        cats.forEachIndexed { index, (cat, cents) ->
            val share = if (total > 0) cents.toDouble() / total else 0.0
            val shareLabel = formatCategorySharePct(cents, total)
            val stack = LocalDensity.current.fontScale >= 1.3f
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .then(
                        if (onOpenCategory != null) Modifier.clickable {
                            PlatformEffects.haptic(Haptic.Tick)
                            onOpenCategory(cat)
                        } else Modifier,
                    ),
            ) {
            if (stack) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(categoryIcon(cat), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(IconSize.inline))
                    Spacer(Modifier.width(Space.s))
                    Text(categoryLabel(store, cat), color = scheme.onSurface, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("RM ${rm(cents)}", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                    Text(shareLabel, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(categoryIcon(cat), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(IconSize.inline))
                    Spacer(Modifier.width(Space.s))
                    Text(categoryLabel(store, cat), color = scheme.onSurface, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    Text("RM ${rm(cents)}", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    Spacer(Modifier.width(Space.s))
                    Text(shareLabel, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), textAlign = TextAlign.End)
                }
            }
            Spacer(Modifier.height(Space.xs))
            val animShare by animateFloatAsState(
                targetValue = share.toFloat().coerceIn(0.01f, 1f),
                animationSpec = BakiMotion.tweenOrSnap(BakiMotion.GaugeMs),
                label = "whereItWent",
            )
            BraunGaugeBar(
                progress = animShare,
                color = scheme.primary,
            )
            if (index != cats.lastIndex) {
                Spacer(Modifier.height(Space.s))
            }
            }
        }
        Spacer(Modifier.height(Space.xs))
    }
}

