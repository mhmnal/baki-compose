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
private fun DeskTableHead(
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
private fun DeskTableRow(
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
                val funds = remember(store, month) { fundStats(store, month) }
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
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
                        DeskMetric("FUEL", "RM ${rm(funds.fuel.balance)}")
                        DeskMetric("WEAR", "RM ${rm(funds.wear.balance)}")
                    }
                    Spacer(Modifier.height(Space.s))
                    val caps = remember(store, month) { budgetUsage(store, month).take(3) }
                    if (caps.isEmpty()) {
                        Text("rolling provisions", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        caps.forEach { b ->
                            val capColor = when {
                                b.over -> scheme.error
                                b.fraction >= 0.8 -> scheme.secondary
                                else -> scheme.onSurfaceVariant
                            }
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                Text(categoryLabel(store, b.cat), color = scheme.onSurface, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("RM ${rm(b.spent)} / ${rm(b.limit)}", color = capColor, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"))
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

private data class DeskLedgerRow(
    val key: String,
    val date: String,
    val sortKey: String,
    val catId: String,
    val catLabel: String,
    val note: String,
    val deltaCents: Long,
    val isShift: Boolean,
    val entry: Entry? = null,
    val shift: Shift? = null,
    val metrics: ShiftMetrics? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DeskLedger(
    repo: BakiRepo,
    month: String,
    nav: DeskNavigator,
    initCat: String? = null,
    initQuery: String? = null,
    initialEntryId: String? = null,
    focusTick: Int = 0,
    onConsumeInit: () -> Unit = {},
    onConsumeEntryInit: () -> Unit = {},
) {
    val store = repo.store
    val scheme = MaterialTheme.colorScheme
    val reduceMotion = LocalReducedMotion.current
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(repo.config.deskQuery) }
    var cat by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(repo.config.deskCategory) }
    var sort by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(repo.config.deskSort) }
    var sortAsc by remember { mutableStateOf(false) }
    var kindFilter by remember { mutableStateOf("all") } // all | entries | shifts
    var flowFilter by remember { mutableStateOf("all") } // all | in | out
    var allMonths by remember { mutableStateOf(false) }
    var expandedKey by remember { mutableStateOf<String?>(null) }
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(initCat, initQuery) {
        if (initCat != null || initQuery != null) {
            if (initCat != null) cat = initCat
            if (initQuery != null) query = initQuery
            onConsumeInit()
        }
    }
    LaunchedEffect(initialEntryId, month) {
        if (initialEntryId != null) {
            query = ""
            cat = "all"
            kindFilter = "all"
            flowFilter = "all"
            allMonths = false
            expandedKey = "e-$initialEntryId"
            onConsumeEntryInit()
        }
    }
    LaunchedEffect(focusTick) {
        if (focusTick > 0) runCatching { searchFocus.requestFocus() }
    }
    androidx.compose.runtime.LaunchedEffect(query, cat, sort) { repo.setDeskLedgerPrefs(query, cat, sort) }
    val cats = remember(store) { store.settings.cats.catsOut }

    val baseRows = remember(store, month, allMonths) {
        val es = (if (allMonths) store.entries else store.entries.filter { it.date.startsWith(month) }).map { e ->
            DeskLedgerRow(
                key = "e-${e.id}",
                date = e.date,
                sortKey = e.loggedAt.ifBlank { e.updated },
                catId = e.cat,
                catLabel = categoryLabel(store, e.cat),
                note = e.note.ifBlank { "—" },
                deltaCents = if (e.type == "income") e.amount else -e.amount,
                isShift = false,
                entry = e,
            )
        }
        val ss = (if (allMonths) store.shifts else store.shifts.filter { it.date.startsWith(month) }).map { s ->
            val m = operatingMetrics(store, s)
            DeskLedgerRow(
                key = "s-${s.id}",
                date = s.date,
                sortKey = "${s.date}T${s.start}",
                catId = "shift",
                catLabel = "Shift",
                note = s.note.ifBlank { "${s.start} · ${"%.1f".format(m.hrs)}h · ${"%.0f".format(m.km)} km" },
                deltaCents = cents(m.net),
                isShift = true,
                shift = s,
                metrics = m,
            )
        }
        es + ss
    }
    val filtered = baseRows
        .filter { kindFilter == "all" || (kindFilter == "entries" && !it.isShift) || (kindFilter == "shifts" && it.isShift) }
        .filter { flowFilter == "all" || (flowFilter == "in" && it.deltaCents >= 0L) || (flowFilter == "out" && it.deltaCents < 0L) }
        .filter { cat == "all" || it.catId == cat }
        .filter { query.isBlank() || (it.note + " " + it.catLabel).contains(query, ignoreCase = true) }
    val chronological = remember(baseRows) {
        var running = 0L
        baseRows.sortedWith(compareBy<DeskLedgerRow> { it.date }.thenBy { it.sortKey })
            .associate { row ->
                running += row.deltaCents
                row.key to running
            }
    }
    val baseComparator = when (sort) {
        "Amount" -> compareByDescending<DeskLedgerRow> { kotlin.math.abs(it.deltaCents) }
        "Category" -> compareBy<DeskLedgerRow> { it.catLabel }.thenByDescending { it.date }
        else -> compareByDescending<DeskLedgerRow> { it.date }.thenByDescending { it.sortKey }
    }
    val rows = filtered.sortedWith(if (sortAsc) baseComparator.reversed() else baseComparator)
    val netTotal = filtered.sumOf { it.deltaCents }
    val entryCount = rows.count { !it.isShift }
    val shiftCount = rows.count { it.isShift }
    val hasActiveFilter = query.isNotEmpty() || cat != "all" || kindFilter != "all" || flowFilter != "all" || allMonths

    Column(Modifier.fillMaxSize().padding(horizontal = Space.xxl)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "/ 01  LEDGER",
                color = scheme.primary,
                fontFamily = LocalBakiMono.current,
                letterSpacing = 1.4.sp,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
            Spacer(Modifier.weight(1f))
            Text(
                "$entryCount entries · $shiftCount shifts operating · ${(if (netTotal < 0) "−" else "")}RM ${rm(kotlin.math.abs(netTotal))} net",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            )
            Spacer(Modifier.width(Space.m))
            TextButton(onClick = {
                fun csvQuote(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
                val sb = StringBuilder("kind,date,category,note,net_rm,running_rm\n")
                rows.forEach { r ->
                    val run = chronological[r.key] ?: 0L
                    sb.appendLine("${if (r.isShift) "shift" else "entry"},${r.date},${csvQuote(r.catLabel)},${csvQuote(r.note)},${"%.2f".format(r.deltaCents / 100.0)},${"%.2f".format(run / 100.0)}")
                }
                val file = "baki-ledger-${if (allMonths) "all" else month}.csv"
                val ok = PlatformEffects.exportFile(file, "text/csv", sb.toString())
                nav.toast(if (ok) "Exported $file (${rows.size} rows)" else "Could not export $file")
            }) { Text("Export filtered CSV", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)) }
        }
        Spacer(Modifier.height(Space.s))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            val onSearchFocus = LocalDeskTextInputFocus.current
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search notes or categories (/)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Text("⌕", style = MaterialTheme.typography.titleMedium) },
                trailingIcon = if (query.isNotEmpty()) {
                    { TextButton(onClick = { query = "" }) { Text("×", style = MaterialTheme.typography.titleMedium) } }
                } else null,
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = scheme.surfaceContainerHigh,
                    unfocusedContainerColor = scheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier
                    .widthIn(min = 240.dp, max = 300.dp)
                    .border(1.dp, scheme.outlineVariant.copy(alpha = 0.65f), MaterialTheme.shapes.small)
                    .focusRequester(searchFocus)
                    .onFocusChanged { onSearchFocus(it.isFocused) },
            )
            DeskSegmentedGroup(
                options = listOf("all" to "All", "entries" to "Entries", "shifts" to "Shifts"),
                selectedKey = kindFilter,
                onSelect = { kindFilter = it },
            )
            Spacer(Modifier.width(Space.xs))
            DeskFilter("In", flowFilter == "in") { flowFilter = if (flowFilter == "in") "all" else "in" }
            DeskFilter("Out", flowFilter == "out") { flowFilter = if (flowFilter == "out") "all" else "out" }
            DeskFilter(if (allMonths) "All months" else monthLabel(month), allMonths) { allMonths = !allMonths }
            if (hasActiveFilter) {
                TextButton(onClick = {
                    query = ""
                    cat = "all"
                    kindFilter = "all"
                    flowFilter = "all"
                    allMonths = false
                }) { Text("Reset filters", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)) }
            }
        }
        Spacer(Modifier.height(Space.s))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            DeskFilter("All", cat == "all") { cat = "all" }
            val presentIds = remember(baseRows) { baseRows.map { it.catId }.distinct() }
            val chipCats = remember(cats, presentIds) {
                val known = cats.filter { it.id in presentIds }.map { it.id to it.name }
                val extra = presentIds.filter { id -> known.none { it.first == id } }
                    .map { id -> id to if (id == "shift") "Shift" else categoryLabel(store, id) }
                known + extra
            }
            chipCats.forEach { (id, label) ->
                DeskFilter(label, cat == id) { cat = id }
            }
        }
        Spacer(Modifier.height(Space.s))
        Column(Modifier.fillMaxWidth().weight(1f)) {
            val activeSortCol = when (sort) {
                "Amount" -> "AMOUNT"
                "Category" -> "CATEGORY"
                else -> "DATE"
            }
            DeskTableHead(
                "DATE" to 0.85f, "CATEGORY" to 1.1f, "NOTE" to 2.4f,
                "AMOUNT" to 1f, "RUNNING" to 1.2f,
                activeSort = activeSortCol,
                sortAsc = sortAsc,
                sortableCols = setOf("DATE", "CATEGORY", "AMOUNT"),
                onSort = { col ->
                    val mapped = when (col) {
                        "AMOUNT" -> "Amount"
                        "CATEGORY" -> "Category"
                        else -> "Newest"
                    }
                    if (sort == mapped) sortAsc = !sortAsc else { sort = mapped; sortAsc = false }
                },
            )
            LazyColumn(Modifier.fillMaxSize()) {
                if (rows.isEmpty()) item {
                    Text("No entries match this view.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = Space.l))
                }
                items(rows, key = { it.key }) { row ->
                    val run = chronological[row.key] ?: 0L
                    val runText = (if (run < 0L) "−" else "") + "RM " + rm(kotlin.math.abs(run))
                    val amtText = (if (row.deltaCents >= 0L) "+" else "−") + "RM " + rm(kotlin.math.abs(row.deltaCents))
                    DeskTableRow(
                        listOf(
                            shortDate(row.date) to 0.85f,
                            row.catLabel to 1.1f,
                            row.note to 2.4f,
                            amtText to 1f,
                            runText to 1.2f,
                        ),
                        colors = listOf(
                            scheme.onSurfaceVariant, scheme.onSurface, scheme.onSurface,
                            if (row.deltaCents >= 0L) scheme.tertiary else scheme.onSurface,
                            scheme.onSurfaceVariant,
                        ),
                        alignments = listOf(TextAlign.Start, TextAlign.Start, TextAlign.Start, TextAlign.End, TextAlign.End),
                        selected = expandedKey == row.key,
                        onClick = { expandedKey = if (expandedKey == row.key) null else row.key },
                    )
                    AnimatedVisibility(
                        visible = expandedKey == row.key,
                        enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(150)) + expandVertically(tween(180)),
                        exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(110)) + shrinkVertically(tween(140)),
                    ) {
                        Surface(
                            color = scheme.surfaceContainerLow,
                            shape = MaterialTheme.shapes.extraLarge,
                            modifier = Modifier.fillMaxWidth().padding(vertical = Space.xs),
                        ) {
                            Row(
                                Modifier.padding(Space.m),
                                horizontalArrangement = Arrangement.spacedBy(Space.xl),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (row.isShift && row.shift != null && row.metrics != null) {
                                    val s = row.shift
                                    val m = row.metrics
                                    DeskMetric("GROSS", "RM ${rm(s.gross)}")
                                    DeskMetric("FUEL", "−RM ${rm(m.fuel)}")
                                    DeskMetric("WEAR", "−RM ${rm(m.wear)}")
                                    DeskMetric("COVER", "−RM ${rm(m.grabFee)}")
                                    if (m.extraCost > 0.005) DeskMetric("TOLLS", "−RM ${rm(m.extraCost)}")
                                    DeskMetric("OPERATING", "RM ${rm(m.net)}", tint = if (m.net < 0) scheme.error else scheme.tertiary)
                                    Spacer(Modifier.weight(1f))
                                    TextButton(onClick = { nav.openShift(s.date.take(7), s.id) }) {
                                        Text("Inspect shift →", fontWeight = FontWeight.Bold)
                                    }
                                    TextButton(onClick = { nav.openRoute(s.date.take(7), s.date, s.id) }) {
                                        Text("View route →", fontWeight = FontWeight.Bold)
                                    }
                                } else if (row.entry != null) {
                                    val e = row.entry
                                    DeskMetric("DATE", e.date)
                                    DeskMetric("CATEGORY", categoryLabel(store, e.cat))
                                    e.odo?.let { DeskMetric("ODOMETER", "$it km") }
                                    e.loggedAt.takeIf { it.isNotBlank() }?.let { DeskMetric("LOGGED", it.take(16).replace('T', ' ')) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeskFilter(label: String, selected: Boolean, onClick: () -> Unit) {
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
private fun DeskSegmentedGroup(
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

@Composable
internal fun DeskAudit(
    repo: BakiRepo,
    week: String,
    onWeek: (String) -> Unit,
    nav: DeskNavigator,
) {
    val store = repo.store
    val scheme = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    var weekMenuOpen by remember { mutableStateOf(false) }
    var weekFilter by remember { mutableStateOf(AuditWeekFilter.ALL) }
    val allWeeks = remember(store) {
        (store.shifts.map { weekStartOf(it.date) } + store.statements.keys + store.weekCloses.keys)
            .distinct()
            .sortedDescending()
    }
    val filteredWeeks = remember(store, allWeeks, weekFilter) {
        filterAuditWeeks(store, allWeeks, weekFilter)
    }
    val view = remember(store, week) { weekCloseView(store, week) }
    val cfg = store.settings.profit
    val end = addDays(week, 7)
    val shifts = remember(store, week) {
        store.shifts.filter { it.date >= week && it.date < end }.sortedBy { it.date + it.start }
    }
    val rows = remember(store, week) {
        shifts.map { it to operatingMetrics(store, it) }
    }
    val hours = rows.sumOf { it.second.hrs }
    val km = rows.sumOf { it.second.km }
    val net = rows.sumOf { cents(it.second.net) }
    val netHr = if (hours > 0) net / 100.0 / hours else 0.0
    val floor = rows.count { it.second.netHr?.let { hr -> hr < cfg.targetRate } == true }
    val payouts = shifts.map(::payoutTruth)
    val outstanding = payouts.sumOf { it.outstanding }
    val measuredKml = rows.mapNotNull { it.first.kmPerLitre?.takeIf { v -> v > 0 } }.takeIf { it.isNotEmpty() }?.average()
    val statement = view.statement

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.l),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = Space.m, bottom = Space.xl),
    ) {
        item {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        PhoneSectionLabel("weekly audit", color = scheme.primary)
                        Spacer(Modifier.height(Space.xs))
                        Text(
                            "${prettyDate(view.weekStart)} – ${prettyDate(view.weekEnd)}",
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = { onWeek(addDays(week, -7)) }) { Text("Previous", color = scheme.onSurfaceVariant) }
                    Box {
                        TextButton(onClick = { weekMenuOpen = true }) {
                            val countTag = if (weekFilter == AuditWeekFilter.ALL) "" else " (${filteredWeeks.size})"
                            Text("Pick week$countTag", color = scheme.primary, fontWeight = FontWeight.Bold)
                        }
                        DropdownMenu(expanded = weekMenuOpen, onDismissRequest = { weekMenuOpen = false }) {
                            if (filteredWeeks.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("No ${weekFilter.label.lowercase()} weeks") },
                                    onClick = { weekMenuOpen = false },
                                )
                            } else {
                                filteredWeeks.take(16).forEach { w ->
                                    val closedTag = if (w in store.weekCloses) " · closed" else ""
                                    DropdownMenuItem(
                                        text = { Text("${prettyDate(w)} – ${prettyDate(addDays(w, 6))}$closedTag") },
                                        onClick = { onWeek(w); weekMenuOpen = false },
                                    )
                                }
                            }
                        }
                    }
                    TextButton(onClick = { onWeek(addDays(week, 7)) }) { Text("Next", color = scheme.onSurfaceVariant) }
                    TextButton(onClick = {
                        val summary = "Week ${view.weekStart}..${view.weekEnd}: operating net RM ${rm(view.recordedNet)}, ${view.shiftCount} shifts, ${"%.1f".format(hours)}h, received RM ${rm(view.received)}"
                        clipboard.setText(AnnotatedString(summary))
                        nav.toast("Week summary copied")
                    }) { Text("Copy summary", color = scheme.primary, fontWeight = FontWeight.Bold) }
                    if (statement != null) {
                        Spacer(Modifier.width(Space.m))
                        BakiStamp(if (view.statementReconciled) "RECONCILED" else "STATEMENT", tone = if (view.statementReconciled) StampTone.Lime else StampTone.Outline)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                    Box(Modifier.width(240.dp)) {
                        ConnectedChoiceGroup(
                            options = AuditWeekFilter.entries.map { it.label },
                            selected = weekFilter.label,
                            onSelect = { label ->
                                val next = AuditWeekFilter.entries.firstOrNull { it.label == label } ?: AuditWeekFilter.ALL
                                weekFilter = next
                                val nextWeeks = filterAuditWeeks(store, allWeeks, next)
                                if (nextWeeks.isNotEmpty() && week !in nextWeeks) onWeek(nextWeeks.first())
                            },
                        )
                    }
                    Text(
                        "${filteredWeeks.size} ${if (filteredWeeks.size == 1) "week" else "weeks"} matching · ${store.weekCloses.size} closed",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xl), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1.25f)) {
                    ReceiptCard(reduceMotion = LocalReducedMotion.current) {
                        Text("/ 01  WEEK RECORD", color = scheme.primary, fontFamily = LocalBakiMono.current, letterSpacing = 1.4.sp, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                        Spacer(Modifier.height(Space.s))
                        DeskMoney("RM ${rm(view.recordedNet)}", scheme.onSurface, MaterialTheme.typography.displayMedium)
                        Text("operating net · ${view.shiftCount} shifts · ${"%.1f".format(hours)}h", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(Space.m))
                        ReceiptRule()
                        Spacer(Modifier.height(Space.m))
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
                            DeskMetric("STATEMENT", statement?.let { "RM ${rm((it.weekly * 100).roundToLong())}" } ?: "Not imported")
                            DeskMetric("GROSS GAP", view.grossGap?.let(::signedMoney) ?: "—")
                            DeskMetric("NET/HR", "RM ${"%.2f".format(netHr)}")
                        }
                        Spacer(Modifier.height(Space.m))
                        ReceiptRule()
                        Spacer(Modifier.height(Space.m))
                        Text("/ SHIFTS", color = scheme.primary, fontFamily = LocalBakiMono.current, letterSpacing = 1.1.sp, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        Spacer(Modifier.height(Space.xs))
                        if (rows.isEmpty()) {
                            Text("No shifts this week.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        } else rows.forEach { (shift, metrics) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
                                Text(prettyDateShort(shift.date) + " " + shift.start, color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text("${"%.1f".format(metrics.hrs)}h · ${"%.0f".format(metrics.km)} km", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.width(Space.m))
                                Text("RM ${rm(metrics.net)}", color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
                            }
                            ReceiptRule()
                        }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    DeskAuditPlate(
                        "Shifts",
                        if (floor == 0) "above floor" else "$floor below floor",
                        tone = if (floor == 0) AuditBadgeTone.OK else AuditBadgeTone.WARN,
                        shape = m3eGroupShape(0, 6),
                    ) {
                        DeskAuditLine("Hours", "${"%.1f".format(hours)}h")
                        DeskAuditLine("Distance", "${"%.0f".format(km)} km")
                        DeskAuditLine("Floor", "RM ${"%.0f".format(cfg.targetRate)}/hr")
                        DeskAuditLine("Breaches", floor.toString())
                    }
                    DeskAuditPlate(
                        "Payouts",
                        if (outstanding == 0L) "settled" else "RM ${rm(outstanding)} open",
                        tone = if (outstanding == 0L) AuditBadgeTone.OK else AuditBadgeTone.WARN,
                        shape = m3eGroupShape(1, 6),
                    ) {
                        DeskAuditLine("Recorded", "RM ${rm(payouts.sumOf { it.recorded })}")
                        DeskAuditLine("Received", "RM ${rm(payouts.sumOf { it.received })}")
                        DeskAuditLine("Outstanding", "RM ${rm(outstanding)}")
                    }
                    DeskAuditPlate(
                        "Statement",
                        if (statement == null) "missing" else if (view.statementReconciled) "reconciled" else "open",
                        tone = when {
                            statement == null -> AuditBadgeTone.ALERT
                            view.statementReconciled -> AuditBadgeTone.OK
                            else -> AuditBadgeTone.WARN
                        },
                        shape = m3eGroupShape(2, 6),
                    ) {
                        if (statement == null) {
                            DeskAuditLine("Weekly statement", "not imported")
                        } else {
                            DeskAuditLine("Weekly payout", "RM ${rm((statement.weekly * 100).roundToLong())}")
                            DeskAuditLine("Gross", "RM ${rm((statement.income * 100).roundToLong())}")
                            if (view.standaloneEarnings > 0L) {
                                DeskAuditLine("Standalone earnings (${view.standaloneEarningsCount})", "RM ${rm(view.standaloneEarnings)}")
                            }
                            if (view.statementAutoIncome > 0L) {
                                DeskAuditLine("Statement extras posted", "RM ${rm(view.statementAutoIncome)}")
                            }
                            view.grossGap?.let { DeskAuditLine("Gross gap", signedMoney(it)) }
                            DeskAuditLine("Insurance", "${statement.insuranceCount ?: "—"}")
                        }
                    }
                    DeskAuditPlate(
                        "Running cost",
                        measuredKml?.let { "%.1f km/L".format(it) } ?: "not measured",
                        tone = if (measuredKml != null) AuditBadgeTone.OK else AuditBadgeTone.NEUTRAL,
                        shape = m3eGroupShape(3, 6),
                    ) {
                        DeskAuditLine("Default km/L", "%.1f".format(cfg.kmPerLitre))
                        DeskAuditLine("Cover", "RM ${rm(rows.sumOf { cents(it.second.grabFee) })}")
                        DeskAuditLine("Statement variance", if (view.received == 0L && !view.isClosed) "—" else view.cashVariance?.let(::signedMoney) ?: "—")
                    }
                    val statements = remember(store) { store.statements.values.sortedByDescending { it.weekStart } }
                    DeskAuditPlate("Statements archive", "${statements.size} weeks", shape = m3eGroupShape(4, 6)) {
                        if (statements.isEmpty()) {
                            DeskAuditLine("Imported statements", "none yet")
                        } else {
                            statements.take(4).forEach { st ->
                                val stStatus = statementWeekStatus(store, st.weekStart)
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable { onWeek(st.weekStart) }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(prettyDateShort(st.weekStart), color = scheme.primary, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                                    Text(
                                        "RM ${rm((st.income * 100).roundToLong())} · ${if (stStatus.reconciled) "reconciled" else "open"}",
                                        color = scheme.onSurface,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                    )
                                }
                            }
                        }
                    }
                    val svc = remember(store) { serviceInfo(store, store.settings.serviceOdoBase, store.settings.serviceOdoBaseOn) }
                    val health = remember(store, repo.config.lastBackupAt, repo.config.serverUrl) {
                        dataHealth(
                            store = store,
                            lastBackupAt = repo.config.lastBackupAt,
                            lastBackupEntries = repo.config.lastBackupEntries,
                            lastBackupShifts = repo.config.lastBackupShifts,
                            lastBackupStatements = repo.config.lastBackupStatements,
                            lastBackupCommitments = repo.config.lastBackupCommitments,
                            portableBackupExists = PlatformEffects.portableBackupExists(),
                            serverSyncConfigured = repo.config.serverUrl.isNotBlank(),
                        )
                    }
                    DeskAuditPlate(
                        "Data health & service",
                        when {
                            svc.overdue -> "service due"
                            health.hasIssues -> "${health.issueCount} to review"
                            else -> "all clear"
                        },
                        tone = when {
                            svc.overdue -> AuditBadgeTone.ALERT
                            health.hasIssues -> AuditBadgeTone.WARN
                            else -> AuditBadgeTone.OK
                        },
                        shape = m3eGroupShape(5, 6),
                    ) {
                        DeskAuditLine("Odometer readings", store.odometerReadings.size.toString())
                        DeskAuditLine("Bills", store.bills.size.toString())
                        DeskAuditLine("Health checks", if (health.hasIssues) "${health.issueCount} item(s)" else "all clear")
                        svc.targetKm?.let { target ->
                            DeskAuditLine("Next service", "${svc.remainingKm ?: 0} km left (at $target km)")
                        } ?: DeskAuditLine("Next service", "not set")
                    }
                }
            }
        }
        item {
            Text("Close and reopen happen on the phone.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp))
        }
    }
}

private enum class AuditBadgeTone { NEUTRAL, OK, WARN, ALERT }

@Composable
private fun DeskAuditPlate(
    title: String,
    trailing: String,
    tone: AuditBadgeTone = AuditBadgeTone.NEUTRAL,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.extraLarge,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val (badgeBg, badgeInk) = when (tone) {
        AuditBadgeTone.OK -> scheme.primaryContainer to scheme.onPrimaryContainer
        AuditBadgeTone.WARN -> scheme.secondaryContainer to scheme.onSecondaryContainer
        AuditBadgeTone.ALERT -> scheme.errorContainer to scheme.onErrorContainer
        AuditBadgeTone.NEUTRAL -> scheme.surfaceContainerHigh to scheme.onSurfaceVariant
    }
    Surface(
        shape = shape,
        color = scheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = scheme.onSurface, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f).semantics { heading() })
                Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                    color = badgeBg,
                ) {
                    Text(
                        trailing,
                        color = badgeInk,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.padding(horizontal = Space.s, vertical = 2.dp),
                    )
                }
            }
            HorizontalDivider(color = scheme.outlineVariant)
            content()
        }
    }
}

@Composable
private fun DeskAuditLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(value, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
    }
}

@Composable
internal fun DeskYear(
    repo: BakiRepo,
    month: String,
    year: Int,
    onYear: (Int) -> Unit,
    subTab: String = "year",
    onSubTab: (String) -> Unit = {},
    nav: DeskNavigator,
    onOpenMonth: (String) -> Unit = {},
) {
    val store = repo.store
    val scheme = MaterialTheme.colorScheme
    val reduceMotion = LocalReducedMotion.current
    var barMode by remember { mutableStateOf("recorded") } // recorded | operating | hours
    val months = remember(store, year) {
        (1..12).map { m ->
            val label = "%04d-%02d".format(year, m)
            val totals = monthTotals(store, label)
            val mShifts = store.shifts.filter { it.date.startsWith(label) }
            val opNet = mShifts.sumOf { cents(operatingMetrics(store, it).net) }
            val hrs = mShifts.sumOf { it.hours }
            Triple(label, totals, opNet to hrs)
        }
    }
    val yearShifts = remember(store, year) { store.shifts.filter { it.date.startsWith(year.toString()) } }
    val operatingNet = remember(store, yearShifts) {
        yearShifts.sumOf { cents(operatingMetrics(store, it).net) }
    }
    val topCats = remember(store, year) {
        store.entries
            .filter { it.type != "income" && it.date.startsWith(year.toString()) }
            .groupBy { it.cat }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
            .take(4)
    }
    val net = months.sumOf { it.second.net }
    val peakValue = when (barMode) {
        "operating" -> months.maxOfOrNull { kotlin.math.abs(it.third.first).toFloat() }?.coerceAtLeast(1f) ?: 1f
        "hours" -> months.maxOfOrNull { it.third.second.toFloat() }?.coerceAtLeast(1f) ?: 1f
        else -> months.maxOfOrNull { kotlin.math.abs(it.second.net).toFloat() }?.coerceAtLeast(1f) ?: 1f
    }
    val statementMonth = if (month.startsWith("$year-")) month else "%04d-12".format(year)
    var statementOpen by remember { mutableStateOf(false) }
    if (statementOpen) DeskStatementPreview(store, statementMonth) { statementOpen = false }

    Column(Modifier.fillMaxSize().padding(horizontal = Space.xxl, vertical = Space.m)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            DeskSegmentedGroup(
                options = listOf("year" to "Year", "compare" to "Compare"),
                selectedKey = subTab,
                onSelect = onSubTab,
            )
            Spacer(Modifier.weight(1f))
            if (subTab == "year") {
                DeskArrow("‹", "Previous year") { onYear(year - 1) }
                Text(year.toString(), color = scheme.onSurface, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                DeskArrow("›", "Next year") { onYear(year + 1) }
            }
        }
        Spacer(Modifier.height(Space.s))
        AnimatedContent(
            targetState = subTab,
            transitionSpec = {
                if (reduceMotion) EnterTransition.None togetherWith ExitTransition.None
                else fadeIn(tween(BakiMotion.TabFadeMs)) togetherWith fadeOut(tween(120))
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            label = "desk-year-subtab",
        ) { currentSubTab ->
            if (currentSubTab == "compare") {
                DeskCompare(repo, month, embedded = true)
            } else {
                Column(Modifier.fillMaxSize()) {
                    FoilSecurityStrip(
                        leading = "$year ANNUAL LEDGER",
                        trailing = "${yearShifts.size} SHIFTS · ${"%.1f".format(yearShifts.sumOf { it.hours })}H",
                        mood = if (net < 0L) BloomMood.NEGATIVE else BloomMood.NORMAL,
                    )
                    Spacer(Modifier.height(Space.m))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xl), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1.2f)) {
                            DeskLabel("$year AT A GLANCE")
                            Spacer(Modifier.height(Space.xs))
                            DeskMoney("RM ${rm(net)} net", if (net < 0) scheme.error else scheme.onSurface, MaterialTheme.typography.displayMedium)
                            Spacer(Modifier.height(Space.s))
                            Text(
                                "recorded RM ${rm(net)} · shift operating RM ${rm(operatingNet)} · in RM ${rm(months.sumOf { it.second.income })} · out RM ${rm(months.sumOf { it.second.expense })}",
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Column(Modifier.weight(0.65f)) {
                            DeskLabel("THE YEAR IN MOTION")
                            Spacer(Modifier.height(Space.m))
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                                DeskMetric("HOURS", "%.1f".format(yearShifts.sumOf { it.hours }))
                                DeskMetric("KM", "%.0f".format(yearShifts.sumOf { shiftKm(it, store.settings.profit) }))
                                DeskMetric("SHIFTS", yearShifts.size.toString())
                            }
                        }
                        Column(Modifier.weight(0.85f)) {
                            DeskLabel("STATEMENT")
                            Spacer(Modifier.height(Space.xs))
                            Text(monthLabel(statementMonth), color = scheme.onSurface, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Spacer(Modifier.height(Space.s))
                            FilledTonalButton(
                                onClick = { statementOpen = true },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = scheme.primaryContainer,
                                    contentColor = scheme.onPrimaryContainer,
                                ),
                            ) {
                                Text("Preview", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                                TextButton(onClick = {
                                    PlatformEffects.printStatement(statementHtml(store, statementMonth))
                                    nav.toast("Opened ${monthLabel(statementMonth)} statement")
                                }, modifier = Modifier.weight(1f)) {
                                    Text("Print", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                }
                                TextButton(onClick = {
                                    val f = "baki-$year.csv"
                                    PlatformEffects.exportFile(f, "text/csv", annualCsv(store, year))
                                    nav.toast("Exported $f")
                                }, modifier = Modifier.weight(1f)) {
                                    Text("CSV", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                }
                                TextButton(onClick = {
                                    PlatformEffects.printStatement(annualSummaryHtml(store, year))
                                    nav.toast("Opened $year annual summary")
                                }, modifier = Modifier.weight(1f)) {
                                    Text("PDF", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(Space.m))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant))
                    if (topCats.isNotEmpty()) {
                        Spacer(Modifier.height(Space.s))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                            topCats.forEach { (catId, amt) ->
                                DeskMetric(categoryLabel(store, catId).uppercase(), "RM ${rm(amt)}")
                            }
                        }
                    }
                    Spacer(Modifier.height(Space.s))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        DeskLabel("MONTHS")
                        Spacer(Modifier.weight(1f))
                        DeskSegmentedGroup(
                            options = listOf("recorded" to "Recorded", "operating" to "Operating", "hours" to "Hours"),
                            selectedKey = barMode,
                            onSelect = { barMode = it },
                        )
                    }
                    Spacer(Modifier.height(Space.xs))
                    DeskYearSkyline(
                        months = months,
                        barMode = barMode,
                        peakValue = peakValue,
                        selectedMonth = month,
                        onOpenMonth = onOpenMonth,
                    )
                    Spacer(Modifier.height(Space.s))
                    Row(
                        Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Space.xl),
                        verticalAlignment = Alignment.Top,
                    ) {
                        listOf(months.take(6), months.drop(6)).forEach { colMonths ->
                            Column(Modifier.weight(1f)) {
                                colMonths.forEach { (label, t, extra) ->
                                    val (opNet, hrs) = extra
                                    val rawVal = when (barMode) {
                                        "operating" -> kotlin.math.abs(opNet).toFloat()
                                        "hours" -> hrs.toFloat()
                                        else -> kotlin.math.abs(t.net).toFloat()
                                    }
                                    val isNeg = (barMode == "recorded" && t.net < 0L) || (barMode == "operating" && opNet < 0L)
                                    val targetFraction = if (rawVal <= 0f) 0f else (rawVal / peakValue).coerceIn(0.03f, 1f)
                                    val fraction by animateFloatAsState(
                                        targetValue = targetFraction,
                                        animationSpec = if (reduceMotion) androidx.compose.animation.core.snap() else tween(220),
                                        label = "year-bar-$label",
                                    )
                                    val valueLabel = when (barMode) {
                                        "operating" -> "${if (opNet < 0) "−" else ""}RM ${rm(kotlin.math.abs(opNet))}"
                                        "hours" -> "${"%.1f".format(hrs)} h"
                                        else -> "${if (t.net < 0) "−" else ""}RM ${rm(kotlin.math.abs(t.net))}"
                                    }
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clip(MaterialTheme.shapes.small)
                                            .clickable { onOpenMonth(label) }
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            monthLabel(label).substringBefore(' '),
                                            color = if (label == month) scheme.primary else scheme.onSurface,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (label == month) FontWeight.Bold else FontWeight.Medium),
                                            modifier = Modifier.width(88.dp),
                                        )
                                        Box(Modifier.weight(1f).height(8.dp).clip(MaterialTheme.shapes.extraSmall).background(scheme.surfaceContainerHigh)) {
                                            if (fraction > 0f) {
                                                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(MaterialTheme.shapes.extraSmall).background(if (isNeg) scheme.secondary else scheme.primary))
                                            }
                                        }
                                        Text(
                                            valueLabel,
                                            color = if (isNeg) scheme.secondary else scheme.onSurface,
                                            textAlign = TextAlign.End,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold),
                                            modifier = Modifier.width(120.dp).padding(start = Space.s),
                                            maxLines = 1,
                                        )
                                    }
                                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeskYearSkyline(
    months: List<Triple<String, Totals, Pair<Long, Double>>>,
    barMode: String,
    peakValue: Float,
    selectedMonth: String,
    onOpenMonth: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shortNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val hasNeg = months.any { (_, t, extra) ->
        (barMode == "recorded" && t.net < 0L) || (barMode == "operating" && extra.first < 0L)
    }
    Surface(shape = MaterialTheme.shapes.large, color = scheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Canvas(Modifier.fillMaxWidth().height(80.dp)) {
                val count = months.size.coerceAtLeast(1)
                val slotW = size.width / count
                val barW = (slotW * 0.5f).coerceAtMost(26.dp.toPx())
                val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                val baseY = if (hasNeg) size.height * 0.62f else size.height - 4.dp.toPx()
                val topPad = 4.dp.toPx()
                val upSpan = (baseY - topPad).coerceAtLeast(1f)
                val downSpan = (size.height - baseY - 4.dp.toPx()).coerceAtLeast(1f)
                drawLine(scheme.outlineVariant, Offset(0f, baseY), Offset(size.width, baseY), 1.dp.toPx())
                months.forEachIndexed { i, (label, t, extra) ->
                    val (opNet, hrs) = extra
                    val signedVal = when (barMode) {
                        "operating" -> opNet.toFloat()
                        "hours" -> hrs.toFloat()
                        else -> t.net.toFloat()
                    }
                    val x = i * slotW + (slotW - barW) / 2f
                    if (kotlin.math.abs(signedVal) < 0.001f) {
                        val tickH = 2.dp.toPx()
                        drawRoundRect(
                            color = scheme.surfaceContainerHigh,
                            topLeft = Offset(x, baseY - tickH / 2f),
                            size = Size(barW, tickH),
                            cornerRadius = radius,
                        )
                    } else if (signedVal > 0f) {
                        val h = ((signedVal / peakValue).coerceIn(0.05f, 1f) * upSpan).coerceAtLeast(3.dp.toPx())
                        val color = if (label == selectedMonth) scheme.primary else scheme.primary.copy(alpha = 0.78f)
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, baseY - h),
                            size = Size(barW, h),
                            cornerRadius = radius,
                        )
                    } else {
                        val h = ((kotlin.math.abs(signedVal) / peakValue).coerceIn(0.05f, 1f) * downSpan).coerceAtLeast(3.dp.toPx())
                        drawRoundRect(
                            color = scheme.secondary,
                            topLeft = Offset(x, baseY),
                            size = Size(barW, h),
                            cornerRadius = radius,
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                months.forEachIndexed { i, (label, _, _) ->
                    val isSelected = label == selectedMonth
                    Text(
                        shortNames.getOrElse(i) { label.takeLast(2) },
                        color = if (isSelected) scheme.primary else scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onOpenMonth(label) }
                            .padding(vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DeskStatementPreview(store: Store, month: String, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier.fillMaxSize().padding(Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.xs),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(
                        onClick = { PlatformEffects.printStatement(statementHtml(store, month)) },
                        colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    ) { Text("Print / PDF") }
                    Spacer(Modifier.width(Space.s))
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
            }
            DeskStatementPaper(store = store, month = month, modifier = Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
internal fun DeskStatementPaper(
    store: Store,
    month: String,
    modifier: Modifier = Modifier.fillMaxHeight().widthIn(max = 1040.dp),
) {
    val scheme = MaterialTheme.colorScheme
    val t = monthTotals(store, month)
    val shifts = store.shifts.filter { it.date.startsWith(month) }.sortedBy { it.date }
    val entries = store.entries.filter { it.date.startsWith(month) }.sortedBy { it.date }

    Surface(
        modifier,
        shape = ReceiptShape(),
        color = scheme.surface,
        border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.55f)),
    ) {
        Column(Modifier.fillMaxSize().padding(Space.xl)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "/ STATEMENT · ${monthLabel(month).uppercase()}",
                        color = scheme.primary,
                        fontFamily = LocalBakiMono.current,
                        letterSpacing = 1.4.sp,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        "NET",
                        color = scheme.onSurfaceVariant,
                        fontFamily = LocalBakiMono.current,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    DeskMoney("RM ${rm(t.net)}", if (t.net < 0) scheme.error else scheme.onSurface, MaterialTheme.typography.displayMedium)
                    Text("${t.entryCount} entries · ${t.shiftCount} shifts · in RM ${rm(t.income)} · out RM ${rm(t.expense)}", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(Space.m))
            ReceiptRule()
            Spacer(Modifier.height(Space.m))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Text(
                    "/ 01  SHIFTS",
                    color = scheme.primary,
                    fontFamily = LocalBakiMono.current,
                    letterSpacing = 1.2.sp,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                )
                Spacer(Modifier.height(Space.xs))
                DeskTableHead("DATE" to 1f, "START" to 0.8f, "HOURS" to 0.7f, "KM" to 0.7f, "GROSS" to 1f, "NET" to 1f)
                shifts.forEach { sh ->
                    val m = operatingMetrics(store, sh)
                    DeskTableRow(
                        listOf(sh.date to 1f, sh.start to 0.8f, "%.1f".format(sh.hours) to 0.7f, "%.0f".format(m.km) to 0.7f, "RM ${rm(sh.gross)}" to 1f, "RM ${rm(m.net)}" to 1f),
                        alignments = listOf(TextAlign.Start, TextAlign.Start, TextAlign.End, TextAlign.End, TextAlign.End, TextAlign.End),
                    )
                }
                Spacer(Modifier.height(Space.m))
                Text(
                    "/ 02  ENTRIES",
                    color = scheme.primary,
                    fontFamily = LocalBakiMono.current,
                    letterSpacing = 1.2.sp,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                )
                Spacer(Modifier.height(Space.xs))
                DeskTableHead("DATE" to 1f, "CATEGORY" to 1f, "NOTE" to 2.4f, "AMOUNT" to 1f)
                entries.forEach { e ->
                    DeskTableRow(
                        listOf(shortDate(e.date) to 1f, categoryLabel(store, e.cat) to 1f, e.note.ifBlank { "—" } to 2.4f, (if (e.type == "income") "+" else "−") + "RM " + rm(e.amount) to 1f),
                        colors = listOf(scheme.onSurfaceVariant, scheme.onSurface, scheme.onSurface, if (e.type == "income") scheme.tertiary else scheme.secondary),
                        alignments = listOf(TextAlign.Start, TextAlign.Start, TextAlign.Start, TextAlign.End),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Settings
// ---------------------------------------------------------------------------

@Composable
internal fun DeskSettings(repo: BakiRepo, nav: DeskNavigator, sync: DeskSyncState) {
    val scheme = MaterialTheme.colorScheme
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val onTextFocus = LocalDeskTextInputFocus.current
    var url by remember(repo.config.serverUrl) { mutableStateOf(repo.config.serverUrl) }
    var token by remember(repo.config.serverToken) { mutableStateOf(repo.config.serverToken) }
    var showToken by remember { mutableStateOf(false) }
    var pairDialogOpen by remember { mutableStateOf(false) }
    var routeKey by remember(repo.config.routeSecret) { mutableStateOf(repo.config.routeSecret) }
    var showRouteKey by remember { mutableStateOf(false) }
    var routeSync by remember(repo.config.syncRoutes) { mutableStateOf(repo.config.syncRoutes) }
    var saved by remember { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<String?>(null) }
    var restoreSummary by remember { mutableStateOf<BackupSummary?>(null) }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var backupPassMode by remember { mutableStateOf<String?>(null) }
    var encryptedRestore by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val pickRestore = rememberJsonImport { text ->
        if (text != null) {
            if (isEncryptedBackup(text)) {
                encryptedRestore = text
                backupPassMode = "restore"
                restoreError = null
            } else {
                val summary = summarizeBackup(text)
                if (summary == null) {
                    restoreError = "That file is not a Baki backup."
                    PlatformEffects.haptic(Haptic.Warn)
                } else {
                    restoreError = null
                    restoreSummary = summary
                    pendingRestore = text
                }
            }
        }
    }

    fun note(text: String) {
        saved = text
        nav.toast(text)
    }

    LaunchedEffect(repo.config.serverUrl, repo.lastSyncAt) {
        repo.refreshServerMeta()
    }
    var backingUpServer by remember { mutableStateOf(false) }

    Box(
        Modifier.fillMaxSize().padding(horizontal = Space.xl, vertical = Space.s).verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
    Row(
        Modifier.widthIn(max = 1120.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.m),
        verticalAlignment = Alignment.Top,
    ) {
        val health = repo.serverHealth
        val hasDevTools = PlatformEffects.devToolsEnabled()
        val leftColCount = 2 + (if (health != null) 1 else 0) + (if (hasDevTools) 1 else 0)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        DeskCard(Modifier.fillMaxWidth(), shape = m3eGroupShape(0, leftColCount)) {
            DeskLabel("CONNECTION")
            Spacer(Modifier.height(Space.s))
            OutlinedTextField(
                value = url, onValueChange = { url = it }, singleLine = true,
                label = { Text("Server address") }, modifier = Modifier.fillMaxWidth().onFocusChanged { onTextFocus(it.isFocused) },
                shape = MaterialTheme.shapes.large,
            )
            Spacer(Modifier.height(Space.s))
            OutlinedTextField(
                value = token, onValueChange = { token = it }, singleLine = true,
                label = { Text("API token (optional)") },
                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (token.isNotBlank()) {
                            TextButton(onClick = {
                                clipboard.setText(androidx.compose.ui.text.AnnotatedString(token))
                                note("API token copied")
                            }) { Text("Copy", style = MaterialTheme.typography.labelMedium) }
                        }
                        TextButton(onClick = { showToken = !showToken }) {
                            Text(if (showToken) "Hide" else "Show", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().onFocusChanged { onTextFocus(it.isFocused) }, shape = MaterialTheme.shapes.large,
            )
            Spacer(Modifier.height(Space.s))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = {
                    val cleanUrl = url.trim().trimEnd('/')
                    if (cleanUrl.isBlank()) {
                        note("Enter a server address first")
                    } else {
                        repo.setServer(cleanUrl, token)
                        note("Connection saved — syncing")
                    }
                }, shape = MaterialTheme.shapes.small, colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                )) { Text("Save & sync") }
                FilledTonalButton(
                    onClick = { pairDialogOpen = true },
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                    ),
                ) { Text("Pair phone") }
                TextButton(onClick = { scope.launch { runCatching { repo.sync() }; note("Sync requested") } }) { Text("Sync now") }
                Spacer(Modifier.weight(1f))
                Text(
                    sync.label +
                        if (repo.lastMergeConflicts > 0) " · ${repo.lastMergeConflicts} overlaps" else "",
                    color = if (repo.lastMergeConflicts > 0) scheme.secondary else scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (sync.detail.isNotBlank()) {
                Spacer(Modifier.height(Space.xs))
                Text(
                    sync.detail,
                    color = if (sync.kind == DeskSyncKind.ERROR) scheme.error else scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (repo.lastMergeConflicts > 0) {
                Spacer(Modifier.height(Space.xs))
                Text(
                    "${repo.lastMergeConflicts} record(s) overlapped on the last pull · newest edit wins.",
                    color = scheme.secondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                "Read-only pull from server. Newest edit per record wins; deletions stay deleted.",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        DeskCard(Modifier.fillMaxWidth(), shape = m3eGroupShape(1, leftColCount)) {
            DeskLabel("ROUTES")
            Spacer(Modifier.height(Space.s))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Sync route traces", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                    Text("Routes are sealed end-to-end; the server never sees coordinates.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                BakiSwitch(checked = routeSync, onCheckedChange = { routeSync = it })
            }
            Spacer(Modifier.height(Space.s))
            OutlinedTextField(
                value = routeKey, onValueChange = { routeKey = it }, singleLine = true,
                label = { Text("Shared route key") },
                visualTransformation = if (showRouteKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { showRouteKey = !showRouteKey }) {
                        Text(if (showRouteKey) "Hide" else "Show", style = MaterialTheme.typography.labelMedium)
                    }
                },
                modifier = Modifier.fillMaxWidth().onFocusChanged { onTextFocus(it.isFocused) }, shape = MaterialTheme.shapes.large,
            )
            Spacer(Modifier.height(Space.s))
            FilledTonalButton(onClick = {
                repo.setRouteSync(routeSync, routeKey)
                note("Route sync saved")
            }, shape = MaterialTheme.shapes.small, colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
            )) { Text("Save route settings") }
        }
        if (health != null) {
            DeskCard(Modifier.fillMaxWidth(), shape = m3eGroupShape(2, leftColCount)) {
                DeskLabel("SERVER HEALTH")
                Spacer(Modifier.height(Space.xs))
                val routesMb = if (health.routesBytes >= 1_048_576L) {
                    "%.1f MB".format(health.routesBytes / 1_048_576.0)
                } else {
                    "${(health.routesBytes / 1024L).coerceAtLeast(0L)} KB"
                }
                val upLabel = when {
                    health.uptimeSec >= 86_400L -> "${health.uptimeSec / 86_400L}d ${(health.uptimeSec % 86_400L) / 3600L}h"
                    health.uptimeSec >= 3600L -> "${health.uptimeSec / 3600L}h ${(health.uptimeSec % 3600L) / 60L}m"
                    else -> "${(health.uptimeSec / 60L).coerceAtLeast(1L)}m"
                }
                Text(
                    "${health.entries} entries · ${health.shifts} shifts · ${health.routes} routes ($routesMb) · up $upLabel",
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                )
                if (health.devices.isNotEmpty()) {
                    Spacer(Modifier.height(Space.xs))
                    health.devices.take(4).forEach { dev ->
                        val seenMs = runCatching { java.time.Instant.parse(dev.lastSeenAt).toEpochMilli() }.getOrNull()
                        val seenLabel = if (seenMs != null) ago(nowMillis(), seenMs) else dev.lastSeenAt.take(16)
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                dev.name,
                                color = scheme.onSurface,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            )
                            Text(
                                "${dev.ip} · $seenLabel",
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(Space.xs))
                val backupText = health.latestBackup?.let { b ->
                    val bMs = runCatching { java.time.Instant.parse(b.at).toEpochMilli() }.getOrNull()
                    val age = if (bMs != null) ago(nowMillis(), bMs) else b.at.take(16)
                    "Encrypted snapshot: ${b.name} · $age"
                } ?: "No server encrypted snapshot yet"
                Text(
                    backupText,
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(Space.s))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(
                        enabled = !backingUpServer,
                        onClick = {
                            backingUpServer = true
                            scope.launch {
                                val res = repo.triggerServerBackup()
                                backingUpServer = false
                                note(if (res?.ok == true) "Encrypted snapshot saved: ${res.file}" else "Server backup failed")
                            }
                        },
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.secondaryContainer,
                            contentColor = scheme.onSecondaryContainer,
                        ),
                    ) { Text(if (backingUpServer) "Snapshotting…" else "Backup now") }
                    TextButton(onClick = {
                        scope.launch {
                            repo.refreshServerMeta()
                            note("Server health refreshed")
                        }
                    }) { Text("Refresh") }
                }
            }
        }
        if (hasDevTools) {
            val devIdx = if (health != null) 3 else 2
            DeskCard(Modifier.fillMaxWidth(), shape = m3eGroupShape(devIdx, leftColCount)) {
                DeskLabel("PHONE PREVIEW")
                Spacer(Modifier.height(Space.xs))
                Text(
                    "Open the interactive phone shell beside the desk. It uses an isolated copy of the ledger for motion and UI testing.",
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(Space.s))
                FilledTonalButton(
                    onClick = {
                        PlatformEffects.openPhonePreview()
                        note("Opening Phone Preview")
                    },
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.primaryContainer,
                        contentColor = scheme.onPrimaryContainer,
                    ),
                ) { Text("Open Phone Preview", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
            }
        }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        DeskCard(Modifier.fillMaxWidth(), shape = m3eGroupShape(0, 3)) {
            DeskLabel("APPEARANCE")
            Spacer(Modifier.height(Space.s))
            ConnectedChoiceGroup(
                options = listOf("Auto", "Light", "Dark"),
                selected = when (repo.config.themeMode) { "light" -> "Light"; "dark" -> "Dark"; else -> "Auto" },
                onSelect = { repo.setThemeMode(it.lowercase()) },
            )
            Spacer(Modifier.height(Space.xs))
            Text("Braun Chalk & Carbon · fixed light and dark palettes.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(Space.m))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("High contrast", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                    Text("stronger text and outlines", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                BakiSwitch(checked = repo.config.highContrast, onCheckedChange = { repo.setHighContrast(it) })
            }
            Spacer(Modifier.height(Space.s))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Reduce motion", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                    Text("turns off slides, scales and cover sweep", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                BakiSwitch(checked = repo.config.reducedMotion, onCheckedChange = { repo.setReducedMotion(it) })
            }
            Spacer(Modifier.height(Space.m))
            Text("Text size", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
            Text("scales desktop typography for readability", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(Space.xs))
            ConnectedChoiceGroup(
                options = DESK_FONT_SCALE_OPTIONS.map { it.first },
                selected = deskFontScaleLabel(repo.config.deskFontScale),
                onSelect = { label ->
                    val chosen = DESK_FONT_SCALE_OPTIONS.firstOrNull { it.first == label }?.second ?: 1.0f
                    repo.setDeskFontScale(chosen)
                    note("Desktop text size $label")
                },
            )
        }
        DeskCard(Modifier.fillMaxWidth(), shape = m3eGroupShape(1, 3)) {
            DeskLabel("EXPORT & BACKUP")
            Spacer(Modifier.height(Space.s))
            val tonalColors = ButtonDefaults.filledTonalButtonColors(
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                FilledTonalButton(onClick = {
                    val f = "baki-${todayStamp()}.csv"
                    val ok = PlatformEffects.exportFile(f, "text/csv", exportCsv(repo.store))
                    note(if (ok) "Exported $f" else "Could not export $f")
                }, shape = MaterialTheme.shapes.small, colors = tonalColors) { Text("CSV") }
                FilledTonalButton(onClick = {
                    scope.launch {
                        val json = runCatching { backupBundleJson(repo) }.getOrNull()
                        val savedOk = json != null &&
                            PlatformEffects.exportFile("baki-${todayStamp()}-backup.json", "application/json", json)
                        if (savedOk && json != null) repo.markBackupExported(json)
                        note(
                            when {
                                json == null -> "Backup could not be created"
                                savedOk -> "Backup saved to Downloads"
                                else -> "Backup could not be saved to Downloads"
                            },
                        )
                    }
                }, shape = MaterialTheme.shapes.small, colors = tonalColors) { Text("Backup JSON") }
                FilledTonalButton(onClick = {
                    scope.launch {
                        val routes = runCatching { RouteStore.routesSince(addDays(todayIso(), -30)) }.getOrDefault(emptyList())
                        val ok = PlatformEffects.exportFile("baki-${todayStamp()}-routes.gpx", "application/gpx+xml", exportGpx(todayIso(), routes))
                        note(if (ok) "Exported ${routes.size} routes" else "Could not export routes")
                    }
                }, shape = MaterialTheme.shapes.small, colors = tonalColors) { Text("Routes GPX") }
                FilledTonalButton(
                    onClick = { pickRestore() },
                    shape = MaterialTheme.shapes.small,
                    colors = tonalColors,
                ) { Text("Restore backup") }
                FilledTonalButton(onClick = { backupPassMode = "create" }, shape = MaterialTheme.shapes.small, colors = tonalColors) { Text("Encrypted") }
            }
            saved?.let {
                Spacer(Modifier.height(Space.xs))
                Text(it, color = scheme.tertiary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
            Spacer(Modifier.height(Space.s))
            val deskBackupAt = repo.config.lastBackupAt
            val deskBackupPresent = remember(deskBackupAt) { deskBackupAt == null || PlatformEffects.portableBackupExists() }
            Text(
                when {
                    deskBackupAt == null -> "No portable backup yet. Create one before resetting this device."
                    !deskBackupPresent -> "Last backup ${ago(nowMillis(), deskBackupAt)} · file no longer on this device"
                    else -> "Last backup ${ago(nowMillis(), deskBackupAt)} · ${repo.config.lastBackupEntries} entries, ${repo.config.lastBackupShifts} shifts"
                },
                color = if (deskBackupAt == null || !deskBackupPresent) scheme.secondary else scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Restore merges into the local copy and keeps writes off. Desktop never edits ledger records.",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            restoreError?.let { Text(it, color = scheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
        val profit = repo.store.settings.profit
        DeskCard(Modifier.fillMaxWidth(), shape = m3eGroupShape(2, 3)) {
            DeskLabel("PROFIT RATES")
            Spacer(Modifier.height(Space.xs))
            DeskAuditLine("Target floor", "RM ${"%.0f".format(profit.targetRate)} / hr")
            DeskAuditLine("Consumption", "${"%.1f".format(profit.kmPerLitre)} km / L")
            DeskAuditLine("Fuel price", "RM ${"%.2f".format(profit.fuelPrice)} / L")
            DeskAuditLine("Wear allowance", "RM ${"%.2f".format(profit.wearPerKm)} / km")
            DeskAuditLine("Grab cover", "RM ${"%.2f".format(profit.grabInsurance)} / day")
        }
        }
    }
    }

    backupPassMode?.let { mode ->
        BackupPassphraseDialog(
            title = if (mode == "create") "Create encrypted backup" else "Open encrypted backup",
            confirmLabel = if (mode == "create") "Create" else "Open",
            onConfirm = { passphrase ->
                backupPassMode = null
                if (mode == "create") {
                    scope.launch {
                        val json = runCatching { backupBundleJson(repo) }.getOrNull()
                        val sealed = json?.let { encryptBackup(it, passphrase) }
                        if (json != null && sealed != null) {
                            val saved = PlatformEffects.exportFile("baki-${todayStamp()}-backup.bak", "application/octet-stream", sealed)
                            if (saved) repo.markBackupExported(json)
                            note(if (saved) "Encrypted backup saved to Downloads" else "Encrypted backup could not be saved to Downloads")
                        } else note("Could not create encrypted backup")
                    }
                } else {
                    val text = encryptedRestore
                    val decoded = text?.let { decryptBackup(it, passphrase) }
                    val summary = decoded?.let { summarizeBackup(it) }
                    if (text == null || decoded == null || summary == null) {
                        restoreError = "Wrong passphrase or damaged encrypted backup"
                        encryptedRestore = null
                        PlatformEffects.haptic(Haptic.Warn)
                    } else {
                        encryptedRestore = null
                        restoreSummary = summary
                        pendingRestore = decoded
                    }
                }
            },
            onDismiss = { backupPassMode = null; encryptedRestore = null },
        )
    }

    restoreSummary?.let { summary ->
        BakiAlertDialog(
            onDismissRequest = { restoreSummary = null; pendingRestore = null },
            title = { Text("Restore this backup?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    Text("Exported ${summary.exportedAt.ifBlank { "unknown time" }}")
                    Text(
                        "${summary.entries} entries · ${summary.shifts} shifts · ${summary.bills} bills · ${summary.statements} statements · ${summary.routes} routes",
                    )
                    Text("This merges into the local copy. Same-id records follow the newest edit; nothing is deleted.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val text = pendingRestore
                    restoreSummary = null
                    pendingRestore = null
                    if (text != null) scope.launch {
                        val added = repo.importJson(text)
                        note(if (added > 0) "Restored $added records" else "Backup merged")
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { restoreSummary = null; pendingRestore = null }) { Text("Cancel") } },
        )
    }

    if (pairDialogOpen) {
        DeskPairPhoneDialog(
            desktopUrl = url,
            token = token,
            routeSecret = routeKey,
            syncRoutes = routeSync,
            onCopy = { link ->
                clipboard.setText(androidx.compose.ui.text.AnnotatedString(link))
                note("Pairing link copied")
            },
            onDismiss = { pairDialogOpen = false },
        )
    }
}

@Composable
private fun DeskPairPhoneDialog(
    desktopUrl: String,
    token: String,
    routeSecret: String,
    syncRoutes: Boolean,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val lanIp = remember { localLanIpv4() }
    val pairUrl = remember(desktopUrl, lanIp) { resolvePairingUrl(desktopUrl, lanIp) }
    val payload = remember(pairUrl, token, routeSecret, syncRoutes) {
        PairingPayload(
            serverUrl = pairUrl,
            serverToken = token.trim(),
            routeSecret = if (syncRoutes) routeSecret.trim() else "",
            syncRoutes = syncRoutes,
        )
    }
    val uri = remember(payload) { encodePairingUri(payload) }
    val qr = remember(uri) { QrEncoder.encode(uri) }
    val loopbackOnly = extractUrlHost(pairUrl) in setOf("127.0.0.1", "localhost", "0.0.0.0", "::1")
    val included = buildList {
        if (payload.serverToken.isNotBlank()) add("API token")
        if (payload.routeSecret.isNotBlank()) add("Shared route key")
    }

    BakiAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pair phone with Baki", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.s),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (qr != null) {
                    Box(
                        modifier = Modifier
                            .size(236.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(Color.White)
                            .padding(14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        QrMatrixCanvas(matrix = qr, modifier = Modifier.fillMaxSize())
                    }
                } else {
                    Text(
                        "Pairing data is too long for a QR code. Use Copy pairing link instead.",
                        color = scheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    pairUrl.ifBlank { "No server address configured" },
                    color = scheme.primary,
                    fontFamily = LocalBakiMono.current,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                )
                if (loopbackOnly) {
                    Text(
                        "Connect this laptop to Wi-Fi so the QR uses your LAN IP instead of 127.0.0.1.",
                        color = scheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    "Scan with your phone's Camera or Quick Settings QR scanner, then tap Open in Baki." +
                        if (included.isNotEmpty()) " Includes ${included.joinToString(" + ")}." else "",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Keep this QR private — it contains your sync credentials.",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        },
        confirmButton = {
            FilledTonalButton(
                onClick = { onCopy(uri) },
                shape = MaterialTheme.shapes.small,
            ) { Text("Copy pairing link") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

@Composable
private fun QrMatrixCanvas(matrix: QrMatrix, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val count = matrix.size
        if (count <= 0) return@Canvas
        val cell = minOf(size.width, size.height) / count.toFloat()
        val ox = (size.width - cell * count) / 2f
        val oy = (size.height - cell * count) / 2f
        val ink = Color(0xFF111111)
        for (y in 0 until count) {
            for (x in 0 until count) {
                if (matrix.get(x, y)) {
                    drawRect(
                        color = ink,
                        topLeft = Offset(ox + x * cell, oy + y * cell),
                        size = Size(cell + 0.5f, cell + 0.5f),
                    )
                }
            }
        }
    }
}

private fun shortDate(iso: String): String {
    if (iso.length < 10) return iso
    val day = iso.substring(8, 10).trimStart('0').ifBlank { "0" }
    val month = when (iso.substring(5, 7)) {
        "01" -> "Jan"; "02" -> "Feb"; "03" -> "Mar"; "04" -> "Apr"
        "05" -> "May"; "06" -> "Jun"; "07" -> "Jul"; "08" -> "Aug"
        "09" -> "Sep"; "10" -> "Oct"; "11" -> "Nov"; else -> "Dec"
    }
    return "$day $month"
}
