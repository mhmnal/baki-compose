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


@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LiveCard(
    repo: BakiRepo,
    live: LiveShift,
    onPayout: () -> Unit,
    onPayouts: () -> Unit = {},
    onQuickLog: (String) -> Unit = {},
    onEndShift: () -> Unit = {},
    onCoverTap: () -> Unit = {},
    coverPaidUntilMs: Long? = null,
) {
    val scheme = MaterialTheme.colorScheme
    var now by remember { mutableStateOf(nowMillis()) }
    var ending by remember { mutableStateOf(false) }
    var editingStart by remember { mutableStateOf(false) }
    var editingDailyTarget by remember { mutableStateOf(false) }
    var loggingLiveToll by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val largeText = LocalDensity.current.fontScale >= 1.6f

    LaunchedEffect(live.start) {
        while (true) {
            now = nowMillis()
            repo.ensureLiveCover(now)
            delay(1000)
        }
    }

    val worked = liveWorkedMs(live, now)
    val onBreak = isPaused(live)
    val breakMs = pausedMs(live, now)
    val total = liveTotalCents(live)
    val be = liveBreakEven(repo.store, live, now)
    val net = be.earned - be.costs
    val netCents = (net * 100).roundToLong()
    val accent = if (onBreak) scheme.secondary else scheme.primary

    val cockpitBg = scheme.surfaceContainerHigh
    val cockpitInk = if (onBreak) scheme.onSurfaceVariant else scheme.primary
    val titanium = scheme.onSurfaceVariant
    val signalColor = when {
        net < 0 -> scheme.error
        onBreak -> scheme.secondary
        else -> scheme.tertiary
    }
    val inkMuted = scheme.onSurfaceVariant
    val badgeBg = if (onBreak) scheme.secondaryContainer else scheme.tertiaryContainer
    val badgeInk = if (onBreak) scheme.onSecondaryContainer else scheme.onTertiaryContainer
    val reducedMotion = LocalReducedMotion.current
    val roadMotion = rememberLiveRoadMotion(active = !onBreak, reducedMotion = reducedMotion)
    val animLeadAccent by animateColorAsState(
        targetValue = signalColor,
        animationSpec = BakiMotion.tweenOrSnap(350),
        label = "liveLeadAccent",
    )
    val payoutPop = remember { Animatable(1f) }
    val popSpec = BakiMotion.fastSpatialFloat()
    LaunchedEffect(total) {
        if (!reducedMotion && total > 0L) {
            payoutPop.animateTo(1.06f, popSpec)
            payoutPop.animateTo(1f, popSpec)
        }
    }

    Column(Modifier.fillMaxWidth()) {
        // ---- Top Hero: Kinetic M3E Live Hero Surface ----
        val cockpitShape = MaterialTheme.shapes.extraLarge
        Surface(
            modifier = Modifier.fillMaxWidth().qsInnerRimLight(),
            shape = cockpitShape,
            color = cockpitBg,
        ) {
            Box(Modifier.fillMaxWidth()) {
            LiveCockpitSheen(
                motion = roadMotion,
                active = !onBreak,
                accent = animLeadAccent,
                modifier = Modifier.matchParentSize(),
            )
            Column(Modifier.fillMaxWidth().padding(Space.l)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val pulseTransition = rememberInfiniteTransition(label = "liveDotPulse")
                    val pulse by if (!onBreak && !reducedMotion) {
                        pulseTransition.animateFloat(
                            initialValue = 0f,
                            targetValue = 1f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1600, easing = LinearEasing),
                                repeatMode = RepeatMode.Restart,
                            ),
                            label = "liveDotScale",
                        )
                    } else {
                        remember { mutableFloatStateOf(0f) }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = badgeBg,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Space.s, vertical = Space.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(Modifier.size(12.dp), contentAlignment = Alignment.Center) {
                                if (!onBreak && !reducedMotion) {
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .scale(0.8f + pulse * 0.9f)
                                            .clip(CircleShape)
                                            .background(animLeadAccent.copy(alpha = (1f - pulse) * 0.45f)),
                                    )
                                }
                                Box(Modifier.size(8.dp).clip(CircleShape).background(animLeadAccent))
                            }
                            AnimatedContent(
                                targetState = onBreak,
                                transitionSpec = {
                                    if (reducedMotion) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                                    else (fadeIn(tween(150)) + slideInVertically(tween(150)) { it / 3 })
                                        .togetherWith(fadeOut(tween(110)))
                                },
                                label = "liveBadge",
                            ) { pausedNow ->
                                Text(
                                    if (pausedNow) "PAUSED" else "LIVE",
                                    color = badgeInk,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable {
                                PlatformEffects.haptic(Haptic.Tick)
                                editingStart = true
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            liveClock(worked),
                            color = cockpitInk,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                        Text(
                            "since ${startClock(live.start)} · edit",
                            color = inkMuted,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }

                Spacer(Modifier.height(Space.m))
                HorizontalDivider(color = titanium.copy(alpha = 0.16f))
                Spacer(Modifier.height(Space.m))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("NET SO FAR", color = inkMuted, style = MaterialTheme.typography.labelSmall)
                        RollingMoneyText(
                            cents = netCents,
                            color = if (net < 0) scheme.error else cockpitInk,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontWeight = FontWeight.Black,
                                fontFeatureSettings = "tnum",
                            ),
                            modifier = Modifier.scale(payoutPop.value),
                        )
                    }
                    Text(
                        "${"%.1f".format(be.km)} km",
                        color = animLeadAccent,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                Spacer(Modifier.height(Space.s))
                LiveRoadTrack(
                    active = !onBreak,
                    motion = roadMotion,
                    trailAccent = titanium,
                    leadAccent = animLeadAccent,
                    ink = cockpitInk,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            }
        }

        Spacer(Modifier.height(Space.s))

        // ---- Middle Telemetry: Flat Instrument Plate for razor-sharp readability ----
        Surface(
            shape = MaterialTheme.shapes.large,
            color = scheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.m),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                if (be.costs > 0.01) {
                    val beFrac by animateFloatAsState(
                        targetValue = be.stage1Fraction,
                        animationSpec = BakiMotion.tweenOrSnap(BakiMotion.GaugeMs),
                        label = "liveBreakEven",
                    )
                    val goalFrac by animateFloatAsState(
                        targetValue = be.stage2Fraction,
                        animationSpec = BakiMotion.tweenOrSnap(BakiMotion.GaugeMs),
                        label = "liveDailyGoal",
                    )

                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (be.covered) "Daily net goal" else "Break-even",
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        if (be.covered && !repo.readOnly) {
                            Spacer(Modifier.width(Space.xs))
                            Text(
                                "RM ${rmCompact(be.dailyTargetCents)} · edit",
                                color = scheme.primary,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .clickable {
                                        PlatformEffects.haptic(Haptic.Tick)
                                        editingDailyTarget = true
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            when {
                                !be.covered -> be.minutesToGo?.let { "${it.toInt()} min to go" } ?: "Add a payout"
                                be.targetHit -> "Goal hit · +RM ${rmCompact((be.netCents - be.dailyTargetCents).coerceAtLeast(0L))}"
                                else -> "RM ${rmCompact(be.remainingToTargetCents)} left"
                            },
                            color = when {
                                be.targetHit -> bakiSuccessColor()
                                be.covered -> scheme.primary
                                else -> scheme.onSurfaceVariant
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        )
                    }
                    // 2-stage bar: Stage 1 fills Break-even; once covered, Stage 2 tracks Daily Net Target.
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.weight(1f)) {
                            BraunGaugeBar(
                                progress = beFrac,
                                color = if (be.covered) bakiSuccessColor() else scheme.tertiary,
                            )
                        }
                        Box(Modifier.weight(1f)) {
                            BraunGaugeBar(
                                progress = goalFrac,
                                color = if (be.targetHit) bakiSuccessColor() else scheme.primary,
                            )
                        }
                    }
                    if (!be.covered && !repo.readOnly) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Text(
                                "Stage 2 goal: RM ${rmCompact(be.dailyTargetCents)} · edit",
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .clickable {
                                        PlatformEffects.haptic(Haptic.Tick)
                                        editingDailyTarget = true
                                    }
                                    .padding(vertical = 2.dp),
                            )
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onPayouts, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                        Text(
                            "${live.payouts.size} ${if (live.payouts.size == 1) "payout" else "payouts"} · view",
                            color = scheme.primary,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "Gross RM ${rm(total)}",
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    )
                }

                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))

                Column(Modifier.fillMaxWidth().padding(top = Space.xs)) {
                    LiveMetric("Costs so far", "RM ${rm(be.costs)}", scheme.onSurfaceVariant)
                    if (be.netPerHour != null) {
                        LiveMetric(
                            "Yield now",
                            buildString {
                                append("RM ${rm(be.netPerHour)}/h")
                                be.grossPerKm?.let { append(" · RM ${rm(it)}/km") }
                            },
                            if ((be.netPerHour ?: 0.0) >= repo.store.settings.profit.targetRate) scheme.tertiary else scheme.error,
                        )
                    }
                    LiveMetric(
                        "Tracked",
                        buildString {
                            append("${"%.1f".format(be.km)} km")
                            if (breakMs > 0) append(" · ${liveClock(breakMs)} break")
                        },
                        scheme.onSurfaceVariant,
                    )
                    if (live.tollPassThroughCents > 0L) {
                        LiveMetric(
                            "Grab tolls",
                            "RM ${rm(live.tollPassThroughCents)} (pass-through)",
                            scheme.onSurfaceVariant,
                        )
                    }
                    val coverAdvice = remember(repo.store, now / 60_000L) { computeCoverCliffAdvice(repo.store, now) }
                    if (coverAdvice != null) {
                        Spacer(Modifier.height(Space.xs))
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (coverAdvice.worthRenewing) scheme.tertiaryContainer else scheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(horizontal = Space.m, vertical = Space.s), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    coverAdvice.headline,
                                    color = if (coverAdvice.worthRenewing) scheme.onTertiaryContainer else scheme.onErrorContainer,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    coverAdvice.detail,
                                    color = (if (coverAdvice.worthRenewing) scheme.onTertiaryContainer else scheme.onErrorContainer).copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    } else {
                        val coverUntil = remember(repo.store) { coverPaidUntil(repo.store) }
                        if (coverUntil != null) {
                            val coverRemMin = ((coverUntil - now) / 60_000L).toInt()
                            if (coverRemMin in 91..180) {
                                LiveMetric(
                                    "Cover renews",
                                    "${coverRemMin / 60}h ${coverRemMin % 60}m",
                                    scheme.onSurface,
                                )
                            }
                        }
                    }
                }

                Text(
                    if (onBreak) "Recharging. The road can wait." else "The meter is running.",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    Spacer(Modifier.height(Space.s))
    val payoutButtonColors = ButtonDefaults.filledTonalButtonColors(
        containerColor = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
    )
    if (largeText) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            FilledTonalButton(onClick = onPayout, modifier = Modifier.fillMaxWidth(), colors = payoutButtonColors) {
                Text("Payout", style = MaterialTheme.typography.labelLargeEmphasized)
            }
            Button(
                enabled = !repo.readOnly,
                onClick = {
                    PlatformEffects.haptic(if (onBreak) Haptic.ToggleOn else Haptic.ToggleOff)
                    if (onBreak) repo.resumeLive() else repo.pauseLive()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (onBreak) "Resume" else "Pause", style = MaterialTheme.typography.labelLargeEmphasized) }
            Button(
                enabled = !repo.readOnly && !ending,
                onClick = onEndShift,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer),
            ) { Text("End", style = MaterialTheme.typography.labelLargeEmphasized) }
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            FilledTonalButton(onClick = onPayout, modifier = Modifier.weight(1f), colors = payoutButtonColors) {
                Text("Payout", style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 1, softWrap = false)
            }
            Button(
                enabled = !repo.readOnly,
                onClick = {
                    PlatformEffects.haptic(if (onBreak) Haptic.ToggleOn else Haptic.ToggleOff)
                    if (onBreak) repo.resumeLive() else repo.pauseLive()
                },
                modifier = Modifier.weight(1f),
            ) { Text(if (onBreak) "Resume" else "Pause", style = MaterialTheme.typography.labelLargeEmphasized) }
            Button(
                enabled = !repo.readOnly && !ending,
                onClick = onEndShift,
                modifier = Modifier.weight(0.82f),
                colors = ButtonDefaults.buttonColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer),
            ) { Text("End", style = MaterialTheme.typography.labelLargeEmphasized) }
        }
    }
    if (!repo.readOnly) {
        Spacer(Modifier.height(Space.s))
        val coverRemaining = formatCoverRemaining(coverPaidUntilMs, nowMs = now, compact = true)
        val coverLabel = if (coverRemaining != null) "Cover $coverRemaining" else "Cover"
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            listOf("toll" to "+ Toll", "fuel" to "+ Fuel", "food" to "+ Food", "cover" to coverLabel).forEach { (catId, label) ->
                val chipInter = remember { MutableInteractionSource() }
                val isCover = catId == "cover"
                val coverActive = isCover && coverRemaining != null
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = when {
                        coverActive -> scheme.tertiaryContainer
                        isCover -> scheme.secondaryContainer
                        else -> scheme.surfaceContainerLow
                    },
                    border = if (isCover) null else BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .weight(if (isCover) 1.05f else 1f)
                        .heightIn(min = Control.primary)
                        .bakiPressSquish(chipInter)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(interactionSource = chipInter, indication = androidx.compose.foundation.LocalIndication.current) {
                            PlatformEffects.haptic(if (isCover && !coverActive) Haptic.Confirm else Haptic.Tick)
                            when (catId) {
                                "cover" -> onCoverTap()
                                "toll" -> loggingLiveToll = true
                                else -> onQuickLog(catId)
                            }
                        }
                        .semantics {
                            role = Role.Button
                            contentDescription = if (isCover) {
                                if (coverActive) "Adjust Grab cover ($coverRemaining left)" else "Start 24 hour Grab cover now"
                            } else "Quick log $catId"
                        },
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = Space.xs)) {
                        Text(
                            label,
                            color = when {
                                coverActive -> scheme.onTertiaryContainer
                                isCover -> scheme.onSecondaryContainer
                                else -> scheme.onSurface
                            },
                            maxLines = 1,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (isCover) FontWeight.Bold else FontWeight.Medium),
                        )
                    }
                }
            }
        }
    }
    }
    if (editingStart) {
        AdjustLiveStartDialog(
            currentStartMs = live.start,
            defaultSyncCover = repo.store.settings.coverAnchorMs == null,
            onDismiss = { editingStart = false },
            onSave = { newStartMs, syncCover ->
                editingStart = false
                scope.launch {
                    repo.adjustLiveStart(newStartMs, syncCoverAnchor = syncCover)
                    ActionFeedback.show(
                        if (syncCover) "Start & 24h Cover set to ${startClock(newStartMs)}"
                        else "Shift start set to ${startClock(newStartMs)}",
                    )
                }
            },
        )
    }
    if (editingDailyTarget) {
        DailyNetTargetDialog(
            currentCustomCents = repo.store.settings.dailyNetTargetCents,
            autoCents = effectiveDailyNetTargetCents(repo.store.copy(settings = repo.store.settings.copy(dailyNetTargetCents = null))),
            onDismiss = { editingDailyTarget = false },
            onSave = { target ->
                editingDailyTarget = false
                scope.launch { repo.setDailyNetTarget(target) }
            },
        )
    }
    if (loggingLiveToll) {
        LiveTollDialog(
            onDismiss = { loggingLiveToll = false },
            onPassThrough = { cents ->
                loggingLiveToll = false
                repo.addLivePassThroughToll(cents)
            },
            onPersonalExpense = { cents ->
                loggingLiveToll = false
                scope.launch {
                    val id = repo.addExpense(cents, "toll", "Personal toll", todayIso())
                    if (id != null) ActionFeedback.show("Logged personal toll RM ${rm(cents)}")
                }
            },
        )
    }
}

