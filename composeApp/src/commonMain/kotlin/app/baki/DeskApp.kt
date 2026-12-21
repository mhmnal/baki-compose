package app.baki

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Desktop-only surfaces. The phone never reaches this enum. */
internal enum class DeskScreen(val label: String, val subtitle: String, val icon: ImageVector) {
    OVERVIEW("Overview", "month & cash position", BakiIcons.Today),
    LEDGER("Ledger", "entries & shifts", BakiIcons.Receipt),
    SHIFTS("Shifts", "shift yield & waterfall", BakiIcons.Car),
    ROUTES("Routes", "GPS traces & playback", BakiIcons.Route),
    YEAR("Year", "annual & comparison", BakiIcons.Doc),
    AUDIT("Audit", "weekly reconciliation", BakiIcons.Shield),
    SETTINGS("Settings", "sync & appearance", BakiIcons.More),
}

internal data class DeskNavigator(
    val openLedger: (month: String?, category: String?, query: String?) -> Unit,
    val openShift: (month: String, shiftId: String) -> Unit,
    val openRoute: (month: String, date: String, shiftId: String?) -> Unit,
    val openAudit: (weekStart: String?) -> Unit,
    val toast: (String) -> Unit,
)

internal val LocalDeskTextInputFocus = androidx.compose.runtime.staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
fun DeskApp(repo: BakiRepo) {
    LaunchedEffect(Unit) { repo.start() }
    val previewMode = PhonePreview.desktopView != null
    val initialWorkspace = remember { repo.config.deskWorkspace.normalized() }
    var screen by remember {
        mutableStateOf(
            when (PhonePreview.desktopView) {
                "entries" -> DeskScreen.LEDGER
                "shifts" -> DeskScreen.SHIFTS
                "routes" -> DeskScreen.ROUTES
                "compare", "year" -> DeskScreen.YEAR
                "audit" -> DeskScreen.AUDIT
                "settings" -> DeskScreen.SETTINGS
                "command" -> DeskScreen.OVERVIEW
                else -> if (previewMode) DeskScreen.OVERVIEW else deskScreenFromName(initialWorkspace.screen)
            },
        )
    }
    var yearSubTab by remember {
        mutableStateOf(
            when {
                PhonePreview.desktopView == "compare" -> "compare"
                previewMode -> "year"
                else -> initialWorkspace.yearSubTab
            },
        )
    }
    var month by remember { mutableStateOf(if (previewMode) todayIso().take(7) else initialWorkspace.month) }
    var ledgerInitCat by remember { mutableStateOf<String?>(null) }
    var ledgerInitQuery by remember { mutableStateOf<String?>(null) }
    var ledgerInitEntry by remember { mutableStateOf<String?>(null) }
    var ledgerFocusTick by remember { mutableStateOf(0) }
    var shiftInitId by remember { mutableStateOf(if (previewMode) null else initialWorkspace.lastShiftId) }
    var routeInitId by remember { mutableStateOf(if (previewMode) null else initialWorkspace.lastRouteId) }
    var auditWeek by remember { mutableStateOf(if (previewMode) weekStartOf(todayIso()) else initialWorkspace.auditWeek) }
    var yearState by remember { mutableStateOf(if (previewMode) (todayIso().take(4).toIntOrNull() ?: 2026) else initialWorkspace.year) }
    var railPrefCollapsed by remember { mutableStateOf(if (previewMode) false else initialWorkspace.railCollapsed) }
    var shortcutsOpen by remember { mutableStateOf(false) }
    var commandOpen by remember { mutableStateOf(PhonePreview.desktopView == "command") }
    var paletteRoutes by remember { mutableStateOf<List<ShiftRoute>>(emptyList()) }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toastMsg) {
        if (toastMsg != null) {
            kotlinx.coroutines.delay(2400)
            toastMsg = null
        }
    }
    LaunchedEffect(previewMode, screen, month, yearState, yearSubTab, auditWeek, railPrefCollapsed, shiftInitId, routeInitId) {
        if (!previewMode) {
            repo.setDeskWorkspace(
                DeskWorkspace(
                    screen = screen.name,
                    month = month,
                    year = yearState,
                    yearSubTab = yearSubTab,
                    auditWeek = auditWeek,
                    railCollapsed = railPrefCollapsed,
                    lastShiftId = shiftInitId,
                    lastRouteId = routeInitId,
                ).normalized(),
            )
        }
    }
    LaunchedEffect(commandOpen) {
        if (commandOpen) {
            shortcutsOpen = false
            paletteRoutes = runCatching { RouteStore.allRoutes() }.getOrDefault(emptyList())
        }
    }

    val nav = remember {
        DeskNavigator(
            openLedger = { m, cat, q ->
                if (m != null) month = m
                ledgerInitCat = cat
                ledgerInitQuery = q
                ledgerInitEntry = null
                screen = DeskScreen.LEDGER
            },
            openShift = { m, id ->
                month = m
                shiftInitId = id
                screen = DeskScreen.SHIFTS
            },
            openRoute = { m, _, id ->
                month = m
                routeInitId = id
                screen = DeskScreen.ROUTES
            },
            openAudit = { w ->
                if (w != null) auditWeek = w
                screen = DeskScreen.AUDIT
            },
            toast = { msg -> toastMsg = msg },
        )
    }

    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val monthScoped = screen == DeskScreen.OVERVIEW || screen == DeskScreen.LEDGER || screen == DeskScreen.SHIFTS || screen == DeskScreen.ROUTES
    val reduceMotion = LocalReducedMotion.current
    val desktopSync = repo.deskSyncState()
    var deskTextFocused by remember { mutableStateOf(false) }
    LaunchedEffect(screen) { deskTextFocused = false }

    val openSearchHit: (DeskSearchHit) -> Unit = { hit ->
        commandOpen = false
        when (hit.kind) {
            DeskSearchKind.SECTION -> screen = hit.screen ?: DeskScreen.OVERVIEW
            DeskSearchKind.ENTRY -> {
                month = hit.month ?: month
                ledgerInitCat = null
                ledgerInitQuery = null
                ledgerInitEntry = hit.entryId
                screen = DeskScreen.LEDGER
            }
            DeskSearchKind.SHIFT -> {
                month = hit.month ?: month
                shiftInitId = hit.shiftId
                screen = DeskScreen.SHIFTS
            }
            DeskSearchKind.ROUTE -> {
                month = hit.month ?: month
                routeInitId = hit.routeId
                screen = DeskScreen.ROUTES
            }
            DeskSearchKind.STATEMENT -> {
                auditWeek = hit.auditWeek ?: auditWeek
                screen = DeskScreen.AUDIT
            }
            DeskSearchKind.SETTING -> screen = DeskScreen.SETTINGS
            DeskSearchKind.ACTION -> when (hit.action) {
                "sync" -> {
                    scope.launch { runCatching { repo.sync() }; toastMsg = "Sync requested" }
                }
                "export_csv" -> {
                    val file = "baki-${todayStamp()}-entries.csv"
                    val ok = PlatformEffects.exportFile(file, "text/csv", exportCsv(repo.store))
                    toastMsg = if (ok) "Exported $file" else "Could not export $file"
                }
                "export_gpx" -> scope.launch {
                    val routes = runCatching { RouteStore.allRoutes() }.getOrDefault(emptyList())
                    val file = "baki-${todayStamp()}-routes.gpx"
                    val ok = PlatformEffects.exportFile(file, "application/gpx+xml", exportGpx(todayIso(), routes))
                    toastMsg = if (ok) "Exported ${routes.size} routes" else "Could not export routes"
                }
                "month_prev" -> {
                    month = addDays("$month-01", -1).take(7)
                    if (!monthScoped) screen = DeskScreen.OVERVIEW
                }
                "month_next" -> {
                    month = addDays("$month-01", 32).take(7)
                    if (!monthScoped) screen = DeskScreen.OVERVIEW
                }
                "month_today" -> {
                    month = todayIso().take(7)
                    if (!monthScoped) screen = DeskScreen.OVERVIEW
                }
                "audit_prev" -> { auditWeek = addDays(auditWeek, -7); screen = DeskScreen.AUDIT }
                "audit_next" -> { auditWeek = addDays(auditWeek, 7); screen = DeskScreen.AUDIT }
                "year_prev" -> { yearState = (yearState - 1).coerceAtLeast(2000); yearSubTab = "year"; screen = DeskScreen.YEAR }
                "year_next" -> { yearState = (yearState + 1).coerceAtMost(2100); yearSubTab = "year"; screen = DeskScreen.YEAR }
                "shortcuts" -> shortcutsOpen = true
            }
        }
    }

    val baseDensity = androidx.compose.ui.platform.LocalDensity.current
    val deskScale = clampDeskFontScale(repo.config.deskFontScale)
    val scaledDensity = remember(baseDensity, deskScale) {
        androidx.compose.ui.unit.Density(
            density = baseDensity.density,
            fontScale = baseDensity.fontScale * deskScale,
        )
    }

    DeskTypography {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides scaledDensity,
        LocalDeskTextInputFocus provides { deskTextFocused = it },
    ) {
    BoxWithConstraints(
        Modifier.fillMaxSize().background(scheme.surface).onPreviewKeyEvent { ev ->
            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when {
                ev.isCtrlPressed && ev.key == Key.K -> { commandOpen = !commandOpen; shortcutsOpen = false; true }
                commandOpen && ev.key == Key.Escape -> { commandOpen = false; true }
                commandOpen -> false
                ev.isCtrlPressed && ev.key == Key.One -> { screen = DeskScreen.OVERVIEW; true }
                ev.isCtrlPressed && ev.key == Key.Two -> { screen = DeskScreen.LEDGER; true }
                ev.isCtrlPressed && ev.key == Key.Three -> { screen = DeskScreen.SHIFTS; true }
                ev.isCtrlPressed && ev.key == Key.Four -> { screen = DeskScreen.ROUTES; true }
                ev.isCtrlPressed && ev.key == Key.Five -> { screen = DeskScreen.YEAR; true }
                ev.isCtrlPressed && ev.key == Key.Six -> { screen = DeskScreen.AUDIT; true }
                ev.isCtrlPressed && ev.key == Key.Seven -> { screen = DeskScreen.SETTINGS; true }
                ev.isCtrlPressed && ev.key == Key.B -> { railPrefCollapsed = !railPrefCollapsed; true }
                ev.isCtrlPressed && ev.key == Key.F -> {
                    screen = DeskScreen.LEDGER
                    ledgerFocusTick++
                    true
                }
                !deskTextFocused && !ev.isCtrlPressed && !ev.isAltPressed && !ev.isShiftPressed && ev.key == Key.Slash && screen == DeskScreen.LEDGER -> {
                    ledgerFocusTick++
                    true
                }
                !deskTextFocused && ev.isShiftPressed && ev.key == Key.Slash -> { shortcutsOpen = !shortcutsOpen; true }
                ev.key == Key.Escape -> {
                    when {
                        shortcutsOpen -> { shortcutsOpen = false; true }
                        toastMsg != null -> { toastMsg = null; true }
                        else -> false
                    }
                }
                (ev.isCtrlPressed && ev.key == Key.R) || ev.key == Key.F5 -> { scope.launch { runCatching { repo.sync() } }; true }
                monthScoped && ev.isAltPressed && ev.key == Key.DirectionLeft -> { month = addDays("$month-01", -1).take(7); true }
                monthScoped && ev.isAltPressed && ev.key == Key.DirectionRight -> { month = addDays("$month-01", 32).take(7); true }
                screen == DeskScreen.AUDIT && ev.isAltPressed && ev.key == Key.DirectionLeft -> { auditWeek = addDays(auditWeek, -7); true }
                screen == DeskScreen.AUDIT && ev.isAltPressed && ev.key == Key.DirectionRight -> { auditWeek = addDays(auditWeek, 7); true }
                screen == DeskScreen.YEAR && yearSubTab == "year" && ev.isAltPressed && ev.key == Key.DirectionLeft -> { yearState -= 1; true }
                screen == DeskScreen.YEAR && yearSubTab == "year" && ev.isAltPressed && ev.key == Key.DirectionRight -> { yearState += 1; true }
                else -> false
            }
        },
    ) {
        val railCollapsed = railPrefCollapsed || maxWidth < 1140.dp
        Row(Modifier.fillMaxSize()) {
            DeskRail(
                selected = screen,
                collapsed = railCollapsed,
                onToggleCollapse = { railPrefCollapsed = !railPrefCollapsed },
                onSelect = { screen = it },
                onShortcuts = { shortcutsOpen = true },
            )
            Column(Modifier.weight(1f).fillMaxHeight()) {
                DeskHeader(
                    sync = desktopSync,
                    screen = screen,
                    month = month,
                    onMonth = { month = it },
                    onSync = { scope.launch { runCatching { repo.sync() } } },
                    onShortcuts = { shortcutsOpen = true },
                )
                AnimatedContent(
                    targetState = screen,
                    transitionSpec = {
                        if (reduceMotion) EnterTransition.None togetherWith ExitTransition.None
                        else fadeIn(tween(BakiMotion.TabFadeMs)) togetherWith fadeOut(tween(120))
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    label = "desk-screen",
                ) { current ->
                    when (current) {
                        DeskScreen.OVERVIEW -> DeskOverview(repo, month, nav, sync = desktopSync)
                        DeskScreen.LEDGER -> DeskLedger(
                            repo = repo,
                            month = month,
                            nav = nav,
                            initCat = ledgerInitCat,
                            initQuery = ledgerInitQuery,
                            initialEntryId = ledgerInitEntry,
                            focusTick = ledgerFocusTick,
                            onConsumeInit = { ledgerInitCat = null; ledgerInitQuery = null },
                            onConsumeEntryInit = { ledgerInitEntry = null },
                        )
                        DeskScreen.SHIFTS -> DeskShifts(repo, month, nav, initialShiftId = shiftInitId, onShiftSelected = { shiftInitId = it })
                        DeskScreen.ROUTES -> DeskRoutes(repo, month, nav, initialShiftId = routeInitId, onRouteSelected = { routeInitId = it })
                        DeskScreen.YEAR -> DeskYear(
                            repo = repo,
                            month = month,
                            year = yearState,
                            onYear = { yearState = it },
                            subTab = yearSubTab,
                            onSubTab = { yearSubTab = it },
                            nav = nav,
                            onOpenMonth = { month = it; screen = DeskScreen.OVERVIEW },
                        )
                        DeskScreen.AUDIT -> DeskAudit(repo, auditWeek, { auditWeek = it }, nav)
                        DeskScreen.SETTINGS -> DeskSettings(repo, nav, sync = desktopSync)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = toastMsg != null,
            enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(150)) + slideInVertically(tween(180)) { it / 2 },
            exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(120)) + slideOutVertically(tween(140)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = Space.l),
        ) {
            toastMsg?.let { msg ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = scheme.inverseSurface,
                    shadowElevation = 0.dp,
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
                ) {
                    Text(
                        msg,
                        color = scheme.inverseOnSurface,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = Space.l, vertical = Space.s),
                    )
                }
            }
        }

        if (commandOpen) {
            DeskCommandPalette(
                store = repo.store,
                routes = paletteRoutes,
                onDismiss = { commandOpen = false },
                onOpen = openSearchHit,
            )
        }

        if (shortcutsOpen) {
            BakiAlertDialog(
                onDismissRequest = { shortcutsOpen = false },
                title = { Text("Keyboard shortcuts", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        listOf(
                            "Ctrl+1 – 7" to "Switch desk section",
                            "Ctrl+K" to "Search everything and run safe commands",
                            "Ctrl+B" to "Collapse or expand sidebar",
                            "Ctrl+F / /" to "Search Ledger",
                            "Ctrl+R / F5" to "Sync with server",
                            "Alt+← / →" to "Step month, audit week, or year",
                            "? / Esc" to "Toggle this guide / close",
                        ).forEach { (keys, desc) ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(keys, fontFamily = LocalBakiMono.current, color = scheme.primary, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(120.dp))
                                Text(desc, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { shortcutsOpen = false }) { Text("Done") } },
            )
        }
    }
    }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DeskRail(
    selected: DeskScreen,
    collapsed: Boolean,
    onToggleCollapse: () -> Unit,
    onSelect: (DeskScreen) -> Unit,
    onShortcuts: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val reduceMotion = LocalReducedMotion.current
    val railWidth by animateDpAsState(
        targetValue = if (collapsed) 72.dp else 228.dp,
        animationSpec = if (reduceMotion) snap() else tween(BakiMotion.TabFadeMs),
        label = "desk-rail-width",
    )
    Surface(
        color = scheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.extraLarge,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxHeight().width(railWidth).padding(if (collapsed) Space.s else Space.m),
    ) {
        Column(
            Modifier.fillMaxSize().padding(if (collapsed) Space.xs else Space.m),
            horizontalAlignment = if (collapsed) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onToggleCollapse).padding(vertical = 4.dp),
                horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.Start,
            ) {
                BakiBrandMark()
                if (!collapsed) {
                    Spacer(Modifier.width(Space.s))
                    Column {
                        Text("Baki", color = scheme.onSurface, letterSpacing = 2.sp, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black))
                        Text("LOCAL LEDGER · READ-ONLY", color = scheme.onSurfaceVariant, letterSpacing = 1.6.sp, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Spacer(Modifier.height(Space.xl))
            DeskScreen.entries.forEach { item ->
                DeskRailItem(item, selected == item, collapsed) { onSelect(item) }
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.weight(1f))
            if (collapsed) {
                Surface(
                    shape = CircleShape,
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onShortcuts),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("?", color = scheme.onSurfaceVariant, fontFamily = LocalBakiMono.current, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    }
                }
            } else {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable(onClick = onShortcuts),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("? Shortcuts", color = scheme.onSurface, style = MaterialTheme.typography.labelSmall)
                        Text("Ctrl+1–7", color = scheme.onSurfaceVariant, fontFamily = LocalBakiMono.current, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeskRailItem(item: DeskScreen, active: Boolean, collapsed: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg by animateColorAsState(
        targetValue = when {
            active -> scheme.primaryContainer
            hovered -> scheme.onSurface.copy(alpha = 0.055f)
            else -> Color.Transparent
        },
        animationSpec = BakiMotion.tweenOrSnap(BakiMotion.HoverMs),
        label = "desk-rail-hover",
    )
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.large)
            .background(bg)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics {
                role = Role.Tab
                selected = active
                contentDescription = item.label
            }
            .padding(horizontal = if (collapsed) 0.dp else Space.m, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.spacedBy(Space.m),
    ) {
        Icon(item.icon, contentDescription = null, tint = if (active) scheme.onPrimaryContainer else scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        if (!collapsed) {
            Text(
                item.label,
                color = if (active) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DeskHeader(
    sync: DeskSyncState,
    screen: DeskScreen,
    month: String,
    onMonth: (String) -> Unit,
    onSync: () -> Unit = {},
    onShortcuts: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().height(72.dp).padding(start = Space.l, end = Space.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(screen.label, color = scheme.primary, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Text(screen.subtitle, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.weight(1f))
        if (screen == DeskScreen.OVERVIEW || screen == DeskScreen.LEDGER || screen == DeskScreen.SHIFTS || screen == DeskScreen.ROUTES) {
            DeskMonthStepper(month, onMonth, compact = true)
            Spacer(Modifier.width(Space.m))
        }
        Surface(
            shape = MaterialTheme.shapes.small,
            color = scheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.65f)),
            modifier = Modifier
                .clip(MaterialTheme.shapes.small)
                .clickable(onClick = onShortcuts)
                .semantics {
                    role = Role.Button
                    contentDescription = "Keyboard shortcuts (?)"
                },
        ) {
            Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                Text("?", color = scheme.onSurfaceVariant, fontFamily = LocalBakiMono.current, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            }
        }
        Spacer(Modifier.width(Space.s))
        Surface(
            shape = MaterialTheme.shapes.extraSmall,
            color = scheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.65f)),
            modifier = Modifier
                .clip(MaterialTheme.shapes.extraSmall)
                .clickable(onClick = onSync)
                .semantics {
                    role = Role.Button
                    contentDescription = "Sync now, ${sync.label}"
                },
        ) {
            Row(Modifier.padding(horizontal = Space.m, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                if (sync.kind == DeskSyncKind.SYNCING) {
                    LoadingIndicator(
                        modifier = Modifier.size(14.dp),
                        color = scheme.primary,
                    )
                } else {
                    val dot = when (sync.kind) {
                        DeskSyncKind.SYNCED -> scheme.tertiary
                        DeskSyncKind.PENDING_PUSH -> scheme.secondary
                        DeskSyncKind.CACHED, DeskSyncKind.ERROR -> scheme.error
                        DeskSyncKind.NOT_SYNCED -> scheme.onSurfaceVariant
                        DeskSyncKind.SYNCING -> scheme.primary
                    }
                    Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
                }
                Text(sync.label, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
internal fun DeskMonthStepper(month: String, onMonth: (String) -> Unit, compact: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        DeskArrow("‹", "Previous month") { onMonth(addDays("$month-01", -1).take(7)) }
        Text(
            monthLabel(month),
            color = scheme.onSurface,
            style = if (compact) MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier
                .clip(CircleShape)
                .clickable { onMonth(todayIso().take(7)) }
                .padding(horizontal = Space.s, vertical = 4.dp),
        )
        DeskArrow("›", "Next month") { onMonth(addDays("$month-01", 32).take(7)) }
    }
}

@Composable
internal fun DeskArrow(label: String, description: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg by animateColorAsState(
        targetValue = if (hovered) scheme.surfaceContainerHighest else scheme.surfaceContainerHigh,
        animationSpec = BakiMotion.tweenOrSnap(BakiMotion.HoverMs),
        label = "desk-arrow-hover",
    )
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(bg)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Text(label, color = scheme.onSurface, style = MaterialTheme.typography.titleMedium) }
}


@Composable
fun DeskTypography(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme,
        typography = desktopTypography(MaterialTheme.typography),
        shapes = MaterialTheme.shapes,
        content = content,
    )
}
