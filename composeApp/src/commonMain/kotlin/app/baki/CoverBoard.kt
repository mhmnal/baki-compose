package app.baki

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
    val burstShape = MaterialShapes.SoftBurst.toShape()
    Spacer(
        modifier.size(28.dp).drawWithCache {
            val inset = 3.dp.toPx()
            val outerOutline = burstShape.createOutline(size, layoutDirection, this)
            val innerSize = Size(
                (size.width - inset * 2f).coerceAtLeast(0f),
                (size.height - inset * 2f).coerceAtLeast(0f),
            )
            val innerOutline = burstShape.createOutline(innerSize, layoutDirection, this)
            onDrawBehind {
                val s = sealScale.value * breath.value * stampScale.value
                val a = (sealAlpha.value * stampAlpha.value).coerceIn(0f, 1f)
                if (a <= 0f || s <= 0f) return@onDrawBehind
                scale(scaleX = s, scaleY = s, pivot = center) {
                    drawOutline(outerOutline, color = board.ink.copy(alpha = 0.30f * a))
                    translate(left = inset, top = inset) {
                        drawOutline(innerOutline, color = board.ink.copy(alpha = 0.90f * a))
                    }
                }
            }
        },
    )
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

/** Cut-corner pine board with one lime board edge showing at the right and bottom. */
@Composable
fun BakiCoverBoard(
    modifier: Modifier = Modifier,
    bloom: BloomKind = BloomKind.TODAY,
    mood: BloomMood = BloomMood.NORMAL,
    cut: Dp = 26.dp,
    edgeDp: Float = 6f,
    content: @Composable BoxScope.() -> Unit,
) {
    val board = boardFor(bloom, mood)
    val reduceMotion = LocalReducedMotion.current
    var edgeSettled by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            edgeSettled = true
        } else {
            delay(30)
            edgeSettled = true
        }
    }
    val edgeOffset by animateFloatAsState(
        targetValue = if (edgeSettled) edgeDp else 0f,
        animationSpec = BakiMotion.tweenOrSnap(BakiMotion.CoverEdgeMs),
        label = "coverBoardEdge",
    )
    val (hoverMod, hoverTilt) = rememberHoverTilt(enabled = mood != BloomMood.PAUSED)
    Box(modifier) {
        val shape = CoverShape(cut)
        Box(
            Modifier.matchParentSize().offset(edgeOffset.dp, edgeOffset.dp)
                .clip(shape).background(board.edge),
        )
        Box(Modifier.fillMaxWidth().clip(shape).background(board.face).then(hoverMod)) {
            CoverBloom(bloom, Modifier.matchParentSize(), mood = mood, hoverTilt = hoverTilt)
            content()
        }
    }
}

/** Sleek horizontal Vault Prism masthead for desktop Overview without phone cut-corner or offset block. */
@Composable
fun VaultMastheadBoard(
    modifier: Modifier = Modifier,
    mood: BloomMood = BloomMood.NORMAL,
    content: @Composable BoxScope.() -> Unit,
) {
    val board = boardFor(BloomKind.VAULT, mood)
    val shape = MastheadShape
    val (hoverMod, hoverTilt) = rememberHoverTilt(enabled = mood != BloomMood.PAUSED)
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(board.face)
            .border(1.5.dp, board.edge.copy(alpha = 0.55f), shape)
            .then(hoverMod),
    ) {
        CoverBloom(BloomKind.VAULT, Modifier.matchParentSize(), mood = mood, hoverTilt = hoverTilt)
        content()
    }
}

/** Holographic banknote-style Botanical Prism ribbon for milestone banners and wrap-ups. */
@Composable
fun FoilSecurityStrip(
    leading: String,
    trailing: String,
    modifier: Modifier = Modifier,
    mood: BloomMood = BloomMood.NORMAL,
) {
    val board = boardFor(BloomKind.STRIP, mood).copy(ink = LocalBakiBoard.current.ink)
    val shape = CoverShape(12.dp)
    val (hoverMod, hoverTilt) = rememberHoverTilt(enabled = mood != BloomMood.PAUSED)
    Box(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .background(board.face)
            .then(hoverMod),
        contentAlignment = Alignment.Center,
    ) {
        CoverBloom(
            BloomKind.STRIP,
            Modifier.matchParentSize(),
            mood = mood,
            interactiveTilt = true,
            hoverTilt = hoverTilt,
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.m),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                leading,
                color = board.ink.copy(alpha = 0.88f),
                fontFamily = LocalBakiMono.current,
                letterSpacing = 1.2.sp,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            )
            Text(
                trailing,
                color = board.ink,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            )
        }
    }
}

/** Accounting equation strip under Cash on Hand: earned − unpaid − spent = cash. */
@Composable
fun CashTruthBridge(truth: CashTruth, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val largeText = LocalDensity.current.fontScale >= 1.3f
    val earned = truth.cashReceived + truth.unpaid
    val unpaid = truth.unpaid
    val spent = truth.cashSpent
    val cash = truth.cashNet
    val unpaidColor = if (unpaid > 0L) scheme.secondary else scheme.onSurfaceVariant
    val cashColor = if (cash < 0L) scheme.error else scheme.primary
    val cashLabel = "${if (cash < 0L) "−" else ""}RM ${rm(kotlin.math.abs(cash))}"

    Surface(shape = InstrumentShape, color = scheme.surfaceContainerLow, modifier = modifier.fillMaxWidth()) {
        if (largeText) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                listOf(
                    Triple("Earned", "RM ${rm(earned)}", scheme.onSurface),
                    Triple("Unpaid", "RM ${rm(unpaid)}", unpaidColor),
                    Triple("Spent", "RM ${rm(spent)}", scheme.onSurface),
                ).forEach { (label, value, ink) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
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
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                CashTruthCell("EARNED", "RM ${rm(earned)}", scheme.onSurface, Modifier.weight(1f))
                Text("−", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                CashTruthCell("UNPAID", "RM ${rm(unpaid)}", unpaidColor, Modifier.weight(1f))
                Text("−", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                CashTruthCell("SPENT", "RM ${rm(spent)}", scheme.onSurface, Modifier.weight(1f))
                Text("=", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                CashTruthCell("CASH", cashLabel, cashColor, Modifier.weight(1f))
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
