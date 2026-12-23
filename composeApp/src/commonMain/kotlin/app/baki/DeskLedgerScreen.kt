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
                deltaCents = m.netCents,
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
                                    DeskMetric("FUEL", "−RM ${rm(m.fuelCents)}")
                                    DeskMetric("WEAR", "−RM ${rm(m.wearCents)}")
                                    DeskMetric("COVER", "−RM ${rm(m.grabFeeCents)}")
                                    if (m.extraCostCents > 0L) DeskMetric("TOLLS", "−RM ${rm(m.extraCostCents)}")
                                    DeskMetric("OPERATING", "RM ${rm(m.netCents)}", tint = if (m.netCents < 0L) scheme.error else scheme.tertiary)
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