private class LiveRoadMotion {
    var phase by mutableFloatStateOf(0f)
    var travel by mutableFloatStateOf(0f)
}

/** One frame clock for the road rail and the cockpit sheen. */
@Composable
private fun rememberLiveRoadMotion(active: Boolean, reducedMotion: Boolean): LiveRoadMotion {
    val speed by animateFloatAsState(
        targetValue = if (active && !reducedMotion) 1f else 0f,
        animationSpec = tween(550),
        label = "roadSpeed",
    )
    val motion = remember { LiveRoadMotion() }
    LaunchedEffect(active, reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        var lastNs = 0L
        while (active || speed > 0.01f) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val dt = ((ns - lastNs).coerceAtMost(50_000_000L)) / 1_000_000_000f
                    motion.phase = (motion.phase + dt * 52f * speed) % 34f
                    motion.travel = (motion.travel + dt * 0.18f * speed) % 1f
                }
                lastNs = ns
            }
        }
    }
    return motion
}

/** A slow specular band behind the cockpit content; same live-only phase, no text movement. */
@Composable
private fun LiveCockpitSheen(
    motion: LiveRoadMotion,
    active: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        if (!active) return@Canvas
        val travel = motion.travel
        val radius = size.maxDimension * 0.34f
        val centerX = size.width + radius - travel * (size.width + radius * 2f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = 0.055f),
                    Color.White.copy(alpha = 0.018f),
                    Color.Transparent,
                ),
                center = Offset(centerX, size.height * 0.5f),
                radius = radius,
            ),
            radius = radius,
            center = Offset(centerX, size.height * 0.5f),
        )
    }
}

