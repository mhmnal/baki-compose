package app.baki

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal enum class ActivityFilter(val label: String) {
    ALL("All"),
    SHIFTS("Shifts"),
    SPEND("Spend"),
    INCOME("Income"),
}

internal sealed class ActivityItem {
    abstract val date: String
    abstract val sortKey: String

    data class ShiftRow(val shift: Shift, val metrics: ShiftMetrics) : ActivityItem() {
        override val date: String get() = shift.date
        override val sortKey: String get() = shift.updated.ifBlank { "${shift.date}T${shift.start.ifBlank { "00:00" }}" }
    }

    data class EntryRow(val entry: Entry) : ActivityItem() {
        override val date: String get() = entry.date
        override val sortKey: String get() = entry.loggedAt.ifBlank { entry.updated.ifBlank { entry.date } }
    }
}

internal fun buildActivityItems(
    store: Store,
    month: String,
    allTime: Boolean,
    filter: ActivityFilter,
    catFilter: String = "all",
    query: String = "",
): List<ActivityItem> {
    val q = query.trim().lowercase()
    val cfg = store.settings.profit
    val items = mutableListOf<ActivityItem>()

    if (filter == ActivityFilter.ALL || filter == ActivityFilter.SHIFTS) {
        if (catFilter == "all") {
            val overheadByMonth = store.shifts
                .map { it.date.take(7) }
                .distinct()
                .associateWith { m -> overheadPerHour(store, m) }
            store.shifts
                .asSequence()
                .filter { allTime || it.date.startsWith(month) }
                .map { sh -> sh to shiftMetrics(sh, cfg, overheadByMonth[sh.date.take(7)] ?: 0.0) }
                .filter { (sh, m) ->
                    q.isEmpty() || buildString {
                        append("shift ")
                        append(sh.date).append(' ')
                        append(sh.start).append(' ')
                        append(sh.note).append(' ')
                        append(rm(sh.gross)).append(' ')
                        append(rm(m.netCents))
                    }.lowercase().contains(q)
                }
                .forEach { (sh, m) -> items += ActivityItem.ShiftRow(sh, m) }
        }
    }

    if (filter != ActivityFilter.SHIFTS) {
        store.entries
            .asSequence()
            .filter { allTime || it.date.startsWith(month) }
            .filter { e ->
                when (filter) {
                    ActivityFilter.SPEND -> e.type != "income"
                    ActivityFilter.INCOME -> e.type == "income"
                    ActivityFilter.ALL -> true
                    ActivityFilter.SHIFTS -> false
                }
            }
            .filter { e -> catFilter == "all" || e.cat == catFilter }
            .filter { e ->
                q.isEmpty() || buildString {
                    append(e.cat).append(' ')
                    append(categoryLabel(store, e.cat)).append(' ')
                    append(e.note).append(' ')
                    append(e.date).append(' ')
                    append(rm(e.amount)).append(' ')
                    append(e.amount / 100.0)
                }.lowercase().contains(q)
            }
            .forEach { e -> items += ActivityItem.EntryRow(e) }
    }

    return items.sortedWith(
        compareByDescending<ActivityItem> { it.date }
            .thenByDescending { it.sortKey },
    )
}

internal fun unpaidPayoutReassurance(safeToSpendCents: Long, unpaidCents: Long): String? {
    if (safeToSpendCents >= 0L || unpaidCents <= 0L) return null
    if (safeToSpendCents + unpaidCents < 0L) return null
    return "RM ${rmCompact(unpaidCents)} in unpaid Grab payouts covers this"
}

