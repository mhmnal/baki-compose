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
    val net = rows.sumOf { it.second.netCents }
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
internal fun DeskAuditLine(label: String, value: String) {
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
                        listOf(sh.date to 1f, sh.start to 0.8f, "%.1f".format(sh.hours) to 0.7f, "%.0f".format(m.km) to 0.7f, "RM ${rm(sh.gross)}" to 1f, "RM ${rm(m.netCents)}" to 1f),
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

