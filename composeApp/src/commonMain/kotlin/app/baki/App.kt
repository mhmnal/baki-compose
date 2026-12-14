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

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun App(initialRepo: BakiRepo? = null) {
    // Encrypted store opening is real I/O. Do it off the composition thread so the brand gate
    // gets the first frame instead of making the launch janky.
    var loadedRepo by remember(initialRepo) { mutableStateOf(initialRepo) }
    if (loadedRepo == null) {
        LaunchedEffect(Unit) {
            loadedRepo = withContext(Dispatchers.Default) { BakiRepo() }
        }
        StartupGate()
        return
    }
    val repo = loadedRepo!!

    // A PDF shared into the app is a statement import; the effect keeps it off the composition thread.
    val shared = SharedStatement.pending
    LaunchedEffect(shared) {
        val bytes = shared ?: return@LaunchedEffect
        SharedStatement.pending = null
        val parsed = withContext(Dispatchers.Default) {
            PdfText.extract(bytes)?.let { StatementParse.parse(it) }
        }
        if (parsed == null) {
            PlatformEffects.notice("That PDF doesn't look like a Grab statement")
        } else {
            when (stageStatementImport(repo, parsed)) {
                StatementImportOutcome.IMPORTED -> {
                    StatementReview.pendingWeek = parsed.weekStart
                    PlatformEffects.notice("Imported week of ${parsed.weekStart}")
                }
                StatementImportOutcome.ALREADY -> {
                    StatementReview.pendingWeek = parsed.weekStart
                    PlatformEffects.notice("That week is already imported")
                }
                StatementImportOutcome.CONFLICT -> PlatformEffects.notice("Review replacing week of ${parsed.weekStart}")
            }
        }
    }
    BakiTheme(
        mode = repo.config.themeMode,
        edition = repo.config.edition,
        highContrast = repo.config.highContrast,
        dynamicColor = repo.config.dynamicColor,
        reducedMotion = repo.config.reducedMotion,
    ) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
            AtmosphereBackdrop(
                active = repo.config.atmosphere && !repo.config.highContrast,
                dark = LocalBakiDark.current,
                modifier = Modifier.fillMaxSize(),
            )
            if (Caps.isDesktop && !PhonePreview.active) {
                // Desktop is a separate read-only review surface, not a stretched phone.
                DeskApp(repo)
            } else {
                AppContent(repo)
            }
            val gestureInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            ActionFeedbackOverlay(Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp + gestureInset))
        }
    }
}

/** Static first frame while the encrypted ledger opens off the UI thread. */
@Composable
private fun StartupGate() {
    BakiTheme(mode = "auto") {
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier.size(30.dp).clip(MaterialTheme.shapes.extraSmall).background(BraunCarbon),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(BraunSignalVermilion))
                    }
                    Text(
                        "Baki",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    )
                }
                Spacer(Modifier.height(Space.s))
                Text(
                    "LOCAL LEDGER",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalBakiMono.current,
                    letterSpacing = 1.4.sp,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}

