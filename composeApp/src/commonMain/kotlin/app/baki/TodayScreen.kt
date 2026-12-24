package app.baki

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Surface
import androidx.compose.material3.toShape

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.scale
import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import kotlin.math.roundToLong
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TodayScreen(
    repo: BakiRepo,
    day: String,
    today: String,
    onDay: (String) -> Unit,
    onPayout: () -> Unit,
    onPayouts: () -> Unit,
    onQuickAdd: (String, Long) -> Unit,
    onEditEntry: (Entry) -> Unit,
    onDeleteEntry: (Entry) -> Unit,
    onEditShift: (Shift) -> Unit = {},
    onPreset: (String) -> Unit,
    onSeeAll: () -> Unit,
    onAdd: () -> Unit,
    onPrefillEntry: (String, Long) -> Unit = { _, _ -> },
    onEndShift: () -> Unit = {},
    openCoverDialogNonce: Int = 0,
    onOpenPlan: (() -> Unit)? = null,
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    bottomInset: androidx.compose.ui.unit.Dp = 190.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val store = repo.store
    // memoised: a sync tick or the 1s live tick must not re-scan the whole store
    val t = remember(store, day) { dayTotals(store, day) }
    val operating = remember(store, day) { dayOperating(store, day) }
    val food = remember(store, day) { dailyFood(store, day) }
    val entries = remember(store, day) {
        entriesOn(store, day).sortedWith(
            compareByDescending<Entry> { it.loggedAt.ifBlank { it.updated } },
        )
    }
    val shifts = remember(store, day) { shiftsOn(store, day) }
    val cfg = store.settings.profit
    val live = repo.live
    // One live moment: the seal breathes while a shift runs, then stamps when it stops.
    var hadLive by remember { mutableStateOf(live != null) }
    var stampKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(live) {
        val now = live != null
        if (hadLive && !now) stampKey++
        hadLive = now
    }
    val shift = shifts.maxByOrNull { it.updated }
    val paidUntil = coverPaidUntil(store)
    var editingCoverAnchor by remember { mutableStateOf(false) }
    LaunchedEffect(openCoverDialogNonce) {
        if (openCoverDialogNonce > 0) editingCoverAnchor = true
    }
    var shiftExpanded by remember(day) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val quick = remember(store) { quickAdds(store) }
    val density = LocalDensity.current
    val largeText = density.fontScale >= 1.6f
    val reduced = LocalReducedMotion.current
    val targetHours = shifts.sumOf { it.hours }
    val targetCents = (targetHours * cfg.targetRate * 100).roundToLong()
    val liveActive = live != null && day == today
    val livePaused = liveActive && isPaused(live!!)
    val anchoredCashCents = remember(store) {
        cashTruth(store, null).cashNet + store.settings.cashOffsetCents
    }
    val hero = remember(day, today, t, shifts, liveActive, livePaused, targetCents, operating.net, anchoredCashCents) {
        computeTodayHeroState(
            day = day,
            today = today,
            totals = t,
            hasShifts = shifts.isNotEmpty(),
            liveActive = liveActive,
            livePaused = livePaused,
            targetCents = targetCents,
            operatingNetCents = operating.net,
            anchoredCashCents = anchoredCashCents,
        )
    }

    M3eContractingHeroScaffold(
        listState = listState,
        resetKey = day,
        compactLabel = hero.compactLabel,
        compactCents = hero.displayCents,
        accentAmount = true,
        topBar = { DayPill(day, today, onDay) },
        expandedHero = {
            Column(Modifier.fillMaxWidth()) {
                PhoneSectionLabel(
                    hero.sectionLabel,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Space.xs))
                TodayCover(
                    cents = hero.displayCents,
                    reducedMotion = reduced,
                    largeText = largeText,
                    description = hero.description,
                    live = liveActive,
                    stampKey = stampKey,
                    mood = hero.mood,
                    caption = hero.cushionCaption,
                )
            }
        },
    ) { heroScrollMod ->
    val refreshState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = repo.status == "syncing",
        onRefresh = {
            PlatformEffects.haptic(Haptic.ToggleOn)
            scope.launch { repo.sync() }
        },
        state = refreshState,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        indicator = {
            if (repo.status == "syncing" || refreshState.distanceFraction > 0.08f) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = Space.s),
                ) {
                    androidx.compose.material3.LoadingIndicator(
                        modifier = Modifier.size(34.dp),
                        color = scheme.primary,
                    )
                }
            }
        },
    ) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().then(heroScrollMod).padding(horizontal = Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.s),
        // Leave room for the floating bar and the + at the end of the page.
        contentPadding = PaddingValues(top = Space.xs, bottom = bottomInset),
    ) {
        item {
            Column(Modifier.fillMaxWidth()) {
                FoodStrip(
                    food, paidUntil, animate = !reduced,
                    onClick = { if (!repo.readOnly) onPreset("food") },
                    onCoverClick = if (repo.readOnly) null else {
                        {
                            val coveredNow = paidUntil != null && paidUntil > nowMillis()
                            if (coveredNow) {
                                PlatformEffects.haptic(Haptic.SegmentTick)
                                editingCoverAnchor = true
                            } else {
                                PlatformEffects.haptic(Haptic.Confirm)
                                scope.launch { repo.setCoverAnchor(nowMillis()) }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (day == today) {
                    val pace = remember(store, today) { dailyObligationPace(store, today) }
                    val todayDom = today.drop(8).take(2).toIntOrNull()
                    val thisMonth = today.take(7)
                    val dueSoon = remember(store, thisMonth, todayDom) {
                        if (todayDom == null) null
                        else Bills.unpaid(store, thisMonth).mapNotNull { b ->
                            val d = b.dueDay ?: return@mapNotNull null
                            val diff = d - todayDom
                            if (diff in 0..5) b to diff else null
                        }.minByOrNull { it.second }
                    }
                    val milestone = remember(store, thisMonth) { computeBillsMilestone(store, thisMonth) }
                    val baseStripText = todayBillsStripText(pace, dueSoon?.first, dueSoon?.second)
                    val milestoneTag = if (pace.unpaidCents > 0L) formatBillsMilestoneTag(milestone) else null
                    val stripText = when {
                        baseStripText == null -> null
                        dueSoon == null && pace.unpaidCents > 0L && milestoneTag != null ->
                            "RM ${rmCompact(pace.unpaidCents)} bills · $milestoneTag · RM ${rmCompact(pace.perDayCents)}/d"
                        milestoneTag != null && !baseStripText.contains("shift", ignoreCase = true) -> "$baseStripText · $milestoneTag"
                        else -> baseStripText
                    }
                    if (stripText != null) {
                        Spacer(Modifier.height(Space.xs))
                        val urgent = dueSoon != null && pace.unpaidCents > 0L
                        val stripBg = if (urgent) scheme.secondaryContainer else scheme.surfaceContainerLow
                        val stripInk = when {
                            urgent -> scheme.onSecondaryContainer
                            pace.unpaidCents == 0L -> bakiSuccessColor()
                            else -> scheme.onSurfaceVariant
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = stripBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(enabled = onOpenPlan != null) {
                                    PlatformEffects.haptic(Haptic.SegmentTick)
                                    onOpenPlan?.invoke()
                                },
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.xs),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Space.s),
                            ) {
                                Text(
                                    stripText,
                                    color = stripInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (urgent || pace.unpaidCents == 0L) FontWeight.SemiBold else FontWeight.Medium,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    modifier = Modifier.weight(1f),
                                )
                                if (onOpenPlan != null) {
                                    Text(
                                        "Plan",
                                        color = if (urgent) scheme.onSecondaryContainer else scheme.primary,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (live != null && day == today) {
            item {
                val reduced = LocalReducedMotion.current
                val visible = remember {
                    MutableTransitionState(reduced).apply { targetState = true }
                }
                val motion = MaterialTheme.motionScheme
                androidx.compose.animation.AnimatedVisibility(
                    visibleState = visible,
                    enter = if (reduced) androidx.compose.animation.EnterTransition.None else {
                        fadeIn(motion.defaultEffectsSpec<Float>()) +
                            scaleIn(initialScale = 0.97f, animationSpec = motion.defaultSpatialSpec<Float>()) +
                            slideInVertically(motion.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()) { it / 12 }
                    },
                ) {
                    LiveCard(
                        repo = repo,
                        live = live,
                        onPayout = onPayout,
                        onPayouts = onPayouts,
                        onQuickLog = onPreset,
                        onEndShift = onEndShift,
                        coverPaidUntilMs = paidUntil,
                        onCoverTap = {
                            val coveredNow = paidUntil != null && paidUntil > nowMillis()
                            if (coveredNow) editingCoverAnchor = true
                            else scope.launch { repo.setCoverAnchor(nowMillis()) }
                        },
                    )
                }
            }
        }

        if (day == today && live == null && !repo.readOnly) {
            item { StartShiftCard(hasShift = shift != null, onStart = { repo.startLive() }) }
        }

        if (shifts.isNotEmpty()) {
            item {
                val overheadHr = overheadPerHour(store, day.take(7))
                val metrics = shifts.map { it to shiftMetrics(it, cfg, overheadHr) }
                val totalNet = metrics.sumOf { it.second.net }
                val totalHours = shifts.sumOf { it.hours }
                val totalKm = metrics.sumOf { it.second.km }
                val totalRunning = metrics.sumOf { it.second.running }
                val blendedHr = if (totalHours > 0.01) totalNet / totalHours else null
                val largeText = LocalDensity.current.fontScale >= 1.6f
                val reduced = LocalReducedMotion.current
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = scheme.surfaceContainerLow,
                    border = bakiGlassBorder(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            PlatformEffects.haptic(Haptic.Tick)
                            shiftExpanded = !shiftExpanded
                        }
                        .semantics {
                            role = Role.Button
                            contentDescription = if (shiftExpanded) "Collapse shift details" else "Expand shift details"
                        }
                        .then(
                            if (reduced) Modifier else Modifier.animateContentSize(
                                spring(dampingRatio = 0.85f, stiffness = 480f),
                            ),
                        ),
                ) {
                    Column(Modifier.padding(Space.m)) {
                        val titleLabel = if (shifts.size == 1) "Shift pay" else "Shift pay · ${shifts.size} shifts"
                        val plusRotation by animateFloatAsState(
                            targetValue = if (shiftExpanded) 45f else 0f,
                            animationSpec = BakiMotion.tweenOrSnap(200),
                            label = "shiftPayExpandRot",
                        )
                        val shiftPayStyle = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = archivoVariableFontFamily(850, 82f),
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.Bold,
                        )
                        if (largeText) {
                            Text(titleLabel, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            Text(
                                "RM ${rm(totalNet)}",
                                color = scheme.onSurface,
                                style = shiftPayStyle,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                                blendedHr?.let {
                                    Text("RM ${rm(it)}/hr", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                }
                                Spacer(Modifier.weight(1f))
                                Icon(
                                    BakiIcons.Add,
                                    contentDescription = if (shiftExpanded) "Collapse shift breakdown" else "Expand shift breakdown",
                                    tint = scheme.primary,
                                    modifier = Modifier.size(IconSize.row).graphicsLayer { rotationZ = plusRotation },
                                )
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(titleLabel, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                                    RollingMoneyText(
                                        cents = cents(totalNet),
                                        style = shiftPayStyle,
                                        color = scheme.onSurface,
                                        prefix = "RM ",
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    blendedHr?.let {
                                        Text("RM ${rm(it)}/hr", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                    }
                                }
                                Spacer(Modifier.width(Space.s))
                                Icon(
                                    BakiIcons.Add,
                                    contentDescription = if (shiftExpanded) "Collapse shift breakdown" else "Expand shift breakdown",
                                    tint = scheme.primary,
                                    modifier = Modifier.size(IconSize.row).graphicsLayer { rotationZ = plusRotation },
                                )
                            }
                        }
                        val shiftTargetCents = (totalHours * cfg.targetRate * 100).roundToLong()
                        if (shiftTargetCents > 0) {
                            Spacer(Modifier.height(Space.s))
                            val progress = (operating.net.toDouble() / shiftTargetCents).coerceIn(0.0, 1.0)
                            if (largeText) {
                                Text(
                                    "Target RM ${rm(shiftTargetCents)} · ${(progress * 100).toInt()}%",
                                    color = scheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                )
                                Text("${"%.1f".format(totalHours)}h", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "Target RM ${rm(shiftTargetCents)} · ${(progress * 100).toInt()}%",
                                        color = scheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    )
                                    Spacer(Modifier.weight(1f))
                                    Text("${"%.1f".format(totalHours)}h", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Spacer(Modifier.height(Space.xs))
                            val animTarget by animateFloatAsState(
                                targetValue = progress.toFloat(),
                                animationSpec = BakiMotion.tweenOrSnap(BakiMotion.GaugeMs),
                                label = "todayTargetProgress",
                            )
                            BraunGaugeBar(
                                progress = animTarget,
                                color = scheme.primary,
                            )
                        }
                        if (shiftExpanded) {
                            Spacer(Modifier.height(Space.s))
                            Text(
                                "${"%.1f".format(totalHours)}h · ${"%.0f".format(totalKm)} km · fuel + wear RM ${rm(totalRunning)}",
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            blendedHr?.let { rate ->
                                val delta = rate - cfg.targetRate
                                Text(
                                    "Target delta: ${if (delta >= 0) "+" else "−"}RM ${rm(kotlin.math.abs(delta))}/hr",
                                    color = scheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            Text(
                                "Operating net after fuel, wear & cover; Today's take is recorded cash net.",
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                            )
                            if (shifts.size > 1) {
                                Spacer(Modifier.height(Space.xs))
                                metrics.forEach { (sh, sm) ->
                                    Text(
                                        "${sh.start.ifEmpty { sh.date }} · ${"%.1f".format(sh.hours)}h · ${"%.0f".format(sm.km)} km · RM ${rm(sm.netCents)}",
                                        color = scheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // the day's movement: between the shift card and the ledger
        item { TodayRouteCard(store = store, day = day, live = live) }

        // what you keep buying, one tap away
        if (day == today && !repo.readOnly && quick.isNotEmpty()) item {
            Column {
                PhoneSectionLabel("quick hits")
                Spacer(Modifier.height(Space.s))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                ) {
                    val cats = store.settings.cats.catsOut
                    quick.forEach { q ->
                        val name = cats.firstOrNull { it.id == q.cat }?.name ?: q.cat
                        QuickAction(
                            label = name,
                            amount = "RM ${rm(q.cents)}",
                            onLongClick = {
                                PlatformEffects.haptic(Haptic.Tick)
                                onPrefillEntry(q.cat, q.cents)
                            },
                        ) {
                            PlatformEffects.haptic(Haptic.Tick)
                            onQuickAdd(q.cat, q.cents)
                        }
                    }
                    QuickAction("More", null) { onAdd() }
                }
            }
        }

        if (day == today && !repo.readOnly && quick.isEmpty()) item {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.m),
                verticalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                // skip categories already offered as one-tap amounts above: the same chip twice is noise
                val presets = remember(store, quick) {
                    val counts = store.entries.filter { it.type != "income" }.groupingBy { it.cat }.eachCount()
                    val quickCats = quick.map { it.cat }.toSet()
                    val used = store.settings.cats.catsOut
                        .filter { it.id != "grabfee" && it.id !in quickCats && (counts[it.id] ?: 0) > 0 }
                        .sortedByDescending { counts[it.id] ?: 0 }
                    (if (used.isEmpty()) store.settings.cats.catsOut.filter { it.id != "grabfee" && it.id !in quickCats } else used)
                        .take(6)
                }
                presets.forEach { c ->
                    QuickAction(c.name, null, icon = categoryIcon(c.id, c.name)) {
                        PlatformEffects.haptic(Haptic.Tick)
                        onPreset(c.id)
                    }
                }
            }
        }

        if (shifts.isNotEmpty() || entries.isNotEmpty()) item {
            DayReceipt(
                day = day,
                today = today,
                shifts = shifts,
                entries = entries,
                store = store,
                cfg = cfg,
                netCents = t.net,
                offDutySpendCents = if (hero.isOffDutySpend) t.expense else null,
                reduceMotion = LocalReducedMotion.current,
                onEditEntry = onEditEntry,
                onDeleteEntry = onDeleteEntry,
                onEditShift = onEditShift,
            )
        }
        if (shifts.isEmpty() && entries.isEmpty()) item {
            EmptyState(
                title = "A clean page.",
                hint = "Tap +. Your wallet isn't going to log itself.",
                stamp = "NO ACTIVITY",
                compact = true,
            )
        }
    }
    }
    }
    if (editingCoverAnchor) {
        CoverAnchorDialog(
            currentPaidUntil = paidUntil,
            hasAnchor = store.settings.coverAnchorMs != null,
            onDismiss = { editingCoverAnchor = false },
            onSave = { anchorMs ->
                editingCoverAnchor = false
                scope.launch { repo.setCoverAnchor(anchorMs) }
            },
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun QuickAction(
    label: String,
    amount: String?,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val (pressShape, pressScale) = rememberM3ePressFeedback(interaction, restingCorner = 24.dp, pressedCorner = 12.dp)
    Row(
        Modifier.heightIn(min = Control.secondary)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .clip(pressShape)
            .background(scheme.surfaceContainerHigh)
            .combinedClickable(
                interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = Space.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(IconSize.row))
            }
            Text(label, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            amount?.let { Text(it, color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold)) }
        }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CoverAnchorDialog(
    currentPaidUntil: Long?,
    hasAnchor: Boolean,
    onDismiss: () -> Unit,
    onSave: (Long?) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val now = remember { nowMillis() }
    var clockText by remember { mutableStateOf(clockOf(now)) }
    val active = currentPaidUntil != null && currentPaidUntil > now
    BakiAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Grab 24h cover clock") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(
                    if (active) "Active until ${clockOf(currentPaidUntil!!)}. Set the time Grab Driver actually deducted insurance when you went online."
                    else "No active 24h cover. Set when you went online in Grab Driver to start the 24h countdown without changing shift hours.",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    listOf(
                        "Now" to 0L,
                        "−15m" to 15L,
                        "−30m" to 30L,
                        "−45m" to 45L,
                        "−1h" to 60L,
                    ).forEach { (label, minsAgo) ->
                        androidx.compose.material3.FilledTonalButton(
                            onClick = {
                                PlatformEffects.haptic(Haptic.SegmentTick)
                                onSave(now - minsAgo * 60_000L)
                            },
                            contentPadding = PaddingValues(horizontal = Space.m, vertical = Space.xs),
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
                androidx.compose.material3.OutlinedTextField(
                    value = clockText,
                    onValueChange = { clockText = it.take(5) },
                    label = { Text("Or exact online time (HH:mm)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = {
                    val resolved = resolveCoverAnchorMs(clockText, now) ?: return@TextButton
                    PlatformEffects.haptic(Haptic.Confirm)
                    onSave(resolved)
                },
            ) { Text("Set time") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (hasAnchor) {
                    androidx.compose.material3.TextButton(onClick = { onSave(null) }) {
                        Text("Reset", color = scheme.onSurfaceVariant)
                    }
                }
                androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DayPill(day: String, today: String, onChange: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val isToday = day == today
    val largeText = LocalDensity.current.fontScale >= 1.6f
    Row(
        Modifier.fillMaxWidth().padding(vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        ShapeNavButton(
            label = "‹", enabled = true, onClick = { onChange(addDays(day, -1)) },
            description = "Previous day",
        )
        Column(
            Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.medium)
                .pointerInput(day, today) {
                    var totalDrag = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { totalDrag = 0f },
                        onHorizontalDrag = { _, dragAmount: Float -> totalDrag += dragAmount },
                        onDragEnd = {
                            if (totalDrag > 48f) {
                                PlatformEffects.haptic(Haptic.Tick)
                                onChange(addDays(day, -1))
                            } else if (totalDrag < -48f && day < today) {
                                PlatformEffects.haptic(Haptic.Tick)
                                onChange(addDays(day, 1))
                            }
                        },
                    )
                }
                .then(
                    if (!isToday) {
                        Modifier.clickable {
                            PlatformEffects.haptic(Haptic.Tick)
                            onChange(today)
                        }
                    } else Modifier,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PhoneSectionLabel(
                if (isToday) "day in play" else weekdayShort(day),
                color = scheme.primary,
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                prettyDate(day),
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = (if (largeText) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
                    .copy(fontWeight = FontWeight.Bold),
            )
            if (!isToday) {
                Text(
                    "tap to jump to today",
                    color = scheme.primary,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        ShapeNavButton(
            label = "›", enabled = day < today, onClick = { onChange(addDays(day, 1)) },
            description = "Next day",
        )
    }
}

@OptIn(
    ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)
@Composable
private fun DayReceipt(
    day: String,
    today: String,
    shifts: List<Shift>,
    entries: List<Entry>,
    store: Store,
    cfg: Profit,
    netCents: Long,
    offDutySpendCents: Long? = null,
    reduceMotion: Boolean,
    onEditEntry: (Entry) -> Unit,
    onDeleteEntry: (Entry) -> Unit,
    onEditShift: (Shift) -> Unit = {},
) {
    // Render settled on initial composition to avoid a cold-start frame burst under the backdrop.
    val linesIn = true
    val compactRows = shifts.size + entries.size > 6 && LocalDensity.current.fontScale < 1.3f
    ReceiptCard(reduceMotion = reduceMotion) {
        ConnectedGroup(
            header = "${if (day == today) "Today" else day} · ${shifts.size + entries.size} ${if (shifts.size + entries.size == 1) "line" else "lines"}",
            itemSpacing = GroupTokens.LedgerGap,
            trailingHeaderText = if (offDutySpendCents != null) "RM ${rm(offDutySpendCents)} spent" else "RM ${rm(netCents)}",
        ) {
        shifts.forEachIndexed { index, sh ->
            key(sh.id) {
                val m = shiftMetrics(sh, cfg, overheadPerHour(store, sh.date.take(7)))
                StaggeredReceiptRow(index, reduceMotion, linesIn) {
                    RowCardIcon(
                        icon = BakiIcons.Car,
                        title = "Shift ${sh.start.ifEmpty { sh.date }}",
                        sub = "${"%.1f".format(sh.hours)}h · ${"%.0f".format(m.km)} km",
                        amount = "RM ${rm(m.netCents)}",
                        tint = bakiSuccessColor(),
                        receipt = true,
                        shape = m3eGroupShape(index, shifts.size + entries.size),
                        onEdit = { onEditShift(sh) },
                        compact = compactRows,
                    )
                }
            }
        }
        entries.forEachIndexed { index, e ->
            key(e.id) {
                ReceiptLine(shifts.size + index, reduceMotion, linesIn, onDelete = { onDeleteEntry(e) }) { requestDelete ->
                    RowCardIcon(
                    icon = categoryIcon(e.cat),
                    title = e.note.ifEmpty { categoryLabel(store, e.cat) },
                    sub = listOfNotNull(
                        categoryLabel(store, e.cat),
                        e.odo?.takeIf { it > 0 }?.let { "$it km" },
                        loggedTime(e.loggedAt)?.let { "logged $it" },
                    ).joinToString(" · "),
                    amount = (if (e.type == "income") "+" else "−") + rm(e.amount),
                    tint = if (e.type == "income") bakiSuccessColor() else MaterialTheme.colorScheme.error,
                    sharedKey = "entry-${e.id}",
                    receipt = true,
                    onEdit = { onEditEntry(e) },
                    onDelete = requestDelete,
                    compact = compactRows,
                    shape = m3eGroupShape(shifts.size + index, shifts.size + entries.size),
                    )
                }
            }
        }
        }
    }
}

@Composable
fun RowCardIcon(
    icon: ImageVector,
    title: String,
    sub: String,
    amount: String,
    tint: Color,
    sharedKey: String? = null,
    editable: Boolean = true,
    receipt: Boolean = false,
    onEdit: () -> Unit = {},
    onDelete: (() -> Unit)? = null,
    compact: Boolean = false,
    shape: androidx.compose.ui.graphics.Shape? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val rowShape = shape ?: if (receipt) ReceiptCorner else MaterialTheme.shapes.large
    val gestureScope = rememberCoroutineScope()
    var acted by remember { mutableStateOf(false) }

    val swipe = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (editable && value != SwipeToDismissBoxValue.Settled && !acted) {
                acted = true
                when (value) {
                    SwipeToDismissBoxValue.StartToEnd -> onEdit()
                    SwipeToDismissBoxValue.EndToStart -> onDelete?.invoke()
                    else -> {}
                }
                // one gesture, one action; allow the next swipe after the spring-back
                gestureScope.launch { delay(650); acted = false }
            }
            false          // always spring back: the action is the swipe, not the removal
        },
    )

    LaunchedEffect(swipe.targetValue) {
        when (swipe.targetValue) {
            SwipeToDismissBoxValue.StartToEnd -> PlatformEffects.haptic(Haptic.Tick)
            SwipeToDismissBoxValue.EndToStart -> PlatformEffects.haptic(Haptic.Warn)
            else -> {}
        }
    }

    SwipeToDismissBox(
        state = swipe,
        enableDismissFromStartToEnd = editable,
        enableDismissFromEndToStart = editable && onDelete != null,
        backgroundContent = {
            if (swipe.dismissDirection != SwipeToDismissBoxValue.Settled) {
                val editing = swipe.dismissDirection == SwipeToDismissBoxValue.StartToEnd
                Row(
                    Modifier.fillMaxSize().clip(rowShape)
                        .background(if (editing) scheme.primaryContainer else scheme.error.copy(alpha = 0.22f))
                        .padding(horizontal = Space.ml),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (editing) Arrangement.Start else Arrangement.End,
                ) {
                    Text(
                        if (editing) "Edit" else "Delete",
                        color = if (editing) scheme.onPrimaryContainer else scheme.error,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        },
    ) {
    val a11yActions = buildList {
        if (editable) {
            add(CustomAccessibilityAction("Edit") { onEdit(); true })
            if (onDelete != null) add(CustomAccessibilityAction("Delete") { onDelete(); true })
        }
    }
    val currentOnEdit by androidx.compose.runtime.rememberUpdatedState(onEdit)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .then(
                    Modifier.clip(rowShape).background(if (receipt) scheme.surfaceContainerHigh else scheme.surfaceContainerLow)
                )
                .then(
                    if (editable) Modifier.pointerInput(editable) {
                        detectTapGestures(onTap = { currentOnEdit() }, onLongPress = { currentOnEdit() })
                    } else Modifier,
                )
                .semantics { customActions = a11yActions }
                .heightIn(min = if (compact) 48.dp else 0.dp)
                .padding(vertical = if (compact) 6.dp else Space.m, horizontal = if (receipt) Space.s else Space.l),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(if (compact) 28.dp else GroupTokens.IconWellSize)
                    .clip(if (receipt) GroupTokens.IconWellShape else CircleShape)
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(if (compact) 16.dp else IconSize.inline)) }
            Spacer(Modifier.width(if (compact) Space.s else Space.m))
            Column(Modifier.weight(1f)) {
                Text(title, color = scheme.onSurface, style = (if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge).copy(fontWeight = FontWeight.Bold))
                if (sub.isNotEmpty()) Text(sub, color = scheme.onSurfaceVariant, style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium)
            }
            Text(amount, color = tint, style = (if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium).copy(fontFeatureSettings = "tnum"))
        }
    }
    }
}

@Composable
private fun CompactTodayTake(day: String, today: String, cents: Long, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = scheme.surfaceContainerHigh,
        contentColor = scheme.onSurface,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (day == today) "Today's take" else "Take · ${prettyDate(day)}",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
                Text(
                    "RM ${rm(cents)}",
                    color = scheme.primary,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                )
            }
            Text("Back to top", color = scheme.primary, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
        }
    }
}

internal data class TodayHeroState(
    val isOffDutySpend: Boolean,
    val sectionLabel: String,
    val compactLabel: String,
    val description: String,
    val displayCents: Long,
    val mood: BloomMood,
    val cushionCaption: String? = null,
)

/**
 * Computes the Today Hero presentation.
 * - Off-duty days (no shifts, no live shift, no income, >0 spend): calm "Spent today" mode
 *   with unsigned spend amount, NORMAL mood, and a quiet Cash-on-Hand cushion caption.
 * - Working days: shows cash net ("Today's take"), reserving NEGATIVE mood strictly for
 *   actual shift operating losses (never for paying a bill or refuelling after a profitable shift).
 */
internal fun computeTodayHeroState(
    day: String,
    today: String,
    totals: Totals,
    hasShifts: Boolean,
    liveActive: Boolean,
    livePaused: Boolean,
    targetCents: Long,
    operatingNetCents: Long,
    anchoredCashCents: Long,
): TodayHeroState {
    val isToday = day == today
    val isOffDutySpend = !hasShifts && !liveActive && totals.income == 0L && totals.expense > 0L
    if (isOffDutySpend) {
        return TodayHeroState(
            isOffDutySpend = true,
            sectionLabel = if (isToday) "spent today" else "spent · ${prettyDate(day)}",
            compactLabel = if (isToday) "Spent today" else "Spent · ${prettyDate(day)}",
            description = if (isToday) "Spent today" else "Spent on ${prettyDate(day)}",
            displayCents = totals.expense,
            mood = BloomMood.NORMAL,
            cushionCaption = "Cash on hand · RM ${rm(anchoredCashCents)}",
        )
    }
    val mood = when {
        hasShifts && operatingNetCents < 0L -> BloomMood.NEGATIVE
        livePaused -> BloomMood.PAUSED
        targetCents > 0L && operatingNetCents >= targetCents -> BloomMood.TARGET_HIT
        else -> BloomMood.NORMAL
    }
    return TodayHeroState(
        isOffDutySpend = false,
        sectionLabel = if (isToday) "today's take" else "that day's take",
        compactLabel = if (isToday) "Today's take" else "Take · ${prettyDate(day)}",
        description = if (isToday) "Today's take" else "Take for ${prettyDate(day)}",
        displayCents = totals.net,
        mood = mood,
        cushionCaption = null,
    )
}

@Composable
private fun TodayCover(
    cents: Long,
    reducedMotion: Boolean,
    largeText: Boolean,
    description: String,
    live: Boolean = false,
    stampKey: Int = 0,
    mood: BloomMood = BloomMood.NORMAL,
    caption: String? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        BakiCoverBoard(Modifier.fillMaxWidth(), bloom = if (live) BloomKind.LIVE else BloomKind.TODAY, mood = mood, sharedKey = "baki-money-hero") {
            val board = LocalBakiBoard.current
            val dynamic = LocalBakiDynamicColor.current
            if (live && !dynamic) {
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF0C0B0A).copy(alpha = 0.36f),
                                    Color(0xFF0C0B0A).copy(alpha = 0.68f),
                                ),
                            ),
                        ),
                )
            }
            Column(Modifier.fillMaxWidth()) {
                HeroAmount(
                    cents = cents, reducedMotion = reducedMotion,
                    fontFamily = bakiDisplayVariableFontFamily(800, heroDigitWidthFor(cents), opticalSize = 96f),
                    currencyFontFamily = bakiDisplayVariableFontFamily(400, 100f, opticalSize = 36f),
                    decimalFontFamily = bakiDisplayVariableFontFamily(550, 100f, opticalSize = 48f),
                    ink = board.ink,
                    decimalInk = board.ink.copy(alpha = 0.94f), largeText = largeText,
                    height = if (largeText) null else if (caption != null) 136.dp else 156.dp,
                    description = description,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (caption != null) {
                    Text(
                        caption,
                        color = board.ink.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                        modifier = Modifier.padding(start = Space.l, end = Space.l, bottom = Space.m),
                    )
                }
            }
        }
    }
}

@Composable
internal fun HeroAmount(
    cents: Long,
    reducedMotion: Boolean,
    fontFamily: FontFamily,
    currencyFontFamily: FontFamily = fontFamily,
    decimalFontFamily: FontFamily = fontFamily,
    ink: Color,
    decimalInk: Color,
    largeText: Boolean,
    description: String,
    height: androidx.compose.ui.unit.Dp? = null,
    modifier: Modifier = Modifier,
) {
    val motion = MaterialTheme.motionScheme
    val shown = remember { Animatable(cents.toFloat()) }
    val appear = remember { Animatable(1f) }
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(cents, reducedMotion) {
        if (!initialized) {
            initialized = true
            shown.snapTo(cents.toFloat())
            appear.snapTo(1f)
        } else if (reducedMotion) {
            shown.snapTo(cents.toFloat())
            appear.snapTo(1f)
        } else {
            launch { shown.animateTo(cents.toFloat(), motion.defaultSpatialSpec()) }
            launch { appear.animateTo(1f, motion.defaultSpatialSpec()) }
        }
    }
    val raw = rm(shown.value.roundToLong())
    val negative = raw.startsWith("\u2212") || raw.startsWith("-")
    val unsigned = raw.removePrefix("\u2212").removePrefix("-")
    val dot = unsigned.lastIndexOf('.')
    val whole = if (dot >= 0) unsigned.substring(0, dot) else unsigned
    val decimal = if (dot >= 0) unsigned.substring(dot) else ""
    val style = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = BakiHeroFontSize,
        fontFeatureSettings = "tnum",
        letterSpacing = (-4).sp,
    )
    val decimalStyle = style.copy(
        fontFamily = decimalFontFamily,
        fontSize = (BakiHeroFontSize.value * 0.33f).sp,
        letterSpacing = (-1).sp,
    )
    // "RM" belongs to the hero but must not compete with the number: small, baseline-aligned.
    // A negative hero keeps the drawn minus as the sign and tucks RM underneath it, so the
    // number itself keeps the same left edge as a positive value.
    val currencyStyle = style.copy(
        fontFamily = currencyFontFamily,
        fontSize = (BakiHeroFontSize.value * 0.11f).sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.SemiBold,
    )
    val cardHeight = height ?: if (largeText) 175.dp else 206.dp
    val measurer = rememberTextMeasurer()
    Box(
        modifier
            .fillMaxWidth()
            .height(cardHeight)
            .semantics { contentDescription = "$description, RM ${rm(cents)}" },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // Cover: one flat ink field. No decorative shapes compete with the number.
            val edge = 10.dp.toPx()
            val available = (size.width - edge * 2f).coerceAtLeast(1f)
            val gap = 3.dp.toPx()
            val int = measurer.measure(
                whole, style, maxLines = 1, softWrap = false,
            )
            val dec = decimal.takeIf { it.isNotEmpty() }?.let {
                measurer.measure(it, decimalStyle, maxLines = 1, softWrap = false)
            }
            val currency = measurer.measure("RM", currencyStyle, maxLines = 1, softWrap = false)
            val currencyGap = 10.dp.toPx()
            val leftOverhang = (-int.getLineLeft(0)).coerceAtLeast(0f)
            val signWidth = if (negative) (size.width * 0.12f).coerceIn(16.dp.toPx(), 34.dp.toPx()) else 0f
            // Positive: reserve room for RM + any negative glyph overhang before the number.
            val currencySpace = if (negative) 0f else currency.size.width + currencyGap + leftOverhang
            val numberWidth = int.size.width + (dec?.size?.width ?: 0) + if (dec != null) gap else 0f
            val numberAvailable = (available - signWidth - (if (negative) gap else 0f) - currencySpace).coerceAtLeast(1f)
            val maxScale = if (negative) 1.18f else 1f
            val scaleX = (numberAvailable / numberWidth).coerceIn(0.20f, maxScale)
            val targetHeight = size.height * 0.90f
            val maxAspectY = (scaleX * 1.45f).coerceIn(0.65f, 2.2f)
            val scaleY = (targetHeight / int.size.height.toFloat()).coerceIn(0.35f, maxAspectY)
            val left = if (negative) {
                edge + signWidth + gap + (numberAvailable - numberWidth * scaleX).coerceAtLeast(0f) / 2f
            } else {
                edge + currencySpace
            }
            val top = (size.height - int.size.height * scaleY) / 2f
            val intBaseline = int.getLineBaseline(0)
            val visualBaseline = top + intBaseline * scaleY
            val currencyTop = if (whole.length >= 4) 12.dp.toPx() else visualBaseline - currency.getLineBaseline(0)
            val currencyLeft = if (negative) {
                edge + ((signWidth - currency.size.width) / 2f).coerceAtLeast(0f)
            } else edge
            val decTop = dec?.let { intBaseline - it.getLineBaseline(0) - int.size.height * 0.08f } ?: 0f
            scale(appear.value, appear.value, pivot = Offset(size.width / 2f, size.height / 2f)) {
                drawText(currency, color = ink.copy(alpha = 0.82f), topLeft = Offset(currencyLeft, currencyTop))
                if (negative) {
                    drawRoundRect(
                        color = ink,
                        topLeft = Offset(edge, size.height * 0.49f),
                        size = androidx.compose.ui.geometry.Size(signWidth, 4.dp.toPx()),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
                    )
                }
                withTransform({
                    translate(left, top)
                    scale(scaleX, scaleY, pivot = Offset.Zero)
                }) {
                    drawText(int, color = ink, topLeft = Offset(0f, 0f))
                    dec?.let { drawText(it, color = decimalInk, topLeft = Offset(int.size.width + gap, decTop)) }
                }
            }
        }
    }
}

@Composable
private fun StartShiftCard(hasShift: Boolean, onStart: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val largeText = LocalDensity.current.fontScale >= 1.6f
    val readout: @Composable () -> Unit = {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = scheme.surfaceContainerLow,
            border = bakiGlassBorder(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(horizontal = Space.m, vertical = Space.s)) {
                Text(
                    "Live shift",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    if (hasShift) "Start another live shift" else "Ready when you are",
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
    }
    val startDotColor = scheme.tertiary
    val action: @Composable () -> Unit = {
        FilledTonalButton(
            onClick = onStart,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.height(48.dp),
            colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                containerColor = scheme.primary,
                contentColor = scheme.onPrimary,
            ),
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(startDotColor))
            Spacer(Modifier.width(6.dp))
            Text("Start", style = MaterialTheme.typography.labelLargeEmphasized)
        }
    }
    if (largeText) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            readout()
            FilledTonalButton(
                onClick = onStart,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                ),
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(startDotColor))
                Spacer(Modifier.width(6.dp))
                Text("Start", style = MaterialTheme.typography.labelLargeEmphasized)
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Column(Modifier.weight(1f)) { readout() }
            action()
        }
    }
}

@Composable
private fun FoodStrip(
    food: DailyFood?,
    paidUntil: Long?,
    animate: Boolean = true,
    onClick: (() -> Unit)? = null,
    onCoverClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReducedMotion.current
    val now = nowMillis()
    val cover = paidUntil?.takeIf { it > now }
    val status = food?.let {
        if (it.over) "RM ${rm(-it.remaining)} over · RM ${rm(it.spent)} / ${rm(it.cap)}"
        else "RM ${rm(it.remaining)} left · RM ${rm(it.spent)} / ${rm(it.cap)}"
    } ?: "no cap set"
    val target = if (food != null && food.cap > 0) (food.spent.toFloat() / food.cap).coerceIn(0f, 1f) else 0f
    val fraction by animateFloatAsState(
        targetValue = target,
        animationSpec = if (!animate || reduced) androidx.compose.animation.core.snap()
        else MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "food cap progress",
    )
    val coverWarn = cover?.let { until ->
        val remMin = ((until - now) / 60_000L).toInt()
        if (remMin in 1..180) {
            val h = remMin / 60
            val m = remMin % 60
            val dur = if (h > 0) "${h}h ${m}m" else "${m}m"
            "renews in $dur (${clockOf(until)})"
        } else null
    }
    Surface(
        modifier.then(if (onClick != null) Modifier.clip(MaterialTheme.shapes.large).clickable(onClick = onClick) else Modifier),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerLow,
        border = bakiGlassBorder(),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Space.ml, vertical = Space.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Food fund",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        status,
                        color = if (food?.over == true) scheme.error else scheme.onSurface,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        coverWarn?.let { "today's cap · cover $it" } ?: "today's cap",
                        color = if (coverWarn != null) scheme.tertiary else scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                CoverMark(cover != null, paidUntil, onClick = onCoverClick)
            }
            Spacer(Modifier.height(Space.s))
            BraunGaugeBar(
                progress = if (animate && !reduced) fraction else target,
                color = if (food?.over == true) scheme.error else scheme.primary,
            )
        }
    }
}

@Composable
private fun CoverMark(active: Boolean, paidUntil: Long?, onClick: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 2.dp)
            .semantics {
                contentDescription = if (active) {
                    paidUntil?.let { "Cover active until ${clockOf(it)}, tap to adjust" } ?: "Cover active, tap to adjust"
                } else "Cover not active, tap to set Grab online time"
            },
    ) {
        Icon(
            BakiIcons.Shield,
            contentDescription = null,
            tint = if (active) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(IconSize.inline),
        )
        if (active) {
            Text(
                "COVER",
                color = scheme.primary,
                fontFamily = LocalBakiMono.current,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

