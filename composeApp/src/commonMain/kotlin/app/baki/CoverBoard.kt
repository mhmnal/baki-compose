package app.baki

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** A bound ledger board: square corners with one cut at the bottom-right. */
class CoverShape(private val cut: Dp = 26.dp) : Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { cut.toPx() }.coerceAtMost(minOf(size.width, size.height) * 0.45f)
        val path = Path().apply {
            addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(2.dp.value * density.density, 2.dp.value * density.density)))
            moveTo(size.width - c, size.height)
            lineTo(size.width, size.height - c)
            lineTo(size.width, size.height)
            close()
        }
        // Cut the bottom-right corner out of the rounded board.
        val cutPath = Path().apply {
            moveTo(size.width - c, size.height + 1f)
            lineTo(size.width + 1f, size.height - c)
            lineTo(size.width + 1f, size.height + 1f)
            close()
        }
        return Outline.Generic(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, path, cutPath))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BakiSeal(
    modifier: Modifier = Modifier,
    live: Boolean = false,
    stampKey: Int = 0,
) {
    val board = LocalBakiBoard.current
    val reduceMotion = LocalReducedMotion.current
    var pressed by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            pressed = true
        } else {
            delay(BakiMotion.SealDelayMs.toLong())
            pressed = true
        }
    }
    val sealScale = animateFloatAsState(
        targetValue = if (pressed) 1f else 0.78f,
        animationSpec = if (reduceMotion) androidx.compose.animation.core.snap() else spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "coverSealScale",
    )
    val sealAlpha = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = BakiMotion.tweenOrSnap(BakiMotion.TabFadeMs),
        label = "coverSealAlpha",
    )
    // While a shift runs the seal breathes; when it stops, the stamp lands again.
    val breath: State<Float> = if (live && !reduceMotion) {
        rememberInfiniteTransition(label = "liveSeal").animateFloat(
            initialValue = 1f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "liveSealBreath",
        )
    } else {
        remember { mutableStateOf(1f) }
    }
    val stampScale = remember { Animatable(1f) }
    val stampAlpha = remember { Animatable(1f) }
    LaunchedEffect(stampKey) {
        if (stampKey > 0 && !reduceMotion) {
            stampScale.snapTo(1.55f)
            stampAlpha.snapTo(0.2f)
            launch {
                stampScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.5f, stiffness = 420f),
                )
            }
            stampAlpha.animateTo(1f, BakiMotion.tweenSpec(BakiMotion.SealDelayMs))
        }
    }
    val dynamic = LocalBakiDynamicColor.current
    val scheme = MaterialTheme.colorScheme
    val ringBg = if (dynamic) scheme.surfaceContainerHighest.copy(alpha = 0.72f) else Color(0xFF1F1F1C)
    val ringBorder = if (dynamic) scheme.outlineVariant.copy(alpha = 0.5f) else Color(0xFF3A3A38)
    // Braun physical signal LED inside a matte recessed ring; keeps M3E entrance & live breath physics.
    Box(
        modifier
            .size(22.dp)
            .graphicsLayer {
                val s = sealScale.value * breath.value * stampScale.value
                scaleX = s
                scaleY = s
                alpha = (sealAlpha.value * stampAlpha.value).coerceIn(0f, 1f)
            }
            .clip(CircleShape)
            .background(ringBg)
            .border(1.dp, ringBorder, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(board.edge),
        )
    }
}

@Composable
private fun rememberHoverTilt(enabled: Boolean): Pair<Modifier, Offset> {
    val reduceMotion = LocalReducedMotion.current
    var rawTilt by remember { mutableStateOf(Offset.Zero) }
    val smoothTilt by animateOffsetAsState(
        targetValue = if (enabled && !reduceMotion) rawTilt else Offset.Zero,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 220f),
        label = "hoverTilt",
    )
    val mod = if (!enabled || reduceMotion) {
        Modifier
    } else {
        Modifier.pointerInput(enabled) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    when (event.type) {
                        PointerEventType.Move, PointerEventType.Enter -> {
                            val pos = event.changes.firstOrNull()?.position
                            if (pos != null && size.width > 0 && size.height > 0) {
                                val nx = ((pos.x / size.width.toFloat()) * 2f - 1f).coerceIn(-1f, 1f)
                                val ny = ((pos.y / size.height.toFloat()) * 2f - 1f).coerceIn(-1f, 1f)
                                rawTilt = Offset(nx, ny)
                            }
                        }
                        PointerEventType.Exit -> rawTilt = Offset.Zero
                        else -> {}
                    }
                }
            }
        }
    }
    return mod to smoothTilt
}

val LocalBakiSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalBakiAnimatedVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** M3E expressive money surface. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun BakiCoverBoard(
    modifier: Modifier = Modifier,
    bloom: BloomKind = BloomKind.TODAY,
    mood: BloomMood = BloomMood.NORMAL,
    @Suppress("UNUSED_PARAMETER") cut: Dp = 26.dp,
    @Suppress("UNUSED_PARAMETER") edgeDp: Float = 6f,
    sharedKey: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isToday = bloom == BloomKind.TODAY || bloom == BloomKind.LIVE
    val face = if (isToday) scheme.primaryContainer else scheme.surfaceContainerHigh
    val ink = if (isToday) scheme.onPrimaryContainer else scheme.onSurface
    val board = boardFor(bloom, mood).copy(
        face = face,
        ink = ink,
        edge = if (mood == BloomMood.NEGATIVE) scheme.error else scheme.primary,
    )
    val sharedScope = LocalBakiSharedTransitionScope.current
    val animatedScope = LocalBakiAnimatedVisibilityScope.current
    val sharedModifier = if (sharedKey != null && sharedScope != null && animatedScope != null) {
        with(sharedScope) {
            Modifier.sharedBounds(
                rememberSharedContentState(sharedKey),
                animatedVisibilityScope = animatedScope,
                enter = fadeIn(tween(durationMillis = 140, delayMillis = 75)),
                exit = fadeOut(tween(durationMillis = 75)),
            )
        }
    } else Modifier
    Box(modifier.fillMaxWidth().then(sharedModifier).clip(MaterialTheme.shapes.extraLarge).background(face).qsInnerRimLight()) {
        if (isToday) {
            val glowColor = if (mood == BloomMood.NEGATIVE) scheme.error else scheme.primary
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                drawCircle(
                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                        colors = listOf(glowColor.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.86f, size.height * 0.16f),
                        radius = size.maxDimension * 0.72f,
                    ),
                    radius = size.maxDimension * 0.72f,
                    center = Offset(size.width * 0.86f, size.height * 0.16f),
                )
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalBakiBoard provides board) {
            content()
        }
    }
}

@Composable
fun VaultMastheadBoard(
    modifier: Modifier = Modifier,
    mood: BloomMood = BloomMood.NORMAL,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val board = boardFor(BloomKind.VAULT, mood).copy(
        face = scheme.surfaceContainerHigh,
        ink = scheme.onSurface,
        edge = if (mood == BloomMood.NEGATIVE) scheme.error else scheme.primary,
    )
    Box(modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(scheme.surfaceContainerHigh)) {
        androidx.compose.runtime.CompositionLocalProvider(LocalBakiBoard provides board) {
            content()
        }
    }
}

@Composable
private fun HeroAtmosphereOverlay(signal: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val glowRadius = size.maxDimension * 0.78f
        val glowCenter = Offset(size.width * 0.85f, size.height * 0.18f)
        drawRect(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                0.0f to signal.copy(alpha = 0.16f),
                0.45f to signal.copy(alpha = 0.05f),
                1.0f to Color.Transparent,
                center = glowCenter,
                radius = glowRadius.coerceAtLeast(1f),
            ),
        )
        drawRect(
            brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.06f),
                0.28f to Color.Transparent,
            ),
        )
    }
}

@Composable
private fun BraunScaleOverlay(
    @Suppress("UNUSED_PARAMETER") signal: Color,
    tickBase: Color = BraunTitanium,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val pad = 16.dp.toPx()
        val step = 8.dp.toPx()
        val baseY = size.height
        var x = pad
        var idx = 0
        while (x < size.width - pad) {
            val major = (idx % 4) == 0
            val len = if (major) 6.dp.toPx() else 3.dp.toPx()
            drawLine(
                color = tickBase.copy(alpha = if (major) 0.34f else 0.18f),
                start = Offset(x, baseY - len),
                end = Offset(x, baseY),
                strokeWidth = 1.dp.toPx(),
            )
            x += step
            idx++
        }
    }
}

