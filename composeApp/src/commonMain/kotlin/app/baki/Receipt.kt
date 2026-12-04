package app.baki

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** A paper ticket: four small radius corners, with a shallow bite on each side at mid-height. */
internal class ReceiptShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val corner = with(density) { 4.dp.toPx() }
        val notch = with(density) { 7.dp.toPx() }
        val base = Path().apply {
            addRoundRect(
                RoundRect(
                    0f, 0f, size.width, size.height,
                    CornerRadius(corner, corner),
                ),
            )
        }
        val notchY = with(density) { 52.dp.toPx() }.coerceIn(corner * 2f + notch, (size.height * 0.5f).coerceAtLeast(corner * 2f + notch))
        val cuts = Path().apply {
            addOval(Rect(center = Offset(0f, notchY), radius = notch))
            addOval(Rect(center = Offset(size.width, notchY), radius = notch))
        }
        val outline = Path().apply { op(base, cuts, PathOperation.Difference) }
        return Outline.Generic(outline)
    }
}

/** Receipt paper is the only surface allowed a border plus an offset shadow. */
@Composable
internal fun ReceiptCard(
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    delayMillis: Int = 0,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val effectiveReduce = reduceMotion || LocalReducedMotion.current
    var entered by remember { mutableStateOf(effectiveReduce) }
    LaunchedEffect(effectiveReduce) { entered = true }
    val progress by animateFloatAsState(
        targetValue = if (entered || effectiveReduce) 1f else 0f,
        animationSpec = if (effectiveReduce) androidx.compose.animation.core.snap()
        else tween(durationMillis = BakiMotion.ReceiptRiseMs, delayMillis = delayMillis, easing = FastOutSlowInEasing),
        label = "receipt-in",
    )
    Box(
        modifier.fillMaxWidth().graphicsLayer {
            alpha = progress
            translationY = (1f - progress) * 12.dp.toPx()
        },
    ) {
        val paper = ReceiptShape()
        val isDark = scheme.surface.luminance() < 0.5f
        val shadowInk = if (isDark) {
            Color(0xFF090706).copy(alpha = 0.78f)
        } else {
            scheme.primary.copy(alpha = 0.18f)
        }
        Box(
            Modifier.matchParentSize()
                .offset(x = 5.dp, y = 5.dp)
                .background(shadowInk, paper),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = paper,
            color = scheme.surface,
            border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.55f)),
        ) {
            Column(Modifier.padding(Space.l), content = content)
        }
    }
}

@Composable
internal fun ReceiptRule(color: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)) {
    Canvas(Modifier.fillMaxWidth().height(1.dp)) {
        drawLine(
            color = color,
            start = Offset(0f, 0f),
            end = Offset(size.width, 0f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
        )
    }
}

@Composable
internal fun ReceiptTotalRule(color: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)) {
    Canvas(Modifier.fillMaxWidth().height(4.dp)) {
        val stroke = 1.dp.toPx()
        drawLine(color = color, start = Offset(0f, 0.5f), end = Offset(size.width, 0.5f), strokeWidth = stroke)
        drawLine(color = color, start = Offset(0f, size.height - 0.5f), end = Offset(size.width, size.height - 0.5f), strokeWidth = stroke)
    }
}

@Composable
internal fun StaggeredReceiptRow(
    index: Int,
    reduceMotion: Boolean,
    shown: Boolean,
    content: @Composable () -> Unit,
) {
    val effectiveReduce = reduceMotion || LocalReducedMotion.current
    val p by animateFloatAsState(
        targetValue = if (shown || effectiveReduce) 1f else 0f,
        animationSpec = if (effectiveReduce) androidx.compose.animation.core.snap() else
            tween(
                durationMillis = BakiMotion.ReceiptLineMs,
                delayMillis = index.coerceAtMost(8) * BakiMotion.ReceiptStaggerMs,
                easing = FastOutSlowInEasing,
            ),
        label = "receipt-line-in",
    )
    Box(Modifier.graphicsLayer {
        alpha = p
        translationY = (1f - p) * 7.dp.toPx()
    }) { content() }
}


/** A record leaves the page before the ledger commits its deletion. */
@Composable
internal fun ReceiptLine(
    index: Int,
    reduceMotion: Boolean,
    shown: Boolean,
    onDelete: (() -> Unit)?,
    content: @Composable (requestDelete: () -> Unit) -> Unit,
) {
    val effectiveReduce = reduceMotion || LocalReducedMotion.current
    var leaving by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }
    fun deleteNow() {
        if (!deleted) {
            deleted = true
            onDelete?.invoke()
        }
    }
    val exitMs = if (effectiveReduce) 0 else BakiMotion.CollapseMs
    LaunchedEffect(leaving) {
        if (leaving) {
            delay(exitMs.toLong())
            deleteNow()
        }
    }
    DisposableEffect(Unit) {
        onDispose { if (leaving && !deleted) deleteNow() }
    }
    AnimatedVisibility(
        visible = !leaving,
        exit = fadeOut(tween(exitMs)) + shrinkVertically(tween(exitMs)),
    ) {
        StaggeredReceiptRow(index, effectiveReduce, shown) {
            content {
                if (!leaving) leaving = true
            }
        }
    }
}

/** An open ruled blank: no card, one stamp, one line. */
@Composable
internal fun BlankLedger(
    stamp: String,
    title: String,
    hint: String,
    modifier: Modifier = Modifier,
    folio: String? = null,
) {
    Column(modifier.fillMaxWidth().padding(vertical = Space.s)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BakiStamp(stamp, tone = StampTone.Outline)
            if (folio != null) {
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                androidx.compose.material3.Text(
                    folio,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = LocalBakiMono.current,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Spacer(Modifier.height(Space.s))
        Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
        Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(Space.s))
        ReceiptRule()
    }
}
