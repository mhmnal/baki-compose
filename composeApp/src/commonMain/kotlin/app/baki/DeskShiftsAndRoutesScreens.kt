package app.baki

import kotlin.math.roundToInt
import kotlin.math.roundToLong
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.focusable
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch

@Composable
internal fun DeskShifts(
    repo: BakiRepo,
    month: String,
    nav: DeskNavigator,
    initialShiftId: String? = null,
    onShiftSelected: (String) -> Unit = {},
) {
    val store = repo.store
    val scheme = MaterialTheme.colorScheme
    val reduceMotion = LocalReducedMotion.current
    val shifts = remember(store, month) {
        store.shifts.filter { it.date.startsWith(month) }.sortedByDescending { "${it.date} ${it.start}" }
    }
    var selectedId by remember(month) { mutableStateOf(initialShiftId ?: shifts.firstOrNull()?.id) }
    LaunchedEffect(initialShiftId, shifts) {
        if (initialShiftId != null && shifts.any { it.id == initialShiftId }) selectedId = initialShiftId
    }
    val selected = shifts.firstOrNull { it.id == selectedId } ?: shifts.firstOrNull()
    LaunchedEffect(selected?.id) { selected?.id?.let(onShiftSelected) }

    if (shifts.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(horizontal = Space.xl, vertical = Space.m)) {
            DeskEmpty("No shifts this month", "Shifts recorded on the phone will appear here.")
        }
        return
    }

    Row(Modifier.fillMaxSize().padding(horizontal = Space.xl, vertical = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.l)) {
        Column(Modifier.widthIn(min = 380.dp, max = 520.dp).weight(1f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "/ 01  SHIFTS",
                    color = scheme.primary,
                    fontFamily = LocalBakiMono.current,
                    letterSpacing = 1.4.sp,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
                Spacer(Modifier.weight(1f))
                Text("${shifts.size} shifts · ${"%.1f".format(shifts.sumOf { it.hours })}h", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"))
            }
            Spacer(Modifier.height(Space.s))
            Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant))
            Spacer(Modifier.height(Space.s))
            val floorRate = store.settings.profit.targetRate
            val chronoShifts = remember(shifts) { shifts.asReversed() }
            DeskShiftYieldStrip(
                store = store,
                shifts = chronoShifts,
                selectedId = selected?.id,
                floorRate = floorRate,
                onSelect = { selectedId = it },
            )
            Spacer(Modifier.height(Space.xs))
            LazyColumn(Modifier.fillMaxSize()) {
                val weeks = shifts.groupBy { weekStartOf(it.date) }.toList().sortedByDescending { it.first }
                weeks.forEach { (week, weekShifts) ->
                    item(key = "head-$week") {
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { nav.openAudit(week) }
                                .padding(top = Space.m, bottom = Space.xs),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Text(
                                "WEEK OF ${prettyDateShort(week).uppercase()} →",
                                color = scheme.primary,
                                fontFamily = LocalBakiMono.current,
                                letterSpacing = 1.1.sp,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${weekShifts.size} shifts · ${"%.1f".format(weekShifts.sumOf { it.hours })}h · ${"%.0f".format(weekShifts.sumOf { shiftKm(it, store.settings.profit) })} km",
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                        DeskTableHead("DATE" to 1.1f, "START" to 0.8f, "HOURS" to 0.7f, "KM" to 0.7f, "NET" to 1f)
                    }
                    items(weekShifts, key = { it.id }) { sh ->
                        val metrics = operatingMetrics(store, sh)
                        DeskTableRow(
                            listOf(
                                shortDate(sh.date) to 1.1f,
                                sh.start to 0.8f,
                                "%.1f".format(sh.hours) to 0.7f,
                                "%.0f".format(metrics.km) to 0.7f,
                                "RM ${rm(metrics.net)}" to 1f,
                            ),
                            colors = listOf(scheme.onSurfaceVariant, scheme.onSurfaceVariant, scheme.onSurface, scheme.onSurfaceVariant, if (metrics.net < 0) scheme.error else scheme.onSurface),
                            alignments = listOf(TextAlign.Start, TextAlign.Start, TextAlign.End, TextAlign.End, TextAlign.End),
                            selected = sh.id == selected?.id,
                            onClick = { selectedId = sh.id },
                        )
                    }
                    item(key = "space-$week") { Spacer(Modifier.height(Space.s)) }
                }
            }
        }
        if (selected != null) {
            AnimatedContent(
                targetState = selected,
                transitionSpec = {
                    if (reduceMotion) EnterTransition.None togetherWith ExitTransition.None
                    else fadeIn(tween(BakiMotion.TabFadeMs)) togetherWith fadeOut(tween(110))
                },
                modifier = Modifier.weight(1.3f).fillMaxHeight(),
                label = "desk-shift-detail",
            ) { sh ->
                DeskShiftDetail(repo, sh, nav, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun DeskShiftYieldStrip(
    store: Store,
    shifts: List<Shift>,
    selectedId: String?,
    floorRate: Double,
    onSelect: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val rates = remember(store, shifts) {
        shifts.map { sh -> sh.id to (operatingMetrics(store, sh).netHr ?: 0.0) }
    }
    val belowCount = rates.count { it.second < floorRate }
    val maxRate = maxOf(floorRate * 1.25, rates.maxOfOrNull { it.second } ?: floorRate, 1.0)
    Surface(shape = MaterialTheme.shapes.large, color = scheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "YIELD VS FLOOR",
                    color = scheme.onSurfaceVariant,
                    fontFamily = LocalBakiMono.current,
                    style = MaterialTheme.typography.labelSmall,
                )
                Text(
                    "Floor RM ${"%.0f".format(floorRate)}/hr · ${if (belowCount == 0) "all above" else "$belowCount below"}",
                    color = if (belowCount > 0) scheme.secondary else scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                )
            }
            Canvas(
                Modifier.fillMaxWidth()
                    .height(56.dp)
                    .pointerInput(rates) {
                        detectTapGestures { offset ->
                            if (rates.isNotEmpty() && size.width > 0) {
                                val idx = ((offset.x / size.width) * rates.size).toInt().coerceIn(0, rates.lastIndex)
                                onSelect(rates[idx].first)
                            }
                        }
                    },
            ) {
                val count = rates.size.coerceAtLeast(1)
                val slotW = size.width / count
                val barW = (slotW * 0.52f).coerceAtMost(28.dp.toPx())
                val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                val topPad = 4.dp.toPx()
                val baseY = size.height - 4.dp.toPx()
                val span = (baseY - topPad).coerceAtLeast(1f)
                val floorY = baseY - ((floorRate / maxRate).toFloat().coerceIn(0f, 1f) * span)
                drawLine(scheme.secondary.copy(alpha = 0.55f), Offset(0f, floorY), Offset(size.width, floorY), 1.dp.toPx())
                rates.forEachIndexed { i, (id, rate) ->
                    val frac = (rate / maxRate).toFloat().coerceIn(0.05f, 1f)
                    val h = (frac * span).coerceAtLeast(3.dp.toPx())
                    val x = i * slotW + (slotW - barW) / 2f
                    val baseColor = if (rate >= floorRate) scheme.primary else scheme.secondary
                    val color = if (id == selectedId) baseColor else baseColor.copy(alpha = 0.72f)
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, baseY - h),
                        size = Size(barW, h),
                        cornerRadius = radius,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeskShiftDetail(repo: BakiRepo, shift: Shift, nav: DeskNavigator, modifier: Modifier) {
    val store = repo.store
    val scheme = MaterialTheme.colorScheme
    val metrics = remember(store, shift) { operatingMetrics(store, shift) }
    var route by remember(shift.id) { mutableStateOf<ShiftRoute?>(null) }
    LaunchedEffect(shift.id) { route = runCatching { RouteStore.route(shift.id) }.getOrNull() }
    val scroll = androidx.compose.runtime.key(shift.id) { rememberScrollState() }
    val bandTone = when {
        metrics.net < 0 -> StampTone.Alert
        metrics.band.equals("below", ignoreCase = true) || metrics.band.equals("low", ignoreCase = true) -> StampTone.Outline
        else -> StampTone.Lime
    }

    Column(modifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(Space.m)) {
        DeskCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                DeskLabel("NET · ${prettyDate(shift.date)}")
                Spacer(Modifier.weight(1f))
                BakiStamp(metrics.band.uppercase(), tone = bandTone)
            }
            Spacer(Modifier.height(Space.xs))
            DeskMoney("RM ${rm(metrics.net)}", if (metrics.net < 0) scheme.error else scheme.onSurface, MaterialTheme.typography.displayLarge)
            Spacer(Modifier.height(Space.m))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
                DeskMetric("HOURS", "%.1f".format(shift.hours))
                DeskMetric("KM", "%.1f".format(metrics.km))
                DeskMetric("GROSS", "RM ${rm(shift.gross)}")
                DeskMetric("RM / H", "RM ${rm(if (shift.hours > 0) metrics.net / shift.hours else 0.0)}")
            }
            Spacer(Modifier.height(Space.s))
            Text("Started ${shift.start}", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        val overhead = remember(store, shift.date) { overheadPerHour(store, shift.date.take(7)) * shift.hours }
        val totalGrossRm = (shift.gross + shift.incentive) / 100.0
        fun pctLabel(rmVal: Double): String = if (totalGrossRm > 0.01) " (${((rmVal / totalGrossRm) * 100.0).roundToLong()}%)" else ""
        DeskCard(Modifier.fillMaxWidth()) {
            DeskLabel("COST WATERFALL")
            Spacer(Modifier.height(Space.s))
            if (totalGrossRm > 0.01) {
                val denom = totalGrossRm.coerceAtLeast(0.01)
                val segments = listOf(
                    (metrics.net.coerceAtLeast(0.0) / denom).toFloat() to scheme.primary,
                    (metrics.fuel.coerceAtLeast(0.0) / denom).toFloat() to scheme.tertiary,
                    (metrics.wear.coerceAtLeast(0.0) / denom).toFloat() to scheme.secondary,
                    ((metrics.grabFee + metrics.extraCost + overhead).coerceAtLeast(0.0) / denom).toFloat() to scheme.outline,
                )
                Row(
                    Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(scheme.surfaceContainerHigh),
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    segments.filter { it.first > 0.01f }.forEach { (w, c) ->
                        Box(Modifier.weight(w).fillMaxHeight().background(c))
                    }
                }
                Spacer(Modifier.height(Space.xs))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(
                        "Net" to scheme.primary,
                        "Fuel" to scheme.tertiary,
                        "Wear" to scheme.secondary,
                        "Cover" to scheme.outline,
                    ).forEach { (label, color) ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Space.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                            Text(label, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Spacer(Modifier.height(Space.s))
            }
            DeskAuditLine("Gross", "RM ${rm(shift.gross)}")
            if (shift.incentive > 0L) DeskAuditLine("Incentive", "+RM ${rm(shift.incentive)}")
            DeskAuditLine("Fuel est.", "−RM ${rm(metrics.fuel)}${pctLabel(metrics.fuel)}")
            DeskAuditLine("Wear est.", "−RM ${rm(metrics.wear)}${pctLabel(metrics.wear)}")
            DeskAuditLine("Grab cover", "−RM ${rm(metrics.grabFee)}${pctLabel(metrics.grabFee)}")
            if (shift.extra > 0L) {
                DeskAuditLine(
                    if (shift.reimbursedTolls) "Tolls (reimbursed)" else "Tolls",
                    if (shift.reimbursedTolls) "RM ${rm(shift.extra)}" else "−RM ${rm(metrics.extraCost)}${pctLabel(metrics.extraCost)}",
                )
            }
            if (overhead > 0.005) DeskAuditLine("Fixed overhead", "−RM ${rm(overhead)}${pctLabel(overhead)}")
            HorizontalDivider(color = scheme.outlineVariant, modifier = Modifier.padding(vertical = Space.xs))
            DeskAuditLine("Operating net", "RM ${rm(metrics.net)}${pctLabel(metrics.net)}")
        }
        DeskCard(Modifier.fillMaxWidth()) {
            DeskLabel("PAYOUTS")
            Spacer(Modifier.height(Space.s))
            if (shift.payouts.isEmpty()) {
                Text("No payout breakdown recorded for this shift.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            } else {
                shift.payouts.forEachIndexed { index, payout ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Text(clockOf(payout.at), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.weight(1f))
                        Text("RM ${rm(payout.c)}", color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold))
                    }
                    if (index < shift.payouts.lastIndex) HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }
        if (route != null && route!!.points.size >= 2) {
            DeskCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    DeskLabel("ROUTE")
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { nav.openRoute(shift.date.take(7), shift.date, shift.id) }) {
                        Text("Open in Routes →", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }
                }
                Spacer(Modifier.height(Space.xs))
                RouteMap(
                    routes = listOf(MapRoute(route!!, scheme.tertiary, "Shift ${shift.start}")),
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Routes
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DeskRoutes(
    repo: BakiRepo,
    month: String,
    nav: DeskNavigator,
    initialShiftId: String? = null,
    onRouteSelected: (String) -> Unit = {},
) {
    val store = repo.store
    val scheme = MaterialTheme.colorScheme
    val reduceMotion = LocalReducedMotion.current
    val shifts = remember(store, month) {
        store.shifts.filter { it.date.startsWith(month) }.sortedByDescending { "${it.date} ${it.start}" }
    }
    var routes by remember(month) { mutableStateOf<Map<String, ShiftRoute>>(emptyMap()) }
    var selectedId by remember(month) { mutableStateOf<String?>(initialShiftId) }
    var loading by remember(month) { mutableStateOf(true) }
    var dayOverlay by remember { mutableStateOf(false) }
    var speedHeat by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    var scrubFraction by remember(selectedId) { mutableStateOf<Float?>(null) }
    var playing by remember(selectedId) { mutableStateOf(false) }
    var replaySpeed by remember { mutableStateOf(4) }
    var zoomScale by remember(selectedId) { mutableStateOf(1f) }
    var panOffset by remember(selectedId) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(initialShiftId, shifts) {
        if (initialShiftId != null && shifts.any { it.id == initialShiftId }) {
            selectedId = initialShiftId
        }
    }

    LaunchedEffect(month, shifts, reload) {
        val found = mutableMapOf<String, ShiftRoute>()
        shifts.forEach { sh ->
            RouteStore.route(sh.id)?.takeIf { it.points.size >= 2 }?.let { found[sh.id] = it }
        }
        routes = found
        if (selectedId == null || (selectedId !in found && shifts.none { it.id == selectedId })) {
            selectedId = found.keys.firstOrNull() ?: shifts.firstOrNull()?.id
        }
    }

    LaunchedEffect(month, reload) {
        loading = true
        runCatching { repo.pullRoutes("$month-01") }
        val found = mutableMapOf<String, ShiftRoute>()
        shifts.forEach { sh ->
            RouteStore.route(sh.id)?.takeIf { it.points.size >= 2 }?.let { found[sh.id] = it }
        }
        routes = found
        loading = false
        if (selectedId == null || (selectedId !in found && shifts.none { it.id == selectedId })) {
            selectedId = found.keys.firstOrNull() ?: shifts.firstOrNull()?.id
        }
    }

    LaunchedEffect(playing, replaySpeed, selectedId, reduceMotion) {
        if (!playing) return@LaunchedEffect
        var pos = scrubFraction ?: 0f
        if (pos >= 0.999f) pos = 0f
        while (playing) {
            val step = if (reduceMotion) 0.05f else 0.004f * replaySpeed
            val waitMs = if (reduceMotion) 280L else 50L
            pos = (pos + step).coerceAtMost(1f)
            scrubFraction = pos
            if (pos >= 1f) {
                playing = false
                break
            }
            kotlinx.coroutines.delay(waitMs)
        }
    }

    val selectedShift = shifts.firstOrNull { it.id == selectedId }
    val selectedRoute = selectedId?.let { routes[it] }
    LaunchedEffect(selectedId) { selectedId?.let(onRouteSelected) }

    Row(Modifier.fillMaxSize().padding(horizontal = Space.xl, vertical = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        Surface(Modifier.width(340.dp).fillMaxHeight(), shape = MaterialTheme.shapes.extraLarge, color = scheme.surfaceContainerLow) {
            Column(Modifier.fillMaxSize().padding(Space.m)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DeskLabel("DRIVES · ${routes.size}/${shifts.size}")
                    Spacer(Modifier.weight(1f))
                    if (loading) {
                        LoadingIndicator(modifier = Modifier.size(16.dp), color = scheme.primary)
                        Spacer(Modifier.width(Space.xs))
                    }
                    TextButton(onClick = { reload++ }, enabled = !loading) {
                        Text(if (loading) "Pulling…" else "Pull", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    }
                }
                Spacer(Modifier.height(Space.xs))
                if (shifts.isEmpty()) {
                    Text("No shifts this month.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        items(shifts, key = { it.id }) { sh ->
                            val hasRoute = routes.containsKey(sh.id)
                            val active = sh.id == selectedId
                            Row(
                                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
                                    .background(if (active) scheme.primaryContainer else Color.Transparent)
                                    .clickable { selectedId = sh.id }
                                    .padding(horizontal = Space.m, vertical = Space.s),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(prettyDate(sh.date), color = if (active) scheme.onPrimaryContainer else scheme.onSurface, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                                    Text("${sh.start} · ${"%.0f".format(shiftKm(sh, store.settings.profit))} km", color = if (active) scheme.onPrimaryContainer.copy(alpha = 0.78f) else scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                }
                                Text(
                                    if (hasRoute) "route" else "—",
                                    color = when {
                                        active -> scheme.onPrimaryContainer
                                        hasRoute -> scheme.tertiary
                                        else -> scheme.onSurfaceVariant
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }
                }
            }
        }
        Surface(Modifier.weight(1f).fillMaxHeight(), shape = MaterialTheme.shapes.extraLarge, color = scheme.surfaceContainerLow) {
            if (selectedShift == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Choose a shift to review its drive.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                }
            } else if (selectedRoute == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(Space.xl)) {
                        DeskLabel("NO ROUTE")
                        Spacer(Modifier.height(Space.s))
                        Text("${prettyDate(selectedShift.date)} · ${selectedShift.start}", color = scheme.onSurface, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Spacer(Modifier.height(Space.xs))
                        Text("Location may have been off, or the route has not been pulled yet.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                val pts = selectedRoute.points
                val avgKmh = remember(pts) { pts.map { it.speed * 3.6 }.takeIf { it.isNotEmpty() }?.average() ?: 0.0 }
                val maxKmh = remember(pts) { pts.maxOfOrNull { it.speed * 3.6 } ?: 0.0 }
                val movingPct = remember(pts) {
                    if (pts.isEmpty()) 0 else (pts.count { it.speed * 3.6 >= 5.0 } * 100) / pts.size
                }
                Column(Modifier.fillMaxSize().padding(Space.m)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            DeskLabel("ROUTE REVIEW")
                            Text(
                                prettyDate(selectedShift.date) + " · " + selectedShift.start,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                        Spacer(Modifier.width(Space.m))
                        DeskMetric("GPS TRACE", "%.1f km".format(routeMetres(pts) / 1000.0))
                        Spacer(Modifier.width(Space.l))
                        val speedReady = maxKmh >= 0.5
                        DeskMetric("AVG / MAX", if (speedReady) "${"%.0f".format(avgKmh)} / ${"%.0f".format(maxKmh)} km/h" else "—")
                        Spacer(Modifier.width(Space.l))
                        DeskMetric("MOVING", if (speedReady) "$movingPct%" else "—")
                        Spacer(Modifier.width(Space.l))
                        DeskMetric("TIME", "%.1f h".format(selectedShift.hours))
                    }
                    Spacer(Modifier.height(Space.s))
                    val dayShifts = remember(shifts, selectedShift.date) {
                        shifts.filter { it.date == selectedShift.date }
                    }
                    val overlayRoutes = remember(
                        dayOverlay, dayShifts, routes, selectedShift, selectedRoute,
                        scheme.tertiary, scheme.primary, scheme.secondary,
                    ) {
                        if (!dayOverlay) {
                            listOf(MapRoute(selectedRoute, scheme.tertiary, "Shift ${selectedShift.start}"))
                        } else {
                            val palette = listOf(scheme.tertiary, scheme.primary, scheme.secondary)
                            dayShifts.mapIndexedNotNull { idx, sh ->
                                routes[sh.id]?.let { r -> MapRoute(r, palette[idx % palette.size], "Shift ${sh.start}") }
                            }.ifEmpty { listOf(MapRoute(selectedRoute, scheme.tertiary, "Shift ${selectedShift.start}")) }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        DeskFilter("Speed heat", speedHeat) { speedHeat = !speedHeat }
                        if (dayShifts.size > 1) {
                            DeskFilter("Day overlay (${dayShifts.size})", dayOverlay) { dayOverlay = !dayOverlay }
                        }
                        if (zoomScale > 1.02f || panOffset != Offset.Zero) {
                            TextButton(onClick = { zoomScale = 1f; panOffset = Offset.Zero }) {
                                Text("Fit", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = {
                            val fileName = "baki-${selectedShift.date}-${selectedShift.start.replace(":", "")}.gpx"
                            PlatformEffects.exportFile(
                                fileName,
                                "application/gpx+xml",
                                exportGpx(selectedShift.date, listOf(selectedRoute)),
                            )
                            nav.toast("Exported $fileName")
                        }) { Text("Export GPX", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)) }
                    }
                    if (dayOverlay && overlayRoutes.size > 1) {
                        Row(
                            Modifier.padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(Space.m),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            overlayRoutes.forEach { mr ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(mr.color))
                                    Text(mr.label, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(Space.xs))
                    RouteMap(
                        routes = overlayRoutes,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        interactive = true,
                        speedHeat = speedHeat,
                        activeFraction = scrubFraction,
                        zoomScale = zoomScale,
                        panOffset = panOffset,
                        onZoomPanChange = { s, p -> zoomScale = s; panOffset = p },
                    )
                    Spacer(Modifier.height(Space.s))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        DeskFilter(if (playing) "Pause" else "Replay", playing) {
                            playing = !playing
                            if (playing && scrubFraction == null) scrubFraction = 0f
                        }
                        DeskSegmentedGroup(
                            options = listOf("1" to "1x", "4" to "4x", "16" to "16x"),
                            selectedKey = replaySpeed.toString(),
                            onSelect = { replaySpeed = it.toInt() },
                        )
                        Slider(
                            value = scrubFraction ?: 0f,
                            onValueChange = { playing = false; scrubFraction = it },
                            colors = SliderDefaults.colors(
                                thumbColor = scheme.primary,
                                activeTrackColor = scheme.primary,
                                inactiveTrackColor = scheme.surfaceContainerHigh,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        val activePt = scrubFraction?.let { frac ->
                            pts.getOrNull((frac.coerceIn(0f, 1f) * (pts.size - 1)).roundToInt())
                        }
                        Text(
                            if (activePt != null) "${clockOf(activePt.t)} · ${"%.0f".format(activePt.speed * 3.6)} km/h"
                            else "Drag map to pan · scroll to zoom",
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Compare / Year
// ---------------------------------------------------------------------------

@Composable
internal fun DeskCompare(repo: BakiRepo, month: String, embedded: Boolean = false) {
    val store = repo.store
    val scheme = MaterialTheme.colorScheme
    var a by remember(month) { mutableStateOf(month) }
    var b by remember(month) { mutableStateOf(addDays("$month-01", -1).take(7)) }
    val rows = remember(store, a, b) { compareMonths(store, a, b) }
    val totalsA = remember(store, a) { monthTotals(store, a) }
    val totalsB = remember(store, b) { monthTotals(store, b) }
    val opA = remember(store, a) { store.shifts.filter { it.date.startsWith(a) }.sumOf { cents(operatingMetrics(store, it).net) } }
    val opB = remember(store, b) { store.shifts.filter { it.date.startsWith(b) }.sumOf { cents(operatingMetrics(store, it).net) } }
    val netDelta = totalsA.net - totalsB.net
    val opDelta = opA - opB
    val catDeltas = remember(store, a, b) {
        val mapA = expensesByCategory(store, a).toMap()
        val mapB = expensesByCategory(store, b).toMap()
        (mapA.keys + mapB.keys).distinct().map { id ->
            val ca = mapA[id] ?: 0L
            val cb = mapB[id] ?: 0L
            listOf(id, categoryLabel(store, id), ca, cb)
        }.sortedByDescending { kotlin.math.max(it[2] as Long, it[3] as Long) }.take(6)
    }
    Box(
        Modifier.fillMaxSize().padding(horizontal = if (embedded) 0.dp else Space.xl, vertical = if (embedded) 0.dp else Space.s),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = 960.dp).fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(
                    "/ 01  COMPARE",
                    color = scheme.primary,
                    fontFamily = LocalBakiMono.current,
                    letterSpacing = 1.4.sp,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
                Spacer(Modifier.weight(1f))
                val yoyMonth = (a.take(4).toIntOrNull()?.minus(1)?.toString() ?: a.take(4)) + a.drop(4)
                DeskSegmentedGroup(
                    options = listOf("mom" to "MoM", "yoy" to "YoY"),
                    selectedKey = if (b == yoyMonth) "yoy" else "mom",
                    onSelect = { b = if (it == "yoy") yoyMonth else addDays("$a-01", -1).take(7) },
                )
                TextButton(onClick = { val tmp = a; a = b; b = tmp }) {
                    Text("Swap A ↔ B", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                }
            }
            Spacer(Modifier.height(Space.s))
            Row(verticalAlignment = Alignment.Bottom) {
                Column {
                    Text("/ PERIOD A", color = scheme.onSurfaceVariant, fontFamily = LocalBakiMono.current, letterSpacing = 1.1.sp, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    DeskMonthStepper(a, { a = it }, compact = true)
                }
                Spacer(Modifier.weight(1f))
                Text("VERSUS", color = scheme.onSurfaceVariant, fontFamily = LocalBakiMono.current, letterSpacing = 1.4.sp, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text("/ PERIOD B", color = scheme.onSurfaceVariant, fontFamily = LocalBakiMono.current, letterSpacing = 1.1.sp, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    DeskMonthStepper(b, { b = it }, compact = true)
                }
            }
            Spacer(Modifier.height(Space.m))
            Surface(
                shape = MaterialTheme.shapes.small,
                color = scheme.surfaceContainerLow,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                ) {
                    BakiStamp(
                        when {
                            netDelta > 0L -> "AHEAD"
                            netDelta < 0L -> "BEHIND"
                            else -> "EVEN"
                        },
                        tone = if (netDelta > 0L) StampTone.Lime else StampTone.Outline,
                    )
                    val netSign = if (netDelta >= 0L) "+" else "−"
                    val opSign = if (opDelta >= 0L) "+" else "−"
                    Text(
                        "${monthLabel(a)} vs ${monthLabel(b)}: ${netSign}RM ${rm(kotlin.math.abs(netDelta))} recorded · ${opSign}RM ${rm(kotlin.math.abs(opDelta))} operating",
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
            Spacer(Modifier.height(Space.m))
            Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant))
            val colA = monthLabel(a).uppercase()
            val colB = monthLabel(b).uppercase()
            DeskTableHead("METRIC" to 1.2f, colA to 1f, colB to 1f, "CHANGE" to 0.8f, rightAlignedCols = setOf(colA, colB))
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                items(rows, key = { it.label }) { row ->
                    DeskTableRow(
                        listOf(row.label to 1.2f, row.a to 1f, row.b to 1f, (row.changeLabel ?: "—") to 0.8f),
                        colors = listOf(
                            scheme.onSurface, scheme.onSurface, scheme.onSurface,
                            when (row.good) { true -> scheme.tertiary; false -> scheme.error; null -> scheme.onSurfaceVariant },
                        ),
                        alignments = listOf(TextAlign.Start, TextAlign.End, TextAlign.End, TextAlign.End),
                    )
                }
                if (catDeltas.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(Space.l))
                        Text(
                            "/ 02  CATEGORY SPEND DELTA",
                            color = scheme.primary,
                            fontFamily = LocalBakiMono.current,
                            letterSpacing = 1.4.sp,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                        Spacer(Modifier.height(Space.xs))
                        DeskTableHead("CATEGORY" to 1.2f, colA to 1f, colB to 1f, "DELTA" to 0.8f, rightAlignedCols = setOf(colA, colB, "DELTA"))
                    }
                    val maxCat = catDeltas.maxOfOrNull { kotlin.math.max(it[2] as Long, it[3] as Long) }?.coerceAtLeast(1L) ?: 1L
                    items(catDeltas, key = { "cat-${it[0]}" }) { row ->
                        val label = row[1] as String
                        val ca = row[2] as Long
                        val cb = row[3] as Long
                        val diff = ca - cb
                        val deltaStr = when {
                            diff == 0L -> "—"
                            diff > 0L -> "+RM ${rm(diff)}"
                            else -> "−RM ${rm(-diff)}"
                        }
                        DeskTableRow(
                            listOf(label to 1.2f, "RM ${rm(ca)}" to 1f, "RM ${rm(cb)}" to 1f, deltaStr to 0.8f),
                            colors = listOf(
                                scheme.onSurface, scheme.onSurface, scheme.onSurface,
                                if (diff > 0L) scheme.secondary else if (diff < 0L) scheme.tertiary else scheme.onSurfaceVariant,
                            ),
                            alignments = listOf(TextAlign.Start, TextAlign.End, TextAlign.End, TextAlign.End),
                        )
                        val fracA = (ca.toFloat() / maxCat).coerceIn(0f, 1f)
                        val fracB = (cb.toFloat() / maxCat).coerceIn(0f, 1f)
                        Column(
                            Modifier.fillMaxWidth(0.55f).padding(bottom = Space.xs),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(scheme.surfaceContainerHigh)) {
                                if (fracA > 0f) Box(Modifier.fillMaxWidth(fracA).fillMaxHeight().clip(CircleShape).background(scheme.primary))
                            }
                            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(scheme.surfaceContainerHigh)) {
                                if (fracB > 0f) Box(Modifier.fillMaxWidth(fracB).fillMaxHeight().clip(CircleShape).background(scheme.outline.copy(alpha = 0.45f)))
                            }
                        }
                    }
                }
            }
        }
    }
}