/** Matte Braun hardware readout banner for milestone strips and shift wrap-ups. */
@Composable
fun FoilSecurityStrip(
    leading: String,
    trailing: String,
    modifier: Modifier = Modifier,
    mood: BloomMood = BloomMood.NORMAL,
) {
    val scheme = MaterialTheme.colorScheme
    val dynamic = LocalBakiDynamicColor.current
    val board = if (dynamic) {
        BakiBoardColors(
            face = scheme.primaryContainer,
            ink = scheme.onPrimaryContainer,
            edge = if (mood == BloomMood.NEGATIVE) scheme.error else scheme.primary,
            bloom = boardFor(BloomKind.STRIP, mood).bloom,
        )
    } else {
        boardFor(BloomKind.STRIP, mood).copy(ink = LocalBakiBoard.current.ink)
    }
    val shape = MaterialTheme.shapes.small
    val ledColor = if (dynamic) {
        when (mood) {
            BloomMood.NEGATIVE -> scheme.error
            BloomMood.PAUSED -> scheme.tertiary
            BloomMood.NORMAL, BloomMood.TARGET_HIT -> scheme.primary
        }
    } else {
        when (mood) {
            BloomMood.NEGATIVE -> BraunSignalVermilion
            BloomMood.PAUSED -> BraunSignalYellow
            BloomMood.NORMAL, BloomMood.TARGET_HIT -> BraunSignalGreen
        }
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .background(board.face)
            .border(
                1.dp,
                if (dynamic) scheme.outlineVariant.copy(alpha = 0.45f) else BraunTitanium.copy(alpha = 0.28f),
                shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.m),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(ledColor),
                )
                Text(
                    leading,
                    color = board.ink.copy(alpha = 0.88f),
                    fontFamily = LocalBakiMono.current,
                    letterSpacing = 1.2.sp,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                )
            }
            Text(
                trailing,
                color = board.ink,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            )
        }
    }
}

/** Accounting equation strip: earned − unpaid − spent = cash. */
@Composable
fun CashTruthBridge(
    truth: CashTruth,
    modifier: Modifier = Modifier,
    cashCents: Long = truth.cashNet,
    anchorOffsetCents: Long = 0L,
    anchoredOn: String? = null,
    onClickUnpaid: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val largeText = LocalDensity.current.fontScale >= 1.3f
    val earned = truth.cashReceived + truth.unpaid
    val unpaid = truth.unpaid
    val spent = truth.cashSpent
    val cash = cashCents
    val unpaidColor = if (unpaid > 0L) scheme.secondary else scheme.onSurfaceVariant
    val cashColor = if (cash < 0L) scheme.error else scheme.primary
    val cashLabel = "${if (cash < 0L) "−" else ""}RM ${rm(kotlin.math.abs(cash))}"
    val unpaidInteractive = unpaid > 0L && onClickUnpaid != null

    Surface(
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
        if (largeText) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                listOf(
                    Triple("Earned", "RM ${rm(earned)}", scheme.onSurface),
                    Triple(if (unpaidInteractive) "Unpaid ›" else "Unpaid", "RM ${rm(unpaid)}", unpaidColor),
                    Triple("Spent", "RM ${rm(spent)}", scheme.onSurface),
                ).forEachIndexed { idx, (label, value, ink) ->
                    val rowMod = if (idx == 1 && unpaidInteractive) {
                        Modifier.fillMaxWidth()
                            .clip(MaterialTheme.shapes.extraSmall)
                            .clickable {
                                PlatformEffects.haptic(Haptic.SegmentTick)
                                onClickUnpaid?.invoke()
                            }
                            .padding(vertical = 2.dp)
                    } else Modifier.fillMaxWidth()
                    Row(rowMod, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = if (idx == 1 && unpaidInteractive) scheme.primary else scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        Text(value, color = ink, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
                    }
                }
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Cash", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Text(cashLabel, color = cashColor, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CashTruthCell("EARNED", "RM ${rm(earned)}", scheme.onSurface)
                Text("−", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                Box(
                    modifier = if (unpaidInteractive) {
                        Modifier
                            .clip(MaterialTheme.shapes.extraSmall)
                            .clickable {
                                PlatformEffects.haptic(Haptic.SegmentTick)
                                onClickUnpaid?.invoke()
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    } else Modifier,
                ) {
                    CashTruthCell(if (unpaidInteractive) "UNPAID ›" else "UNPAID", "RM ${rm(unpaid)}", unpaidColor)
                }
                Text("−", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                CashTruthCell("SPENT", "RM ${rm(spent)}", scheme.onSurface)
                Text("=", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                CashTruthCell("CASH", cashLabel, cashColor)
            }
        }
        if (anchorOffsetCents != 0L) {
            HorizontalDivider(
                Modifier.padding(horizontal = Space.m),
                color = scheme.outlineVariant.copy(alpha = 0.55f),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "ANCHORED ${anchoredOn ?: "today"}",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "ledger RM ${rm(truth.cashNet)} · ${if (anchorOffsetCents < 0) "−" else "+"}RM ${rm(kotlin.math.abs(anchorOffsetCents))}",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        }
    }
}

@Composable
private fun CashTruthCell(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            label,
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            value,
            color = valueColor,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
