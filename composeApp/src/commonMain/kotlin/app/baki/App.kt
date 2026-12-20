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
    androidx.compose.runtime.DisposableEffect(repo) {
        ActiveRepoHolder.attach(repo)
        onDispose { ActiveRepoHolder.detach(repo) }
    }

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
                StatementImportOutcome.BLOCKED -> PlatformEffects.notice("Could not import — enable Allow writes")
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

            val pairing = PendingPairing.pending
            if (pairing != null) {
                PairServerDialog(
                    payload = pairing,
                    onConfirm = {
                        repo.applyPairing(pairing)
                        PendingPairing.clear()
                    },
                    onDismiss = { PendingPairing.clear() },
                )
            }
        }
    }
}

@Composable
private fun PairServerDialog(
    payload: PairingPayload,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val details = buildList {
        if (payload.serverToken.isNotBlank()) add("API token included")
        if (payload.routeSecret.isNotBlank()) add("Shared route key included")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pair with Baki server?", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(
                    payload.serverUrl,
                    color = scheme.primary,
                    fontFamily = LocalBakiMono.current,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                )
                if (details.isNotEmpty()) {
                    Text(
                        details.joinToString(" · "),
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    "Baki will save this server address and sync immediately.",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) { Text("Pair & sync") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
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
    var tab by remember { mutableStateOf(PhonePreview.initialTab.coerceIn(0, 2)) }
    var adding by remember { mutableStateOf(0) }   // 0 none, 2 entry, 3 shift, 4 payout
    var endingShift by remember { mutableStateOf(false) }
    var debriefShift by remember { mutableStateOf<Shift?>(null) }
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
    var presetOdo by remember { mutableStateOf<String?>(null) }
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
                val linkedCommitment = repo.store.commitments.firstOrNull { it.entryId == entry.id && it.paidAt.isNotBlank() }
                if (!repo.deleteEntry(entry.id)) {
                    ActionFeedback.show("Could not delete — enable Allow writes")
                    return@launch
                }
                val res = snackbar.showSnackbar(
                    "Deleted ${entry.note.ifEmpty { categoryLabel(repo.store, entry.cat) }} · RM ${rm(entry.amount)}",
                    actionLabel = "Undo", duration = SnackbarDuration.Short,
                )
                if (res == SnackbarResult.ActionPerformed) {
                    repo.restoreEntry(entry, linkedPayment, linkedCommitment)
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

    var activityOpen by remember { mutableStateOf(PhonePreview.initialTab == 3) }
    var activityFilter by remember { mutableStateOf(ActivityFilter.ALL) }
    var activityCatPreset by remember { mutableStateOf<String?>(null) }
    var activityAllTime by remember { mutableStateOf(false) }
    var moreInitialTab by remember { mutableStateOf<MoreTab?>(null) }
    var settingsOpen by remember { mutableStateOf(PhonePreview.initialTab >= 4) }

    fun openActivity(
        filter: ActivityFilter = ActivityFilter.ALL,
        cat: String? = null,
        allTime: Boolean = false,
    ) {
        addMenuOpen = false
        settingsOpen = false
        activityFilter = filter
        activityCatPreset = cat
        activityAllTime = allTime
        activityOpen = true
    }

    // notification actions: "+ Payout" and "End shift" come back as intents
    val pendingAction = BakiIntents.pending
    LaunchedEffect(pendingAction) {
        when (pendingAction) {
            "start_shift" -> {
                settingsOpen = false
                activityOpen = false
                tab = 0
                day = todayIso()
                if (repo.live == null && !repo.readOnly) {
                    PlatformEffects.tapFeedback()
                    repo.startLive()
                }
            }
            "payout" -> if (repo.live != null && !repo.readOnly) adding = 4
            "qr" -> {
                moreInitialTab = MoreTab.SHIFT
                activityOpen = false
                settingsOpen = true
            }
            "end" -> if (repo.live != null && !repo.readOnly) { PlatformEffects.tapFeedback(); endingShift = true }
            "pause" -> if (!repo.readOnly) repo.live?.let { live ->
                PlatformEffects.tapFeedback()
                if (isPaused(live)) repo.resumeLive() else repo.pauseLive()
            }
        }
        if (pendingAction != null) BakiIntents.pending = null
    }

    var predictiveBackProgress by remember { mutableStateOf(0f) }
    var predictiveBackEdge by remember { mutableIntStateOf(0) }
    // Handle quick-actions menu separately so swiping back deflates the menu without shrinking the whole screen.
    PlatformBackHandler(enabled = addMenuOpen) { addMenuOpen = false }
    PlatformPredictiveBackHandler(
        enabled = !addMenuOpen && (adding != 0 || settingsOpen || activityOpen || tab != 0),
        onProgress = { predictiveBackProgress = it },
        onEdge = { predictiveBackEdge = it },
        onCancel = { predictiveBackProgress = 0f },
        onBack = {
            predictiveBackProgress = 0f
            when {
                adding != 0 -> {
                    adding = 0
                    editingEntry = null
                    editingShift = null
                    presetCat = null
                    presetAmount = null
                    presetNote = null
                    presetOdo = null
                    editingBudgets = false
                }
                settingsOpen -> settingsOpen = false
                activityOpen -> activityOpen = false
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
                activityOpen = activityOpen,
                onToggleActivity = {
                    PlatformEffects.haptic(Haptic.Tick)
                    addMenuOpen = false
                    if (activityOpen) {
                        activityOpen = false
                    } else {
                        openActivity(ActivityFilter.ALL)
                    }
                },
                settingsOpen = settingsOpen,
                onToggleSettings = {
                    PlatformEffects.haptic(Haptic.Tick)
                    addMenuOpen = false
                    activityOpen = false
                    settingsOpen = !settingsOpen
                },
            )
            StoreHealth.recoveryWarning?.let { RecoveryBanner(it) }
            if (repo.store.entries.isEmpty() && repo.store.shifts.isEmpty() && repo.status == "offline") {
                FirstRunCard(onOpenMore = { activityOpen = false; settingsOpen = true })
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
                targetState = when {
                    settingsOpen -> 4
                    activityOpen -> 3
                    else -> tab
                },
                transitionSpec = {
                    if (reduceMotion) {
                        androidx.compose.animation.EnterTransition.None.togetherWith(androidx.compose.animation.ExitTransition.None)
                    } else {
                        val fade = motion.fastEffectsSpec<Float>()
                        val sharedHeroHop = initialState in 0..2 && targetState in 0..2 && initialState != targetState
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
                modifier = Modifier
                    .fillMaxSize()
                    .let { m ->
                        if (predictiveBackProgress > 0.005f) {
                            m.clip(RoundedCornerShape((predictiveBackProgress * 28f).dp))
                        } else m
                    }
                    .graphicsLayer {
                        val p = predictiveBackProgress
                        val s = 1f - p * 0.08f
                        scaleX = s
                        scaleY = s
                        // Shift subtly away from the gesture edge (0 = left edge -> shift right; 1 = right edge -> shift left)
                        translationX = (if (predictiveBackEdge == 0) 1f else -1f) * p * 28.dp.toPx()
                        alpha = 1f - p * 0.20f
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
                        presetAmount = null
                        presetNote = null
                        presetOdo = null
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
                    onEditShift = { sh -> editingShift = sh; adding = 3 },
                    onPreset = { catId ->
                        if (catId == "fuel") {
                            QuickCaptureRequest.open(
                                QuickAddRequest(
                                    type = "expense",
                                    category = "fuel",
                                    source = "live_card",
                                ),
                            )
                        } else {
                            editingEntry = null
                            entryType = "expense"
                            presetCat = catId
                            presetAmount = null
                            presetNote = null
                            presetOdo = null
                            adding = 2
                        }
                    },
                    onOpenQr = {
                        if (!openPaymentQrDirectly()) {
                            moreInitialTab = MoreTab.SHIFT
                            settingsOpen = true
                        }
                    },
                    onPrefillEntry = { catId, amountCents ->
                        editingEntry = null
                        entryType = "expense"
                        presetCat = catId
                        presetAmount = "%.2f".format(amountCents / 100.0)
                        presetNote = null
                        presetOdo = null
                        adding = 2
                    },
                    onSeeAll = { openActivity(ActivityFilter.ALL) },
                    onOpenPlan = { settingsOpen = false; activityOpen = false; tab = 2 },
                    bottomInset = measuredNavHeight + 24.dp,
                )
                1 -> SummaryScreen(
                    repo = repo,
                    store = repo.store,
                    month = month,
                    onMonth = { month = it },
                    onOpenDay = { picked ->
                        day = picked
                        tab = 0
                    },
                    onOpenCategory = { cat ->
                        openActivity(ActivityFilter.SPEND, cat = cat)
                    },
                    onOpenVehicle = {
                        moreInitialTab = MoreTab.SHIFT
                        activityOpen = false
                        settingsOpen = true
                    },
                    bottomInset = measuredNavHeight + 24.dp,
                )
                2 -> PlanScreen(
                    repo = repo,
                    store = repo.store,
                    month = month,
                    onOpenCategory = { cat ->
                        openActivity(ActivityFilter.SPEND, cat = cat)
                    },
                    onOpenUnpaidShifts = {
                        openActivity(ActivityFilter.SHIFTS, allTime = true)
                    },
                    onManageBills = {
                        moreInitialTab = MoreTab.MONEY
                        activityOpen = false
                        settingsOpen = true
                    },
                    onEditCaps = { adding = 5 },
                    bottomInset = measuredNavHeight + 24.dp,
                )
                3 -> ActivityScreen(
                    repo = repo,
                    month = month,
                    initialFilter = activityFilter,
                    initialCat = activityCatPreset,
                    initialAllTime = activityAllTime,
                    onConsumedPresets = { activityCatPreset = null },
                    onMonth = { month = it },
                    onAddShift = { editingShift = null; adding = 3 },
                    onEditShift = { editingShift = it; adding = 3 },
                    onPayouts = { payoutsTarget = PayoutsTarget.Stored(it.id) },
                    onDeleteShift = { shift ->
                        if (repo.readOnly) {
                            ActionFeedback.show("Could not delete — enable Allow writes")
                        } else {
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
                        }
                    },
                    onEditEntry = { editingEntry = it; entryType = it.type; adding = 2 },
                    onRepeatEntry = { entry ->
                        editingEntry = null
                        entryType = entry.type
                        presetCat = entry.cat
                        presetAmount = "%.2f".format(entry.amount / 100.0)
                        presetNote = entry.note
                        presetOdo = null
                        adding = 2
                    },
                    onDeleteEntry = { entry -> deleteEntryWithUndo(entry) },
                    onClose = { activityOpen = false },
                    bottomInset = measuredNavHeight + 24.dp,
                )
                else -> MoreScreen(
                    repo,
                    initialMoreTab = moreInitialTab,
                    onConsumedInitialTab = { moreInitialTab = null },
                    snackbar = snackbar,
                    bottomInset = measuredNavHeight + 24.dp,
                    onOpenWeek = { settingsOpen = false; activityOpen = false; tab = 1 },
                    onPayouts = { payoutsTarget = PayoutsTarget.Stored(it.id) },
                    onEditBudgets = { editingBudgets = true; adding = 5 },
                    onAddService = {
                        editingEntry = null
                        entryType = "expense"
                        presetCat = "maintenance"
                        presetAmount = null
                        presetNote = null
                        presetOdo = null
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
            labels = listOf("Today", "Stats", "Plan"),
            icons = listOf(BakiIcons.Today, BakiIcons.Insights, BakiIcons.Wallet),
            selected = if (settingsOpen || activityOpen) -1 else tab,
            expanded = wideRailExpanded,
            onToggle = { wideRailExpanded = !wideRailExpanded },
            onSelect = { i -> PlatformEffects.haptic(Haptic.Tick); addMenuOpen = false; settingsOpen = false; activityOpen = false; tab = i },
            showAdd = tab == 0 && !settingsOpen && !activityOpen && !repo.readOnly && repo.live == null,
            onAdd = {
                editingEntry = null
                entryType = "expense"
                presetCat = null
                presetAmount = null
                presetNote = null
                presetOdo = null
                adding = 2
            },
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
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.36f))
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
        val fabLabel = "Log"
        // Soft bottom edge scrim behind the floating Liquid Glass dock so scrolled text softens cleanly.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(measuredNavHeight + 28.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            scheme.surface.copy(alpha = 0.58f),
                        ),
                    ),
                ),
        )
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
                    labels = listOf("Today", "Stats", "Plan"),
                    icons = listOf(BakiIcons.Today, BakiIcons.Insights, BakiIcons.Wallet),
                    selected = if (settingsOpen || activityOpen) -1 else tab,
                    onSelect = { i -> PlatformEffects.haptic(Haptic.SegmentTick); addMenuOpen = false; settingsOpen = false; activityOpen = false; tab = i },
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
                labels = listOf("Today", "Stats", "Plan"),
                icons = listOf(BakiIcons.Today, BakiIcons.Insights, BakiIcons.Wallet),
                selected = if (settingsOpen || activityOpen) -1 else tab,
                onSelect = { i -> PlatformEffects.haptic(Haptic.SegmentTick); addMenuOpen = false; settingsOpen = false; activityOpen = false; tab = i },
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

    // M3 Expressive FAB menu: floating tonal pills blooming directly above the morphed circle close FAB.
    val menuMotion = MaterialTheme.motionScheme
    val menuEnter = if (reduceMotion) snap<Float>() else menuMotion.defaultSpatialSpec<Float>()
    val menuSlide = if (reduceMotion) snap<IntOffset>() else menuMotion.defaultSpatialSpec<IntOffset>()
    if (!wide) {
        Box(
            modifier = Modifier.align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(
                    end = if (stackFab) Space.l else Space.m,
                    bottom = if (stackFab) measuredNavHeight + 80.dp else navFloatLift + 76.dp,
                ),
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
                        presetAmount = null
                        presetNote = null
                        presetOdo = null
                        adding = 2
                    },
                    onIncome = {
                        addMenuOpen = false
                        editingEntry = null
                        entryType = "income"
                        presetCat = null
                        presetAmount = null
                        presetNote = null
                        presetOdo = null
                        adding = 2
                    },
                    onShift = {
                        addMenuOpen = false
                        editingShift = null
                        adding = 3
                    },
                    onQr = {
                        addMenuOpen = false
                        if (!openPaymentQrDirectly()) {
                            moreInitialTab = MoreTab.SHIFT
                            settingsOpen = true
                        }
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
                onConfirmEnd = { gross, inc, extra, reimb, note, odoEnd, splitGoals, endMs, breakMin, markSettled ->
                    endingShift = false
                    scope.launch {
                        val savedShift = repo.endLive(
                            now = endMs,
                            overrideGrossCents = gross,
                            incentiveCents = inc,
                            extraCents = extra,
                            reimbursedTolls = reimb,
                            note = note,
                            odoEnd = odoEnd,
                            overrideBreakMinutes = breakMin,
                            markSettled = markSettled,
                        )
                        if (savedShift == null) {
                            ActionFeedback.show("Could not save shift — enable Allow writes")
                        } else {
                            val split = if (splitGoals) computeShiftGoalSplit(repo.store.settings.goals) else null
                            if (split != null && split.totalCents > 0L) {
                                repo.saveGoals(split.updatedGoals)
                                ActionFeedback.show("Shift saved · +RM ${rmCompact(split.totalCents)} split to goals")
                            } else {
                                ActionFeedback.show("Shift saved")
                            }
                            debriefShift = savedShift
                        }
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

    debriefShift?.let { finished ->
        ShiftDebriefSheet(
            store = repo.store,
            shift = finished,
            onLogFuel = {
                val odo = finished.odoEnd?.toInt()?.takeIf { it > 0 }
                debriefShift = null
                QuickCaptureRequest.open(
                    QuickAddRequest(
                        type = "expense",
                        category = "fuel",
                        source = "debrief",
                        initialOdoKm = odo,
                    ),
                )
            },
            onEditShift = {
                debriefShift = null
                editingShift = finished
                adding = 3
            },
            onDismiss = { debriefShift = null },
        )
    }

    payoutsTarget?.let { target ->
        val liveShift = repo.live
        val stored = (target as? PayoutsTarget.Stored)
            ?.let { t -> repo.store.shifts.firstOrNull { it.id == t.shiftId } }
        if (target is PayoutsTarget.Stored && stored == null) {
            LaunchedEffect(target.shiftId) { payoutsTarget = null }
        } else {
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
                        val saved = repo.saveStatement(conflict.incoming)
                        StatementImportGate.pop()
                        if (saved) {
                            StatementReview.pendingWeek = conflict.incoming.weekStart
                            ActionFeedback.show("Statement replaced")
                        } else {
                            ActionFeedback.show("Could not replace — enable Allow writes")
                        }
                    }
                }) { Text("Replace", color = MaterialTheme.colorScheme.primary) }
            },
            dismissButton = { TextButton(onClick = { StatementImportGate.pop() }) { Text("Keep existing") } },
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
            val quickLastFuelOdo = remember(repo.store) {
                repo.store.entries
                    .filter { isFuelCat(it.cat) }
                    .mapNotNull { it.odo?.takeIf { o -> o > 0 } }
                    .maxOrNull()
            }
            QuickCaptureSheet(
                request = request,
                settings = repo.store.settings,
                lastOdometerKm = quickLastOdo,
                lastFuelOdometerKm = quickLastFuelOdo ?: quickLastOdo,
                recentAmounts = recentAmounts,
                onUpdateFuelPrice = if (repo.readOnly) null else { price -> scope.launch { repo.updateFuelPrice(price) } },
                onUpdateKml = if (repo.readOnly) null else { kml -> scope.launch { repo.updateKmPerLitre(kml) } },
                onDismiss = { QuickCaptureRequest.clear() },
                onMoreDetails = { chosenType, chosenCat, cents, note, odoText ->
                    QuickCaptureRequest.clear()
                    adding = 2
                    entryType = chosenType
                    presetCat = chosenCat
                    presetAmount = if (cents > 0) "%.2f".format(cents / 100.0) else null
                    presetNote = note.takeIf { it.isNotBlank() }
                    presetOdo = odoText.takeIf { it.isNotBlank() }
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
            initialOdo = presetOdo,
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
            onDismiss = { adding = 0; editingEntry = null; presetCat = null; presetAmount = null; presetNote = null; presetOdo = null },
            onSave = { type, cents, cat, note, date, odoAtFill ->
                presetCat = null
                presetAmount = null
                presetNote = null
                presetOdo = null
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
                adding = 0
                editingEntry = null
                presetCat = null
                presetAmount = null
                presetNote = null
                presetOdo = null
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
                if (repo.readOnly) {
                    ActionFeedback.show("Could not delete — enable Allow writes")
                } else {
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
    activityOpen: Boolean = false,
    onToggleActivity: () -> Unit = {},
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
            onClick = onToggleActivity,
            shape = CircleShape,
            color = if (activityOpen) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = if (activityOpen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(40.dp)
                .testTag("header-activity")
                .semantics {
                    role = Role.Button
                    selected = activityOpen
                    contentDescription = if (activityOpen) "Close activity" else "Activity"
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (activityOpen) BakiIcons.Close else BakiIcons.Search,
                    contentDescription = null,
                    modifier = Modifier.size(IconSize.row),
                )
            }
        }
        Spacer(Modifier.width(Space.xs))
        Surface(
            onClick = onToggleSettings,
            shape = CircleShape,
            color = if (settingsOpen) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = if (settingsOpen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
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
    // Official M3 Expressive FAB Menu: right-aligned stack of individual floating tonal pills
    // blooming bottom-to-top above the morphed close FAB (tertiaryContainer / onTertiaryContainer).
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        M3eFabMenuPill("Payment QR", BakiIcons.Phone, staggerMs = 95, onClick = onQr)
        M3eFabMenuPill("Log shift", BakiIcons.Car, staggerMs = 60, onClick = onShift)
        M3eFabMenuPill("Add income", BakiIcons.Wallet, staggerMs = 30, onClick = onIncome)
        M3eFabMenuPill("Add spending", BakiIcons.Receipt, staggerMs = 0, onClick = onSpending)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun M3eFabMenuPill(
    label: String,
    icon: ImageVector,
    staggerMs: Long = 0,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReducedMotion.current
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val (pressShape, pressScale) = rememberM3ePressFeedback(
        interactionSource = interaction,
        restingCorner = 28.dp,
        pressedCorner = 16.dp,
    )
    var shown by remember { mutableStateOf(reduced) }
    LaunchedEffect(Unit) {
        if (!reduced && staggerMs > 0) delay(staggerMs)
        shown = true
    }
    val enterScale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.72f,
        animationSpec = if (reduced) snap() else motion.defaultSpatialSpec(),
        label = "m3eFabPillEnter",
    )
    val enterAlpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = if (reduced) snap() else motion.fastEffectsSpec(),
        label = "m3eFabPillAlpha",
    )
    val containerColor = scheme.tertiaryContainer
    val contentColor = scheme.onTertiaryContainer

    Surface(
        onClick = {
            PlatformEffects.haptic(Haptic.Tick)
            onClick()
        },
        interactionSource = interaction,
        shape = pressShape,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 4.dp,
        tonalElevation = 0.dp,
        modifier = Modifier
            .heightIn(min = 56.dp)
            .graphicsLayer {
                scaleX = enterScale * pressScale
                scaleY = enterScale * pressScale
                alpha = enterAlpha
                transformOrigin = TransformOrigin(1f, 0.5f)
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Space.l, vertical = Space.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(20.dp))
            Text(
                label,
                color = contentColor,
                style = MaterialTheme.typography.labelLargeEmphasized,
                maxLines = 1,
                softWrap = false,
            )
        }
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
internal fun Hero(label: String, amountCents: Long, bloom: BloomKind = BloomKind.TODAY) {
    val mood = if (amountCents < 0L) BloomMood.NEGATIVE else BloomMood.NORMAL
    Column(Modifier.fillMaxWidth()) {
        PhoneSectionLabel(label)
        Spacer(Modifier.height(Space.s))
        BakiCoverBoard(Modifier.fillMaxWidth(), bloom = bloom, mood = mood, sharedKey = if (bloom == BloomKind.SPEND) "baki-money-hero" else null) {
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
    val curOnClick by androidx.compose.runtime.rememberUpdatedState(onClick)
    val curOnLongPress by androidx.compose.runtime.rememberUpdatedState(onLongPress)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .then(
                    Modifier.clip(rowShape).background(
                        if (receipt) scheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
                    )
                )
                .then(
                    if (onClick != null || onLongPress != null) Modifier.pointerInput(onClick != null || onLongPress != null) {
                        detectTapGestures(
                            onTap = { (curOnClick ?: curOnLongPress)?.invoke() },
                            onLongPress = { curOnLongPress?.invoke() },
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
internal fun SectionTitle(text: String, trailing: String = "") {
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
    initialOdo: String? = null,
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
    var odo by remember { mutableStateOf(existing?.odo?.toString() ?: initialOdo ?: "") }
    // Grab insurance is derived from the shift timeline; manual entry would double-charge it.
    val cats = (if (type == "income") settings.cats.catsIn else settings.cats.catsOut)
        .filterNot { isDerivedCategory(it.id) }
    var cat by remember {
        val initial = existing?.cat ?: initialCat
        mutableStateOf(if (initial != null && cats.any { it.id == initial }) initial else (cats.firstOrNull()?.id ?: if (type == "income") "otherin" else "other"))
    }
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
                        if (existing == null) "Log money" else "Edit money",
                        color = scheme.onSurface,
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
                            settings.cats.catsOut.firstOrNull { !isDerivedCategory(it.id) }?.id ?: "other"
                        } else {
                            settings.cats.catsIn.firstOrNull { !isDerivedCategory(it.id) }?.id ?: "otherin"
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
                        if (existing == null) "Log shift" else "Edit shift",
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text("count the real cost.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
                FormSection("When")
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
                FormSection("Pay & distance")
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
                FormSection("Odometer")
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
                                "Estimated take",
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
internal fun ProfitDialog(profit: Profit, onDismiss: () -> Unit, onSave: (Profit) -> Unit) {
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
                    Text("Payout", color = scheme.onSurface, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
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
        BakiDialogHeader("Monthly caps & food fund", "limits for spending and daily food", "▦")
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