@Composable
private fun LiveRoadTrack(
    active: Boolean,
    motion: LiveRoadMotion,
    trailAccent: Color,
    leadAccent: Color,
    ink: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.height(28.dp)) {
        val cy = size.height * 0.5f
        val trackH = 4.dp.toPx()
        // Subtle pill background track
        drawRoundRect(
            color = trailAccent.copy(alpha = 0.16f),
            topLeft = Offset(0f, cy - trackH / 2f),
            size = Size(size.width, trackH),
            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
        )

        val leadX = size.width * 0.78f
        if (!active) {
            drawRoundRect(
                color = leadAccent.copy(alpha = 0.55f),
                topLeft = Offset(0f, cy - trackH / 2f),
                size = Size(leadX, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
            )
        } else {
            // Kinetic M3E flowing sine-wave ribbon that tapers cleanly into the exact center of the lead dot
            val amp = 4.dp.toPx()
            val waveLen = 24.dp.toPx()
            val taperIn = 10.dp.toPx()
            val taperOut = 18.dp.toPx()
            val phaseRad = (motion.phase / 34f) * (kotlin.math.PI * 2.0).toFloat()
            val wavePath = androidx.compose.ui.graphics.Path()
            val step = 3f
            var x = 0f
            while (x <= leadX) {
                val eIn = (x / taperIn).coerceIn(0f, 1f)
                val eOut = ((leadX - x) / taperOut).coerceIn(0f, 1f)
                val env = (eIn * eIn * (3f - 2f * eIn)) * (eOut * eOut * (3f - 2f * eOut))
                val y = cy + kotlin.math.sin((x / waveLen) * (kotlin.math.PI * 2.0).toFloat() - phaseRad) * amp * env
                if (x == 0f) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                x += step
            }
            wavePath.lineTo(leadX, cy)
            drawPath(
                path = wavePath,
                color = leadAccent,
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 3.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                ),
            )
        }

        // Clean M3E lead dot (sized to cleanly anchor the tapered wave end)
        drawCircle(
            color = leadAccent,
            radius = 5.5.dp.toPx(),
            center = Offset(leadX, cy),
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AdjustLiveStartDialog(
    currentStartMs: Long,
    defaultSyncCover: Boolean,
    onDismiss: () -> Unit,
    onSave: (Long, Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val now = remember { nowMillis() }
    var clockText by remember(currentStartMs) { mutableStateOf(startClock(currentStartMs)) }
    var syncCover by remember { mutableStateOf(defaultSyncCover) }

    BakiAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust shift start") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(
                    "Started late in Baki? Nudge the start time back so your worked hours and hourly rate stay accurate.",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    listOf(
                        "−15m" to 15L,
                        "−30m" to 30L,
                        "−45m" to 45L,
                        "−1h" to 60L,
                    ).forEach { (label, mins) ->
                        FilledTonalButton(
                            onClick = {
                                PlatformEffects.haptic(Haptic.SegmentTick)
                                onSave(currentStartMs - mins * 60_000L, syncCover)
                            },
                            contentPadding = PaddingValues(horizontal = Space.m, vertical = Space.xs),
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
                OutlinedTextField(
                    value = clockText,
                    onValueChange = { clockText = it.take(5) },
                    label = { Text("Or exact start time (HH:mm)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { syncCover = !syncCover }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Also anchor 24h Grab Cover here", color = scheme.onSurface, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                        Text("Matches when Grab Driver deducted daily insurance", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    }
                    BakiSwitch(checked = syncCover, onCheckedChange = { syncCover = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val resolved = resolveCoverAnchorMs(clockText, now) ?: return@TextButton
                    PlatformEffects.haptic(Haptic.Confirm)
                    onSave(resolved, syncCover)
                },
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun DailyNetTargetDialog(
    currentCustomCents: Long?,
    autoCents: Long,
    onDismiss: () -> Unit,
    onSave: (Long?) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var digits by remember(currentCustomCents) { mutableStateOf(currentCustomCents?.toString().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Daily net take-home goal", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(
                    "Stage 2 of your live shift & Android 17 status bar tracks progress toward this net target after break-even. Auto is RM ${rmCompact(autoCents)}.",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    listOf(10_000L to "RM 100", 15_000L to "RM 150", 20_000L to "RM 200").forEach { (preset, label) ->
                        FilledTonalButton(
                            onClick = {
                                PlatformEffects.haptic(Haptic.Tick)
                                digits = preset.toString()
                            },
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
                val targetCents = centsFromDigits(digits)
                CentsField(
                    digits = digits,
                    onDigitsChange = { digits = it },
                    label = "Custom daily net target (RM)",
                    isError = digits.isNotEmpty() && targetCents <= 0L,
                    supportingText = if (digits.isNotEmpty() && targetCents <= 0L) "Enter an amount above RM 0.00" else null,
                )
            }
        },
        confirmButton = {
            val targetCents = centsFromDigits(digits)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                TextButton(onClick = {
                    PlatformEffects.haptic(Haptic.Confirm)
                    onSave(null)
                }) { Text("Use Auto") }
                TextButton(
                    enabled = targetCents > 0L,
                    onClick = {
                        if (targetCents > 0L) {
                            PlatformEffects.haptic(Haptic.Confirm)
                            onSave(targetCents)
                        }
                    },
                ) { Text("Save") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun LiveTollDialog(
    onDismiss: () -> Unit,
    onPassThrough: (Long) -> Unit,
    onPersonalExpense: (Long) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var digits by remember { mutableStateOf("") }
    var passThrough by remember { mutableStateOf(true) }
    val cents = centsFromDigits(digits)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log toll", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                CentsField(
                    digits = digits,
                    onDigitsChange = { digits = it },
                    label = "Toll amount (RM)",
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    listOf(250L to "2.50", 350L to "3.50", 500L to "5.00").forEach { (amt, lbl) ->
                        FilledTonalButton(
                            onClick = {
                                PlatformEffects.haptic(Haptic.Tick)
                                digits = amt.toString()
                            },
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f),
                        ) { Text("RM $lbl", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)) }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { passThrough = !passThrough }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Grab pass-through (reimbursed)", color = scheme.onSurface, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                        Text("Pre-fills shift wrap-up without deducting from net", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    }
                    BakiSwitch(checked = passThrough, onCheckedChange = { passThrough = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = cents > 0L,
                onClick = {
                    if (cents > 0L) {
                        if (passThrough) onPassThrough(cents) else onPersonalExpense(cents)
                    }
                },
            ) { Text(if (passThrough) "Add pass-through" else "Log expense") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun LiveMetric(label: String, value: String, tint: Color) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, color = tint, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold))
    }
}

