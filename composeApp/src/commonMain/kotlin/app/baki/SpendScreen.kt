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


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpendingScreen(
    repo: BakiRepo,
    month: String,
    initialCat: String? = null,
    onConsumedInitialCat: () -> Unit = {},
    onMonth: (String) -> Unit,
    onEditEntry: (Entry) -> Unit,
    onRepeatEntry: (Entry) -> Unit,
    onDeleteEntry: (Entry) -> Unit,
    bottomInset: androidx.compose.ui.unit.Dp = 188.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    var query by remember { mutableStateOf("") }
    var catFilter by remember { mutableStateOf(initialCat ?: "all") }
    LaunchedEffect(initialCat) {
        if (initialCat != null) {
            catFilter = initialCat
            onConsumedInitialCat()
        }
    }
    val t = monthTotals(repo.store, month)
    val all = repo.store.entries.filter { it.date.startsWith(month) }
    val entries = all
        .filter { catFilter == "all" || it.cat == catFilter }
        .filter { e ->
            query.isBlank() || (e.cat + " " + e.note + " " + (e.amount / 100.0)).lowercase().contains(query.lowercase())
        }
        .sortedWith(
            compareByDescending<Entry> { it.date }
                .thenByDescending { it.loggedAt.ifBlank { it.updated } },
        )
    val cats = remember(repo.store) { repo.store.settings.cats.catsOut }

    // the headline follows the filter: a category view answers "how much on this?" not "how much at all"
    val filtering = catFilter != "all" || query.isNotBlank()
    val catName = cats.firstOrNull { it.id == catFilter }?.name
    val shown = if (filtering) entries.filter { it.type != "income" }.sumOf { it.amount } else t.expense
    val shownLabel = when {
        catFilter != "all" -> "Spent · ${catName ?: catFilter}"
        query.isNotBlank() -> "Spent · ${entries.size} ${if (entries.size == 1) "match" else "matches"}"
        else -> "Money out"
    }
    val expenseCount = all.count { it.type != "income" }
    val entriesByDay = remember(entries) {
        entries.groupBy { it.date }.toSortedMap(compareByDescending { it })
    }

    val envelopes = remember(repo.store, month) { budgetUsage(repo.store, month) }
    M3eContractingHeroScaffold(
        listState = listState,
        resetKey = month,
        compactLabel = shownLabel.lowercase().replaceFirstChar { it.uppercase() },
        compactCents = shown,
        topBar = { MonthHeader(month, onMonth) },
        expandedHero = { Hero(shownLabel, shown, BloomKind.SPEND) },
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
                    (if (filtering) {
                        "${entries.size} ${if (entries.size == 1) "purchase" else "purchases"}${catName?.let { " · $it" } ?: ""} of ${t.entryCount} this month"
                    } else {
                        "$expenseCount ${if (expenseCount == 1) "purchase" else "purchases"} this month"
                    }),
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
                Spacer(Modifier.height(Space.s))
                TextField(
                    value = query, onValueChange = { query = it },
                    placeholder = { Text("Search note, category, amount") },
                    leadingIcon = { Icon(BakiIcons.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(IconSize.row)) },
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
                Spacer(Modifier.height(Space.s))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                ) {
                    val usedCats = all.map { it.cat }.distinct()
                    val knownChips = cats.filter { it.id in usedCats || it.id == catFilter }.map { it.id to it.name }
                    val extraChips = usedCats.filter { id -> knownChips.none { it.first == id } }.map { id -> id to categoryLabel(repo.store, id) }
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
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            modifier = Modifier.bakiPressSquish(chipInter).heightIn(min = Control.primary).widthIn(min = 52.dp),
                        )
                    }
                }
                Spacer(Modifier.height(Space.s))
                val repeats = remember(all) {
                    all.filter { it.type == "expense" }
                        .distinctBy { it.cat to (it.note.trim().lowercase() to it.amount) }
                        .sortedByDescending { it.loggedAt.ifBlank { it.updated } }
                        .take(3)
                }
                if (repeats.isNotEmpty()) {
                    Text("Repeat last", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(Space.xs))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        repeats.forEach { entry ->
                            val label = (entry.note.ifBlank { categoryLabel(repo.store, entry.cat) }) + " · RM " + rm(entry.amount)
                            val repInter = remember { MutableInteractionSource() }
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = scheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .bakiPressSquish(repInter)
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable(interactionSource = repInter, indication = androidx.compose.foundation.LocalIndication.current) {
                                        PlatformEffects.haptic(Haptic.Tick)
                                        onRepeatEntry(entry)
                                    },
                            ) {
                                Box(Modifier.padding(horizontal = Space.m, vertical = Space.s), contentAlignment = Alignment.Center) {
                                    Text(label, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(Space.s))
            }
        }

            val warnedEnvelopes = envelopes.filter { it.over || it.fraction >= 0.8 }
            if (warnedEnvelopes.isNotEmpty()) {
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                        verticalArrangement = Arrangement.spacedBy(Space.xs),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        warnedEnvelopes.forEach { b ->
                            val name = repo.store.settings.cats.catsOut.firstOrNull { it.id == b.cat }?.name ?: b.cat
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = if (b.over) scheme.errorContainer else scheme.secondaryContainer,
                                contentColor = if (b.over) scheme.onErrorContainer else scheme.onSecondaryContainer,
                                border = BorderStroke(
                                    1.dp,
                                    (if (b.over) scheme.error else scheme.secondary).copy(alpha = 0.45f),
                                ),
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .clickable {
                                        PlatformEffects.haptic(Haptic.Tick)
                                        catFilter = if (catFilter == b.cat) "all" else b.cat
                                    },
                            ) {
                                Text(
                                    "$name · ${if (b.over) "RM ${rm(-b.remaining)} over" else "${(b.fraction * 100).toInt()}%"}",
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
            entriesByDay.forEach { (date, dayEntries) ->
                item(key = "day-$date") {
                    SpendDayReceipt(
                        date = date,
                        entries = dayEntries,
                        store = repo.store,
                        reduceMotion = LocalReducedMotion.current,
                        onEditEntry = onEditEntry,
                        onDeleteEntry = onDeleteEntry,
                    )
                }
            }
            if (entries.isEmpty()) item {
                if (query.isNotBlank() || catFilter != "all") {
                    EmptyState("Nothing matches that filter", "Clear the search or choose another category.", stamp = "no matches")
                } else {
                    EmptyState("Nothing recorded this month", "Expenses you log will appear here.", stamp = "no records")
                }
            }
        }
    }
}


@Composable
private fun SpendDayReceipt(
    date: String,
    entries: List<Entry>,
    store: Store,
    reduceMotion: Boolean,
    onEditEntry: (Entry) -> Unit,
    onDeleteEntry: (Entry) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var linesIn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { linesIn = true }
    val compactRows = entries.size > 6 && LocalDensity.current.fontScale < 1.3f
    val out = entries.filter { it.type != "income" }.sumOf { it.amount }
    ReceiptCard(reduceMotion = reduceMotion) {
        ConnectedGroup(
            header = "${weekdayShort(date)} · ${prettyDate(date)}",
            itemSpacing = GroupTokens.LedgerGap,
            trailingHeaderText = "RM ${rm(out)} OUT",
        ) {
        entries.forEachIndexed { index, e ->
            key(e.id) {
                ReceiptLine(index, reduceMotion, linesIn, onDelete = { onDeleteEntry(e) }) { requestDelete ->
                    RowCard(
                    e.note.ifEmpty { categoryLabel(store, e.cat) },
                    buildString {
                        e.odo?.takeIf { it > 0 }?.let { append("$it km") }
                        loggedTime(e.loggedAt)?.let { if (isNotEmpty()) append(" · "); append("logged $it") }
                    },
                    (if (e.type == "income") "+" else "−") + rm(e.amount),
                    if (e.type == "income") bakiSuccessColor() else scheme.onSurface,
                    icon = categoryIcon(e.cat),
                        onLongPress = { onEditEntry(e) },
                        onDelete = requestDelete,
                        receipt = true,
                        compact = compactRows,
                        shape = m3eGroupShape(index, entries.size),
                    )
                }
            }
        }
    }
        }
}

