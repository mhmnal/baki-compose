package app.baki

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
    LEDGER("Ledger", "every entry, read-only", BakiIcons.Receipt),
    SHIFTS("Shifts", "what the road paid", BakiIcons.Car),
    ROUTES("Routes", "the drives behind the numbers", BakiIcons.Route),
    COMPARE("Compare", "two periods, side by side", BakiIcons.Insights),
    YEAR("Year", "the long view", BakiIcons.Doc),
    AUDIT("Audit", "the week under review", BakiIcons.Shield),
    SETTINGS("Settings", "connection and appearance", BakiIcons.More),
}

@Composable
fun DeskApp(repo: BakiRepo) {
    LaunchedEffect(Unit) { repo.start() }
    var screen by remember {
        mutableStateOf(
            when (PhonePreview.desktopView) {
                "entries" -> DeskScreen.LEDGER
                "shifts" -> DeskScreen.SHIFTS
                "routes" -> DeskScreen.ROUTES
                "compare" -> DeskScreen.COMPARE
                "year" -> DeskScreen.YEAR
                "audit" -> DeskScreen.AUDIT
                "settings" -> DeskScreen.SETTINGS
                else -> DeskScreen.OVERVIEW
            },
        )
    }
    var month by remember { mutableStateOf(todayIso().take(7)) }
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val monthScoped = screen == DeskScreen.OVERVIEW || screen == DeskScreen.LEDGER || screen == DeskScreen.SHIFTS || screen == DeskScreen.ROUTES
    val reduceMotion = LocalReducedMotion.current

    DeskTypography {
    Row(
        Modifier.fillMaxSize().background(scheme.surface).onPreviewKeyEvent { ev ->
            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when {
                ev.isCtrlPressed && ev.key == Key.One -> { screen = DeskScreen.OVERVIEW; true }
                ev.isCtrlPressed && ev.key == Key.Two -> { screen = DeskScreen.LEDGER; true }
                ev.isCtrlPressed && ev.key == Key.Three -> { screen = DeskScreen.SHIFTS; true }
                ev.isCtrlPressed && ev.key == Key.Four -> { screen = DeskScreen.ROUTES; true }
                ev.isCtrlPressed && ev.key == Key.Five -> { screen = DeskScreen.COMPARE; true }
                ev.isCtrlPressed && ev.key == Key.Six -> { screen = DeskScreen.YEAR; true }
                ev.isCtrlPressed && ev.key == Key.Seven -> { screen = DeskScreen.AUDIT; true }
                ev.isCtrlPressed && ev.key == Key.Eight -> { screen = DeskScreen.SETTINGS; true }
                ev.isCtrlPressed && ev.key == Key.H -> { repo.setDiscreet(!repo.config.discreet); true }
                (ev.isCtrlPressed && ev.key == Key.R) || ev.key == Key.F5 -> { scope.launch { runCatching { repo.sync() } }; true }
                monthScoped && ev.isAltPressed && ev.key == Key.DirectionLeft -> { month = addDays("$month-01", -1).take(7); true }
                monthScoped && ev.isAltPressed && ev.key == Key.DirectionRight -> { month = addDays("$month-01", 32).take(7); true }
                else -> false
            }
        },
    ) {
        DeskRail(selected = screen, onSelect = { screen = it })
        Column(Modifier.weight(1f).fillMaxHeight()) {
            DeskHeader(repo = repo, screen = screen, month = month, onMonth = { month = it }, onSync = { scope.launch { runCatching { repo.sync() } } })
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
                    DeskScreen.OVERVIEW -> DeskOverview(repo, month)
                    DeskScreen.LEDGER -> DeskLedger(repo, month)
                    DeskScreen.SHIFTS -> DeskShifts(repo, month)
                    DeskScreen.ROUTES -> DeskRoutes(repo, month)
                    DeskScreen.COMPARE -> DeskCompare(repo, month)
                    DeskScreen.YEAR -> DeskYear(repo, month, onOpenMonth = { month = it; screen = DeskScreen.OVERVIEW })
                    DeskScreen.AUDIT -> DeskAudit(repo)
                    DeskScreen.SETTINGS -> DeskSettings(repo)
                }
            }
        }
    }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DeskRail(selected: DeskScreen, onSelect: (DeskScreen) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = scheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.extraLarge,
        border = androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxHeight().width(228.dp).padding(Space.m),
    ) {
        Column(Modifier.fillMaxSize().padding(Space.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(24.dp).clip(MaterialShapes.SoftBurst.toShape()).background(scheme.primary))
                Spacer(Modifier.width(Space.s))
                Column {
                    Text("BAKI", color = scheme.onSurface, letterSpacing = 2.sp, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black))
                    Text("DESK", color = scheme.onSurfaceVariant, letterSpacing = 2.sp, style = MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(Modifier.height(Space.xl))
            DeskScreen.entries.forEach { item ->
                DeskRailItem(item, selected == item) { onSelect(item) }
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.weight(1f))
            Surface(shape = MaterialTheme.shapes.large, color = scheme.surfaceContainerHigh) {
                Column(Modifier.padding(Space.m)) {
                    Text("READ-ONLY", color = scheme.tertiary, letterSpacing = 1.4.sp, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    Spacer(Modifier.height(Space.xs))
                    Text("Ledger editing happens on the phone.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(Space.s))
                    Text("Ctrl+1–8 · Ctrl+H/R · Alt+←/→", color = scheme.onSurfaceVariant.copy(alpha = 0.72f), fontFamily = LocalBakiMono.current, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun DeskRailItem(item: DeskScreen, active: Boolean, onClick: () -> Unit) {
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
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .clip(MaterialTheme.shapes.large)
            .background(bg)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics {
                role = Role.Tab
                selected = active
                contentDescription = item.label
            }
            .padding(horizontal = Space.m, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Icon(item.icon, contentDescription = null, tint = if (active) scheme.onPrimaryContainer else scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(
            item.label,
            color = if (active) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DeskHeader(repo: BakiRepo, screen: DeskScreen, month: String, onMonth: (String) -> Unit, onSync: () -> Unit = {}) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().height(96.dp).padding(start = Space.l, end = Space.l),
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
                Text("desk · read-only · ${repo.status}", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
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
