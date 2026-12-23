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


// ---------------------------------------------------------------------------
// Shared desk primitives
// ---------------------------------------------------------------------------

@Composable
internal fun DeskCard(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.medium,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(Space.l), content = content)
    }
}

@Composable
internal fun DeskLabel(text: String, color: Color? = null) {
    Text(
        if (text.startsWith("/")) text else "/ $text",
        color = color ?: MaterialTheme.colorScheme.onSurfaceVariant,
        letterSpacing = 1.3.sp,
        fontFamily = LocalBakiMono.current,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
    )
}

@Composable
internal fun DeskMetric(label: String, value: String, tint: Color = MaterialTheme.colorScheme.onSurface) {
    Column {
        Text(
            label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = LocalBakiMono.current,
            letterSpacing = 1.1.sp,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            color = tint,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = archivoVariableFontFamily(700, 90f),
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

@Composable
internal fun DeskMoney(
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.displayMedium,
) {
    Text(
        text,
        color = color,
        style = style.copy(
            fontFamily = archivoVariableFontFamily(850, 82f),
            fontFeatureSettings = "tnum",
            fontWeight = FontWeight.Black,
        ),
        maxLines = 1,
    )
}

@Composable
internal fun DeskEmpty(title: String, body: String) {
    DeskCard(Modifier.fillMaxWidth()) {
        Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(Space.xs))
        Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun DeskTableHead(
    vararg cells: Pair<String, Float>,
    rightAlignedCols: Set<String> = emptySet(),
    activeSort: String? = null,
    sortAsc: Boolean = false,
    sortableCols: Set<String> = emptySet(),
    onSort: ((String) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val rightAligned = setOf("AMOUNT", "RUNNING", "HOURS", "KM", "GROSS", "NET", "CHANGE") + rightAlignedCols
    Row(Modifier.fillMaxWidth().padding(vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
        cells.forEach { (label, weight) ->
            val isRight = label in rightAligned
            val isSortable = onSort != null && label in sortableCols
            val isActive = activeSort == label
            val text = if (isActive) "$label ${if (sortAsc) "▲" else "▼"}" else label
            Text(
                text,
                color = if (isActive) scheme.primary else scheme.onSurfaceVariant,
                letterSpacing = 0.9.sp,
                fontFamily = LocalBakiMono.current,
                textAlign = if (isRight) TextAlign.End else TextAlign.Start,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier
                    .weight(weight)
                    .then(if (isSortable) Modifier.clip(MaterialTheme.shapes.small).clickable { onSort?.invoke(label) }.padding(vertical = 2.dp) else Modifier),
            )
        }
    }
    HorizontalDivider(color = scheme.outlineVariant)
}

@Composable
internal fun DeskTableRow(
    values: List<Pair<String, Float>>,
    colors: List<Color> = emptyList(),
    alignments: List<TextAlign> = emptyList(),
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val reduceMotion = LocalReducedMotion.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val base = if (selected) scheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent
    val hover = scheme.onSurface.copy(alpha = 0.045f)
    val background by animateColorAsState(
        targetValue = if (hovered && !selected) hover else base,
        animationSpec = if (reduceMotion) tween(0) else tween(120),
        label = "desk-row-hover",
    )
    Row(
        Modifier.fillMaxWidth()
            .background(background)
            .hoverable(interaction)
            .then(
                if (onClick != null) Modifier
                    .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                    .focusable(interactionSource = interaction)
                    .onFocusChanged { focused = it.isFocused }
                    .drawBehind { if (focused) drawRect(color = scheme.primary, style = Stroke(1.dp.toPx())) }
                else Modifier,
            )
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        values.forEachIndexed { index, (value, weight) ->
            Text(
                value,
                color = colors.getOrNull(index) ?: scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = alignments.getOrNull(index) ?: TextAlign.Start,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.weight(weight),
            )
        }
    }
    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
}

// ---------------------------------------------------------------------------
// Overview
// ---------------------------------------------------------------------------

@Composable
internal fun DeskOverview(repo: BakiRepo, month: String, nav: DeskNavigator, sync: DeskSyncState) {
    val store = repo.store
    val scheme = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val t = remember(store, month) { monthTotals(store, month) }
    val shifts = remember(store, month) { store.shifts.filter { it.date.startsWith(month) } }
    val entries = remember(store, month) {
        store.entries.filter { it.date.startsWith(month) }
            .sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.loggedAt })
            .take(5)
    }
    val days = remember(store, month) { monthDays(store, month) }
    val hours = shifts.sumOf { it.hours }
    val km = shifts.sumOf { shiftKm(it, store.settings.profit) }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.l),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = Space.m, bottom = Space.xl),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.xl),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1.3f)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "/ 01  CASH ON HAND",
                        color = scheme.primary,
                        fontFamily = LocalBakiMono.current,
                        letterSpacing = 1.4.sp,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        val summary = "${monthLabel(month)}: net RM ${rm(t.net)} (in RM ${rm(t.income)}, out RM ${rm(t.expense)}), ${shifts.size} shifts, ${"%.1f".format(hours)}h, ${"%.0f".format(km)} km"
                        clipboard.setText(AnnotatedString(summary))
                        nav.toast("Summary copied to clipboard")
                    }) {
                        Text("Copy summary", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }
                }
                val allTimeCash = remember(store) { cashTruth(store, null) }
                val anchoredCash = allTimeCash.cashNet + store.settings.cashOffsetCents
                val coverMood = if (anchoredCash < 0L) BloomMood.NEGATIVE else BloomMood.NORMAL
                VaultMastheadBoard(
                    modifier = Modifier.fillMaxWidth(),
                    mood = coverMood,
                ) {
                    HeroAmount(
                        cents = anchoredCash,
                        reducedMotion = LocalReducedMotion.current,
                        fontFamily = archivoVariableFontFamily(800, 75f),
                        currencyFontFamily = archivoVariableFontFamily(350, 112f),
                        decimalFontFamily = archivoVariableFontFamily(550, 92f),
                        ink = LocalBakiBoard.current.ink,
                        decimalInk = LocalBakiBoard.current.ink.copy(alpha = 0.94f),
                        largeText = false,
                        height = 148.dp,
                        description = "Cash on hand RM ${rm(anchoredCash)}",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(Space.s))
                CashTruthBridge(
                    allTimeCash,
                    Modifier.fillMaxWidth(),
                    cashCents = anchoredCash,
                    anchorOffsetCents = store.settings.cashOffsetCents,
                    anchoredOn = store.settings.cashAnchoredOn,
                )
                Spacer(Modifier.height(Space.m))
                ReceiptCard(
                    reduceMotion = LocalReducedMotion.current,
                    modifier = Modifier,
                ) {
                    DeskLabel(monthLabel(month).uppercase())
                    Spacer(Modifier.height(Space.xs))
                    DeskMoney(
                        "RM ${rm(t.net)}",
                        if (t.net < 0L) scheme.error else scheme.onSurface,
                        MaterialTheme.typography.headlineMedium,
                    )
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        "in RM ${rm(t.income)} · out RM ${rm(t.expense)} · ${t.entryCount} entries",
                        color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(Space.m))
                    ReceiptRule()
                    Spacer(Modifier.height(Space.m))
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
                        DeskMetric("HOURS", "%.1f".format(hours))
                        DeskMetric("KM", "%.0f".format(km))
                        DeskMetric("SHIFTS", shifts.size.toString())
                    }
                    Spacer(Modifier.height(Space.s))
                    Text(
                        if (shifts.isEmpty()) "No shifts recorded this month."
                        else "${days.size} active ${if (days.size == 1) "day" else "days"} recorded",
                        color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Spacer(Modifier.height(Space.xl))
                DeskLatestEntries(
                    store = store,
                    entries = entries,
                    onOpenEntry = { e -> nav.openLedger(month, e.cat, e.note.ifBlank { null }) },
                )
                }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "/ ANALYSIS",
                            color = scheme.primary,
                            fontFamily = LocalBakiMono.current,
                            letterSpacing = 1.4.sp,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        sync.label,
                        color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(Space.m))
                    DeskCard(Modifier.fillMaxWidth()) { DeskRunningCard(store, month, showTotal = false) }
                    if (remember(store) { hourHeatmap(store).isNotEmpty() }) {
                        Spacer(Modifier.height(Space.l))
                        DeskCard(Modifier.fillMaxWidth()) {
                            DeskLabel("NET BY HOUR")
                            Spacer(Modifier.height(Space.xs))
                            HoursHeatmap(store)
                        }
                    }
                }
            }
        }
        item {
            Text(
                "/ 03  VEHICLE & CASH",
                color = scheme.primary,
                fontFamily = LocalBakiMono.current,
                letterSpacing = 1.4.sp,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.m), verticalAlignment = Alignment.Top) {
                VehicleWearCard(store, Modifier.weight(1f))
                VehicleEconomyCard(store, Modifier.weight(1f), month = month)
            }
        }
        item {
            DeskCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DeskLabel("CASH FLOW · ${monthLabel(month).uppercase()}")
                    Spacer(Modifier.weight(1f))
                    Text("bills · payouts", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.height(Space.m))
                CashFlowGrid(store, month)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                val buckets = remember(store, month) { reservesAndCaps(store, month) }
                val reserveBuckets = remember(buckets) { buckets.filter { it.kind == BucketKind.RESERVE } }
                val capBuckets = remember(buckets) { buckets.filter { it.kind == BucketKind.CAP } }
                val due = remember(store, month) { Bills.due(store, month) }
                val unpaid = remember(store, month) { Bills.unpaid(store, month) }
                val cats = remember(store, month) { expensesByCategory(store, month).take(4) }
                DeskCard(Modifier.weight(1f)) {
                    DeskLabel("COMMITMENTS")
                    Spacer(Modifier.height(Space.s))
                    DeskMoney("RM ${rm(due.sumOf { it.amount })}", scheme.onSurface, MaterialTheme.typography.headlineMedium)
                    Text("${unpaid.size} still open · ${due.size - unpaid.size} covered", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(Space.s))
                    due.take(3).forEach { bill ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(bill.name, color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("RM ${rm(bill.amount)}", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                        }
                    }
                }
                DeskCard(Modifier.weight(1f)) {
                    DeskLabel("RESERVES & CAPS")
                    Spacer(Modifier.height(Space.s))
                    val fuelBucket = reserveBuckets.firstOrNull { it.id == "fuel" }
                    val wearBucket = reserveBuckets.firstOrNull { it.id == "wear" }
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
                        DeskMetric("FUEL", "RM ${rm(fuelBucket?.balanceCents ?: 0L)}")
                        DeskMetric("WEAR", "RM ${rm(wearBucket?.balanceCents ?: 0L)}")
                    }
                    val customReserves = reserveBuckets.filter { it.id != "fuel" && it.id != "wear" }.take(2)
                    if (customReserves.isNotEmpty()) {
                        Spacer(Modifier.height(Space.xs))
                        customReserves.forEach { r ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                Text(r.label, color = scheme.onSurface, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "RM ${rm(r.balanceCents)}",
                                    color = if (r.warning) scheme.error else scheme.tertiary,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(Space.s))
                    val caps = capBuckets.take(3)
                    if (caps.isEmpty()) {
                        Text("rolling provisions", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        caps.forEach { cap ->
                            val lim = cap.limitCents ?: 0L
                            val spent = (lim - cap.balanceCents).coerceAtLeast(0L)
                            val capColor = when {
                                cap.balanceCents < 0L -> scheme.error
                                cap.warning -> scheme.secondary
                                else -> scheme.onSurfaceVariant
                            }
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                Text(cap.label, color = scheme.onSurface, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("RM ${rm(spent)} / ${rm(lim)}", color = capColor, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"))
                            }
                        }
                    }
                }
                DeskCard(Modifier.weight(1f)) {
                    DeskLabel("SPEND BY CATEGORY")
                    Spacer(Modifier.height(Space.s))
                    if (cats.isEmpty()) {
                        Text("No expenses this month.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        cats.forEach { (id, cents) ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { nav.openLedger(month, id, null) }
                                    .padding(vertical = 3.dp, horizontal = 2.dp),
                            ) {
                                Text(categoryLabel(store, id), color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("RM ${rm(cents)}", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                            }
                        }
                    }
                }
            }
        }
        item {
            val allTimeCash = remember(store) { cashTruth(store, null) }
            val unpaidBills = remember(store, month) { Bills.unpaid(store, month).sumOf { it.amount } }
            val unpaidCommitments = remember(store, month) { Commitments.unpaidTotal(store, month) }
            val unpaidCents = unpaidBills + unpaidCommitments
            val goals = store.settings.goals
            val goalsSaved = remember(goals) { goals.sumOf { it.savedCents } }
            val intel = remember(store, month) { computeDeskOverviewIntel(store, month) }
            val anchoredCash = allTimeCash.cashNet + store.settings.cashOffsetCents
            val safeCents = anchoredCash - unpaidCents - goalsSaved - intel.reservedDeductionCents
            DeskCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DeskLabel("SAFE TO SPEND & GOALS")
                    Spacer(Modifier.weight(1f))
                    val formula = buildString {
                        append("cash RM ${rm(anchoredCash)} − bills RM ${rm(unpaidBills)}")
                        if (unpaidCommitments > 0L) append(" − commitments RM ${rm(unpaidCommitments)}")
                        append(" − goals RM ${rm(goalsSaved)}")
                        if (intel.reservedDeductionCents > 0L) append(" − reserves RM ${rm(intel.reservedDeductionCents)}")
                    }
                    Text(
                        formula,
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    )
                }
                Spacer(Modifier.height(Space.s))
                DeskMoney(
                    "RM ${rm(safeCents)}",
                    if (safeCents < 0L) scheme.error else scheme.primary,
                    MaterialTheme.typography.headlineMedium,
                )
                if (goals.isNotEmpty()) {
                    Spacer(Modifier.height(Space.m))
                    goals.forEach { g ->
                        val rem = (g.targetCents - g.savedCents).coerceAtLeast(0L)
                        val shiftsLeft = if (rem > 0L && g.perShiftCents > 0L) kotlin.math.ceil(rem.toDouble() / g.perShiftCents.toDouble()).toInt() else 0
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(g.name, color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                            Text(
                                "RM ${rm(g.savedCents)} / ${rm(g.targetCents)}" + when {
                                    rem <= 0L -> " · reached"
                                    shiftsLeft > 0 -> " · ~$shiftsLeft shifts left"
                                    else -> " · RM ${rm(rem)} left"
                                },
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(Space.xs))
                    Text("No savings goals set on phone yet.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            val intel = remember(store, month) { computeDeskOverviewIntel(store, month) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xl), verticalAlignment = Alignment.Top) {
                DeskCard(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DeskLabel("RESERVED FUNDS")
                        Spacer(Modifier.weight(1f))
                        Text(
                            if (intel.deductReservesFromSafeToSpend) "deducted from Safe to Spend" else "ring-fenced · informational",
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    Spacer(Modifier.height(Space.s))
                    if (intel.reservedBalances.isEmpty()) {
                        Text(
                            "No unified reserved funds yet — add or migrate funds on phone Plan tab.",
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        intel.reservedBalances.take(6).forEach { bal ->
                            val modeTag = when (bal.fund.mode) {
                                FUND_MODE_AUTO_KM -> "auto/km"
                                FUND_MODE_MONTHLY_CAP -> "monthly cap"
                                else -> "sinking"
                            }
                            val tone = if (bal.warning) scheme.error else scheme.onSurface
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(bal.fund.name, color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(modeTag, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                }
                                Text(
                                    bal.limitCents?.let { lim -> "RM ${rm(bal.balanceCents)} / ${rm(lim)}" } ?: "RM ${rm(bal.balanceCents)}",
                                    color = tone,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                    }
                }
                DeskCard(Modifier.weight(1f)) {
                    DeskLabel("DRIVER INTELLIGENCE")
                    Spacer(Modifier.height(Space.s))
                    val lines = buildList {
                        intel.rhythmHeadline?.let { add("Rhythm" to it) }
                        intel.billsMilestoneTag?.let { add("Bills pace" to it) }
                        intel.fatigueDropPct?.let { drop ->
                            add("Fatigue curve" to "Hour 6+ yield drops ~${drop}% vs early shift")
                        }
                        intel.statementTrend?.let { tr ->
                            add("Statement GSF" to "Latest ${"%.1f".format(tr.latestGsfRatePct)}% · avg ${"%.1f".format(tr.avgGsfRatePct)}% · promos ${"%.0f".format(tr.avgPromoSharePct)}%")
                        }
                        intel.vehicleRunway.rolling5FillKml?.let { kml ->
                            add("Fuel economy" to "${"%.1f".format(kml)} km/L rolling 5-fill (${"%.0f".format(intel.vehicleRunway.trailingKmPerDay)} km/day)")
                        }
                    }
                    if (lines.isEmpty()) {
                        Text(
                            "Log at least 3 completed shifts to unlock driver rhythm and CoPilot insights.",
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        lines.forEach { (label, text) ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Text(label, color = scheme.primary, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                Text(text, color = scheme.onSurface, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeskLatestEntries(store: Store, entries: List<Entry>, onOpenEntry: (Entry) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "/ 02  LATEST ENTRIES",
                color = scheme.primary,
                fontFamily = LocalBakiMono.current,
                letterSpacing = 1.4.sp,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
        }
        Spacer(Modifier.height(Space.s))
        Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant))
        Spacer(Modifier.height(Space.s))
        DeskTableHead("DATE" to 0.8f, "CATEGORY" to 1.0f, "NOTE" to 2.0f, "AMOUNT" to 1.35f)
        if (entries.isEmpty()) {
            Text("No entries yet.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = Space.m))
        } else {
            entries.forEach { e ->
                val name = categoryLabel(store, e.cat)
                DeskTableRow(
                    listOf(
                        shortDate(e.date) to 0.8f,
                        name to 1.0f,
                        e.note.ifBlank { "—" } to 2.0f,
                        "${if (e.type == "income") "+" else "−"}RM ${rm(e.amount)}" to 1.35f,
                    ),
                    colors = listOf(scheme.onSurfaceVariant, scheme.onSurface, scheme.onSurface, if (e.type == "income") scheme.tertiary else scheme.secondary),
                    alignments = listOf(TextAlign.Start, TextAlign.Start, TextAlign.Start, TextAlign.End),
                    onClick = { onOpenEntry(e) },
                )
            }
        }
    }
}

@Composable
private fun DeskRunningCard(store: Store, month: String, showTotal: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    var allTime by remember(month) { mutableStateOf(false) }
    val points = remember(store, month, allTime) {
        if (allTime) allTimeRunningPoints(store) else monthRunningPoints(store, month)
    }
    var hoveredIdx by remember(month, allTime) { mutableStateOf<Int?>(null) }
    val total = points.lastOrNull()?.total ?: 0L
    val hoveredPoint = hoveredIdx?.let { points.getOrNull(it) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        DeskLabel(if (allTime) "ALL-TIME RECORDED NET" else "RUNNING NET · ${monthLabel(month).uppercase()}")
        Spacer(Modifier.weight(1f))
        Text(
            hoveredPoint?.let { p ->
                val lbl = if (allTime) monthLabel(p.label) else p.label.takeLast(5)
                val sign = if (p.total < 0L) "−" else ""
                "$lbl · ${sign}RM ${rm(kotlin.math.abs(p.total))}"
            } ?: if (allTime) "${points.size} months" else "${points.size} days",
            color = if (hoveredPoint != null) scheme.onSurface else scheme.onSurfaceVariant,
            fontFamily = LocalBakiMono.current,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (hoveredPoint != null) FontWeight.SemiBold else FontWeight.Normal),
        )
    }
    Spacer(Modifier.height(Space.xs))
    DeskSegmentedGroup(
        options = listOf("month" to "Month", "all" to "All time"),
        selectedKey = if (allTime) "all" else "month",
        onSelect = { allTime = it == "all" },
    )
    Spacer(Modifier.height(Space.s))
    if (showTotal) {
        Row(verticalAlignment = Alignment.Bottom) {
            DeskMoney(
                "RM ${rm(total)}",
                if (total < 0) scheme.error else scheme.onSurface,
                MaterialTheme.typography.headlineLarge,
            )
        }
    }
    Spacer(Modifier.height(Space.s))
    if (points.isEmpty()) {
        Text("No activity yet.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        return
    }
    val minRm = minOf(0.0, points.minOf { it.total / 100.0 })
    val maxRm = maxOf(0.0, points.maxOf { it.total / 100.0 })
    val spanRm = maxOf(1.0, (maxRm - minRm) * 1.12)
    val chartDescription = "Running net chart, ${points.size} " +
        (if (allTime) "months" else "days") +
        ", from ${points.first().label} RM ${rm(points.first().total)} to ${points.last().label} RM ${rm(points.last().total)}"
    Box(Modifier.fillMaxWidth().height(150.dp)) {
        Canvas(
            Modifier.fillMaxSize()
                .pointerInput(points) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            when (event.type) {
                                PointerEventType.Move, PointerEventType.Press -> {
                                    val x = event.changes.firstOrNull()?.position?.x ?: continue
                                    val idx = (x / (size.width.toFloat() / points.size.coerceAtLeast(1)))
                                        .toInt().coerceIn(0, points.lastIndex)
                                    hoveredIdx = idx
                                }
                                PointerEventType.Exit -> hoveredIdx = null
                            }
                        }
                    }
                }
                .semantics { contentDescription = chartDescription },
        ) {
            val topPad = 10.dp.toPx()
            val bottomPad = 10.dp.toPx()
            val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val topVal = maxRm + (spanRm - (maxRm - minRm)) * 0.5
            fun yFor(rmVal: Double): Float =
                (topPad + ((topVal - rmVal) / spanRm * plotH).toFloat()).coerceIn(topPad, size.height - bottomPad)
            val zeroY = yFor(0.0)
            val rightLabelPad = 56.dp.toPx()
            val plotW = (size.width - rightLabelPad).coerceAtLeast(1f)
            val step = plotW / points.size.coerceAtLeast(1)
            val offsets = points.mapIndexed { i, p -> Offset((i + 0.5f) * step, yFor(p.total / 100.0)) }
            // Subtle zero-baseline
            drawLine(scheme.outlineVariant.copy(alpha = 0.5f), Offset(0f, zeroY), Offset(plotW, zeroY), 0.75.dp.toPx())

            val lineColor = if (total < 0) scheme.error else scheme.primary
            val path = Path().apply {
                moveTo(0f, zeroY)
                offsets.forEach { lineTo(it.x, it.y) }
            }
            drawPath(path, lineColor, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

            // Peak point in Signal Green (when positive)
            val peakIdx = points.indices.maxByOrNull { points[it].total }
            if (peakIdx != null && points[peakIdx].total > 0L && peakIdx != offsets.lastIndex) {
                drawCircle(scheme.tertiary, radius = 4.dp.toPx(), center = offsets[peakIdx])
            }

            hoveredIdx?.takeIf { it in offsets.indices }?.let { hi ->
                val hp = offsets[hi]
                drawLine(scheme.secondary.copy(alpha = 0.75f), Offset(hp.x, topPad), Offset(hp.x, size.height - bottomPad), 1.dp.toPx())
                drawCircle(scheme.secondary, radius = 4.5.dp.toPx(), center = hp)
                drawCircle(scheme.surface, radius = 1.5.dp.toPx(), center = hp)
            }
            val end = offsets.last()
            val endColor = if (total < 0) scheme.error else scheme.secondary
            drawCircle(endColor, radius = 4.5.dp.toPx(), center = end)
            drawCircle(scheme.surface, radius = 1.5.dp.toPx(), center = end)
        }
        Column(
            Modifier.align(Alignment.TopEnd).fillMaxHeight().padding(vertical = 4.dp, horizontal = 2.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                if (maxRm > 0.01) "+RM ${"%.0f".format(maxRm)}" else "0",
                color = scheme.onSurfaceVariant.copy(alpha = 0.65f),
                fontFamily = LocalBakiMono.current,
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                if (minRm < -0.01) "−RM ${"%.0f".format(-minRm)}" else "0",
                color = scheme.onSurfaceVariant.copy(alpha = 0.55f),
                fontFamily = LocalBakiMono.current,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
    Spacer(Modifier.height(Space.xs))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val labels = if (points.size <= 2) points.map { it.label } else listOf(points.first().label, points[points.size / 2].label, points.last().label)
        labels.forEach { label ->
            Text(
                if (allTime) monthLabel(label).split(" ").first() else label.takeLast(5),
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}


// ---------------------------------------------------------------------------
// Ledger
// ---------------------------------------------------------------------------


@Composable
internal fun DeskFilter(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Text(
        label,
        color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) scheme.primary else scheme.surfaceContainerHigh)
            .border(
                1.dp,
                if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.65f),
                MaterialTheme.shapes.small,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = Space.m, vertical = 9.dp),
    )
}

@Composable
internal fun DeskSegmentedGroup(
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) {
        options.forEach { (key, label) ->
            val selected = key == selectedKey
            val shape = MaterialTheme.shapes.small
            Text(
                label,
                color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                modifier = Modifier
                    .clip(shape)
                    .background(if (selected) scheme.primary else scheme.surfaceContainerHigh)
                    .border(
                        1.dp,
                        if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.65f),
                        shape,
                    )
                    .clickable { onSelect(key) }
                    .padding(horizontal = Space.m, vertical = 9.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Shifts
// ---------------------------------------------------------------------------


internal fun shortDate(iso: String): String {
    if (iso.length < 10) return iso
    val day = iso.substring(8, 10).trimStart('0').ifBlank { "0" }
    val month = when (iso.substring(5, 7)) {
        "01" -> "Jan"; "02" -> "Feb"; "03" -> "Mar"; "04" -> "Apr"
        "05" -> "May"; "06" -> "Jun"; "07" -> "Jul"; "08" -> "Aug"
        "09" -> "Sep"; "10" -> "Oct"; "11" -> "Nov"; else -> "Dec"
    }
    return "$day $month"
}