internal fun todayBillsStripText(
    pace: DailyObligationPace,
    dueSoonBill: Bill?,
    dueSoonDaysLeft: Int?,
): String? {
    if (!pace.hasAnyMonthlyObligations && dueSoonBill == null) return null
    if (dueSoonBill != null && dueSoonDaysLeft != null && pace.unpaidCents > 0L) {
        val duePart = if (dueSoonDaysLeft == 0) "${dueSoonBill.name} due today" else "${dueSoonBill.name} due in ${dueSoonDaysLeft}d"
        return "$duePart · RM ${rmCompact(pace.unpaidCents)} left · ~RM ${rmCompact(pace.perDayCents)}/day"
    }
    if (pace.unpaidCents > 0L) {
        return "RM ${rmCompact(pace.unpaidCents)} left in bills · ~RM ${rmCompact(pace.perDayCents)}/day across ${pace.daysRemaining}d"
    }
    return "All bills covered this month"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActivityScreen(
    repo: BakiRepo,
    month: String,
    initialFilter: ActivityFilter = ActivityFilter.ALL,
    initialCat: String? = null,
    initialAllTime: Boolean = false,
    onConsumedPresets: () -> Unit = {},
    onMonth: (String) -> Unit,
    onAddShift: () -> Unit,
    onEditShift: (Shift) -> Unit,
    onPayouts: (Shift) -> Unit,
    onDeleteShift: (Shift) -> Unit,
    onEditEntry: (Entry) -> Unit,
    onRepeatEntry: (Entry) -> Unit,
    onDeleteEntry: (Entry) -> Unit,
    onClose: () -> Unit = {},
    bottomInset: Dp = 188.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val store = repo.store
    val listState = rememberLazyListState()
    var filter by remember { mutableStateOf(initialFilter) }
    var allTime by remember { mutableStateOf(initialAllTime) }
    var query by remember { mutableStateOf("") }
    var catFilter by remember { mutableStateOf(initialCat ?: "all") }

    LaunchedEffect(initialFilter, initialCat, initialAllTime) {
        filter = initialFilter
        allTime = initialAllTime
        if (initialCat != null) {
            catFilter = initialCat
            onConsumedPresets()
        }
    }

    val items = remember(store, month, allTime, filter, catFilter, query) {
        buildActivityItems(store, month, allTime, filter, catFilter, query)
    }
    val cats = remember(store) { store.settings.cats.catsOut }
    val scopedEntries = remember(store, month, allTime) {
        store.entries.filter { allTime || it.date.startsWith(month) }
    }
    val filtering = catFilter != "all" || query.isNotBlank()
    val envelopes = remember(store, month) { budgetUsage(store, month) }

    val summaryLine = remember(items, filter, allTime, month) {
        val scopeLabel = if (allTime) "all time" else monthLabel(month)
        when (filter) {
            ActivityFilter.SHIFTS -> {
                val shiftRows = items.filterIsInstance<ActivityItem.ShiftRow>()
                val hrs = shiftRows.sumOf { it.shift.hours }
                val netCents = cents(shiftRows.sumOf { it.metrics.net })
                "${shiftRows.size} ${if (shiftRows.size == 1) "shift" else "shifts"} · ${"%.1f".format(hrs)}h · RM ${rmCompact(netCents)} net · $scopeLabel"
            }
            ActivityFilter.SPEND -> {
                val spent = items.filterIsInstance<ActivityItem.EntryRow>().sumOf { it.entry.amount }
                "${items.size} ${if (items.size == 1) "expense" else "expenses"} · RM ${rmCompact(spent)} · $scopeLabel"
            }
            ActivityFilter.INCOME -> {
                val inc = items.filterIsInstance<ActivityItem.EntryRow>().sumOf { it.entry.amount }
                "${items.size} ${if (items.size == 1) "entry" else "entries"} · RM ${rmCompact(inc)} · $scopeLabel"
            }
            ActivityFilter.ALL -> {
                val shiftCount = items.count { it is ActivityItem.ShiftRow }
                val entryCount = items.count { it is ActivityItem.EntryRow }
                "$shiftCount ${if (shiftCount == 1) "shift" else "shifts"} · $entryCount ${if (entryCount == 1) "entry" else "entries"} · $scopeLabel"
            }
        }
    }

    val itemsByDay = remember(items) {
        items.groupBy { it.date }.toSortedMap(compareByDescending { it })
    }
    val shiftsByWeek = remember(items, filter) {
        if (filter != ActivityFilter.SHIFTS) emptyMap()
        else items.filterIsInstance<ActivityItem.ShiftRow>()
            .map { it.shift to it.metrics }
            .groupBy { weekStartOf(it.first.date) }
            .toSortedMap(compareByDescending { it })
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Space.l)
            .testTag("activity-list"),
        verticalArrangement = Arrangement.spacedBy(Space.s),
        contentPadding = PaddingValues(top = Space.xs, bottom = bottomInset),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    Text(
                        "Activity",
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        onClick = {
                            PlatformEffects.haptic(Haptic.SegmentTick)
                            allTime = !allTime
                        },
                        shape = CircleShape,
                        color = if (allTime) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                    ) {
                        Text(
                            if (allTime) "All time" else "This month",
                            color = if (allTime) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.padding(horizontal = Space.m, vertical = 4.dp),
                        )
                    }
                }

                if (!allTime) {
                    MonthHeader(month, onMonth)
                }

                ConnectedChoiceGroup(
                    options = ActivityFilter.entries.map { it.label },
                    selected = filter.label,
                    onSelect = { label ->
                        ActivityFilter.entries.firstOrNull { it.label == label }?.let { next ->
                            filter = next
                            if (next == ActivityFilter.SHIFTS || next == ActivityFilter.INCOME) {
                                catFilter = "all"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search shifts, notes, amounts", maxLines = 1) },
                    leadingIcon = {
                        Icon(BakiIcons.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(IconSize.row))
                    },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(BakiIcons.Close, contentDescription = "Clear search", tint = scheme.onSurfaceVariant, modifier = Modifier.size(IconSize.row))
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = scheme.surfaceContainerHigh,
                        unfocusedContainerColor = scheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                    ),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        summaryLine,
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.weight(1f),
                    )
                    if (!repo.readOnly && (filter == ActivityFilter.SHIFTS || filter == ActivityFilter.ALL)) {
                        TextButton(
                            onClick = onAddShift,
                            contentPadding = PaddingValues(horizontal = Space.s, vertical = 0.dp),
                        ) {
                            Text("+ Add shift", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }

                if (filter == ActivityFilter.ALL || filter == ActivityFilter.SPEND) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Space.s),
                    ) {
                        val usedCats = scopedEntries.filter { it.type != "income" }.map { it.cat }.distinct()
                        val knownChips = cats.filter { it.id in usedCats || it.id == catFilter }.map { it.id to it.name }
                        val extraChips = usedCats.filter { id -> knownChips.none { it.first == id } }.map { id -> id to categoryLabel(store, id) }
                        val chips = listOf("all" to "All") + knownChips + extraChips
                        if (filtering) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    PlatformEffects.haptic(Haptic.Tick)
                                    query = ""
                                    catFilter = "all"
                                },
                                label = { Text("Clear filters") },
                                shape = CircleShape,
                                border = null,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = scheme.surfaceContainerHigh,
                                    labelColor = scheme.onSurface,
                                ),
                            )
                        }
                        chips.forEach { (id, label) ->
                            val chipShape = morphChipShape(catFilter == id)
                            val chipInter = remember { MutableInteractionSource() }
                            FilterChip(
                                selected = catFilter == id,
                                onClick = {
                                    PlatformEffects.haptic(Haptic.Tick)
                                    catFilter = id
                                },
                                interactionSource = chipInter,
                                label = {
                                    Text(
                                        label,
                                        modifier = if (id == "all") Modifier.padding(horizontal = Space.xs) else Modifier,
                                    )
                                },
                                leadingIcon = if (id != "all") {
                                    { Icon(categoryIcon(id), contentDescription = null, modifier = Modifier.size(IconSize.inline)) }
                                } else null,
                                shape = chipShape,
                                border = null,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = scheme.surfaceContainerLow,
                                    selectedContainerColor = scheme.secondaryContainer,
                                    selectedLabelColor = scheme.onSecondaryContainer,
                                    labelColor = scheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.bakiPressSquish(chipInter).heightIn(min = Control.primary).widthIn(min = 52.dp),
                            )
                        }
                    }

                    val repeats = remember(scopedEntries) {
                        scopedEntries.filter { it.type == "expense" }
                            .distinctBy { it.cat to (it.note.trim().lowercase() to it.amount) }
                            .sortedByDescending { it.loggedAt.ifBlank { it.updated } }
                            .take(3)
                    }
                    if (repeats.isNotEmpty() && !repo.readOnly) {
                        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                            Text("Repeat last", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(Space.s),
                            ) {
                                repeats.forEach { entry ->
                                    val label = (entry.note.ifBlank { categoryLabel(store, entry.cat) }) + " · RM " + rmCompact(entry.amount)
                                    val repInter = remember { MutableInteractionSource() }
                                    Surface(
                                        shape = CircleShape,
                                        color = scheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .heightIn(min = 42.dp)
                                            .bakiPressSquish(repInter)
                                            .clip(CircleShape)
                                            .clickable(interactionSource = repInter, indication = LocalIndication.current) {
                                                PlatformEffects.haptic(Haptic.Tick)
                                                onRepeatEntry(entry)
                                            },
                                    ) {
                                        Box(Modifier.padding(horizontal = Space.m, vertical = Space.xs), contentAlignment = Alignment.Center) {
                                            Text(label, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (filter == ActivityFilter.SPEND && !allTime) {
            val warnedEnvelopes = envelopes.filter { it.over || it.fraction >= 0.8 }
            if (warnedEnvelopes.isNotEmpty()) {
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                        verticalArrangement = Arrangement.spacedBy(Space.xs),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        warnedEnvelopes.forEach { b ->
                            val name = store.settings.cats.catsOut.firstOrNull { it.id == b.cat }?.name ?: b.cat
                            Surface(
                                shape = CircleShape,
                                color = if (b.over) scheme.errorContainer else scheme.secondaryContainer,
                                contentColor = if (b.over) scheme.onErrorContainer else scheme.onSecondaryContainer,
                                border = BorderStroke(
                                    1.dp,
                                    (if (b.over) scheme.error else scheme.secondary).copy(alpha = 0.35f),
                                ),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        PlatformEffects.haptic(Haptic.Tick)
                                        catFilter = if (catFilter == b.cat) "all" else b.cat
                                    },
                            ) {
                                Text(
                                    "$name · ${if (b.over) "RM ${rmCompact(cents(-b.remaining))} over" else "${(b.fraction * 100).toInt()}%"}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    modifier = Modifier.padding(horizontal = Space.m, vertical = Space.xs),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (filter == ActivityFilter.SHIFTS) {
            shiftsByWeek.forEach { (week, weekRows) ->
                item(key = "activity-week-$week") {
                    ActivityShiftWeekReceipt(
                        week = week,
                        rows = weekRows,
                        reduceMotion = LocalReducedMotion.current,
                        readOnly = repo.readOnly,
                        onEditShift = onEditShift,
                        onPayouts = onPayouts,
                        onDeleteShift = onDeleteShift,
                    )
                }
            }
        } else {
            itemsByDay.forEach { (date, dayItems) ->
                item(key = "activity-day-$date") {
                    ActivityDayReceipt(
                        date = date,
                        items = dayItems,
                        store = store,
                        reduceMotion = LocalReducedMotion.current,
                        readOnly = repo.readOnly,
                        onEditShift = onEditShift,
                        onPayouts = onPayouts,
                        onDeleteShift = onDeleteShift,
                        onEditEntry = onEditEntry,
                        onDeleteEntry = onDeleteEntry,
                    )
                }
            }
        }

        if (items.isEmpty()) {
            item {
                if (filtering) {
                    EmptyState("Nothing matches that filter", "Clear the search or switch to All time.", stamp = "no matches")
                } else {
                    EmptyState(
                        if (allTime) "Nothing recorded yet" else "Nothing recorded in ${monthLabel(month)}",
                        "Shifts and entries you log will appear here.",
                        stamp = "no records",
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityDayReceipt(
    date: String,
    items: List<ActivityItem>,
    store: Store,
    reduceMotion: Boolean,
    readOnly: Boolean,
    onEditShift: (Shift) -> Unit,
    onPayouts: (Shift) -> Unit,
    onDeleteShift: (Shift) -> Unit,
    onEditEntry: (Entry) -> Unit,
    onDeleteEntry: (Entry) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val compactRows = items.size > 6 && LocalDensity.current.fontScale < 1.3f
    val dayNetCents = items.sumOf { item ->
        when (item) {
            is ActivityItem.ShiftRow -> cents(item.metrics.net)
            is ActivityItem.EntryRow -> if (item.entry.type == "income") item.entry.amount else -item.entry.amount
        }
    }
    val trailing = (if (dayNetCents >= 0L) "+RM " else "−RM ") + rm(kotlin.math.abs(dayNetCents))

    ReceiptCard(reduceMotion = reduceMotion) {
        ConnectedGroup(
            header = "${weekdayShort(date)} · ${prettyDate(date)}",
            itemSpacing = GroupTokens.LedgerGap,
            trailingHeaderText = trailing,
        ) {
            items.forEachIndexed { index, item ->
                when (item) {
                    is ActivityItem.ShiftRow -> {
                        val sh = item.shift
                        val m = item.metrics
                        val truth = payoutTruth(sh)
                        val hrStr = m.netHr?.let { " · RM ${rm(it)}/hr" } ?: ""
                        key("s-${sh.id}") {
                            ReceiptLine(index, reduceMotion, true, onDelete = if (readOnly) null else ({ onDeleteShift(sh) })) { requestDelete ->
                                RowCard(
                                    title = "Shift ${sh.start.ifBlank { sh.date }}",
                                    sub = "${"%.0f".format(m.km)} km · ${"%.1f".format(m.hrs)}h$hrStr",
                                    amount = "+RM ${rm(m.netCents)}",
                                    amountTint = bakiSuccessColor(),
                                    icon = BakiIcons.Car,
                                    actionLabel = if (!truth.isSettled && truth.outstanding > 0L) "RM ${rmCompact(truth.outstanding)} due" else null,
                                    onAction = if (!truth.isSettled && truth.outstanding > 0L) { { onPayouts(sh) } } else null,
                                    onClick = { onEditShift(sh) },
                                    onLongPress = { onEditShift(sh) },
                                    onDelete = requestDelete,
                                    receipt = true,
                                    compact = compactRows,
                                    shape = m3eGroupShape(index, items.size),
                                )
                            }
                        }
                    }
                    is ActivityItem.EntryRow -> {
                        val e = item.entry
                        key("e-${e.id}") {
                            ReceiptLine(index, reduceMotion, true, onDelete = { onDeleteEntry(e) }) { requestDelete ->
                                RowCard(
                                    title = e.note.ifEmpty { categoryLabel(store, e.cat) },
                                    sub = buildString {
                                        e.odo?.takeIf { it > 0 }?.let { append("$it km") }
                                        loggedTime(e.loggedAt)?.let { if (isNotEmpty()) append(" · "); append("logged $it") }
                                    },
                                    amount = (if (e.type == "income") "+" else "−") + rm(e.amount),
                                    amountTint = if (e.type == "income") bakiSuccessColor() else scheme.onSurface,
                                    icon = categoryIcon(e.cat),
                                    onClick = { onEditEntry(e) },
                                    onLongPress = { onEditEntry(e) },
                                    onDelete = requestDelete,
                                    receipt = true,
                                    compact = compactRows,
                                    shape = m3eGroupShape(index, items.size),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityShiftWeekReceipt(
    week: String,
    rows: List<Pair<Shift, ShiftMetrics>>,
    reduceMotion: Boolean,
    readOnly: Boolean,
    onEditShift: (Shift) -> Unit,
    onPayouts: (Shift) -> Unit,
    onDeleteShift: (Shift) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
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
                    ReceiptLine(index, reduceMotion, !readOnly, onDelete = if (readOnly) null else { { onDeleteShift(sh) } }) { requestDelete ->
                        RowCard(
                            sh.start.ifBlank { "Shift" },
                            "${weekdayShort(sh.date)} ${prettyDateShort(sh.date)} · ${"%.0f".format(m.km)} km · ${"%.1f".format(m.hrs)}h$hrStr",
                            "RM ${rm(m.netCents)}",
                            scheme.onSurface,
                            actionLabel = if (!truth.isSettled && truth.outstanding > 0L) "RM ${rmCompact(truth.outstanding)} due" else null,
                            onAction = if (!truth.isSettled && truth.outstanding > 0L) { { onPayouts(sh) } } else null,
                            onClick = { onEditShift(sh) },
                            onLongPress = { onEditShift(sh) },
                            onDelete = if (readOnly) null else requestDelete,
                            receipt = true,
                            shape = m3eGroupShape(index, rows.size),
                        )
                    }
                }
            }
        }
    }
}
