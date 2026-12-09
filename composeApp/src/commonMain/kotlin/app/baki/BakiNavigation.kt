package app.baki

import androidx.compose.foundation.border

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp

/**
 * Baki's own floating navigation dock. It keeps the M3 tab semantics but uses the soft-burst
 * selection mark instead of the stock navigation indicator.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BakiBottomNavigation(
    labels: List<String>,
    icons: List<ImageVector>,
    selected: Int,
    onSelect: (Int) -> Unit,
    action: (@Composable () -> Unit)? = null,
    compactDock: Boolean = false,
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReducedMotion.current
    val motion = MaterialTheme.motionScheme
    val hasAction = action != null
    val isDark = scheme.surface.luminance() < 0.5f

    if (!hasAction) {
        LiquidGlassNavBar(
            labels = labels,
            icons = icons,
            selected = selected,
            onSelect = onSelect,
            compactDock = compactDock,
            backdrop = backdrop,
            isDark = isDark,
            reduced = reduced,
            modifier = modifier,
        )
        return
    }

    val rimColor = scheme.outlineVariant.copy(alpha = if (isDark) 0.55f else 0.45f)
    val boxMod = (if (compactDock) modifier else modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.m))
    Box(boxMod) {
        // Solid matte Braun hardware dock with a 1dp hairline rim and optional action socket.
        Box(
            Modifier.matchParentSize()
                .drawBehind {
                    drawRoundRect(
                        color = scheme.surfaceContainerHigh,
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                    )
                    drawRoundRect(
                        color = rimColor,
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    if (hasAction) {
                        val gap = ActionMoat.toPx()
                        val tab = 48.dp.toPx()
                        val inset = 14.dp.toPx()
                        val socket = tab + gap * 2f
                        val topLeft = Offset(
                            x = size.width - inset - tab - gap,
                            y = (size.height - socket) / 2f,
                        )
                        val radius = CornerRadius(ActionTabRadius.toPx() + gap, ActionTabRadius.toPx() + gap)
                        val socketFill = if (isDark) scheme.surfaceContainerLowest else scheme.surfaceContainerHighest
                        drawRoundRect(
                            color = socketFill,
                            topLeft = topLeft,
                            size = Size(socket, socket),
                            cornerRadius = radius,
                        )
                        drawRoundRect(
                            color = scheme.outline.copy(alpha = if (isDark) 0.28f else 0.22f),
                            topLeft = topLeft,
                            size = Size(socket, socket),
                            cornerRadius = radius,
                            style = Stroke(width = 1.dp.toPx()),
                        )
                    }
                }
                // The socket is chrome: a tap there must not reach the ledger behind it.
                .pointerInput(hasAction) {
                    if (hasAction) detectTapGestures { }
                },
        )
        val barHeight = when {
            hasAction -> 78.dp
            compactDock -> 64.dp
            else -> 68.dp
        }
        Row(
            Modifier.fillMaxWidth().height(barHeight).padding(horizontal = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            labels.forEachIndexed { i, label ->
                BottomItem(
                    label = label,
                    icon = icons[i],
                    selected = selected == i,
                    onClick = { onSelect(i) },
                    drawOwnPill = true,
                    modifier = Modifier.weight(1f),
                )
            }
            if (action != null) {
                Spacer(Modifier.width(Space.xs))
                Box(
                    Modifier.width(60.dp).fillMaxHeight().padding(end = Space.s),
                    contentAlignment = Alignment.Center,
                ) { action() }
            }
        }
    }
}

/**
 * Real Apple-style Liquid Glass floating nav bar with optical refraction, specular rim,
 * drag-to-scrub, and a sliding refractive liquid lens.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LiquidGlassNavBar(
    labels: List<String>,
    icons: List<ImageVector>,
    selected: Int,
    onSelect: (Int) -> Unit,
    compactDock: Boolean,
    backdrop: Backdrop?,
    isDark: Boolean,
    reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val count = labels.size.coerceAtLeast(1)
    var barWidthPx by remember { mutableStateOf(0f) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var lastDragIdx by remember { mutableStateOf(selected) }

    val lensPos by animateFloatAsState(
        targetValue = dragFraction ?: selected.coerceIn(0, count - 1).toFloat(),
        animationSpec = if (reduced || dragFraction != null) snap() else motion.defaultSpatialSpec(),
        label = "liquidLensPos",
    )
    val lensStretchX by animateFloatAsState(
        targetValue = if (dragFraction != null) 1.12f else 1f,
        animationSpec = if (reduced) snap() else motion.fastSpatialSpec(),
        label = "liquidLensStretchX",
    )
    val lensStretchY by animateFloatAsState(
        targetValue = if (dragFraction != null) 1.08f else 1f,
        animationSpec = if (reduced) snap() else motion.fastSpatialSpec(),
        label = "liquidLensStretchY",
    )

    val outerBase = if (compactDock) {
        modifier.fillMaxWidth()
    } else {
        modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.m)
    }

    val rimBrush = androidx.compose.ui.graphics.Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (isDark) 0.16f else 0.72f),
            scheme.outlineVariant.copy(alpha = if (isDark) 0.35f else 0.25f),
        ),
    )
    val dockGlassModifier = if (backdrop != null && !reduced) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { CircleShape },
            effects = {
                vibrancy()
                blur(18.dp.toPx())
            },
            onDrawSurface = {
                drawRect(scheme.surfaceContainerLow.copy(alpha = if (isDark) 0.72f else 0.80f))
            },
        )
    } else {
        Modifier.background(scheme.surfaceContainerLow, CircleShape)
    }

    // Android 17 frosted-depth floating dock with M3E spring-driven sliding keycap
    Box(
        outerBase
            .height(60.dp)
            .onSizeChanged { barWidthPx = it.width.toFloat() }
            .graphicsLayer {
                shadowElevation = if (backdrop != null) 8.dp.toPx() else 4.dp.toPx()
                shape = CircleShape
                clip = false
            }
            .clip(CircleShape)
            .then(dockGlassModifier)
            .border(1.dp, rimBrush, CircleShape)
            .pointerInput(labels.size) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (barWidthPx > 0f && labels.isNotEmpty()) {
                            val idx = ((offset.x / barWidthPx) * labels.size).toInt().coerceIn(0, labels.lastIndex)
                            lastDragIdx = idx
                            dragFraction = ((offset.x / barWidthPx) * labels.size - 0.5f).coerceIn(0f, labels.lastIndex.toFloat())
                            if (idx != selected) onSelect(idx)
                        }
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        if (barWidthPx > 0f && labels.isNotEmpty()) {
                            val x = change.position.x.coerceIn(0f, barWidthPx)
                            val idx = ((x / barWidthPx) * labels.size).toInt().coerceIn(0, labels.lastIndex)
                            dragFraction = ((x / barWidthPx) * labels.size - 0.5f).coerceIn(0f, labels.lastIndex.toFloat())
                            if (idx != lastDragIdx) {
                                lastDragIdx = idx
                                onSelect(idx)
                            }
                        }
                    },
                    onDragEnd = { dragFraction = null },
                    onDragCancel = { dragFraction = null },
                )
            },
    ) {
        // Sliding M3E spring-driven recessed Braun keycap
        BoxWithConstraints(Modifier.fillMaxSize().padding(Space.xs)) {
            val slotW = maxWidth / count
            Box(
                Modifier
                    .offset(x = slotW * lensPos)
                    .width(slotW)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = lensStretchX
                        scaleY = lensStretchY
                    }
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh)
                    .border(1.dp, scheme.outlineVariant.copy(alpha = 0.65f), CircleShape),
            )
        }

        // Fixed-slot tabs above the recessed keycap
        val fontScale = LocalDensity.current.fontScale
        Row(Modifier.fillMaxSize().padding(horizontal = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { i, label ->
                val isSelected = selected == i
                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                val iconScale by animateFloatAsState(
                    targetValue = if (isSelected) 1.06f else 1f,
                    animationSpec = if (reduced) snap() else motion.fastSpatialSpec(),
                    label = "glassIconScale-$i",
                )
                val keyScale by animateFloatAsState(
                    targetValue = if (pressed) 0.94f else 1f,
                    animationSpec = if (reduced) snap() else motion.fastSpatialSpec(),
                    label = "glassKeyScale-$i",
                )
                val keyDrop by animateDpAsState(
                    targetValue = if (pressed) 1.5.dp else 0.dp,
                    animationSpec = if (reduced) snap() else motion.fastSpatialSpec(),
                    label = "glassKeyDrop-$i",
                )
                val tint = if (isSelected) scheme.onSurface else scheme.onSurfaceVariant
                val signalDot = when (i) {
                    0 -> if (isDark) BraunSignalGreenDark else BraunSignalGreen
                    1, 2 -> if (isDark) BraunSignalVermilionDark else BraunSignalVermilion
                    4 -> BraunSignalYellow
                    else -> scheme.onSurface
                }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = keyScale
                            scaleY = keyScale
                            translationY = keyDrop.toPx()
                        }
                        .clickable(interactionSource = interactionSource, indication = null) { onSelect(i) }
                        .testTag("nav-$label")
                        .semantics {
                            role = Role.Tab
                            this.selected = isSelected
                            contentDescription = label
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        icons[i],
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(19.dp).graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                    )
                    Text(
                        label,
                        color = tint,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (fontScale > 1.3f) (13f / fontScale).sp else MaterialTheme.typography.labelSmall.fontSize,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.1.sp,
                        ),
                    )
                    if (isSelected) {
                        Spacer(Modifier.height(2.dp))
                        Box(Modifier.size(4.dp).clip(CircleShape).background(signalDot))
                    }
                }
            }
        }
    }
}

/**
 * M3 Expressive scroll-collapsing Extended FAB detached from the floating nav pill.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BakiExtendedFab(
    label: String,
    expanded: Boolean,
    open: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReducedMotion.current
    val motion = MaterialTheme.motionScheme
    val interactionSource = remember { MutableInteractionSource() }
    val rotation by animateFloatAsState(
        targetValue = if (open) 45f else 0f,
        animationSpec = if (reduced) snap() else motion.fastSpatialSpec(),
        label = "extendedFabRotation",
    )
    val dynamic = LocalBakiDynamicColor.current
    val showLabel = expanded && !open && LocalDensity.current.fontScale < 1.3f
    val containerColor by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            open -> scheme.surfaceContainerHighest
            dynamic -> scheme.primary
            else -> BraunSignalYellow
        },
        animationSpec = if (reduced) snap() else motion.fastEffectsSpec(),
        label = "extendedFabBg",
    )
    val contentColor by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            open -> scheme.onSurface
            dynamic -> scheme.onPrimary
            else -> BraunCarbon
        },
        animationSpec = if (reduced) snap() else motion.fastEffectsSpec(),
        label = "extendedFabFg",
    )
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            when {
                open -> scheme.outlineVariant
                dynamic -> scheme.outlineVariant.copy(alpha = 0.35f)
                else -> BraunCarbon.copy(alpha = 0.24f)
            },
        ),
        modifier = modifier
            .heightIn(min = 56.dp)
            .bakiPressSquish(interactionSource)
            .testTag("fab-add")
            .semantics {
                contentDescription = if (open) "Close quick actions" else label
            },
    ) {
        Row(
            Modifier.padding(
                horizontal = if (showLabel) Space.l else Space.m,
                vertical = Space.m,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                BakiIcons.Add,
                contentDescription = null,
                modifier = Modifier.size(IconSize.bar).graphicsLayer { rotationZ = rotation },
            )
            AnimatedVisibility(
                visible = showLabel,
                enter = if (reduced) androidx.compose.animation.EnterTransition.None else {
                    fadeIn(motion.fastEffectsSpec()) + expandHorizontally(motion.defaultSpatialSpec())
                },
                exit = if (reduced) androidx.compose.animation.ExitTransition.None else {
                    fadeOut(motion.fastEffectsSpec()) + shrinkHorizontally(motion.fastSpatialSpec())
                },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(Space.s))
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/**
 * M3 Expressive detached squircle FAB that morphs into a rotated primary circle when open.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BakiMorphFab(
    label: String,
    open: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReducedMotion.current
    val motion = MaterialTheme.motionScheme
    val dynamic = LocalBakiDynamicColor.current
    val interactionSource = remember { MutableInteractionSource() }
    val rotation by animateFloatAsState(
        targetValue = if (open) 45f else 0f,
        animationSpec = if (reduced) snap() else motion.defaultSpatialSpec(),
        label = "morphFabRotation",
    )
    val containerColor by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            open -> scheme.surfaceContainerHighest
            dynamic -> scheme.primary
            else -> BraunSignalYellow
        },
        animationSpec = if (reduced) snap() else motion.fastEffectsSpec(),
        label = "morphFabBg",
    )
    val contentColor by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            open -> scheme.onSurface
            dynamic -> scheme.onPrimary
            else -> BraunCarbon
        },
        animationSpec = if (reduced) snap() else motion.fastEffectsSpec(),
        label = "morphFabFg",
    )
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            when {
                open -> scheme.outlineVariant
                dynamic -> scheme.outlineVariant.copy(alpha = 0.35f)
                else -> BraunCarbon.copy(alpha = 0.24f)
            },
        ),
        modifier = modifier
            .size(56.dp)
            .bakiPressSquish(interactionSource)
            .testTag("fab-add")
            .semantics {
                contentDescription = if (open) "Close quick actions" else label
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                BakiIcons.Add,
                contentDescription = null,
                modifier = Modifier.size(IconSize.bar).graphicsLayer { rotationZ = rotation },
            )
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BottomItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    drawOwnPill: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val motion = MaterialTheme.motionScheme
    val pillWidth by animateDpAsState(
        targetValue = if (selected) 52.dp else 24.dp,
        animationSpec = if (reduced) snap() else motion.fastSpatialSpec(),
        label = "bottomItemPillWidth",
    )
    val pillColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected && drawOwnPill) scheme.primaryContainer else ColorTransparent,
        animationSpec = BakiMotion.tweenOrSnap(BakiMotion.TabFadeMs),
        label = "bottomItemPillColor",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = if (reduced) snap() else motion.fastSpatialSpec(),
        label = "bottomItemIconScale",
    )
    val iconTint by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        animationSpec = BakiMotion.tweenOrSnap(BakiMotion.TabFadeMs),
        label = "bottomItemIconTint",
    )
    Column(
        modifier
            .heightIn(min = 56.dp)
            .bakiPressSquish(interactionSource)
            .clip(MaterialTheme.shapes.large)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .testTag("nav-$label")
            .semantics {
                role = Role.Tab
                this.selected = selected
                contentDescription = label
            }
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .width(pillWidth)
                .height(30.dp)
                .clip(CircleShape)
                .background(pillColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(21.dp).graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
            )
        }
        Spacer(Modifier.height(2.dp))
        val fontScale = LocalDensity.current.fontScale
        Text(
            label,
            color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = if (fontScale > 1.3f) (13f / fontScale).sp else MaterialTheme.typography.labelSmall.fontSize,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                letterSpacing = 0.2.sp,
            ),
        )
    }
}

private val ColorTransparent = androidx.compose.ui.graphics.Color.Transparent

/**
 * Floating wide rail with animated width, the same shape mark, and a labelled expand/collapse.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BakiWideNavigation(
    labels: List<String>,
    icons: List<ImageVector>,
    selected: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSelect: (Int) -> Unit,
    showAdd: Boolean,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReducedMotion.current
    val width by animateDpAsState(
        targetValue = if (expanded) 236.dp else 92.dp,
        animationSpec = if (reduced) androidx.compose.animation.core.snap()
        else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "railWidth",
    )
    Surface(
        modifier = modifier.width(width).fillMaxHeight().padding(vertical = Space.m, horizontal = Space.s),
        shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceContainerHigh,
        contentColor = scheme.onSurfaceVariant,
        border = androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.65f)),
    ) {
        Column(Modifier.fillMaxHeight().padding(horizontal = if (expanded) Space.m else Space.s)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BakiBrandMark()
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onToggle,
                    modifier = Modifier.semantics {
                        contentDescription = if (expanded) "Collapse navigation" else "Expand navigation"
                    },
                ) {
                    Icon(
                        if (expanded) BakiIcons.ChevronLeft else BakiIcons.ChevronRight,
                        contentDescription = null,
                        tint = scheme.onSurface,
                        modifier = Modifier.size(IconSize.row),
                    )
                }
            }
            if (showAdd) {
                Spacer(Modifier.height(Space.s))
                val addColors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                    containerColor = BraunSignalYellow,
                    contentColor = BraunCarbon,
                )
                val addBorder = androidx.compose.foundation.BorderStroke(1.dp, BraunCarbon.copy(alpha = 0.24f))
                if (expanded) {
                    FilledTonalButton(
                        onClick = onAdd,
                        colors = addColors,
                        shape = MaterialTheme.shapes.small,
                        border = addBorder,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Add spending", maxLines = 1, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
                } else {
                    FilledTonalButton(
                        onClick = onAdd,
                        colors = addColors,
                        shape = MaterialTheme.shapes.small,
                        border = addBorder,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    ) {
                        Icon(BakiIcons.Add, contentDescription = "Add spending", modifier = Modifier.size(IconSize.row))
                    }
                }
            }
            Spacer(Modifier.height(Space.l))
            labels.forEachIndexed { i, label ->
                RailItem(
                    label = label,
                    icon = icons[i],
                    selected = selected == i,
                    expanded = expanded,
                    onClick = { onSelect(i) },
                )
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RailItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .testTag("nav-$label")
            .semantics {
                role = Role.Tab
                this.selected = selected
                contentDescription = label
            }
            .padding(horizontal = if (expanded) Space.s else 0.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(MaterialTheme.shapes.small)
                .background(if (selected) scheme.primaryContainer else ColorTransparent)
                .then(
                    if (selected) Modifier.border(1.dp, scheme.outlineVariant.copy(alpha = 0.65f), MaterialTheme.shapes.small)
                    else Modifier,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        if (expanded) {
            Spacer(Modifier.width(Space.m))
            Text(
                label,
                color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
            )
        }
    }
}
