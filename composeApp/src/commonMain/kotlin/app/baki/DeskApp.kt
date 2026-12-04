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
    OVERVIEW("Overview", "the month at a glance", BakiIcons.Today),
    LEDGER("Ledger", "every entry and shift", BakiIcons.Receipt),
    SHIFTS("Shifts", "what the road paid", BakiIcons.Car),
    ROUTES("Routes", "the drives behind the numbers", BakiIcons.Route),
    YEAR("Year", "the long view & comparison", BakiIcons.Doc),
    AUDIT("Audit", "the week under review", BakiIcons.Shield),
    SETTINGS("Settings", "connection and appearance", BakiIcons.More),
}

internal data class DeskNavigator(
    val openLedger: (month: String?, category: String?, query: String?) -> Unit,
    val openShift: (month: String, shiftId: String) -> Unit,
    val openRoute: (month: String, date: String, shiftId: String?) -> Unit,
    val openAudit: (weekStart: String?) -> Unit,
    val toast: (String) -> Unit,
)

@Composable
fun DeskApp(repo: BakiRepo) {
    LaunchedEffect(Unit) { repo.start() }
    var screen by remember {
        mutableStateOf(
            when (PhonePreview.desktopView) {
                "entries" -> DeskScreen.LEDGER
                "shifts" -> DeskScreen.SHIFTS
                "routes" -> DeskScreen.ROUTES
                "compare", "year" -> DeskScreen.YEAR
                "audit" -> DeskScreen.AUDIT
                "settings" -> DeskScreen.SETTINGS
                else -> DeskScreen.OVERVIEW
            },
        )
    }
    var yearSubTab by remember { mutableStateOf(if (PhonePreview.desktopView == "compare") "compare" else "year") }
    var month by remember { mutableStateOf(todayIso().take(7)) }
    var ledgerInitCat by remember { mutableStateOf<String?>(null) }
    var ledgerInitQuery by remember { mutableStateOf<String?>(null) }
    var ledgerFocusTick by remember { mutableStateOf(0) }
    var shiftInitId by remember { mutableStateOf<String?>(null) }
    var routeInitId by remember { mutableStateOf<String?>(null) }
    var auditWeek by remember { mutableStateOf(weekStartOf(todayIso())) }
    var yearState by remember(month) { mutableStateOf(month.take(4).toIntOrNull() ?: todayIso().take(4).toIntOrNull() ?: 2026) }
    var railPrefCollapsed by remember { mutableStateOf(false) }
    var shortcutsOpen by remember { mutableStateOf(false) }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toastMsg) {
        if (toastMsg != null) {
            kotlinx.coroutines.delay(2400)
            toastMsg = null
        }
    }

    val nav = remember {
        DeskNavigator(
            openLedger = { m, cat, q ->
                if (m != null) month = m
                ledgerInitCat = cat
                ledgerInitQuery = q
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

    DeskTypography {
    BoxWithConstraints(
        Modifier.fillMaxSize().background(scheme.surface).onPreviewKeyEvent { ev ->
            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when {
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
                !ev.isCtrlPressed && !ev.isAltPressed && !ev.isShiftPressed && ev.key == Key.Slash && screen == DeskScreen.LEDGER -> {
                    ledgerFocusTick++
                    true
                }
                ev.isShiftPressed && ev.key == Key.Slash -> { shortcutsOpen = !shortcutsOpen; true }
                ev.key == Key.Escape -> {
                    when {
                        shortcutsOpen -> { shortcutsOpen = false; true }
                        toastMsg != null -> { toastMsg = null; true }
                        else -> false
                    }
                }
                ev.isCtrlPressed && ev.key == Key.H -> { repo.setDiscreet(!repo.config.discreet); true }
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
                    repo = repo,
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
                        DeskScreen.OVERVIEW -> DeskOverview(repo, month, nav)
                        DeskScreen.LEDGER -> DeskLedger(
                            repo = repo,
                            month = month,
                            nav = nav,
                            initCat = ledgerInitCat,
                            initQuery = ledgerInitQuery,
                            focusTick = ledgerFocusTick,
                            onConsumeInit = { ledgerInitCat = null; ledgerInitQuery = null },
                        )
                        DeskScreen.SHIFTS -> DeskShifts(repo, month, nav, initialShiftId = shiftInitId)
                        DeskScreen.ROUTES -> DeskRoutes(repo, month, nav, initialShiftId = routeInitId)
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
                        DeskScreen.SETTINGS -> DeskSettings(repo, nav)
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
                    shape = CircleShape,
                    color = scheme.inverseSurface,
                    shadowElevation = 6.dp,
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

        if (shortcutsOpen) {
            AlertDialog(
                onDismissRequest = { shortcutsOpen = false },
                title = { Text("Keyboard shortcuts", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        listOf(
                            "Ctrl+1 – 7" to "Switch desk section",
                            "Ctrl+B" to "Collapse or expand sidebar",
                            "Ctrl+F / /" to "Search Ledger",
                            "Ctrl+H" to "Toggle discreet amounts",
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
                Box(Modifier.size(24.dp).clip(MaterialShapes.SoftBurst.toShape()).background(scheme.primary))
                if (!collapsed) {
                    Spacer(Modifier.width(Space.s))
                    Column {
                        Text("BAKI", color = scheme.onSurface, letterSpacing = 2.sp, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black))
                        Text("DESK · READ-ONLY", color = scheme.onSurfaceVariant, letterSpacing = 1.6.sp, style = MaterialTheme.typography.labelSmall)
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
                    Column(Modifier.padding(Space.m), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Ctrl+1–7 · Ctrl+B · Ctrl+H/R", color = scheme.onSurfaceVariant, fontFamily = LocalBakiMono.current, style = MaterialTheme.typography.labelSmall)
                        Text("? shortcuts · Alt+←/→", color = scheme.onSurfaceVariant.copy(alpha = 0.72f), fontFamily = LocalBakiMono.current, style = MaterialTheme.typography.labelSmall)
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
    repo: BakiRepo,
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
            Text(screen.label.uppercase(), color = scheme.primary, letterSpacing = 1.6.sp, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            Text(screen.subtitle, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.weight(1f))
        if (screen == DeskScreen.OVERVIEW || screen == DeskScreen.LEDGER || screen == DeskScreen.SHIFTS || screen == DeskScreen.ROUTES) {
            DeskMonthStepper(month, onMonth, compact = true)
            Spacer(Modifier.width(Space.m))
        }
        Surface(
            shape = CircleShape,
            color = scheme.surfaceContainerHigh,
            modifier = Modifier
                .clip(CircleShape)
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
            shape = CircleShape,
            color = scheme.surfaceContainerHigh,
            modifier = Modifier
                .clip(CircleShape)
                .clickable { repo.setDiscreet(!repo.config.discreet) }
                .semantics {
                    role = Role.Button
                    contentDescription = if (repo.config.discreet) "Show amounts (Ctrl+H)" else "Hide amounts (Ctrl+H)"
                },
        ) {
            Box(Modifier.padding(7.dp), contentAlignment = Alignment.Center) {
                Icon(
                    if (repo.config.discreet) BakiIcons.VisibilityOff else BakiIcons.Visibility,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Spacer(Modifier.width(Space.s))
        Surface(
            shape = CircleShape,
            color = scheme.surfaceContainerHigh,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onSync)
                .semantics {
                    role = Role.Button
                    contentDescription = "Sync now, currently ${repo.status}"
                },
        ) {
            Row(Modifier.padding(horizontal = Space.m, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                if (repo.status == "syncing") {
                    LoadingIndicator(
                        modifier = Modifier.size(14.dp),
                        color = scheme.primary,
                    )
                } else {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (repo.status == "offline") scheme.error else scheme.tertiary))
                }
                Text(repo.status, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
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