/** Which shift's payouts the sheet is showing. */
private sealed interface PayoutsTarget {
    data object Live : PayoutsTarget
    data class Stored(val shiftId: String) : PayoutsTarget
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppContent(repo: BakiRepo) {
    // read the palette *inside* the theme provider, or every colour falls back to dark
    val scheme = MaterialTheme.colorScheme
    var tab by remember { mutableStateOf(PhonePreview.initialTab) }
    var adding by remember { mutableStateOf(0) }   // 0 none, 2 entry, 3 shift, 4 payout
    var endingShift by remember { mutableStateOf(false) }
    var addMenuOpen by remember { mutableStateOf(PhonePreview.menuOpen) }
    var day by remember { mutableStateOf(todayIso()) }
    var month by remember { mutableStateOf(todayIso().take(7)) }
    var todayTick by remember { mutableStateOf(todayIso()) }
    var editingEntry by remember { mutableStateOf<Entry?>(null) }
    var editingShift by remember { mutableStateOf<Shift?>(null) }
    var entryType by remember { mutableStateOf("expense") }
    var presetCat by remember { mutableStateOf<String?>(null) }
    var presetAmount by remember { mutableStateOf<String?>(null) }
    var presetNote by remember { mutableStateOf<String?>(null) }
    var editingBudgets by remember { mutableStateOf(false) }
    var payoutsTarget by remember { mutableStateOf<PayoutsTarget?>(null) }
    var allocation by remember { mutableStateOf<Pair<String, Long>?>(null) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    suspend fun announceAdded(id: String, label: String, cents: Long) {
        val res = snackbar.showSnackbar(
            "Added $label RM ${rm(cents)}",
            actionLabel = "Undo", duration = SnackbarDuration.Short,
        )
        if (res == SnackbarResult.ActionPerformed) repo.deleteEntry(id)
    }
    fun routeAdded(id: String, type: String, cat: String, cents: Long, odo: Int?) {
        val name = (repo.store.settings.cats.catsOut + repo.store.settings.cats.catsIn)
            .firstOrNull { it.id == cat }?.name ?: cat
        scope.launch { announceAdded(id, name, cents) }
    }

    // A swipe can report the same confirmation twice; never queue two Undo bars for one row.
    val deletingIds = remember { mutableSetOf<String>() }
    fun deleteEntryWithUndo(entry: Entry) {
        if (!deletingIds.add(entry.id)) return
        scope.launch {
            try {
                if (repo.store.entries.none { it.id == entry.id }) return@launch
                val linkedPayment = repo.store.billPayments.firstOrNull { it.entryId == entry.id && it.active }
                if (!repo.deleteEntry(entry.id)) {
                    ActionFeedback.show("Could not delete — enable Allow writes")
                    return@launch
                }
                val res = snackbar.showSnackbar(
                    "Deleted ${entry.note.ifEmpty { categoryLabel(repo.store, entry.cat) }} · RM ${rm(entry.amount)}",
                    actionLabel = "Undo", duration = SnackbarDuration.Short,
                )
                if (res == SnackbarResult.ActionPerformed) {
                    repo.restoreEntry(entry, linkedPayment)
                }
            } finally {
                deletingIds.remove(entry.id)
            }
        }
    }
    LaunchedEffect(Unit) {
        repo.start()
        // roll Today over at midnight; if the user deliberately browsed a past day, leave it there
        while (true) {
            val now = todayIso()
            if (now != todayTick) {
                if (day == todayTick) day = now
                if (month == todayTick.take(7)) month = now.take(7)
                todayTick = now
            }
            delay(30_000)
        }
    }

    var spendCatPreset by remember { mutableStateOf<String?>(null) }
    var moreInitialTab by remember { mutableStateOf<MoreTab?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }

    // notification actions: "+ Payout" and "End shift" come back as intents
    val pendingAction = BakiIntents.pending
    LaunchedEffect(pendingAction) {
        when (pendingAction) {
            "payout" -> if (repo.live != null) adding = 4
            "qr" -> {
                moreInitialTab = MoreTab.SHIFT
                settingsOpen = true
            }
            "end" -> if (repo.live != null) { PlatformEffects.tapFeedback(); endingShift = true }
            "pause" -> repo.live?.let { live ->
                PlatformEffects.tapFeedback()
                if (isPaused(live)) repo.resumeLive() else repo.pauseLive()
            }
        }
        if (pendingAction != null) BakiIntents.pending = null
    }

    var predictiveBackProgress by remember { mutableStateOf(0f) }
    PlatformPredictiveBackHandler(
        enabled = addMenuOpen || adding != 0 || settingsOpen || tab != 0,
        onProgress = { predictiveBackProgress = it },
        onCancel = { predictiveBackProgress = 0f },
        onBack = {
            predictiveBackProgress = 0f
            when {
                addMenuOpen -> addMenuOpen = false
                adding != 0 -> { adding = 0; editingEntry = null; editingShift = null; presetCat = null }
                settingsOpen -> settingsOpen = false
                tab != 0 -> tab = 0
            }
        },
    )


    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        var wideRailExpanded by remember { mutableStateOf(maxWidth >= 840.dp) }
        var railWidthPx by remember { mutableIntStateOf(0) }
        var navHeightPx by remember { mutableIntStateOf(0) }
        val railStart = if (wide && railWidthPx > 0) {
            with(LocalDensity.current) { railWidthPx.toDp() }
        } else if (wide) 88.dp else 0.dp
        val contentStart = if (wide) {
            railStart + ((maxWidth - railStart - 960.dp).coerceAtLeast(0.dp) / 2)
        } else 0.dp
        val barHeight = 80.dp
        val navFloatLift = 14.dp
        val measuredNavHeight = if (navHeightPx > 0) {
            with(LocalDensity.current) { navHeightPx.toDp() }
        } else barHeight
        // sit above the gesture bar, not on top of it
        val gestureInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val barGap = gestureInset
        val snackbarBottom = measuredNavHeight + barGap + 10.dp
        val sheetOpen = adding != 0 || payoutsTarget != null || endingShift
        LaunchedEffect(sheetOpen) { if (sheetOpen) addMenuOpen = false }
        var fabExpanded by remember { mutableStateOf(true) }
        LaunchedEffect(tab) { fabExpanded = true }
        val fabScrollConnection = remember {
            object : NestedScrollConnection {
                override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: NestedScrollSource): androidx.compose.ui.geometry.Offset {
                    if (available.y < -6f) fabExpanded = false
                    else if (available.y > 6f) fabExpanded = true
                    return androidx.compose.ui.geometry.Offset.Zero
                }
            }
        }
        // ---- level 1: the app itself. The modal sheet owns the standard MD3 scrim. ----
        val navBackdrop = rememberLayerBackdrop()
        Box(Modifier.fillMaxSize()) {

    Box(Modifier.fillMaxSize()) {
    val atmosphereActive = repo.config.atmosphere && !repo.config.highContrast
    if (!atmosphereActive) {
        Box(Modifier.fillMaxSize().background(scheme.surface)) {}
        // The system status bar is transparent under edge-to-edge. Paint its inset with the
        // same surface as the app bar so the two never split into different bands.
        Box(
            Modifier
                .fillMaxWidth()
                .height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
                .align(Alignment.TopCenter)
                .background(scheme.surface),
        )
    }
    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = {
            BakiSnackbarHost(snackbar, Modifier.padding(horizontal = Space.m).padding(bottom = snackbarBottom))
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize()
                .nestedScroll(fabScrollConnection)
                .padding(start = contentStart)
                .widthIn(max = 960.dp),
        ) {
            Header(
                repo = repo,
                settingsOpen = settingsOpen,
                onToggleSettings = {
                    PlatformEffects.haptic(Haptic.Tick)
                    addMenuOpen = false
                    settingsOpen = !settingsOpen
                },
            )
            StoreHealth.recoveryWarning?.let { RecoveryBanner(it) }
            if (repo.store.entries.isEmpty() && repo.store.shifts.isEmpty() && repo.status == "offline") {
                FirstRunCard(onOpenMore = { settingsOpen = true })
            }
            val reduceMotion = LocalReducedMotion.current
            val motion = MaterialTheme.motionScheme
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(if (atmosphereActive) Color.Transparent else scheme.surface)
                    .layerBackdrop(navBackdrop),
            ) {
            SharedTransitionLayout {
            AnimatedContent(
                targetState = if (settingsOpen) 5 else tab,
                transitionSpec = {
                    if (reduceMotion) {
                        androidx.compose.animation.EnterTransition.None.togetherWith(androidx.compose.animation.ExitTransition.None)
                    } else {
                        val fade = motion.fastEffectsSpec<Float>()
                        val sharedHeroHop =
                            (initialState == 0 && targetState == 1) ||
                                (initialState == 1 && targetState == 0)
                        if (sharedHeroHop) {
                            // The shared money hero already carries the spatial movement; clear the
                            // outgoing amount in 65ms before fading in the incoming screen.
                            fadeIn(tween(durationMillis = 140, delayMillis = 65))
                                .togetherWith(fadeOut(tween(durationMillis = 65)))
                        } else {
                            val dir = if (targetState >= initialState) 1 else -1
                            val slide = motion.defaultSpatialSpec<IntOffset>()
                            (fadeIn(fade) + slideInHorizontally(slide) { dir * (it / 24) })
                                .togetherWith(fadeOut(fade) + slideOutHorizontally(slide) { -dir * (it / 24) })
                        }
                    }
                },
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val s = 1f - predictiveBackProgress * 0.08f
                    scaleX = s
                    scaleY = s
                    alpha = 1f - predictiveBackProgress * 0.25f
                },
                label = "tab",
            ) { current ->
            CompositionLocalProvider(
                LocalBakiSharedTransitionScope provides this@SharedTransitionLayout,
                LocalBakiAnimatedVisibilityScope provides this,
            ) {
            when (current) {
                0 -> TodayScreen(
                    repo = repo,
                    day = day,
                    today = todayTick,
                    onDay = { day = it },
                    onAdd = {
                        editingEntry = null
                        entryType = "expense"
                        presetCat = null
                        adding = 2
                    },
                    onPayout = { adding = 4 },
                    onPayouts = { payoutsTarget = PayoutsTarget.Live },
                    onEndShift = { endingShift = true },
                    onQuickAdd = { cat, cents ->
                        scope.launch {
                            val id = repo.addExpense(cents, cat, "", todayIso())
                            if (id != null) routeAdded(id, "expense", cat, cents, null)
                        }
                    },
                    onEditEntry = { editingEntry = it; entryType = it.type; adding = 2 },
                    onDeleteEntry = { entry -> deleteEntryWithUndo(entry) },
                    onPreset = { catId ->
                        editingEntry = null
                        entryType = "expense"
                        presetCat = catId
                        presetAmount = null
                        presetNote = null
                        adding = 2
                    },
                    onPrefillEntry = { catId, amountCents ->
                        editingEntry = null
                        entryType = "expense"
                        presetCat = catId
                        presetAmount = "%.2f".format(amountCents / 100.0)
                        presetNote = null
                        adding = 2
                    },
                    onSeeAll = { tab = 1 },
                    onOpenPlan = { settingsOpen = false; tab = 4 },
                    bottomInset = measuredNavHeight + 24.dp,
                )
                1 -> SpendingScreen(
                    repo = repo,
                    month = month,
                    initialCat = spendCatPreset,
                    onConsumedInitialCat = { spendCatPreset = null },
                    onMonth = { month = it },
                    onEditEntry = { editingEntry = it; entryType = it.type; adding = 2 },
                    onRepeatEntry = { entry ->
                        editingEntry = null
                        entryType = entry.type
                        presetCat = entry.cat
                        presetAmount = "%.2f".format(entry.amount / 100.0)
                        presetNote = entry.note
                        adding = 2
                    },
                    onDeleteEntry = { entry -> deleteEntryWithUndo(entry) },
                    bottomInset = measuredNavHeight + 24.dp,
                )
                2 -> ShiftsScreen(
                    repo = repo,
                    onAddShift = { editingShift = null; adding = 3 },
                    onEditShift = { editingShift = it; adding = 3 },
                    onPayouts = { payoutsTarget = PayoutsTarget.Stored(it.id) },
                    bottomInset = measuredNavHeight + 24.dp,
                    onDeleteShift = { shift ->
                        scope.launch {
                            val savedRoute = repo.deleteShift(shift.id)
                            val res = snackbar.showSnackbar(
                                "Deleted shift ${shift.date} ${shift.start}",
                                actionLabel = "Undo", duration = SnackbarDuration.Short,
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                repo.restoreShift(shift, savedRoute)
                            }
                        }
                    },
                )
                3 -> SummaryScreen(
                    repo = repo,
                    store = repo.store,
                    month = month,
                    onMonth = { month = it },
                    onOpenDay = { picked ->
                        day = picked
                        tab = 0
                    },
                    onOpenCategory = { cat ->
                        spendCatPreset = cat
                        tab = 1
                    },
                    bottomInset = measuredNavHeight + 24.dp,
                )
                4 -> PlanScreen(
                    repo = repo,
                    store = repo.store,
                    month = month,
                    onOpenCategory = { cat ->
                        spendCatPreset = cat
                        tab = 1
                    },
                    onManageBills = {
                        moreInitialTab = MoreTab.MONEY
                        settingsOpen = true
                    },
                    bottomInset = measuredNavHeight + 24.dp,
                )
                else -> MoreScreen(
                    repo,
                    initialMoreTab = moreInitialTab,
                    onConsumedInitialTab = { moreInitialTab = null },
                    snackbar = snackbar,
                    bottomInset = measuredNavHeight + 24.dp,
                    onOpenWeek = { tab = 3 },
                    onPayouts = { payoutsTarget = PayoutsTarget.Stored(it.id) },
                    onEditBudgets = { editingBudgets = true; adding = 5 },
                    onAddService = {
                        editingEntry = null
                        entryType = "expense"
                        presetCat = "maintenance"
                        presetAmount = null
                        presetNote = null
                        adding = 2
                    },
                )
            }
            }
            }
            }
            }
        }
    }
    }

    // Adaptive navigation: floating rail on tablets, custom dock on phones.
    if (wide && !sheetOpen) {
        BakiWideNavigation(
            labels = listOf("Today", "Spending", "Shifts", "Summary", "Plan"),
            icons = listOf(BakiIcons.Today, BakiIcons.Receipt, BakiIcons.Car, BakiIcons.Insights, BakiIcons.Wallet),
            selected = if (settingsOpen) -1 else tab,
            expanded = wideRailExpanded,
            onToggle = { wideRailExpanded = !wideRailExpanded },
            onSelect = { i -> PlatformEffects.haptic(Haptic.Tick); addMenuOpen = false; settingsOpen = false; tab = i },
            showAdd = tab == 0 && !repo.readOnly && repo.live == null,
            onAdd = { editingEntry = null; entryType = "expense"; presetCat = null; adding = 2 },
            modifier = Modifier
                .align(Alignment.CenterStart)
                .onSizeChanged { railWidthPx = it.width }
                .testTag("wide-navigation"),
        )
    }

    // A light scrim separates the open menu from the ledger; the dock stays crisp above it.
    val reduceMotion = LocalReducedMotion.current
    if (!wide) {
        AnimatedVisibility(
            visible = addMenuOpen,
            enter = if (reduceMotion) androidx.compose.animation.EnterTransition.None else fadeIn(tween(160)),
            exit = if (reduceMotion) androidx.compose.animation.ExitTransition.None else fadeOut(tween(120)),
        ) {
            Box(
                Modifier.fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { addMenuOpen = false }
                    .semantics { contentDescription = "Dismiss quick actions" },
            )
        }
    }

    // Baki floating nav pill + detached morphing squircle FAB on compact screens.
    val stackFab = LocalDensity.current.fontScale >= 1.3f
    if (!wide && !sheetOpen) {
        val showFab = !repo.readOnly && repo.live == null
        val fabLabel = when (tab) {
            1 -> "Expense"
            2 -> "Shift"
            else -> "Log"
        }
        if (!stackFab) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = Space.m)
                    .padding(bottom = navFloatLift)
                    .onSizeChanged { navHeightPx = it.height },
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BakiBottomNavigation(
                    labels = listOf("Today", "Spend", "Shifts", "Stats", "Plan"),
                    icons = listOf(BakiIcons.Today, BakiIcons.Receipt, BakiIcons.Car, BakiIcons.Insights, BakiIcons.Wallet),
                    selected = if (settingsOpen) -1 else tab,
                    onSelect = { i -> PlatformEffects.haptic(Haptic.SegmentTick); addMenuOpen = false; settingsOpen = false; tab = i },
                    action = null,
                    compactDock = true,
                    backdrop = navBackdrop,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bottom-navigation"),
                )
                if (showFab) {
                    BakiMorphFab(
                        label = fabLabel,
                        open = addMenuOpen,
                        onClick = { PlatformEffects.haptic(Haptic.Tick); addMenuOpen = !addMenuOpen },
                    )
                }
            }
        } else {
            BakiBottomNavigation(
                labels = listOf("Today", "Spend", "Shifts", "Stats", "Plan"),
                icons = listOf(BakiIcons.Today, BakiIcons.Receipt, BakiIcons.Car, BakiIcons.Insights, BakiIcons.Wallet),
                selected = if (settingsOpen) -1 else tab,
                onSelect = { i -> PlatformEffects.haptic(Haptic.SegmentTick); addMenuOpen = false; settingsOpen = false; tab = i },
                action = null,
                backdrop = navBackdrop,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = navFloatLift)
                    .onSizeChanged { navHeightPx = it.height }
                    .testTag("bottom-navigation"),
            )
            if (showFab) {
                BakiMorphFab(
                    label = fabLabel,
                    open = addMenuOpen,
                    onClick = { PlatformEffects.haptic(Haptic.Tick); addMenuOpen = !addMenuOpen },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = Space.l, bottom = measuredNavHeight + 12.dp),
                )
            }
        }
    }

    // M3 Expressive quick-action menu, blooming above the detached FAB.
    val menuMotion = MaterialTheme.motionScheme
    val menuEnter = if (reduceMotion) snap<Float>() else menuMotion.defaultSpatialSpec<Float>()
    val menuSlide = if (reduceMotion) snap<IntOffset>() else menuMotion.defaultSpatialSpec<IntOffset>()
    if (!wide) {
        Box(
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = if (stackFab) measuredNavHeight + 76.dp else measuredNavHeight + 12.dp),
            contentAlignment = Alignment.BottomEnd,
        ) {
            AnimatedVisibility(
                visible = addMenuOpen,
                enter = if (reduceMotion) androidx.compose.animation.EnterTransition.None else {
                    fadeIn(tween(140)) + scaleIn(
                        animationSpec = menuEnter,
                        initialScale = 0.72f,
                        transformOrigin = TransformOrigin(1f, 1f),
                    ) + slideInVertically(menuSlide) { it / 2 }
                },
                exit = if (reduceMotion) androidx.compose.animation.ExitTransition.None else {
                    fadeOut(tween(120)) + scaleOut(
                        animationSpec = tween(140),
                        targetScale = 0.8f,
                        transformOrigin = TransformOrigin(1f, 1f),
                    ) + slideOutVertically(tween(140)) { it / 3 }
                },
            ) {
                QuickActionsMenu(
                    onSpending = {
                        addMenuOpen = false
                        editingEntry = null
                        entryType = "expense"
                        presetCat = null
                        adding = 2
                    },
                    onIncome = {
                        addMenuOpen = false
                        editingEntry = null
                        entryType = "income"
                        presetCat = null
                        adding = 2
                    },
                    onShift = {
                        addMenuOpen = false
                        editingShift = null
                        adding = 3
                    },
                    onQr = {
                        addMenuOpen = false
                        moreInitialTab = MoreTab.SHIFT
                        settingsOpen = true
                    },
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        repo.ensureRecoverySnapshot()
        repo.postAllStatementIncome()
    }

    LaunchedEffect(repo.live?.start) {
        if (repo.live != null) addMenuOpen = false
    }


    // ---- level 2: the sheets sit above everything, on a scrim over the blurred app ----
    if (endingShift) {
        val liveNow = repo.live
        if (liveNow != null) {
            val endLastOdo = remember(repo.store) {
                listOfNotNull(
                    repo.store.entries.mapNotNull { it.odo?.takeIf { o -> o > 0 } }.maxOrNull(),
                    repo.store.odometerReadings.map { it.km }.filter { it > 0 }.maxOrNull(),
                    repo.store.shifts.mapNotNull { it.odoEnd?.toInt()?.takeIf { o -> o > 0 } }.maxOrNull(),
                ).maxOrNull()
            }
            EndShiftSheet(
                store = repo.store,
                live = liveNow,
                lastOdometerKm = endLastOdo,
                onDismiss = { endingShift = false },
                onConfirmEnd = { gross, inc, extra, reimb, note, odoEnd ->
                    endingShift = false
                    scope.launch {
                        repo.endLive(
                            overrideGrossCents = gross,
                            incentiveCents = inc,
                            extraCents = extra,
                            reimbursedTolls = reimb,
                            note = note,
                            odoEnd = odoEnd,
                        )
                        ActionFeedback.show("Shift saved")
                    }
                },
                onDiscard = {
                    endingShift = false
                    repo.discardLive()
                    ActionFeedback.show("Live shift discarded")
                },
            )
        } else {
            LaunchedEffect(Unit) { endingShift = false }
        }
    }

    payoutsTarget?.let { target ->
        val liveShift = repo.live
        val stored = (target as? PayoutsTarget.Stored)
            ?.let { t -> repo.store.shifts.firstOrNull { it.id == t.shiftId } }
        val payouts = when (target) {
            PayoutsTarget.Live -> liveShift?.payouts.orEmpty()
            is PayoutsTarget.Stored -> stored?.payouts.orEmpty()
        }
        val title = when (target) {
            PayoutsTarget.Live -> "Shift payouts"
            is PayoutsTarget.Stored -> "Payouts · ${prettyDate(stored?.date.orEmpty())}"
        }
        val allocationWeek = stored?.let { weekStartOf(it.date) }
        val statementCents = allocationWeek?.let { week ->
            repo.store.statements[week]?.let { (it.weekly * 100).roundToLong() }
        } ?: 0L
        val allocationCapacity = allocationWeek?.let { statementAllocationCapacity(repo.store, it) } ?: 0L
        val alreadyAllocated = allocationWeek?.let { week ->
            repo.store.shifts.any { shift -> shift.payouts.any { it.source == "statement:$week" } }
        } == true
        val canAllocate = stored != null && !repo.readOnly && statementCents > 0 && allocationCapacity > 0 && !alreadyAllocated
        PayoutsSheet(
            title = title,
            payouts = payouts,
            recordedCents = stored?.let { (it.gross + it.incentive).coerceAtLeast(0L) },
            editable = !repo.readOnly,
            onAllocateStatement = if (canAllocate && allocationWeek != null) {
                { allocation = allocationWeek to minOf(statementCents, allocationCapacity) }
            } else null,
            onEdit = { index, cents ->
                scope.launch {
                    when (target) {
                        PayoutsTarget.Live -> repo.updatePayout(index, cents)
                        is PayoutsTarget.Stored -> repo.updateShiftPayout(target.shiftId, index, cents)
                    }
                    ActionFeedback.show("Payout updated")
                }
            },
            onDelete = { index ->
                scope.launch {
                    val removed = when (target) {
                        PayoutsTarget.Live -> repo.removePayout(index)
                        is PayoutsTarget.Stored -> repo.removeShiftPayout(target.shiftId, index)
                    }
                    if (removed != null) {
                        val res = snackbar.showSnackbar(
                            "Payout removed · RM ${rm(removed.c)}",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Long,
                        )
                        if (res == SnackbarResult.ActionPerformed) {
                            when (target) {
                                PayoutsTarget.Live -> repo.insertPayout(index, removed)
                                is PayoutsTarget.Stored -> repo.insertShiftPayout(target.shiftId, index, removed)
                            }
                        }
                    }
                }
            },
            onAdd = { cents ->
                scope.launch {
                    when (target) {
                        PayoutsTarget.Live -> repo.addPayout(cents)
                        is PayoutsTarget.Stored -> repo.addShiftPayout(target.shiftId, cents)
                    }
                    ActionFeedback.show("Payout added")
                }
            },
            onDismiss = { payoutsTarget = null },
        )
    }

    allocation?.let { (week, cents) ->
        BakiAlertDialog(
            onDismissRequest = { allocation = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Allocate statement payout") },
            text = {
                Text(
                    "Allocate RM ${rm(cents)} from the week of $week across the unpaid shift gaps. " +
                        "These payouts will be labelled as statement-funded, not observed cash.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    allocation = null
                    scope.launch {
                        val n = repo.allocateStatementPayout(week, cents)
                        payoutsTarget = null
                        ActionFeedback.show(
                            if (n > 0) "Allocated RM ${rm(cents)} across $n shift${if (n == 1) "" else "s"}"
                            else "Nothing to allocate"
                        )
                    }
                }) { Text("Allocate", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { allocation = null }) { Text("Cancel") } },
        )
    }

    QuickCaptureRequest.pending?.let { request ->
        if (repo.readOnly) {
            LaunchedEffect(request) {
                QuickCaptureRequest.clear()
                ActionFeedback.show("Quick add needs writes enabled")
            }
        } else {
            val quickLastOdo = remember(repo.store) {
                listOfNotNull(
                    repo.store.entries.mapNotNull { it.odo?.takeIf { o -> o > 0 } }.maxOrNull(),
                    repo.store.odometerReadings.map { it.km }.filter { it > 0 }.maxOrNull(),
                    repo.store.shifts.mapNotNull { it.odoEnd?.toInt()?.takeIf { o -> o > 0 } }.maxOrNull(),
                ).maxOrNull()
            }
            val recentAmounts = remember(repo.store) {
                repo.store.entries
                    .sortedByDescending { it.loggedAt.ifBlank { it.updated } }
                    .groupBy { it.cat }
                    .mapValues { (_, list) -> list.map { it.amount }.distinct().take(3) }
            }
            QuickCaptureSheet(
                request = request,
                settings = repo.store.settings,
                lastOdometerKm = quickLastOdo,
                recentAmounts = recentAmounts,
                onDismiss = { QuickCaptureRequest.clear() },
                onMoreDetails = { chosenType, chosenCat, cents, note, odoText ->
                    QuickCaptureRequest.clear()
                    adding = 2
                    entryType = chosenType
                    presetCat = chosenCat
                    presetAmount = if (cents > 0) "%.2f".format(cents / 100.0) else null
                    presetNote = note.ifBlank { odoText.takeIf { it.isNotBlank() }?.let { "odo $it" } }
                },
                onSave = { type, cents, cat, note, odo ->
                    QuickCaptureRequest.clear()
                    scope.launch {
                        val id = repo.addEntry(type, cents, cat, note, todayIso(), odo)
                        ActionFeedback.show(
                            if (id != null) "Added RM ${rm(cents)} · ${categoryLabel(repo.store, cat)}"
                            else "Could not add — check writes"
                        )
                    }
                },
            )
        }
    }

    when (adding) {
        2 -> EntryDialog(
            existing = editingEntry,
            initialType = entryType,
            initialCat = presetCat,
            initialAmount = presetAmount,
            initialNote = presetNote,
            settings = repo.store.settings,
            entries = repo.store.entries,
            day = day,
            lastOdometerKm = remember(repo.store) {
                listOfNotNull(
                    repo.store.entries.mapNotNull { it.odo?.takeIf { o -> o > 0 } }.maxOrNull(),
                    repo.store.odometerReadings.map { it.km }.filter { it > 0 }.maxOrNull(),
                    repo.store.shifts.mapNotNull { it.odoEnd?.toInt()?.takeIf { o -> o > 0 } }.maxOrNull(),
                ).maxOrNull()
            },
            autoFocusAmount = editingEntry == null && presetAmount == null,
            onDismiss = { adding = 0; editingEntry = null; presetCat = null; presetAmount = null; presetNote = null },
            onSave = { type, cents, cat, note, date, odoAtFill ->
                presetCat = null
                presetAmount = null
                presetNote = null
                val target = editingEntry
                adding = 0; editingEntry = null
                scope.launch {
                    if (target == null) {
                        val id = repo.addEntry(type, cents, cat, note, date, odoAtFill)
                        if (id != null) routeAdded(id, type, cat, cents, odoAtFill)
                    } else {
                        repo.updateEntry(target, type, cents, cat, note, date, odoAtFill, clearOdo = odoAtFill == null && target.odo != null)
                        val res = snackbar.showSnackbar(
                            "Saved · was ${target.note.ifEmpty { categoryLabel(repo.store, target.cat) }} RM ${rm(target.amount)}",
                            actionLabel = "Undo", duration = SnackbarDuration.Long,
                        )
                        if (res == SnackbarResult.ActionPerformed) {
                            repo.updateEntry(target, target.type, target.amount, target.cat, target.note, target.date, target.odo, clearOdo = target.odo == null)
                        }
                    }
                }
            },
            onDelete = { entry ->
                adding = 0; editingEntry = null
                deleteEntryWithUndo(entry)
            },
        )
        3 -> ShiftDialog(
            store = repo.store,
            existing = editingShift,
            onPayouts = { shift ->
                adding = 0; editingShift = null
                payoutsTarget = PayoutsTarget.Stored(shift.id)
            },
            onDismiss = { adding = 0; editingShift = null },
            onSave = { date, start, hours, km, gross, extra, note, kmPerLitre, odoS, odoE, reimbursed, incentiveCents, breakMin ->
                val target = editingShift
                adding = 0; editingShift = null
                scope.launch {
                    if (target == null) {
                        repo.addShift(
                            date, start, hours, km, gross, extra,
                            note = note, odoStart = odoS, odoEnd = odoE,
                            reimbursedTolls = reimbursed,
                            incentiveCents = incentiveCents,
                            breakMinutes = breakMin,
                        )
                    } else {
                        repo.updateShift(
                            target, date, start, hours, km, gross, extra, note, kmPerLitre,
                            odoS, odoE, reimbursed, incentiveCents, breakMin,
                        )
                        val res = snackbar.showSnackbar(
                            "Shift saved · was RM ${rm(target.gross)}",
                            actionLabel = "Undo", duration = SnackbarDuration.Long,
                        )
                        if (res == SnackbarResult.ActionPerformed) {
                            repo.updateShift(
                                target, target.date, target.start, target.hours, target.km,
                                target.gross, target.extra, target.note, target.kmPerLitre,
                                target.odoStart, target.odoEnd, target.reimbursedTolls,
                                target.incentive, target.breakMinutes,
                            )
                        }
                    }
                }
            },
            onCalibrate = { factor -> scope.launch { repo.setGpsCorrection(factor) } },
            onDelete = { shift ->
                adding = 0; editingShift = null
                scope.launch {
                    val savedRoute = repo.deleteShift(shift.id)
                    val res = snackbar.showSnackbar(
                        message = "Deleted shift ${shift.date} ${shift.start}",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short,
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        repo.restoreShift(shift, savedRoute)
                    }
                }
            },
        )
        5 -> BudgetSheet(
            repo = repo,
            onDismiss = { adding = 0; editingBudgets = false },
            onSave = { cap, limits, carry ->
                // App-level scope: the sheet may disappear while these writes are still in flight.
                scope.launch {
                    try {
                        repo.setDailyFoodCap(cap)
                        repo.setBudgets(limits)
                        repo.setEnvelopeCarry(carry)
                    } finally {
                        adding = 0
                        editingBudgets = false
                    }
                }
            },
        )
        4 -> AddPayoutDialog(
            onDismiss = { adding = 0 },
            onAdd = { cents -> repo.addPayout(cents); adding = 0 },
        )
    }

    }
    }


}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FirstRunCard(onOpenMore: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = Space.s)) {
        BlankLedger(
            stamp = "no data",
            title = "Let's get connected",
            hint = "Baki is empty and offline. Point it at the server in More → App, then enable writes.",
        )
        Spacer(Modifier.height(Space.s))
        FilledTonalButton(
            onClick = onOpenMore,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        ) {
            Text("Open setup", style = MaterialTheme.typography.labelLargeEmphasized)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Header(
    repo: BakiRepo,
    settingsOpen: Boolean = false,
    onToggleSettings: () -> Unit = {},
) {
    val status = repo.status
    val scope = rememberCoroutineScope()
    val ink = when (status) {
        "synced" -> MaterialTheme.colorScheme.onSurfaceVariant
        "offline" -> MaterialTheme.colorScheme.onSurfaceVariant
        "cached" -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.primary
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .padding(start = Space.l, end = Space.m, top = Space.xs, bottom = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BakiBrandMark()
        Spacer(Modifier.width(10.dp))
        Text(
            "Baki",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        )
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .clip(MaterialTheme.shapes.extraSmall)
                .clickable(enabled = status != "syncing") {
                    PlatformEffects.haptic(Haptic.Tick)
                    scope.launch { runCatching { repo.sync() } }
                }
                .semantics {
                    role = Role.Button
                    contentDescription = "Sync now, currently $status"
                },
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = ink.copy(alpha = 0.13f),
                contentColor = ink,
                border = BorderStroke(1.dp, ink.copy(alpha = 0.35f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (status == "syncing") {
                        LoadingIndicator(modifier = Modifier.size(13.dp), color = ink)
                    } else {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(ink))
                    }
                    Text(
                        if (status == "syncing") "Syncing" else status.replaceFirstChar { it.titlecase() },
                        color = ink,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
        Spacer(Modifier.width(Space.xs))
        Surface(
            onClick = onToggleSettings,
            shape = CircleShape,
            color = if (settingsOpen) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = if (settingsOpen) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(40.dp)
                .testTag("header-settings")
                .semantics {
                    role = Role.Button
                    selected = settingsOpen
                    contentDescription = if (settingsOpen) "Close settings" else "Settings"
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (settingsOpen) BakiIcons.Close else BakiIcons.Settings,
                    contentDescription = null,
                    modifier = Modifier.size(IconSize.row),
                )
            }
        }
    }
}

@Composable
private fun QuickActionsMenu(
    onSpending: () -> Unit,
    onIncome: () -> Unit,
    onShift: () -> Unit,
    onQr: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val dynamic = LocalBakiDynamicColor.current
    val spendingSignal = if (dynamic) scheme.error else BraunSignalVermilion
    val incomeSignal = if (dynamic) scheme.secondary else BraunSignalGreen
    val shiftSignal = if (dynamic) scheme.tertiary else BraunSignalYellow
    val qrSignal = if (dynamic) scheme.outline else BraunTitanium
    Surface(
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerHigh,
        contentColor = scheme.onSurface,
        shadowElevation = 10.dp,
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier.widthIn(max = 300.dp),
    ) {
        Column(Modifier.padding(vertical = Space.xs)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "/ QUICK ENTRY",
                    color = scheme.onSurfaceVariant,
                    fontFamily = LocalBakiMono.current,
                    letterSpacing = 1.2.sp,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    "01–04",
                    color = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                    fontFamily = LocalBakiMono.current,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                )
            }
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
            SlipAction("Add spending", BakiIcons.Receipt, index = "01", signalColor = spendingSignal, staggerMs = 70, onClick = onSpending)
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
            SlipAction("Add income", BakiIcons.Wallet, index = "02", signalColor = incomeSignal, staggerMs = 35, onClick = onIncome)
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
            SlipAction("Log shift", BakiIcons.Car, index = "03", signalColor = shiftSignal, staggerMs = 15, onClick = onShift)
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
            SlipAction("Payment QR", BakiIcons.Phone, index = "04", signalColor = qrSignal, onClick = onQr)
        }
    }
}

@Composable
private fun SlipAction(
    label: String,
    icon: ImageVector,
    index: String,
    signalColor: Color,
    staggerMs: Long = 0,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReducedMotion.current
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var shown by remember { mutableStateOf(reduced) }
    LaunchedEffect(Unit) {
        if (!reduced && staggerMs > 0) delay(staggerMs)
        shown = true
    }
    val enter by animateFloatAsState(
        targetValue = if (shown) 1f else 0.75f,
        animationSpec = if (reduced) snap() else motion.defaultSpatialSpec(),
        label = "slipItemEnter",
    )
    val press by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = if (reduced) snap() else motion.fastSpatialSpec(),
        label = "slipItemPress",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = enter * press
                scaleY = enter * press
                transformOrigin = TransformOrigin(1f, 1f)
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    PlatformEffects.haptic(Haptic.Tick)
                    onClick()
                },
            )
            .heightIn(min = 52.dp)
            .padding(horizontal = Space.m, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(signalColor),
        )
        Box(
            Modifier
                .size(32.dp)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(scheme.surfaceContainerLow)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), MaterialTheme.shapes.extraSmall),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(16.dp))
        }
        Text(
            label,
            color = scheme.onSurface,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.weight(1f),
        )
        Text(
            index,
            color = scheme.onSurfaceVariant,
            fontFamily = LocalBakiMono.current,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QuickActionTab(open: Boolean, onClick: () -> Unit) {
    val reduced = LocalReducedMotion.current
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = if (reduced) snap() else motion.fastSpatialSpec(),
        label = "actionTabScale",
    )
    val radius by animateDpAsState(
        targetValue = if (pressed || open) ActionTabPressedRadius else ActionTabRadius,
        animationSpec = if (reduced) snap() else motion.defaultSpatialSpec(),
        label = "actionTabRadius",
    )
    val rotation by animateFloatAsState(
        targetValue = if (open) 45f else 0f,
        animationSpec = if (reduced) snap() else motion.defaultSpatialSpec(),
        label = "addMenuRotation",
    )
    val sheen = remember { Animatable(1f) }
    var sheenPrimed by remember { mutableStateOf(true) }
    LaunchedEffect(open, reduced) {
        if (reduced) {
            sheen.snapTo(1f)
        } else if (sheenPrimed) {
            sheenPrimed = false
            sheen.snapTo(1f)
        } else {
            sheen.snapTo(0f)
            sheen.animateTo(1f, tween(300))
        }
    }
    val sheenColor = MaterialTheme.colorScheme.onPrimary
    val shape = RoundedCornerShape(radius)
    Box(
        Modifier
            .size(48.dp)
            .testTag("quick-actions")
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(MaterialTheme.colorScheme.primary)
            .drawWithContent {
                drawContent()
                if (!reduced && sheen.value < 1f) {
                    val x = size.width * (-0.5f + sheen.value * 2f)
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                sheenColor.copy(alpha = 0.16f),
                                Color.Transparent,
                            ),
                            start = Offset(x, 0f),
                            end = Offset(x + size.width * 0.55f, size.height),
                        ),
                    )
                }
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
            ) {
                PlatformEffects.haptic(Haptic.Tick)
                onClick()
            }
            .semantics {
                contentDescription = if (open) "Close quick actions" else "Open quick actions"
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "+",
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.rotate(rotation),
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Hero(label: String, amountCents: Long, bloom: BloomKind = BloomKind.TODAY) {
    val mood = if (amountCents < 0L) BloomMood.NEGATIVE else BloomMood.NORMAL
    Column(Modifier.fillMaxWidth()) {
        PhoneSectionLabel(label)
        Spacer(Modifier.height(Space.s))
        BakiCoverBoard(Modifier.fillMaxWidth(), bloom = bloom, mood = mood, sharedKey = if (label == "MONEY OUT") "baki-money-hero" else null) {
            val board = LocalBakiBoard.current
            HeroAmount(
                cents = amountCents,
                reducedMotion = LocalReducedMotion.current,
                fontFamily = archivoVariableFontFamily(800, 75f),
                currencyFontFamily = archivoVariableFontFamily(350, 112f),
                decimalFontFamily = archivoVariableFontFamily(550, 92f),
                ink = board.ink,
                decimalInk = board.ink,
                largeText = false,
                height = 180.dp,
                description = label.lowercase(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
fun RowCard(
    title: String,
    sub: String,
    amount: String,
    amountTint: Color = Color.Unspecified,
    dotTint: Color = Color.Unspecified,
    icon: ImageVector? = null,
    onLongPress: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    running: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    receipt: Boolean = false,
    compact: Boolean = false,
    shape: androidx.compose.ui.graphics.Shape? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val rowShape = shape ?: if (receipt) ReceiptCorner else MaterialTheme.shapes.extraLarge
    val ink = if (amountTint == Color.Unspecified) scheme.onSurface else amountTint
    val dot = if (dotTint == Color.Unspecified) ink else dotTint
    val gestureScope = rememberCoroutineScope()
    var acted by remember { mutableStateOf(false) }
    val swipe = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled && !acted) {
                acted = true
                when (value) {
                    SwipeToDismissBoxValue.StartToEnd -> onLongPress?.invoke()
                    SwipeToDismissBoxValue.EndToStart -> onDelete?.invoke()
                    else -> {}
                }
                gestureScope.launch { delay(650); acted = false }
            }
            false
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
        enableDismissFromStartToEnd = onLongPress != null,
        enableDismissFromEndToStart = onDelete != null,
        backgroundContent = {
            val editing = swipe.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            if (swipe.dismissDirection != SwipeToDismissBoxValue.Settled) {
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
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        },
    ) {
    val a11yActions = buildList {
        if (onClick != null) add(CustomAccessibilityAction("Open") { onClick(); true })
        if (onLongPress != null) add(CustomAccessibilityAction("Edit") { onLongPress(); true })
        if (onAction != null && actionLabel != null) add(CustomAccessibilityAction(actionLabel) { onAction(); true })
        if (onDelete != null) add(CustomAccessibilityAction("Delete") { onDelete(); true })
    }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .then(
                    Modifier.clip(rowShape).background(
                        if (receipt) scheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
                    )
                )
                .then(
                    if (onClick != null || onLongPress != null) Modifier.pointerInput(title) {
                        detectTapGestures(
                            onTap = { (onClick ?: onLongPress)?.invoke() },
                            onLongPress = { onLongPress?.invoke() },
                        )
                    } else Modifier
                )
                .semantics {
                    customActions = a11yActions
                    contentDescription = buildString {
                        append(title)
                        if (amount.isNotBlank()) append(", $amount")
                        actionLabel?.let { append(", $it available") }
                    }
                }
                .heightIn(min = if (compact) 48.dp else 0.dp)
                .padding(vertical = if (compact) 6.dp else if (receipt) Space.m else Space.l, horizontal = if (receipt) Space.s else Space.l),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Box(
                    Modifier
                        .size(if (compact) 28.dp else if (receipt) GroupTokens.IconWellSize else 34.dp)
                        .clip(if (receipt) GroupTokens.IconWellShape else InstrumentStampShape)
                        .background(scheme.primaryContainer.copy(alpha = 0.75f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(icon, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(if (compact) 16.dp else IconSize.inline)) }
                Spacer(Modifier.width(if (compact) Space.s else Space.m))
            } else {
                Box(
                    Modifier
                        .width(3.dp)
                        .height(22.dp)
                        .clip(CircleShape)
                        .background(dot.copy(alpha = 0.65f)),
                )
                Spacer(Modifier.width(Space.m))
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = scheme.onSurface, style = (if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge).copy(fontWeight = FontWeight.Bold))
                if (sub.isNotEmpty()) Text(sub, color = scheme.onSurfaceVariant, style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(amount, color = ink, style = (if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium).copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
                if (running != null) Text(running, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                if (actionLabel != null && onAction != null) {
                    if (receipt) {
                        Text(
                            actionLabel,
                            color = scheme.primary,
                            fontFamily = LocalBakiMono.current,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier
                                .heightIn(min = Control.primary)
                                .clickable(onClick = onAction)
                                .padding(horizontal = Space.s, vertical = Space.xs),
                        )
                    } else {
                        Box(
                            Modifier
                                .heightIn(min = 40.dp)
                                .clip(CircleShape)
                                .background(scheme.primary.copy(alpha = 0.11f))
                                .clickable(onClick = onAction)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                actionLabel,
                                color = scheme.primary,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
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
private fun SectionTitle(text: String, trailing: String = "") {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.semantics { heading() },
        )
        if (trailing.isNotEmpty()) Text(trailing, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun bakiFieldColorsPublic(): TextFieldColors = bakiFieldColors()

@Composable
private fun bakiFieldColors(): TextFieldColors {
    val scheme = MaterialTheme.colorScheme
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = scheme.onSurface, unfocusedTextColor = scheme.onSurface,
        focusedBorderColor = scheme.primary, unfocusedBorderColor = scheme.onSurfaceVariant,
        focusedLabelColor = scheme.primary, unfocusedLabelColor = scheme.onSurfaceVariant,
        cursorColor = scheme.primary,
        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LiveCard(
    repo: BakiRepo,
    live: LiveShift,
    onPayout: () -> Unit,
    onPayouts: () -> Unit = {},
    onQuickLog: (String) -> Unit = {},
    onEndShift: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    var now by remember { mutableStateOf(nowMillis()) }
    var ending by remember { mutableStateOf(false) }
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
    val netCents = (net * 100).toLong()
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

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            liveClock(worked),
                            color = cockpitInk,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                        Text(
                            "since ${startClock(live.start)}",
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
                        "${"%.1f".format(live.km)} km",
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
                        targetValue = (be.earned / be.costs).toFloat().coerceIn(0f, 1f),
                        animationSpec = BakiMotion.tweenOrSnap(BakiMotion.GaugeMs),
                        label = "liveBreakEven",
                    )

                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Break-even", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        Text(
                            if (be.covered) "Covered" else be.minutesToGo?.let { "${it.toInt()} min to go" } ?: "Add a payout",
                            color = if (be.covered) bakiSuccessColor() else scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        )
                    }
                    BraunGaugeBar(
                        progress = beFrac,
                        color = if (be.covered) bakiSuccessColor() else scheme.primary,
                    )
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
                            append("${"%.1f".format(live.km)} km")
                            if (breakMs > 0) append(" · ${liveClock(breakMs)} break")
                        },
                        scheme.onSurfaceVariant,
                    )
                    val coverUntil = remember(repo.store, now) { coverPaidUntil(repo.store) }
                    if (coverUntil != null) {
                        val coverRemMin = ((coverUntil - now) / 60_000L).toInt()
                        if (coverRemMin in 1..180) {
                            LiveMetric(
                                "Cover renews",
                                if (coverRemMin >= 60) "${coverRemMin / 60}h ${coverRemMin % 60}m" else "${coverRemMin}m",
                                if (coverRemMin <= 30) scheme.error else scheme.onSurface,
                            )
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
                    PlatformEffects.haptic(Haptic.Tick)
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
                    PlatformEffects.haptic(Haptic.Tick)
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            listOf("toll" to "+ Toll", "fuel" to "+ Fuel", "food" to "+ Food").forEach { (catId, label) ->
                val chipInter = remember { MutableInteractionSource() }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = scheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Control.primary)
                        .bakiPressSquish(chipInter)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(interactionSource = chipInter, indication = androidx.compose.foundation.LocalIndication.current) {
                            PlatformEffects.haptic(Haptic.Tick)
                            onQuickLog(catId)
                        }
                        .semantics {
                            role = Role.Button
                            contentDescription = "Quick log $catId"
                        },
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = Space.s)) {
                        Text(
                            label,
                            color = scheme.onSurface,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        )
                    }
                }
            }
        }
    }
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

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MonthHeader(month: String, onChange: (String) -> Unit, subtitle: String? = null) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        ShapeNavButton(
            label = "‹",
            enabled = true,
            onClick = { onChange(addDays("$month-01", -1).take(7)) },
            description = "Previous month",
        )
        Column(
            Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.medium)
                .clickable {
                    PlatformEffects.haptic(Haptic.Tick)
                    onChange(todayIso().take(7))
                }
                .padding(vertical = Space.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PhoneSectionLabel("month in play", color = scheme.primary, style = MaterialTheme.typography.labelSmall)
            Text(
                monthLabel(month),
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
        }
        ShapeNavButton(
            label = "›",
            enabled = true,
            onClick = { onChange(addDays(endOfMonth(month), 1).take(7)) },
            description = "Next month",
        )
    }
}

fun monthLabel(month: String): String {
    val d = kotlinx.datetime.LocalDate.parse("$month-01")
    val name = d.month.name.lowercase().replaceFirstChar { it.uppercase() }
    return "$name ${d.year}"
}

fun endOfMonth(month: String): String = addDays(addDays("$month-01", 32).take(7) + "-01", -1)


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpendingScreen(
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
        catFilter != "all" -> "SPENT · ${(catName ?: catFilter).uppercase()}"
        query.isNotBlank() -> "SPENT · ${entries.size} MATCH(ES)"
        else -> "MONEY OUT"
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

/**
 * Receipt header rule: title left, total right. At large type the total drops under the title
 * instead of fighting it for the same line, where a wrapped title used to collide with the total.
 */
@Composable
internal fun ReceiptHeader(title: String, trailing: String) {
    val scheme = MaterialTheme.colorScheme
    val titleStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
    val trailingStyle = MaterialTheme.typography.labelSmall.copy(
        fontFeatureSettings = "tnum",
        fontWeight = FontWeight.Bold,
    )
    if (LocalDensity.current.fontScale >= 1.3f) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                title,
                color = scheme.onSurfaceVariant,
                fontFamily = LocalBakiMono.current,
                letterSpacing = 1.1.sp,
                style = titleStyle,
            )
            Spacer(Modifier.height(Space.xs))
            Text(trailing, color = scheme.onSurface, style = trailingStyle)
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                color = scheme.onSurfaceVariant,
                fontFamily = LocalBakiMono.current,
                letterSpacing = 1.1.sp,
                style = titleStyle,
                modifier = Modifier.weight(1f),
            )
            Text(trailing, color = scheme.onSurface, style = trailingStyle)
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

@Composable
private fun ShiftWeekReceipt(
    week: String,
    rows: List<Pair<Shift, ShiftMetrics>>,
    reduceMotion: Boolean,
    onEditShift: (Shift) -> Unit,
    onPayouts: (Shift) -> Unit,
    onDeleteShift: (Shift) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var linesIn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { linesIn = true }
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
                ReceiptLine(index, reduceMotion, linesIn, onDelete = { onDeleteShift(sh) }) { requestDelete ->
                    RowCard(
                        sh.start.ifBlank { "Shift" },
                        "${weekdayShort(sh.date)} ${prettyDateShort(sh.date)} · ${"%.0f".format(m.km)} km · ${"%.1f".format(m.hrs)}h$hrStr",
                        "RM ${rm(m.net)}",
                        scheme.onSurface,
                        actionLabel = if (!truth.isSettled && truth.outstanding > 0L) "RM ${rm(truth.outstanding)} due" else null,
                        onAction = if (!truth.isSettled && truth.outstanding > 0L) { { onPayouts(sh) } } else null,
                        onClick = { onEditShift(sh) },
                        onLongPress = { onEditShift(sh) },
                        onDelete = requestDelete,
                        receipt = true,
                        shape = m3eGroupShape(index, rows.size),
                    )
                }
            }
        }
    }
        }
}

@Composable
private fun ShiftsScreen(
    repo: BakiRepo,
    onAddShift: () -> Unit,
    onEditShift: (Shift) -> Unit,
    onPayouts: (Shift) -> Unit,
    onDeleteShift: (Shift) -> Unit,
    bottomInset: androidx.compose.ui.unit.Dp = 188.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val store = repo.store
    val cfg = store.settings.profit
    val rows = remember(store) {
        val overheadByMonth = store.shifts.groupBy { it.date.take(7) }
            .mapValues { (m, _) -> overheadPerHour(store, m) }
        store.shifts.sortedByDescending { it.date }.map { it to shiftMetrics(it, cfg, overheadByMonth[it.date.take(7)] ?: 0.0) }
    }
    val hours = remember(store) { rows.sumOf { it.first.hours } }
    val net = remember(store) { rows.sumOf { it.second.net } }
    val rowsByWeek = remember(rows) {
        rows.groupBy { weekStartOf(it.first.date) }.toSortedMap(compareByDescending { it })
    }

    M3eContractingHeroScaffold(
        listState = listState,
        resetKey = rows.size,
        compactLabel = "All-time shift net",
        compactCents = cents(net),
        expandedHero = { Hero("ALL-TIME SHIFT NET", cents(net), BloomKind.SHIFTS) },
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
                    "all time · tap a shift to edit or add payout",
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(Space.s))
                TextButton(
                    onClick = onAddShift,
                    contentPadding = PaddingValues(horizontal = Space.s, vertical = 0.dp),
                ) { Text("+ Add shift", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
                Spacer(Modifier.height(Space.m))
            }
        }
        if (rows.isEmpty()) item {
            EmptyState("No shifts yet", "The road is waiting. Add a shift and see what it really paid.", stamp = "no shifts")
        }
        rowsByWeek.forEach { (week, weekRows) ->
            item(key = "week-$week") {
                ShiftWeekReceipt(
                    week = week,
                    rows = weekRows,
                    reduceMotion = repo.config.reducedMotion,
                    onEditShift = onEditShift,
                    onPayouts = onPayouts,
                    onDeleteShift = onDeleteShift,
                )
            }
        }
        if (rows.isNotEmpty()) item {
            val totalKm = rows.sumOf { it.first.km }
            Column(Modifier.fillMaxWidth().padding(top = Space.l)) {
                PhoneSectionLabel("all time")
                Spacer(Modifier.height(Space.xs))
                Text(
                    "${rows.size} ${if (rows.size == 1) "shift" else "shifts"} · ${"%.1f".format(hours)}h · ${"%.0f".format(totalKm)} km · RM ${rm(if (hours > 0) net / hours else 0.0)}/hr",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                )
            }
        }
    }
    }
}

@Composable
private fun BillEditorDialog(
    existing: Bill?,
    categories: List<Cat>,
    scheme: androidx.compose.material3.ColorScheme,
    canDelete: Boolean,
    onSave: (Bill) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var amountDigits by remember { mutableStateOf(existing?.amount?.let(::centsDigits).orEmpty()) }
    var annual by remember { mutableStateOf(existing?.cadence == "annual") }
    var category by remember { mutableStateOf(existing?.category ?: categories.firstOrNull()?.id ?: "other") }
    var optional by remember { mutableStateOf(existing?.optional ?: false) }
    var anchor by remember { mutableStateOf(existing?.anchorMonth?.toString() ?: "1") }
    var dueDay by remember { mutableStateOf(existing?.dueDay?.toString() ?: "") }

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (existing != null) {
                    TextButton(onClick = onDelete, enabled = canDelete) {
                        Text("Delete", color = if (canDelete) scheme.error else scheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    enabled = name.isNotBlank() && centsFromDigits(amountDigits) > 0L,
                    onClick = {
                        val cents = centsFromDigits(amountDigits)
                        onSave(
                            Bill(
                                id = existing?.id ?: "",
                                name = name,
                                amount = cents,
                                cadence = if (annual) "annual" else "monthly",
                                category = category,
                                optional = optional,
                                anchorMonth = if (annual) anchor.toIntOrNull()?.coerceIn(1, 12) ?: 1 else null,
                                dueDay = dueDay.toIntOrNull()?.takeIf { it in 1..31 },
                            ),
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text("Save bill", fontWeight = FontWeight.Bold) }
            }
        },
    ) {
        BakiDialogHeader(if (existing == null) "New bill" else "Edit bill", "recurring money", "▣")
        OutlinedTextField(
            value = name, onValueChange = { name = it }, singleLine = true,
            label = { Text("Name") }, modifier = Modifier.fillMaxWidth(), colors = bakiFieldColorsPublic(),
        )
        CentsField(
            digits = amountDigits,
            onDigitsChange = { amountDigits = it },
            label = "Amount RM",
            prefix = "",
            colors = bakiFieldColorsPublic(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Monthly", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
            BakiSwitch(checked = annual, onCheckedChange = { annual = it })
            Text("Annual", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
        }
        if (annual) {
            OutlinedTextField(
                value = anchor,
                onValueChange = { anchor = it.filter { c -> c.isDigit() }.take(2) },
                singleLine = true, label = { Text("Renews in month (1-12)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(), colors = bakiFieldColorsPublic(),
            )
        }
        OutlinedTextField(
            value = dueDay,
            onValueChange = { dueDay = it.filter { c -> c.isDigit() }.take(2) },
            singleLine = true, label = { Text("Due day (optional, 1-31)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(), colors = bakiFieldColorsPublic(),
        )
        Text("Category", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            categories.forEach { c ->
                val on = c.id == category
                val chipShape = morphChipShape(on)
                Box(
                    Modifier.clip(chipShape)
                        .background(if (on) scheme.primaryContainer else scheme.surfaceContainerLow)
                        .clickable { category = c.id }
                        .padding(horizontal = Space.m, vertical = Space.xs),
                ) {
                    Text(c.name, color = if (on) scheme.onPrimaryContainer else scheme.onSurface, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Optional (pay from leftovers)", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            BakiSwitch(checked = optional, onCheckedChange = { optional = it })
        }
    }
}

private enum class MoreTab(val label: String) { MONEY("Money"), SHIFT("Work"), APP("App") }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MoreTabs(selected: MoreTab, onSelect: (MoreTab) -> Unit) {
    ConnectedChoiceGroup(
        options = MoreTab.entries.map { it.label },
        selected = selected.label,
        onSelect = { label -> MoreTab.entries.firstOrNull { it.label == label }?.let(onSelect) },
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MoreScreen(
    repo: BakiRepo,
    initialMoreTab: MoreTab? = null,
    onConsumedInitialTab: () -> Unit = {},
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    bottomInset: androidx.compose.ui.unit.Dp = 188.dp,
    onEditBudgets: () -> Unit,
    onAddService: () -> Unit = {},
    onOpenWeek: () -> Unit = {},
    onPayouts: (Shift) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    var url by remember { mutableStateOf(repo.config.serverUrl) }
    var token by remember { mutableStateOf(repo.config.serverToken) }
    var finding by remember { mutableStateOf(false) }
    var foundMsg by remember { mutableStateOf<String?>(null) }
    var foundOk by remember { mutableStateOf(false) }
    var routeKey by remember { mutableStateOf(repo.config.routeSecret) }
    var routeSync by remember { mutableStateOf(repo.config.syncRoutes) }
    var routeSaved by remember { mutableStateOf(false) }
    var editingProfit by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var linkTarget by remember { mutableStateOf<Pair<Bill, String>?>(null) }
    var editingBill by remember { mutableStateOf<Bill?>(null) }
    var addingBill by remember { mutableStateOf(false) }
    var unlinkTarget by remember { mutableStateOf<Pair<Bill, String>?>(null) }
    var historyOpen by remember { mutableStateOf(false) }
    var statementHistoryOpen by remember { mutableStateOf(false) }
    var diagnosticsOpen by remember { mutableStateOf(false) }
    var dataHealthOpen by remember { mutableStateOf(false) }
    var serviceTargetOpen by remember { mutableStateOf(false) }
    var serviceBaselineOpen by remember { mutableStateOf(false) }
    var manualOdometerOpen by remember { mutableStateOf(false) }
    var moreTab by remember { mutableStateOf(initialMoreTab ?: MoreTab.MONEY) }
    LaunchedEffect(initialMoreTab) {
        if (initialMoreTab != null) {
            moreTab = initialMoreTab
            onConsumedInitialTab()
        }
    }
    var pendingRestore by remember { mutableStateOf<String?>(null) }
    var restoreSummary by remember { mutableStateOf<BackupSummary?>(null) }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var backupPassMode by remember { mutableStateOf<String?>(null) }
    var encryptedRestore by remember { mutableStateOf<String?>(null) }
    val moreScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val undoSnackbar = snackbar
    LaunchedEffect(moreTab) { moreScroll.scrollTo(0) }
    LaunchedEffect(routeSaved) { if (routeSaved) { delay(1800); routeSaved = false } }
    val pickRestore = rememberJsonImport { text ->
        if (text == null) return@rememberJsonImport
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
    fun createBackup() {
        scope.launch {
            val json = runCatching { backupBundleJson(repo) }.getOrNull()
            if (json == null) {
                ActionFeedback.show("Backup could not be created")
                return@launch
            }
            val check = summarizeBackup(json)
            if (check == null || check.entries != repo.store.entries.size ||
                check.shifts != repo.store.shifts.size || check.statements != repo.store.statements.size ||
                check.commitments != repo.store.commitments.count { it.active }
            ) {
                ActionFeedback.show("Backup failed verification")
                return@launch
            }
            if (PlatformEffects.exportFile("baki-${todayStamp()}-backup.json", "application/json", json)) {
                repo.markBackupExported(json)
                PlatformEffects.successFeedback()
                ActionFeedback.show("Backup saved to Downloads")
            } else {
                ActionFeedback.show("Backup could not be saved to Downloads")
            }
        }
    }

    fun autoBillPayment(bill: Bill, period: String): Boolean {
        val p = Bills.payment(repo.store, bill, period) ?: return false
        return repo.store.entries.firstOrNull { it.id == p.entryId }?.note == "${bill.name} · $period"
    }

    fun offerBillUndo(message: String, items: List<Triple<String, String, Boolean>>) {
        if (items.isEmpty()) return
        scope.launch {
            val result = undoSnackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) {
                items.forEach { (billId, period, auto) -> repo.undoBillPayment(billId, period, auto) }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = Space.l),
    ) {
        // The More header and its tabs stay put; only the settings body scrolls.
        MoreTabs(moreTab, onSelect = { moreTab = it })
        Spacer(Modifier.height(Space.m))
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(moreScroll)) {
        if (moreTab == MoreTab.SHIFT) {
        SectionTitle("Payment QR")
        Spacer(Modifier.height(Space.s))
        PaymentQrSection()
        Spacer(Modifier.height(Space.l))
        SectionTitle("Vehicle")
        Spacer(Modifier.height(Space.s))
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = scheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                ServiceCard(
                    repo,
                    onSetTarget = { serviceTargetOpen = true },
                    onResetBaseline = { serviceBaselineOpen = true },
                    onAddService = onAddService,
                )
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
                VehicleEconomyCard(
                    repo.store,
                    embedded = true,
                    onUseKml = { measured ->
                        scope.launch {
                            repo.updateProfit(repo.store.settings.profit.copy(kmPerLitre = measured))
                            ActionFeedback.show("Updated km/L to ${"%.1f".format(measured)}")
                        }
                    },
                )
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
                VehicleWearCard(repo.store, embedded = true, onAddReading = { manualOdometerOpen = true })
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
                val p = repo.store.settings.profit
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text(
                        "/ RATES & TARGET",
                        color = scheme.primary,
                        fontFamily = LocalBakiMono.current,
                        letterSpacing = 1.2.sp,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        "RM ${rm(p.fuelPrice)}/L · ${"%.1f".format(p.kmPerLitre)} km/L · wear RM ${rm(p.wearPerKm)}/km",
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        "target RM ${rm(p.targetRate)}/hr · avg ${"%.0f".format(p.avgSpeed)} km/h · cover RM ${rm(p.grabInsurance)}",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (repo.store.settings.gpsCorrection != 1.0) {
                        Text(
                            "GPS correction ×${"%.2f".format(repo.store.settings.gpsCorrection)} (from your odometer)",
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Spacer(Modifier.height(Space.xs))
                    Button(
                        onClick = { editingProfit = true },
                        enabled = !repo.readOnly,
                        colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
                        shape = MaterialTheme.shapes.small,
                    ) { Text("Edit costs") }
                }
            }
        }
        if (manualOdometerOpen) {
            ManualOdometerDialog(
                onSave = { date, km ->
                    manualOdometerOpen = false
                    scope.launch {
                        if (repo.addOdometerReading(date, km)) ActionFeedback.show("Odometer reading saved")
                    }
                },
                onDismiss = { manualOdometerOpen = false },
            )
        }
        if (serviceTargetOpen) {
            val info = remember(repo.store) { serviceInfo(repo.store) }
            ServiceTargetDialog(
                initialKm = info.targetKm,
                initialDate = info.targetOn,
                onDismiss = { serviceTargetOpen = false },
                onSave = { km, date ->
                    serviceTargetOpen = false
                    scope.launch { repo.setServiceTarget(km, date) }
                },
            )
        }
        if (serviceBaselineOpen) {
            ServiceBaselineDialog(
                initialKm = repo.store.settings.serviceOdoBase,
                initialDate = repo.store.settings.serviceOdoBaseOn,
                onSave = { km, date ->
                    serviceBaselineOpen = false
                    scope.launch { repo.setServiceBaseline(km, date) }
                },
                onDismiss = { serviceBaselineOpen = false },
            )
        }
        }

        if (moreTab == MoreTab.APP) {
        SectionTitle("Sync")
        Spacer(Modifier.height(Space.s))
        Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
            Text("Server address", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold) )
            Text("where the tracker server is running", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium )
            Spacer(Modifier.height(Space.m))
            OutlinedTextField(
                value = url, onValueChange = { url = it }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), colors = bakiFieldColorsPublic(),
            )
            Spacer(Modifier.height(Space.s))
            OutlinedTextField(
                value = token, onValueChange = { token = it }, singleLine = true,
                label = { Text("API token (optional)") },
                supportingText = { Text("Only needed when the server runs with BAKI_TOKEN set.", color = scheme.onSurfaceVariant) },
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(), colors = bakiFieldColorsPublic(),
            )
            Spacer(Modifier.height(Space.m))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Button( shape = MaterialTheme.shapes.small,
                    onClick = { repo.setServer(url, token) },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                ) { Text("Save & sync") }
                FilledTonalButton(
                    onClick = { scope.launch { repo.sync() } },
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.primaryContainer,
                        contentColor = scheme.onPrimaryContainer,
                    ),
                ) { Text("Sync now") }
            }
            TextButton(
                onClick = {
                    if (finding) return@TextButton
                    foundMsg = null
                    finding = true
                    scope.launch {
                        val found = discoverBakiServer()
                        finding = false
                        if (found != null) {
                            url = found.url
                            foundOk = true
                            foundMsg = "Found ${found.host}:${found.port}"
                            repo.setServer(found.url, token)
                            PlatformEffects.successFeedback()
                        } else {
                            foundOk = false
                            foundMsg = "No Baki server found on this Wi-Fi"
                        }
                    }
                },
                enabled = !finding,
                contentPadding = PaddingValues(horizontal = 0.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (finding) {
                        LoadingIndicator(
                            modifier = Modifier.size(18.dp),
                            color = scheme.primary,
                        )
                        Spacer(Modifier.width(Space.xs))
                    }
                    Text(
                        if (finding) "Searching this Wi-Fi…" else "Find server on this Wi-Fi",
                        color = if (finding) scheme.onSurfaceVariant else scheme.primary,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
            foundMsg?.let {
                Text(it, color = if (foundOk) scheme.tertiary else scheme.error, style = MaterialTheme.typography.bodyMedium )
            }
            repo.lastError?.let {
                Spacer(Modifier.height(Space.s))
                Text(it, color = scheme.error, style = MaterialTheme.typography.bodyMedium )
            }
        }
        Spacer(Modifier.height(Space.m))
        Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
            Text("SYNC HEALTH", color = scheme.primary, letterSpacing = 1.4.sp, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(Space.s))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                Box(
                    Modifier.size(9.dp).clip(CircleShape)
                        .background(if (repo.pendingPush) scheme.secondary else if (repo.status == "synced") scheme.tertiary else scheme.onSurfaceVariant),
                )
                Text(
                    when {
                        repo.readOnly -> "read-only · no uploads"
                        repo.pendingPush -> "pending upload · retries automatically"
                        repo.status == "synced" -> "synced"
                        repo.status == "offline" -> "offline · local copy"
                        else -> repo.status
                    },
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
            Text(
                "Last pull ${repo.lastSyncAt?.let { ago(nowMillis(), it) } ?: "never"} · " +
                    "last upload ${repo.lastPushAt?.let { ago(nowMillis(), it) } ?: "never"}",
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
            if (repo.lastMergeConflicts > 0) {
                Spacer(Modifier.height(Space.s))
                Text(
                    "${repo.lastMergeConflicts} record(s) changed on both sides. Newest edit wins; deletions win. Review the affected month after syncing.",
                    color = scheme.secondary, style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                "Conflict policy: newest edit per record wins, tombstones stay deleted, and the phone remains the writer. Pull always runs before a push. Pending local settings are uploaded before a remote settings block can replace them.",
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(Space.s))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                TextButton(
                    onClick = { scope.launch { repo.sync() } },
                    contentPadding = PaddingValues(horizontal = 0.dp),
                ) { Text("Pull & merge", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
                if (repo.pendingPush && !repo.readOnly) TextButton(
                    onClick = { scope.launch { repo.sync() } },
                    contentPadding = PaddingValues(horizontal = 0.dp),
                ) { Text("Retry upload", color = scheme.secondary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
            }
        }
        Spacer(Modifier.height(Space.m))
        Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
            Text("Route traces", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
            Text(
                "Sealed with a key only your devices know, so the desk can review your drives. The server never sees coordinates.",
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(Space.m))
            SwitchRow(
                title = "Sync route traces",
                sub = if (routeSync) "on — recordings are uploaded sealed" else "off — recordings stay on this phone",
                checked = routeSync,
            ) {
                routeSync = it
                repo.setRouteSync(it, routeKey)
                routeSaved = true
                PlatformEffects.successFeedback()
            }
            Spacer(Modifier.height(Space.m))
            OutlinedTextField(
                value = routeKey, onValueChange = { routeKey = it }, singleLine = true,
                label = { Text("shared route key") },
                modifier = Modifier.fillMaxWidth(), colors = bakiFieldColorsPublic(),
            )
            Spacer(Modifier.height(Space.m))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Button( shape = MaterialTheme.shapes.small,
                    onClick = {
                        repo.setRouteSync(routeSync, routeKey)
                        routeSaved = true
                        PlatformEffects.successFeedback()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                ) { Text("Save route key") }
                if (routeSaved) Text("Saved ✓", color = scheme.tertiary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
        }

        if (moreTab == MoreTab.MONEY) {
        val portableBackup = remember(repo.config.lastBackupAt) { PlatformEffects.portableBackupExists() }
        val healthReport = remember(repo.store, repo.config.lastBackupAt, repo.config.lastBackupEntries, repo.config.lastBackupShifts, repo.config.lastBackupStatements, portableBackup) {
            dataHealth(
                repo.store,
                repo.config.lastBackupAt,
                repo.config.lastBackupEntries,
                lastBackupShifts = repo.config.lastBackupShifts,
                lastBackupStatements = repo.config.lastBackupStatements,
                lastBackupCommitments = repo.config.lastBackupCommitments,
                portableBackupExists = portableBackup,
            )
        }
        DataHealthCard(healthReport, onOpen = { dataHealthOpen = true })
        if (healthReport.hasIssues) Spacer(Modifier.height(Space.l))
        if (dataHealthOpen) {
            DataHealthSheet(
                report = healthReport,
                onPayout = { dataHealthOpen = false; onPayouts(it) },
                onEditBill = { dataHealthOpen = false; editingBill = it },
                onOdometer = { dataHealthOpen = false; manualOdometerOpen = true },
                onBackup = { dataHealthOpen = false; createBackup() },
                onOpenWeek = { dataHealthOpen = false; onOpenWeek() },
                onDismiss = { dataHealthOpen = false },
            )
        }
        SectionTitle("Bills")
        Spacer(Modifier.height(Space.s))
        Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
            val current = Bills.monthPeriod(todayIso())
            val target = Bills.nextOpenMonth(repo.store, current)
            val committed = Bills.due(repo.store, current)
            val covered = committed.count { Bills.isCovered(repo.store, it, Bills.periodOf(it, current)) }
            if (repo.store.bills.isEmpty()) {
                BlankLedger(
                    stamp = "NO BILLS",
                    title = "No bills loaded yet",
                    hint = "Bills sync from the server. Tap the status pill above to sync.",
                )
            } else {
                val committedTotal = Bills.committed(repo.store, current)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${monthLabel(current)} · RM ${rm(committedTotal / 100.0)} committed",
                            color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            "$covered of ${committed.size} covered · average RM ${rm(Bills.averageMonthly(repo.store) / 100.0)}/month incl. annual",
                            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    TextButton(onClick = { historyOpen = true }) { Text("History", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge) }
                    TextButton(onClick = { addingBill = true }) { Text("Add", color = scheme.primary, style = MaterialTheme.typography.labelLarge) }
                }
            }
            if (repo.store.bills.isNotEmpty()) {
                Text(
                    "Cover before month end; covered months roll to the next.",
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.height(Space.m))
            ConnectedGroup(header = null, itemSpacing = GroupTokens.DefaultGap) {
            committed.forEachIndexed { index, bill ->
                val period = Bills.periodOf(bill, current)
                val isPaid = Bills.isCovered(repo.store, bill, period)
                val stackBill = LocalDensity.current.fontScale >= 1.3f
                val billActions: @Composable () -> Unit = {
                    if (isPaid) {
                        Box(
                            Modifier.heightIn(min = Control.primary).clickable { unlinkTarget = bill to period },
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                "covered ${Bills.paidOn(repo.store, bill, period) ?: ""}",
                                color = scheme.tertiary, style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                            FilledTonalButton(
                                enabled = !repo.readOnly,
                                onClick = {
                                    scope.launch {
                                        if (repo.payBill(bill.id, period)) {
                                            offerBillUndo(
                                                "Marked ${bill.name} paid",
                                                listOf(Triple(bill.id, period, autoBillPayment(bill, period))),
                                            )
                                        } else {
                                            ActionFeedback.show("Could not mark paid — check writes and sync")
                                        }
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = Space.m, vertical = Space.xs),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("bill-mark-paid-${bill.id}"),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = scheme.primary,
                                    contentColor = scheme.onPrimary,
                                ),
                            ) { Text("Mark paid") }
                            TextButton(
                                enabled = !repo.readOnly,
                                onClick = { linkTarget = bill to period },
                                contentPadding = PaddingValues(horizontal = Space.m, vertical = Space.xs),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Link") }
                        }
                    }
                }
                Surface(
                    shape = GroupTokens.itemShape(index, committed.size),
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s)) {
                if (stackBill) {
                    Column(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().heightIn(min = Control.primary).clickable { editingBill = bill }) {
                            Text(bill.name, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
                            Text(
                                "RM ${rm(bill.amount / 100.0)} · ${if (bill.cadence == "annual") "annual" else "monthly"}",
                                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                        billActions()
                    }
                } else {
                    Row(Modifier.fillMaxWidth().padding(vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
                        Column(
                            Modifier.weight(1f).heightIn(min = Control.primary).clickable { editingBill = bill },
                        ) {
                            Text(bill.name, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
                            Text(
                                "RM ${rm(bill.amount / 100.0)} · ${if (bill.cadence == "annual") "annual" else "monthly"}",
                                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                        billActions()
                    }
                }
                }
                }
            }
            }
            Spacer(Modifier.height(Space.s))
            if (repo.readOnly) {
                Text(
                    "Read-only mode. Enable writes in More → App to mark bills paid.",
                    color = scheme.secondary, style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(Space.s))
            }
            if (repo.store.bills.isNotEmpty()) FilledTonalButton(
                onClick = {
                    scope.launch {
                        val pending = Bills.unpaid(repo.store, target).map { it.id to Bills.periodOf(it, target) }
                        val n = repo.settleBills(target)
                        if (n > 0) offerBillUndo("Settled $n bill${if (n == 1) "" else "s"}", pending.map { Triple(it.first, it.second, true) })
                    }
                },
                enabled = !repo.readOnly && Bills.unpaid(repo.store, target).isNotEmpty(),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                ),
            ) { Text("Settle all for ${monthLabel(target)}") }

            // optional goals: only when the month actually leaves something over
            val net = monthTotals(repo.store, current).net
            repo.store.bills.filter { it.optional }.forEach { bill ->
                Spacer(Modifier.height(Space.m))
                val paid = Bills.isCovered(repo.store, bill, Bills.periodOf(bill, current))
                Text(
                    "leftover this month: RM ${rm(net / 100.0)}",
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
                if (paid) {
                    Text("${bill.name} covered", color = bakiSuccessColor(), style = MaterialTheme.typography.bodyMedium)
                } else {
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                val period = Bills.periodOf(bill, current)
                                if (repo.payBill(bill.id, period)) {
                                    offerBillUndo("Marked ${bill.name} paid", listOf(Triple(bill.id, period, autoBillPayment(bill, period))))
                                }
                            }
                        },
                        enabled = !repo.readOnly && net >= bill.amount,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.primaryContainer,
                            contentColor = scheme.onPrimaryContainer,
                        ),
                    ) { Text("Pay ${bill.name} · RM ${rm(bill.amount / 100.0)}") }
                }
            }
        }
            if (historyOpen) {
                val rows = Bills.history(repo.store)
                BakiAlertDialog(
                    onDismissRequest = { historyOpen = false },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    title = { BakiDialogHeader("Bill payments", "settle the month", "✓") },
                    text = {
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                        ) {
                            if (rows.isEmpty()) {
                                Text("Nothing paid yet. Marking a bill paid records a payment here.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                            }
                            rows.forEach { p ->
                                Row(Modifier.fillMaxWidth().padding(vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${p.billName} · ${p.period}", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            "paid ${p.paidAt}" +
                                                when {
                                                    !p.active -> " · unlinked"
                                                    !p.entryExists -> " · expense deleted"
                                                    else -> ""
                                                },
                                            color = if (p.active && p.entryExists) scheme.onSurfaceVariant else scheme.error,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                    Text("RM ${rm(p.amount / 100.0)}", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold))
                                    if (p.entryExists) {
                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    if (repo.deleteEntry(p.entryId)) {
                                                        historyOpen = false
                                                        ActionFeedback.show("Deleted ${p.billName} expense")
                                                    } else {
                                                        ActionFeedback.show("Could not delete — enable Allow writes")
                                                    }
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = Space.xs),
                                        ) { Text("Delete", color = scheme.error, style = MaterialTheme.typography.labelMedium) }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { historyOpen = false }) { Text("Close") } },
                )
            }
            unlinkTarget?.let { (bill, period) ->
                val link = Bills.payment(repo.store, bill, period)
                BakiAlertDialog(
                    onDismissRequest = { unlinkTarget = null },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    title = { BakiDialogHeader("Unlink ${bill.name} · $period", "keep the ledger honest", "−") },
                    text = {
                        Text(
                            "Only the covered mark is removed. The RM ${rm((link?.amount ?: bill.amount) / 100.0)} expense stays in your ledger.",
                            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            scope.launch { repo.unlinkBillPayment(bill.id, period) }
                            unlinkTarget = null
                        }) { Text("Unlink", color = scheme.error) }
                    },
                    dismissButton = { TextButton(onClick = { unlinkTarget = null }) { Text("Cancel") } },
                )
            }
            if (addingBill || editingBill != null) {
                val existing = editingBill
                BillEditorDialog(
                    existing = existing,
                    categories = repo.store.settings.cats.catsOut,
                    scheme = scheme,
                    canDelete = existing != null && !repo.readOnly,
                    onSave = { bill ->
                        scope.launch { repo.saveBill(bill) }
                        addingBill = false
                        editingBill = null
                    },
                    onDelete = {
                        existing?.let { b -> scope.launch { repo.deleteBill(b.id) } }
                        editingBill = null
                    },
                    onDismiss = { addingBill = false; editingBill = null },
                )
            }
            linkTarget?.let { (bill, period) ->
                val candidates = Bills.linkCandidates(repo.store, bill, period)
                BakiAlertDialog(
                    onDismissRequest = { linkTarget = null },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    title = { BakiDialogHeader("Link ${bill.name} · $period", "attach a payment", "+") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                            if (candidates.isEmpty()) {
                                Text(
                                    "No entry in that month matches this bill's amount or category. Use Mark paid to record a new one.",
                                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                                )
                            } else {
                                Text("Choose the entry that already paid this bill:", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                candidates.take(6).forEach { entry ->
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                repo.linkBillPayment(bill.id, period, entry.id)
                                                linkTarget = null
                                            }
                                        },
                                        contentPadding = PaddingValues(0.dp),
                                    ) {
                                        Text(
                                            "${entry.date} · RM ${rm(entry.amount / 100.0)} · ${entry.note.ifBlank { entry.cat }}",
                                            color = scheme.onSurface, style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { linkTarget = null }) { Text("Cancel") } },
                )
            }
        Spacer(Modifier.height(Space.l))
        SectionTitle("Weekly statement")
        Spacer(Modifier.height(Space.s))
        Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
            if (repo.store.statements.isEmpty()) {
                BlankLedger(
                    stamp = "NO STATEMENTS",
                    title = "No weekly statement on file",
                    hint = "Import the weekly PDF to reconcile income and insurance.",
                )
            } else {
                Text("Import another weekly PDF", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                Text(
                    "Use the PDF to reconcile income and insurance.",
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.height(Space.m))
            var importMsg by remember { mutableStateOf<String?>(null) }
            val pickStatement = rememberStatementImport { files ->
                if (files.isNullOrEmpty()) return@rememberStatementImport
                scope.launch {
                    var imported = 0
                    var skipped = 0
                    var conflicts = 0
                    var duplicates = 0
                    files.forEach { bytes ->
                        val parsed = withContext(Dispatchers.Default) {
                            PdfText.extract(bytes)?.let { StatementParse.parse(it) }
                        }
                        if (parsed == null) skipped++ else {
                            when (stageStatementImport(repo, parsed)) {
                                StatementImportOutcome.IMPORTED -> {
                                    StatementReview.pendingWeek = parsed.weekStart
                                    imported++
                                }
                                StatementImportOutcome.ALREADY -> {
                                    StatementReview.pendingWeek = parsed.weekStart
                                    duplicates++
                                }
                                StatementImportOutcome.CONFLICT -> conflicts++
                            }
                        }
                    }
                    importMsg = when {
                        imported == 0 && conflicts == 0 && duplicates == 0 -> "None of those looked like Grab statements."
                        conflicts > 0 -> "Imported $imported · needs replace $conflicts · already imported $duplicates · skipped $skipped."
                        duplicates > 0 -> "Imported $imported · already imported $duplicates · skipped $skipped."
                        skipped == 0 -> "Imported $imported statement${if (imported == 1) "" else "s"}."
                        else -> "Imported $imported · skipped $skipped."
                    }
                }
            }
            FilledTonalButton(
                onClick = { pickStatement() },
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.surfaceContainerHigh,
                    contentColor = scheme.onSurface,
                ),
            ) { Text("Import statement PDFs", style = MaterialTheme.typography.labelLargeEmphasized) }
            Spacer(Modifier.height(Space.xs))
            val weeks = repo.store.statements.size
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (weeks == 1) "1 week on file" else "$weeks weeks on file",
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
                if (weeks > 0) {
                    TextButton(onClick = { statementHistoryOpen = true }, contentPadding = PaddingValues(0.dp)) {
                        Text(" · View all weeks", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold) )
                    }
                }
            }
            importMsg?.let {
                Spacer(Modifier.height(Space.s))
                Text(it, color = if (it.startsWith("Imported")) scheme.tertiary else scheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            val latest = repo.store.statements.values.maxByOrNull { it.weekStart }
            if (latest != null) {
                Spacer(Modifier.height(Space.m))
                Text(
                    "${latest.rangeText.ifBlank { latest.weekStart }}",
                    color = scheme.onSurface, style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    "income RM ${rm(latest.income)} · deductions RM ${rm(latest.deductions)} · weekly RM ${rm(latest.weekly)}",
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
                val check = statementCheck(repo.store, latest)
                val gap = check.loggedGross / 100.0 - latest.income
                if (check.loggedShifts == 0) {
                    Text(
                        "no shifts logged for this week (Grab RM ${rm(latest.income)})",
                        color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    )
                } else {
                    Text(
                        "logged ${check.loggedShifts} shifts · RM ${rm(check.loggedGross / 100.0)} · Grab RM ${rm(latest.income)} · gap RM ${rm(gap)}",
                        color = if (kotlin.math.abs(gap) < 1.0) scheme.tertiary else scheme.secondary,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    )
                }
                Text(
                    when {
                        !check.insuranceKnown -> "insurance: statement count not recorded — re-import the PDF"
                        check.insuranceMatches -> "insurance: ${check.statementInsurance} charges match"
                        else -> "insurance: app ${check.appInsurance} vs statement ${check.statementInsurance} — check the cover rule"
                    },
                    color = if (check.insuranceKnown && check.insuranceMatches) scheme.tertiary else scheme.secondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    if (repo.store.statementMarks[latest.weekStart]?.reconciled == true) "statement reconciled"
                    else "statement not reconciled · open history to review",
                    color = if (repo.store.statementMarks[latest.weekStart]?.reconciled == true) scheme.tertiary else scheme.secondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        }

        if (moreTab == MoreTab.APP) {
        SectionTitle("Safety")
        Spacer(Modifier.height(Space.s))
        SwitchRow(
            title = "Allow writes",
            sub = if (repo.readOnly) "off — this app only reads your data" else "on — changes here reach the real ledger",
            checked = !repo.readOnly,
            warn = !repo.readOnly,
            onChange = { repo.setAllowWrites(it) },
        )
        Spacer(Modifier.height(Space.l))
        SectionTitle("Appearance")
        Spacer(Modifier.height(Space.s))
        ConnectedChoiceGroup(
            options = listOf("Auto", "Light", "Dark"),
            selected = when (repo.config.themeMode) {
                "light" -> "Light"
                "dark" -> "Dark"
                else -> "Auto"
            },
            onSelect = { choice ->
                repo.setThemeMode(when (choice) {
                    "Light" -> "light"
                    "Dark" -> "dark"
                    else -> "auto"
                })
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            if (repo.config.dynamicColor) "Pixel wallpaper palette · Material You."
            else "Braun Chalk & Carbon · fixed light and dark palettes.",
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
        if (supportsDynamicColor()) {
            Spacer(Modifier.height(Space.s))
            SwitchRow(
                title = "Dynamic color",
                sub = if (repo.config.dynamicColor) "Pixel wallpaper palette" else "Braun Chalk & Carbon",
                checked = repo.config.dynamicColor,
            ) { repo.setDynamicColor(it) }
        }
        Spacer(Modifier.height(Space.s))
        SwitchRow(
            title = "High contrast",
            sub = if (repo.config.highContrast) "stronger text and outlines" else "standard contrast",
            checked = repo.config.highContrast,
        ) { repo.setHighContrast(it) }
        if (!Caps.isDesktop) {
            Spacer(Modifier.height(Space.s))
            SwitchRow(
                title = "Wallpaper atmosphere",
                sub = if (repo.config.atmosphere) "current wallpaper behind the app" else "off — opaque background",
                checked = repo.config.atmosphere,
            ) { repo.setAtmosphere(it) }
            Spacer(Modifier.height(Space.xs))
            Text(
                "Uses the current wallpaper. Media access is required; if denied, Baki uses a color wash.",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.height(Space.l))
        SectionTitle("Motion")
        Spacer(Modifier.height(Space.s))
        SwitchRow(
            title = "Reduce motion",
            sub = if (repo.config.reducedMotion) "on — snaps transitions, disables sweeps"
            else "off — smooth springs and sweeps",
            checked = repo.config.reducedMotion,
            onChange = { repo.setReducedMotion(it) },
        )
        Text(
            "Android also applies the system animation scale.",
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
        }

        if (moreTab == MoreTab.MONEY) {
        SectionTitle("Categories")
        Spacer(Modifier.height(Space.s))
        CategoriesCard(repo, editable = !repo.readOnly)
        Spacer(Modifier.height(Space.l))
        SectionTitle("Budgets")
        Spacer(Modifier.height(Space.s))
        Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
            Text("Monthly limits", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold) )
            val n = repo.store.settings.budgets.size
            Text(
                if (n == 0) "none set — add caps for food, fuel, tolls"
                else "$n categories capped · shown on Spending",
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium )
            Spacer(Modifier.height(Space.s))
            Button(
                onClick = { onEditBudgets() },
                enabled = !repo.readOnly,
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
                shape = CircleShape,
            ) { Text("Set limits") }
        }
        }

        if (moreTab == MoreTab.APP) {
        Spacer(Modifier.height(Space.l))
        SectionTitle("Backup")
        Spacer(Modifier.height(Space.s))
        Column(Modifier.fillMaxWidth().padding(vertical = Space.s)) {
            val last = repo.config.lastBackupAt
            val backupPresent = remember(last) { last == null || PlatformEffects.portableBackupExists() }
            val backupMissing = last != null && !backupPresent
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(if (last == null || backupMissing) scheme.error else scheme.tertiary))
                Spacer(Modifier.width(Space.s))
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            last == null -> "No portable backup yet"
                            backupMissing -> "Backup file not found on this device"
                            else -> "Last backup ${ago(nowMillis(), last)}"
                        },
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        when {
                            last == null -> "Create one before changing phones or resetting this device."
                            backupMissing -> "The last export is gone. Make a fresh copy before you change phones."
                            else -> "${repo.config.lastBackupEntries} entries · ${repo.config.lastBackupShifts} shifts · ${repo.config.lastBackupBytes / 1024} KB"
                        },
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Spacer(Modifier.height(Space.m))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Button(
                    onClick = { createBackup() },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                    shape = CircleShape, modifier = Modifier.weight(1f),
                ) { Text("Backup now", style = MaterialTheme.typography.labelLarge ) }
                Button(
                    onClick = { pickRestore() },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
                    shape = CircleShape, modifier = Modifier.weight(1f),
                ) { Text("Restore backup", style = MaterialTheme.typography.labelLarge ) }
            }
            Spacer(Modifier.height(Space.s))
            Button(
                onClick = { backupPassMode = "create" },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.onSurface),
                shape = CircleShape, modifier = Modifier.fillMaxWidth(),
            ) { Text("Encrypted backup", style = MaterialTheme.typography.labelLarge) }
            Spacer(Modifier.height(Space.s))
            Button(
                onClick = {
                    scope.launch {
                        val saved = withContext(Dispatchers.Default) { repo.saveRecoverySnapshot() }
                        ActionFeedback.show(
                            if (saved) "Local recovery snapshot saved"
                            else "Could not save recovery snapshot"
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.onSurface),
                shape = CircleShape, modifier = Modifier.fillMaxWidth(),
            ) { Text("Save local recovery snapshot", style = MaterialTheme.typography.labelLarge) }
            Spacer(Modifier.height(Space.xs))
            Text(
                "A local encrypted copy for recovery. This is not portable; Download or Encrypted backup is the off-device copy.",
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(Space.s))
            Text(
                "Backup includes the ledger, device settings, calibration and local routes. Restore merges into this device, never deletes, and keeps writes off. The file contains private server and route-key data; store it securely.",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            restoreError?.let {
                Spacer(Modifier.height(Space.s))
                Text(it, color = scheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(Space.s))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Button(
                    onClick = { PlatformEffects.exportFile("baki-${todayStamp()}.csv", "text/csv", exportCsv(repo.store)) },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.onSurface),
                    shape = CircleShape, modifier = Modifier.weight(1f),
                ) { Text("Export CSV", style = MaterialTheme.typography.labelLarge ) }
            }
        }
        Spacer(Modifier.height(Space.s))
        Button(
            onClick = {
                scope.launch {
                    val from = addDays(todayIso(), -30)
                    val routes = runCatching { RouteStore.routesSince(from) }.getOrDefault(emptyList())
                    if (routes.isNotEmpty()) {
                        PlatformEffects.exportFile(
                            "scheme-routes-${todayStamp()}.gpx",
                            "application/gpx+xml",
                            exportGpx(from, routes),
                        )
                    }
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
            shape = CircleShape, modifier = Modifier.fillMaxWidth(),
        ) { Text("Export routes (GPX · 30 days)", style = MaterialTheme.typography.labelLarge ) }
        Spacer(Modifier.height(Space.l))
        SectionTitle("Home screen")
        Spacer(Modifier.height(Space.s))
        Text(
            "The live shift widget mirrors the clock and payouts. Add it from the launcher; it never writes ledger records.",
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(Space.s))
        Button(
            onClick = { PlatformEffects.requestLiveWidget() },
            colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
            shape = CircleShape, modifier = Modifier.fillMaxWidth(),
        ) { Text("Add the live widget", style = MaterialTheme.typography.labelLarge ) }
        Spacer(Modifier.height(Space.s))
        Button(
            onClick = { confirmReset = true },
            colors = ButtonDefaults.buttonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.error),
            shape = CircleShape, modifier = Modifier.fillMaxWidth(),
        ) { Text("Reset local device", style = MaterialTheme.typography.labelLarge ) }
        Spacer(Modifier.height(Space.l))
        SectionTitle("On this device")
        Spacer(Modifier.height(Space.s))
        ConnectedGroup(header = null, itemSpacing = GroupTokens.DefaultGap) {
            listOf(
                "Store" to repo.storagePath,
                "Records" to "${repo.store.entries.size} entries · ${repo.store.shifts.size} shifts",
                "Status" to repo.status,
            ).forEachIndexed { index, (label, value) ->
                RowCard(
                    label, value, "", scheme.onSurfaceVariant,
                    shape = GroupTokens.itemShape(index, 3),
                )
            }
        }
        Spacer(Modifier.height(Space.l))
        SectionTitle("About & developer")
        Spacer(Modifier.height(Space.s))
        Text("Baki $APP_VERSION · the ledger stays yours.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        val healthWear = remember(repo.store) { odometerWear(repo.store) }
        Text(
            "Odometer coverage: ${healthWear.anchors} anchors / ${healthWear.intervals} intervals · last backup ${repo.config.lastBackupAt?.let { ago(nowMillis(), it) } ?: "never"} · last sync ${repo.lastSyncAt?.let { ago(nowMillis(), it) } ?: "never"}",
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
        TextButton(onClick = { diagnosticsOpen = !diagnosticsOpen }, contentPadding = PaddingValues(0.dp)) {
            Text(if (diagnosticsOpen) "Hide diagnostics" else "Diagnostics & support", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
        }
        if (diagnosticsOpen) {
        Spacer(Modifier.height(Space.s))
        Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
            val h = healthOf(repo)
            val reliability = remember(diagnosticsOpen) { PlatformEffects.reliabilityStatus() }
            var routeStats by remember { mutableStateOf<Pair<Int, Int>?>(null) }
            LaunchedEffect(h.entries, h.shifts) {
                routeStats = runCatching { RouteStore.stats() }.getOrNull()
            }
            val now = nowMillis()
            val rows = buildList {
                add("Sync" to when {
                    h.status == "syncing" -> "syncing…"
                    h.lastSyncAt == null -> "${h.status} · never"
                    else -> "${h.status} · ${ago(now, h.lastSyncAt)}"
                })
                add("Upload" to when {
                    h.readOnly -> "read-only"
                    h.pendingPush -> "pending — retries on next sync"
                    h.lastPushAt == null -> "never"
                    else -> "ok · ${ago(now, h.lastPushAt)}"
                })
                StoreHealth.loadError?.let { add("Local store" to it) }
                StoreHealth.saveError?.let { add("Local save" to it) }
                add("Outbox" to "${repo.outboxDepth()} entry operation(s)")
                add("Notifications" to when {
                    !reliability.notificationsAllowed -> "blocked — enable Baki notifications"
                    reliability.notificationActive -> "allowed · live notification active"
                    else -> "allowed · no live notification"
                })
                add("Battery" to if (reliability.batteryUnrestricted) "unrestricted"
                    else "restricted — long shifts may be killed")
                add("GPS" to when {
                    h.tracker.provider.contains("desktop") -> "unavailable on desktop"
                    h.tracker.provider == "—" || h.tracker.fixes == 0 ->
                        "idle — tracking starts with a live shift"
                    else -> "${h.tracker.provider} · ${h.tracker.fixes} fixes · " +
                        "${h.tracker.rejected} rejected · ${ago(now, h.tracker.lastFixAt)}"
                })
                if (h.live != null) {
                    val paused = isPaused(h.live)
                    add("Live" to (if (paused) "paused" else "running") + " · ${"%.1f".format(h.live.km)} km · ${ago(now, h.live.start)}")
                }
                if (h.gpsCorrection != 1.0) add("Correction" to "×${"%.2f".format(h.gpsCorrection)}")
                routeStats?.let { stats ->
                    add(
                        "Routes" to if (stats.first == 0) "none recorded"
                        else "${stats.first} path(s) · ${stats.second} points",
                    )
                }
            }
            rows.forEachIndexed { index, (k, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = Space.s), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(k, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                    Text(v, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f).padding(start = Space.m), textAlign = TextAlign.End)
                }
            }
            if (!reliability.batteryUnrestricted) {
                TextButton(onClick = { PlatformEffects.openBatterySettings() }, contentPadding = PaddingValues(0.dp)) {
                    Text("Open battery settings", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
            h.lastError?.let { err ->
                Spacer(Modifier.height(Space.s))
                Text("last error: $err", color = scheme.error, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
            }
            Spacer(Modifier.height(Space.m))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                val clipboard = LocalClipboardManager.current
                TextButton(
                    onClick = {
                        val report = buildString {
                            appendLine("Baki $APP_VERSION diagnostics")
                            appendLine("status: ${h.status}")
                            appendLine("sync: ${ago(now, h.lastSyncAt)}  upload: ${ago(now, h.lastPushAt)} pending=${h.pendingPush}")
                            appendLine("notifications: allowed=${reliability.notificationsAllowed} active=${reliability.notificationActive}")
                            appendLine("battery unrestricted=${reliability.batteryUnrestricted}")
                            appendLine("gps: ${h.tracker.provider} fixes=${h.tracker.fixes} rejected=${h.tracker.rejected}")
                            appendLine("live: ${if (h.live != null) "yes" else "no"}  correction=${h.gpsCorrection}")
                            appendLine("records: ${h.entries} entries, ${h.shifts} shifts, readOnly=${h.readOnly}")
                            appendLine("error: ${h.lastError ?: "none"}")
                        }
                        clipboard.setText(AnnotatedString(report))
                    },
                    contentPadding = PaddingValues(0.dp),
                ) { Text("Copy report", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
                TextButton(onClick = { scope.launch { repo.sync() } }, contentPadding = PaddingValues(0.dp)) {
                    Text("Sync now", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
        }
        }
        // keep the last card of every tab clear of the bottom bar / overlay
        Spacer(Modifier.height(bottomInset))
        }
    }
    }


    if (statementHistoryOpen) {
        StatementHistorySheet(repo = repo, onDismiss = { statementHistoryOpen = false })
    }

    StatementReview.pendingWeek?.let { week ->
        WeekCloseSheet(
            repo = repo,
            weekStart = week,
            initial = weekCloseView(repo.store, week),
            onDismiss = { StatementReview.pendingWeek = null },
        )
    }

    StatementImportGate.queue.firstOrNull()?.let { conflict ->
        BakiAlertDialog(
            onDismissRequest = { StatementImportGate.pop() },
            title = { Text("Replace week ${conflict.incoming.weekStart}?") },
            text = {
                Column {
                    Text("That week is already imported. Compare the incoming statement before replacing it.")
                    Spacer(Modifier.height(Space.m))
                    conflict.changes.forEach { change ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(change.label, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text("${change.before} → ${change.after}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        repo.saveStatement(conflict.incoming)
                        StatementImportGate.pop()
                        StatementReview.pendingWeek = conflict.incoming.weekStart
                        ActionFeedback.show("Statement replaced")
                    }
                }) { Text("Replace", color = MaterialTheme.colorScheme.primary) }
            },
            dismissButton = { TextButton(onClick = { StatementImportGate.pop() }) { Text("Keep existing") } },
        )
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
                        val check = sealed?.let { decryptBackup(it, passphrase) }?.let(::summarizeBackup)
                        if (json != null && sealed != null && check != null &&
                            check.entries == repo.store.entries.size && check.shifts == repo.store.shifts.size
                        ) {
                            if (PlatformEffects.exportFile("baki-${todayStamp()}-backup.bak", "application/octet-stream", sealed)) {
                                repo.markBackupExported(json)
                                PlatformEffects.successFeedback()
                                ActionFeedback.show("Encrypted backup saved to Downloads")
                            } else {
                                restoreError = "Encrypted backup could not be saved to Downloads"
                            }
                        } else {
                            restoreError = "Could not create encrypted backup"
                        }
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
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            title = { BakiDialogHeader("Restore this backup?", "merge · never delete", "↺") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    Text(
                        "Exported ${summary.exportedAt.ifBlank { "unknown time" }}",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        "${summary.entries} entries · ${summary.shifts} shifts · ${summary.bills} bills · ${summary.statements} statements · ${summary.routes} routes",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "This merges into this device. Existing records with the same id follow the newest edit; nothing is deleted. " +
                            (if (summary.hasDeviceConfig) "The backup also carries device settings, but writes stay off. " else "") +
                            "A backup copy of the current file is still recommended.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val text = pendingRestore
                        restoreSummary = null
                        pendingRestore = null
                        if (text != null) scope.launch {
                            val added = repo.importJson(text)
                            PlatformEffects.successFeedback()
                            ActionFeedback.show(if (added > 0) "Restored · $added new records" else "Backup merged · no new records")
                        }
                    },
                ) { Text("Restore", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { restoreSummary = null; pendingRestore = null }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    if (confirmReset) {
        BakiAlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                BakiDialogHeader(
                    "Reset this device?",
                    "local data only",
                    "!",
                    background = scheme.errorContainer,
                    ink = scheme.onErrorContainer,
                )
            },
            text = { Text("The local copy is forgotten and pulled again from the server. The server is not touched.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge ) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    scope.launch { repo.resetLocal() }
                }) { Text("Reset", color = scheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel", color = scheme.onSurfaceVariant) } },
        )
    }

    if (editingProfit) {
        ProfitDialog(
            profit = repo.store.settings.profit,
            onDismiss = { editingProfit = false },
            onSave = { updated ->
                editingProfit = false
                scope.launch { repo.updateProfit(updated) }
            },
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SwitchRow(
    title: String,
    sub: String,
    checked: Boolean,
    warn: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (warn) scheme.secondary else scheme.primary),
            )
            Spacer(Modifier.width(Space.s))
            Column {
                Text(title, color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold) )
                Text(sub, color = if (warn) scheme.secondary else scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium )
            }
        }
        BakiSwitch(
            checked = checked,
            onCheckedChange = onChange,
        )
    }
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)
@Composable
private fun EntryDialog(
    existing: Entry?,
    initialType: String,
    settings: Settings,
    entries: List<Entry>,
    day: String,
    initialCat: String? = null,
    initialAmount: String? = null,
    initialNote: String? = null,
    lastOdometerKm: Int? = null,
    autoFocusAmount: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (String, Long, String, String, String, Int?) -> Unit,
    onDelete: (Entry) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val amountFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(autoFocusAmount) {
        if (autoFocusAmount) {
            delay(250)
            runCatching { amountFocus.requestFocus() }
        }
    }
    var type by remember { mutableStateOf(existing?.type ?: initialType) }
    var amountDigits by remember { mutableStateOf(existing?.amount?.let(::centsDigits) ?: initialCentsDigits(initialAmount)) }
    var note by remember { mutableStateOf(existing?.note ?: initialNote ?: "") }
    var date by remember { mutableStateOf(existing?.date ?: day) }
    val dateValid = remember(date) { isValidIsoDate(date) }
    var odo by remember { mutableStateOf(existing?.odo?.toString() ?: "") }
    // Grab insurance is derived from the shift timeline; manual entry would double-charge it.
    val cats = (if (type == "income") settings.cats.catsIn else settings.cats.catsOut)
        .filterNot { isDerivedCategory(it.id) }
    var cat by remember(type) { mutableStateOf(existing?.cat ?: initialCat ?: cats.firstOrNull()?.id ?: "other") }
    val cents = centsFromDigits(amountDigits)

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (existing != null) {
                    TextButton(onClick = { onDelete(existing) }) {
                        Text("Delete", color = scheme.error, fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    enabled = cents > 0 && dateValid,
                    onClick = { onSave(type, cents, cat, note, date, odo.toIntOrNull()) },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Text(
                        if (existing == null) "Log it · RM ${rm(cents)}" else "Save it",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        },
    ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(scheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (type == "income") "+" else "−",
                        color = scheme.onTertiaryContainer,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
                Spacer(Modifier.width(Space.m))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (existing == null) "LOG MONEY" else "EDIT MONEY",
                        color = scheme.onSurface,
                        letterSpacing = 1.sp,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        if (type == "income") "money in. nice." else "money out. it happens.",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
                ConnectedChoiceGroup(
                    options = listOf("Spending", "Income"),
                    selected = if (type == "expense") "Spending" else "Income",
                    onSelect = { choice ->
                        type = if (choice == "Spending") "expense" else "income"
                        cat = if (type == "expense") {
                            settings.cats.catsOut.firstOrNull()?.id ?: "other"
                        } else {
                            settings.cats.catsIn.firstOrNull()?.id ?: "otherin"
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                CentsField(
                    digits = amountDigits,
                    onDigitsChange = { amountDigits = it },
                    label = "HOW MUCH?",
                    isError = amountDigits.isNotBlank() && cents <= 0,
                    supportingText = if (amountDigits.isNotBlank() && cents <= 0) "Enter an amount greater than zero" else null,
                    textStyle = MaterialTheme.typography.displaySmallEmphasized.copy(fontFeatureSettings = "tnum"),
                    shape = MaterialTheme.shapes.extraLarge,
                    filled = true,
                    contentDescription = "Amount in Malaysian ringgit",
                    focusRequester = amountFocus,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = scheme.primaryContainer,
                        unfocusedContainerColor = scheme.surfaceContainerHigh,
                        focusedTextColor = scheme.onPrimaryContainer,
                        unfocusedTextColor = scheme.onSurface,
                        focusedLabelColor = scheme.onPrimaryContainer.copy(alpha = 0.72f),
                        unfocusedLabelColor = scheme.onSurfaceVariant,
                        cursorColor = scheme.onPrimaryContainer,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
                val recentAmounts = remember(entries, type, cat) {
                    recentCategoryAmounts(entries, type, cat, limit = 3)
                }
                if (existing == null && recentAmounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        Text(
                            "Recent",
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        recentAmounts.forEach { amt ->
                            val selectedAmt = cents == amt
                            val pillInter = remember { MutableInteractionSource() }
                            Surface(
                                onClick = {
                                    PlatformEffects.haptic(Haptic.SegmentTick)
                                    amountDigits = centsDigits(amt)
                                },
                                interactionSource = pillInter,
                                shape = CircleShape,
                                color = if (selectedAmt) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                                modifier = Modifier.bakiPressSquish(pillInter),
                            ) {
                                Text(
                                    "RM ${rmCompact(amt)}",
                                    color = if (selectedAmt) scheme.onSecondaryContainer else scheme.onSurface,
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
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                    verticalArrangement = Arrangement.spacedBy(Space.s),
                ) {
                    cats.forEach { c ->
                        val on = c.id == cat
                        val chipShape = morphChipShape(on)
                        Row(
                            Modifier
                                .heightIn(min = Control.primary)
                                .clip(chipShape)
                                .background(if (on) scheme.primaryContainer else scheme.surfaceContainerHigh)
                                .clickable { cat = c.id }
                                .padding(horizontal = Space.m, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.xs),
                        ) {
                            Icon(
                                categoryIcon(c.id),
                                contentDescription = null,
                                tint = if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                modifier = Modifier.size(IconSize.inline),
                            )
                            Text(
                                c.name,
                                color = if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = note, onValueChange = { note = it },
                    label = { Text("Note (optional)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), colors = bakiFieldColors(),
                )
                // fuel needs it for km/L; maintenance needs it to tie the service to the car
                if (isFuelCat(cat) || cat == "maintenance" || odo.isNotEmpty()) {
                    val service = cat == "maintenance"
                    val enteredOdo = odo.toIntOrNull()
                    OutlinedTextField(
                        value = odo,
                        onValueChange = { odo = it.filter { c -> c.isDigit() } },
                        label = {
                            Text(if (service) "Odometer at service (optional)" else "Odometer at fill-up (unlocks km/L)")
                        },
                        placeholder = lastOdometerKm?.let { last -> { Text("last: $last km") } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(), colors = bakiFieldColors(),
                        supportingText = {
                            val hint = when {
                                enteredOdo != null && lastOdometerKm != null && enteredOdo > lastOdometerKm ->
                                    "+${enteredOdo - lastOdometerKm} km since last reading ($lastOdometerKm km)"
                                lastOdometerKm != null ->
                                    "Last recorded: $lastOdometerKm km · " + if (service) "ties service to mileage" else "two fill-ups unlock km/L"
                                service -> "Keeps the service tied to the car's mileage"
                                else -> "Two fill-up readings unlock measured km/L"
                            }
                            Text(hint, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        },
                    )
                }
                OutlinedTextField(
                    value = date, onValueChange = { date = it.filter { c -> c.isDigit() || c == '-' }.take(10) },
                    label = { Text("Date (YYYY-MM-DD)") }, singleLine = true,
                    isError = date.isNotEmpty() && !dateValid,
                    supportingText = if (date.isNotEmpty() && !dateValid) {
                        { Text("Use a real date in YYYY-MM-DD format", color = scheme.error) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(), colors = bakiFieldColors(),
                )
        }
}


@Composable
internal fun PairFields(
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
) {
    BoxWithConstraints {
        val compact = maxWidth < 340.dp || LocalDensity.current.fontScale > 1.15f
        if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                first(Modifier.fillMaxWidth())
                second(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                first(Modifier.weight(1f))
                second(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FormSection(label: String) {
    val scheme = MaterialTheme.colorScheme
    Spacer(Modifier.height(Space.s))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Box(
            Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(scheme.primary),
        )
        Text(label, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
    }
    Spacer(Modifier.height(Space.s))
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ShiftDialog(
    store: Store,
    existing: Shift?,
    onDismiss: () -> Unit,
    onPayouts: (Shift) -> Unit = {},
    onSave: (String, String, Double, Double, Long, Long, String, Double?, Double?, Double?, Boolean, Long, Int) -> Unit,
    onDelete: (Shift) -> Unit,
    onCalibrate: (Double) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    var date by remember { mutableStateOf(existing?.date ?: todayIso()) }
    var start by remember { mutableStateOf(existing?.start ?: "") }
    var hours by remember { mutableStateOf(existing?.hours?.takeIf { it > 0 }?.let { "%.1f".format(it) } ?: "") }
    var km by remember { mutableStateOf(existing?.km?.takeIf { it > 0 }?.let { "%.1f".format(it) } ?: "") }
    var gross by remember { mutableStateOf(existing?.gross?.takeIf { it > 0 }?.let(::centsDigits).orEmpty()) }
    var incentiveDigits by remember { mutableStateOf(existing?.incentive?.takeIf { it > 0 }?.let(::centsDigits).orEmpty()) }
    var extra by remember { mutableStateOf(existing?.extra?.takeIf { it > 0 }?.let(::centsDigits).orEmpty()) }
    var breakMinText by remember { mutableStateOf(existing?.breakMinutes?.takeIf { it > 0 }?.toString() ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var reimbursed by remember { mutableStateOf(existing?.reimbursedTolls ?: false) }
    var kml by remember { mutableStateOf(existing?.kmPerLitre?.let { "%.1f".format(it) } ?: "") }
    var odoA by remember { mutableStateOf(existing?.odoStart?.let { "%.0f".format(it) } ?: "") }
    var odoB by remember { mutableStateOf(existing?.odoEnd?.let { "%.0f".format(it) } ?: "") }
    val odoStart = odoA.toDoubleOrNull()
    val odoEnd = odoB.toDoubleOrNull()
    val dateValid = remember(date) { isValidIsoDate(date) }
    val startValid = remember(start) { isValidClock(start) }

    val grossCents = centsFromDigits(gross)
    val incentiveCents = centsFromDigits(incentiveDigits)
    val breakMin = breakMinText.toIntOrNull() ?: 0
    val hoursValue = hours.toDoubleOrNull() ?: 0.0
    val kmValue = km.toDoubleOrNull() ?: 0.0
    val kmlValue = kml.toDoubleOrNull()?.takeIf { it > 0 }

    val preview = remember(date, start, hoursValue, kmValue, grossCents, incentiveCents, breakMin, kmlValue, odoStart, odoEnd, extra, reimbursed) {
        val charge = existing?.grabFee ?: draftCoverCharge(store, date, start)
        val probe = Shift(
            id = "__preview", date = date, start = start, hours = hoursValue, km = kmValue,
            gross = grossCents, incentive = incentiveCents, extra = centsFromDigits(extra),
            breakMinutes = breakMin, reimbursedTolls = reimbursed,
            grabFee = charge, kmPerLitre = kmlValue, odoStart = odoStart, odoEnd = odoEnd,
        )
        shiftMetrics(probe, store.settings.profit, overheadPerHour(store, date.take(7)))
    }

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (existing != null) {
                    val truth = payoutTruth(existing)
                    TextButton(onClick = { onPayouts(existing) }) {
                        Text(
                            if (truth.count == 0) "Add payout"
                            else "Payouts (${truth.count}) · RM ${rm(truth.received)} received",
                            color = scheme.primary, fontWeight = FontWeight.Bold,
                        )
                    }
                    TextButton(onClick = { onDelete(existing) }) {
                        Text("Delete shift", color = scheme.error, fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    enabled = grossCents > 0 && hoursValue > 0 && dateValid && startValid,
                    onClick = {
                        onSave(
                            date, start, hoursValue, kmValue, grossCents,
                            centsFromDigits(extra), note.trim(), kmlValue,
                            odoStart, odoEnd, reimbursed, incentiveCents, breakMin,
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Text(
                        if (existing == null) "Save shift" else "Save changes",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        },
    ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(scheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(BakiIcons.Car, contentDescription = null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(IconSize.bar))
                }
                Spacer(Modifier.width(Space.m))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (existing == null) "LOG A SHIFT" else "EDIT SHIFT",
                        color = scheme.onSurface,
                        letterSpacing = 1.sp,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text("count the real cost.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
                FormSection("WHEN")
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it.filter { c -> c.isDigit() || c == '-' }.take(10) },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    isError = date.isNotEmpty() && !dateValid,
                    supportingText = if (date.isNotEmpty() && !dateValid) {
                        { Text("Use a real date in YYYY-MM-DD format", color = scheme.error) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(), colors = bakiFieldColors(),
                )
                PairFields(
                    first = { m -> OutlinedTextField(
                        value = start,
                        onValueChange = { start = it.filter { c -> c.isDigit() || c == ':' }.take(5) },
                        label = { Text("Start HH:MM") },
                        singleLine = true,
                        isError = start.isNotEmpty() && !startValid,
                        supportingText = if (start.isNotEmpty() && !startValid) {
                            { Text("Use 00:00–23:59", color = scheme.error) }
                        } else null,
                        modifier = m, colors = bakiFieldColors(),
                    ) },
                    second = { m -> OutlinedTextField(value = hours, onValueChange = { hours = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Hours") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = m, colors = bakiFieldColors()) },
                )
                FormSection("PAY & DISTANCE")
                PairFields(
                    first = { m -> OutlinedTextField(value = km, onValueChange = { km = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Km") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = m, colors = bakiFieldColors()) },
                    second = { m -> CentsField(digits = gross, onDigitsChange = { gross = it }, label = "Payout (RM)", prefix = "", modifier = m, colors = bakiFieldColors()) },
                )
                PairFields(
                    first = { m -> CentsField(digits = extra, onDigitsChange = { extra = it }, label = "Tolls (RM)", prefix = "", modifier = m, colors = bakiFieldColors()) },
                    second = { m -> OutlinedTextField(value = kml, onValueChange = { kml = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("km/L (opt)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = m, colors = bakiFieldColors()) },
                )
                PairFields(
                    first = { m -> CentsField(digits = incentiveDigits, onDigitsChange = { incentiveDigits = it }, label = "Incentive (RM)", prefix = "", modifier = m, colors = bakiFieldColors()) },
                    second = { m -> OutlinedTextField(value = breakMinText, onValueChange = { breakMinText = it.filter { c -> c.isDigit() } },
                        label = { Text("Break (min)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = m, colors = bakiFieldColors()) },
                )
                OutlinedTextField(
                    value = note, onValueChange = { note = it },
                    label = { Text("Note (optional)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), colors = bakiFieldColors(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Tolls reimbursed", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold) )
                        Text("Grab pays these back; excluded from running cost",
                            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium )
                    }
                    BakiSwitch(checked = reimbursed, onCheckedChange = { reimbursed = it })
                }
                FormSection("ODOMETER")
                PairFields(
                    first = { m -> OutlinedTextField(value = odoA, onValueChange = { odoA = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Odometer start") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = m, colors = bakiFieldColors()) },
                    second = { m -> OutlinedTextField(value = odoB, onValueChange = { odoB = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Odometer end") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = m, colors = bakiFieldColors()) },
                )
                if (odoStart != null && odoEnd != null && odoEnd >= odoStart) {
                    Text("odometer says ${"%.1f".format(odoEnd - odoStart)} km — this wins over the Km field",
                        color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium )
                }
                // reconciliation: GPS vs odometer on the same shift
                val tracked = existing?.km?.takeIf { it > 0.5 }
                if (tracked != null && odoStart != null && odoEnd != null && odoEnd > odoStart) {
                    val odo = odoEnd - odoStart
                    val ratio = odo / tracked
                    Text(
                        "GPS tracked ${"%.1f".format(tracked)} km · odometer ${"%.1f".format(odo)} km · ×${"%.2f".format(ratio)}",
                        color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium )
                    if (ratio in 0.5..2.0) {
                        TextButton(onClick = { onCalibrate(ratio) }) {
                            Text(
                                "Use ×${"%.2f".format(ratio)} for future tracking",
                                color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold) )
                        }
                    }
                }
                Spacer(Modifier.height(Space.s))
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = scheme.secondaryContainer,
                    contentColor = scheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box {
                        Column(Modifier.padding(Space.m)) {
                            Text(
                                "ESTIMATED TAKE",
                                color = scheme.onSecondaryContainer.copy(alpha = 0.76f),
                                letterSpacing = 1.2.sp,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                "RM ${rm(preview.net)}",
                                color = scheme.onSecondaryContainer,
                                style = MaterialTheme.typography.displaySmallEmphasized.copy(fontFeatureSettings = "tnum"),
                            )
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Cover RM ${rm(preview.grabFee)}", color = scheme.onSecondaryContainer.copy(alpha = 0.72f), style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.weight(1f))
                                preview.netHr?.let { rate ->
                                    Text("RM ${rm(rate)}/hr", color = scheme.onSecondaryContainer, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                                }
                            }
                            preview.grossPerKm?.let { perKm ->
                                Text("RM ${rm(perKm)}/km gross", color = scheme.onSecondaryContainer.copy(alpha = 0.72f), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                val rate = preview.netHr
                if (rate != null && hoursValue > 0 && rate < store.settings.profit.targetRate) {
                    val needed = grossToClearTarget(preview, store.settings.profit.targetRate)
                    Text(
                        "Below RM ${rm(store.settings.profit.targetRate)}/hr" +
                            (needed?.let { " · need RM ${rm(it)} gross" } ?: ""),
                        color = scheme.error, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
        }
}

@Composable
private fun ProfitDialog(profit: Profit, onDismiss: () -> Unit, onSave: (Profit) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    @Composable fun field(label: String, value: Double) = remember { mutableStateOf("%.2f".format(value)) }
    val fuel = field("fuel", profit.fuelPrice)
    val kml = field("kml", profit.kmPerLitre)
    val wear = field("wear", profit.wearPerKm)
    val target = field("target", profit.targetRate)
    val speed = field("speed", profit.avgSpeed)
    val cover = field("cover", profit.grabInsurance)
    val loan = field("loan", profit.loanMonthly)
    val roadTax = field("roadTax", profit.roadTaxYearly)
    val carIns = field("carIns", profit.carInsuranceYearly)

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Button(
                onClick = {
                    onSave(
                        Profit(
                            fuelPrice = fuel.value.toDoubleOrNull() ?: profit.fuelPrice,
                            kmPerLitre = kml.value.toDoubleOrNull() ?: profit.kmPerLitre,
                            wearPerKm = wear.value.toDoubleOrNull() ?: profit.wearPerKm,
                            targetRate = target.value.toDoubleOrNull() ?: profit.targetRate,
                            avgSpeed = speed.value.toDoubleOrNull() ?: profit.avgSpeed,
                            grabInsurance = cover.value.toDoubleOrNull() ?: profit.grabInsurance,
                            loanMonthly = loan.value.toDoubleOrNull() ?: profit.loanMonthly,
                            roadTaxYearly = roadTax.value.toDoubleOrNull() ?: profit.roadTaxYearly,
                            carInsuranceYearly = carIns.value.toDoubleOrNull() ?: profit.carInsuranceYearly,
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Text("Save vehicle costs", fontWeight = FontWeight.Bold) }
        },
    ) {
        BakiDialogHeader("Vehicle costs & target", "the car's real numbers", "◎")
        ProfitField("Fuel price RM/L", fuel, scheme)
        ProfitField("Fuel economy km/L", kml, scheme)
        ProfitField("Wear RM/km", wear, scheme)
        ProfitField("Target RM/hr", target, scheme)
        ProfitField("Average speed km/h", speed, scheme)
        ProfitField("Grab insurance RM/day", cover, scheme)
        Spacer(Modifier.height(Space.xs))
        Text("Fixed costs, spread over the hours you drive", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        ProfitField("Car loan RM/month", loan, scheme)
        ProfitField("Road tax RM/year", roadTax, scheme)
        ProfitField("Car insurance RM/year", carIns, scheme)
        Text("Saving re-derives every shift's cost, cover and overhead.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ProfitField(label: String, state: androidx.compose.runtime.MutableState<String>, scheme: androidx.compose.material3.ColorScheme) {
    OutlinedTextField(
        value = state.value,
        onValueChange = { state.value = it.filter { c -> c.isDigit() || c == '.' } },
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(), colors = bakiFieldColors(),
    )
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AddPayoutDialog(onDismiss: () -> Unit, onAdd: (Long) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var amountDigits by remember { mutableStateOf("") }
    val cents = centsFromDigits(amountDigits)
    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Button(
                enabled = cents > 0,
                onClick = { onAdd(cents) },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Text("Add RM ${rm(cents)}", fontWeight = FontWeight.Bold) }
        },
    ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(scheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("+", color = scheme.onTertiaryContainer, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(Modifier.width(Space.m))
                Column {
                    Text("PAYOUT", color = scheme.onSurface, letterSpacing = 1.sp, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    Text("log the cash.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                listOf(5_000L, 10_000L, 15_000L).forEach { preset ->
                    val inter = remember { MutableInteractionSource() }
                    Surface(
                        shape = CircleShape,
                        color = scheme.surfaceContainerHigh,
                        modifier = Modifier
                            .bakiPressSquish(inter)
                            .clip(CircleShape)
                            .clickable(interactionSource = inter, indication = androidx.compose.foundation.LocalIndication.current) {
                                PlatformEffects.haptic(Haptic.Tick)
                                amountDigits = centsDigits(preset)
                            },
                    ) {
                        Text(
                            "RM ${rm(preset)}",
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                            modifier = Modifier.padding(horizontal = Space.m, vertical = 6.dp),
                        )
                    }
                }
            }
            CentsField(
                digits = amountDigits,
                onDigitsChange = { amountDigits = it },
                label = "HOW MUCH?",
                isError = amountDigits.isNotBlank() && cents <= 0,
                supportingText = if (amountDigits.isNotBlank() && cents <= 0) "Enter an amount greater than zero" else null,
                textStyle = MaterialTheme.typography.displaySmallEmphasized.copy(fontFeatureSettings = "tnum"),
                shape = MaterialTheme.shapes.extraLarge,
                filled = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = scheme.primaryContainer,
                    unfocusedContainerColor = scheme.surfaceContainerHigh,
                    focusedTextColor = scheme.onPrimaryContainer,
                    unfocusedTextColor = scheme.onSurface,
                    focusedLabelColor = scheme.onPrimaryContainer.copy(alpha = 0.72f),
                    unfocusedLabelColor = scheme.onSurfaceVariant,
                    cursorColor = scheme.onPrimaryContainer,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        }
}



@Composable
private fun BudgetSheet(
    repo: BakiRepo,
    onDismiss: () -> Unit,
    onSave: (Long?, Map<String, Double>, Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val cats = remember(repo.store) { repo.store.settings.cats.catsOut }.filter { it.id != "grabfee" }
    val draft = remember {
        mutableStateMapOf<String, String>().apply {
            repo.store.settings.budgets.forEach { (k, v) -> this[k] = centsDigits((v * 100).roundToLong()) }
        }
    }
    var foodCap by remember {
        mutableStateOf(repo.store.settings.dailyFoodCapCents?.let(::centsDigits) ?: "")
    }
    var carry by remember { mutableStateOf(repo.store.settings.envelopeCarry) }
    var moveOpen by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val canWrite = !repo.readOnly

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Button(
                enabled = canWrite && !saving,
                onClick = {
                    if (saving) return@Button
                    val limits = draft.mapNotNull { (k, v) ->
                        centsFromDigits(v).takeIf { it > 0L }?.let { k to it / 100.0 }
                    }.toMap()
                    val cap = centsFromDigits(foodCap).takeIf { it > 0L }
                    saving = true
                    onSave(cap, limits, carry)
                },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Text(if (saving) "Saving…" else "Save limits", fontWeight = FontWeight.Bold) }
        },
    ) {
        BakiDialogHeader("Monthly envelopes", "give every ringgit a job", "▦")
        if (!canWrite) Text("Read-only · enable writes in More → Allow writes", color = scheme.secondary, style = MaterialTheme.typography.bodyMedium)
        Text("Leave a field blank for no envelope. Base allocation applies every month.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(Space.s))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Carry unspent forward", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                Text("Positive remainder rolls into next month.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            BakiSwitch(checked = carry, onCheckedChange = { carry = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Daily food fund", color = scheme.onSurface, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold) )
            CentsField(
                digits = foodCap,
                onDigitsChange = { foodCap = it },
                placeholder = "—",
                prefix = "",
                modifier = Modifier.width(110.dp),
                colors = bakiFieldColors(),
            )
        }
        Text(
            "This is the Food fund shown on Today. The Food row below is a separate monthly envelope; " +
                "setting one does not set the other.",
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(Space.s))
        cats.forEachIndexed { index, c ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = Space.s)) {
                Icon(categoryIcon(c.id, c.name), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(IconSize.inline))
                Spacer(Modifier.width(Space.s))
                Text(c.name, color = scheme.onSurface, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge )
                CentsField(
                    digits = draft[c.id] ?: "",
                    onDigitsChange = { draft[c.id] = it },
                    placeholder = "—",
                    prefix = "",
                    modifier = Modifier.width(96.dp),
                    colors = bakiFieldColors(),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Move money between envelopes for this month.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { moveOpen = true }, enabled = cats.size > 1 && canWrite) {
                Text("Move", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
    if (moveOpen) {
        EnvelopeMoveDialog(repo, todayIso().take(7), cats.map { it.id to it.name }, onDismiss = { moveOpen = false })
    }
}

@Composable
private fun EnvelopeMoveDialog(
    repo: BakiRepo,
    month: String,
    cats: List<Pair<String, String>>,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var from by remember { mutableStateOf(cats.firstOrNull()?.first ?: "") }
    var to by remember { mutableStateOf(cats.getOrNull(1)?.first ?: "") }
    var amount by remember { mutableStateOf("") }
    val value = centsFromDigits(amount) / 100.0
    BakiAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
        title = { BakiDialogHeader("Move envelope money", "virtual buckets", "↔") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text("From", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    cats.forEach { (id, name) ->
                        val on = from == id
                        Text(
                            name, color = if (on) scheme.primary else scheme.onSurfaceVariant,
                            modifier = Modifier.heightIn(min = Control.primary).clickable { from = id }.semantics { selected = on; role = Role.Tab },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                Text("To", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    cats.forEach { (id, name) ->
                        val on = to == id
                        Text(
                            name, color = if (on) scheme.primary else scheme.onSurfaceVariant,
                            modifier = Modifier.heightIn(min = Control.primary).clickable { to = id }.semantics { selected = on; role = Role.Tab },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                CentsField(
                    digits = amount,
                    onDigitsChange = { amount = it },
                    label = "Amount (RM)",
                    prefix = "",
                    modifier = Modifier.fillMaxWidth(),
                    colors = bakiFieldColors(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = from.isNotBlank() && to.isNotBlank() && from != to && value > 0.0,
                onClick = {
                    scope.launch {
                        try {
                            repo.moveEnvelope(month, from, to, value)
                        } finally {
                            onDismiss()
                        }
                    }
                },
            ) { Text("Move", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = scheme.onSurfaceVariant) } },
    )
}


@Composable
private fun ActionFeedbackOverlay(modifier: Modifier = Modifier) {
    val message = ActionFeedback.message
    LaunchedEffect(message) {
        if (message != null) {
            delay(1800)
            ActionFeedback.clear(message)
        }
    }
    val reduceMotion = LocalReducedMotion.current
    AnimatedVisibility(
        visible = message != null,
        enter = if (reduceMotion) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it / 3 },
        exit = if (reduceMotion) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.fadeOut(),
        modifier = modifier.padding(horizontal = Space.xl, vertical = Space.s),
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        ) {
            Row(
                Modifier.padding(horizontal = Space.m, vertical = Space.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                Icon(
                    BakiIcons.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(IconSize.inline),
                )
                Text(message.orEmpty(), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}


@Composable
private fun RecoveryBanner(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s),
    ) {
        Column(Modifier.padding(horizontal = Space.m, vertical = Space.s)) {
            Text(
                "STORAGE RECOVERY MODE",
                color = MaterialTheme.colorScheme.onErrorContainer,
                letterSpacing = 1.sp,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            )
            Text(
                message,
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
