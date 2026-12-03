package app.baki

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Three bloom plates cut from the same ink: day ripples, spend outflow, shift ribbon. */
enum class BloomKind { TODAY, SPEND, SHIFTS }

@Composable
fun CoverBloom(kind: BloomKind, modifier: Modifier = Modifier) {
    val board = LocalBakiBoard.current
    val reduced = LocalReducedMotion.current
    val inspection = LocalInspectionMode.current
    var phase by remember { mutableFloatStateOf(0.32f) }
    LaunchedEffect(reduced, inspection) {
        if (reduced || inspection) {
            phase = 0.32f
        } else {
            while (true) {
                withInfiniteAnimationFrameNanos { nanos ->
                    phase = ((nanos / 1_000_000_000.0) % 20.0 / 20.0).toFloat()
                }
            }
        }
    }
    val phaseNow = phase
    PlatformBloom(kind, phaseNow, board, modifier)
}

/** Canvas fallback for desktop, older Android, or a rejected shader. */
@Composable
fun CanvasBloom(kind: BloomKind, phase: Float, board: BakiBoardColors, modifier: Modifier = Modifier) {
    val grain = remember {
        val random = Random(13)
        List(170) {
            floatArrayOf(
                random.nextFloat(), random.nextFloat(),
                random.nextFloat(), 0.6f + random.nextFloat() * 1.4f,
            )
        }
    }
    Canvas(modifier) {
        val p = phase * 2f * PI.toFloat()
        when (kind) {
            BloomKind.TODAY -> rippleBloom(p, board, grain)
            BloomKind.SPEND -> outflowBloom(p, board, grain)
            BloomKind.SHIFTS -> routeBloom(p, board, grain)
        }
        drawRect(
            Brush.radialGradient(
                colors = listOf(Color.Transparent, board.face.copy(alpha = 0.30f)),
                center = Offset(size.width * 0.5f, size.height * 0.50f),
                radius = size.minDimension * 0.62f,
            ),
        )
    }
}

@Composable
expect fun PlatformBloom(kind: BloomKind, phase: Float, board: BakiBoardColors, modifier: Modifier = Modifier)

private fun DrawScope.printedGrain(grain: List<FloatArray>, ink: Color) {
    grain.forEach { g ->
        drawCircle(
            color = ink.copy(alpha = 0.045f),
            radius = g[3] * density,
            center = Offset(g[0] * size.width, g[1] * size.height),
        )
    }
}

/** One thick warped stroke, printed three times: red fringe, cyan fringe, luminous core. */
private fun DrawScope.chromaticStroke(path: Path, width: Float, brush: Brush, bloom: BakiBloom) {
    translate(-3.5f, 2.5f) {
        drawPath(path, bloom.red.copy(alpha = 0.46f), style = Stroke(width = width, cap = StrokeCap.Round), blendMode = BlendMode.Screen)
    }
    translate(3.5f, -2.5f) {
        drawPath(path, bloom.cyan.copy(alpha = 0.46f), style = Stroke(width = width, cap = StrokeCap.Round), blendMode = BlendMode.Screen)
    }
    drawPath(path, brush, alpha = 0.86f, style = Stroke(width = width, cap = StrokeCap.Round))
    drawPath(path, bloom.core.copy(alpha = 0.24f), style = Stroke(width = width * 0.18f, cap = StrokeCap.Round), blendMode = BlendMode.Screen)
}

private fun warpedRing(cx: Float, cy: Float, rx: Float, ry: Float, p: Float, invert: Boolean): Path {
    val path = Path()
    val n = 56
    for (i in 0..n) {
        val a = (i.toFloat() / n) * 2f * PI.toFloat()
        val warp = 1f + 0.10f * sin(3f * a + p + if (invert) PI.toFloat() else 0f) +
            0.05f * cos(5f * a - p * 0.7f)
        val x = cx + cos(a) * rx * warp
        val y = cy + sin(a) * ry * warp
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

private fun warpedLine(y: Float, amp: Float, p: Float): Path = Path().apply {
    moveTo(-0.1f * 1080f, y)
    cubicTo(320f, y - amp + sin(p) * amp * 0.4f, 760f, y + amp - cos(p) * amp * 0.4f, 1200f, y - amp * 0.3f)
}

/** Today: two thick warped bands, one above and one below the number. */
private fun DrawScope.rippleBloom(p: Float, board: BakiBoardColors, grain: List<FloatArray>) {
    val w = size.width
    val h = size.height
    val bloom = board.bloom
    val top = warpedRing(w * 0.50f, -h * 0.01f, w * 0.47f, h * 0.19f, p, false)
    val bottom = warpedRing(w * 0.50f, h * 1.01f, w * 0.47f, h * 0.19f, p, true)
    chromaticStroke(
        top, h * 0.15f,
        Brush.horizontalGradient(
            colors = listOf(Color.Transparent, bloom.c.copy(alpha = 0.55f), bloom.a.copy(alpha = 0.55f), bloom.a.copy(alpha = 0.55f), Color.Transparent),
            startX = 0f, endX = w,
        ),
        bloom,
    )
    chromaticStroke(
        bottom, h * 0.15f,
        Brush.horizontalGradient(
            colors = listOf(Color.Transparent, bloom.b.copy(alpha = 0.45f), bloom.a.copy(alpha = 0.55f), bloom.c.copy(alpha = 0.45f), Color.Transparent),
            startX = 0f, endX = w,
        ),
        bloom,
    )
    printedGrain(grain, board.ink)
}

/** Spend: two warped outflow currents, not straight stripes. */
private fun DrawScope.outflowBloom(p: Float, board: BakiBoardColors, grain: List<FloatArray>) {
    val w = size.width
    val h = size.height
    val bloom = board.bloom
    val y1 = h * 0.16f
    val y2 = h * 0.84f
    chromaticStroke(
        warpedLine(y1, h * 0.06f, p), h * 0.13f,
        Brush.horizontalGradient(
            colors = listOf(Color.Transparent, bloom.c.copy(alpha = 0.45f), bloom.a.copy(alpha = 0.55f), bloom.a.copy(alpha = 0.50f), Color.Transparent),
            startX = 0f, endX = w,
        ),
        bloom,
    )
    chromaticStroke(
        warpedLine(y2, h * 0.05f, p + 1.2f), h * 0.11f,
        Brush.horizontalGradient(
            colors = listOf(Color.Transparent, bloom.b.copy(alpha = 0.40f), bloom.a.copy(alpha = 0.55f), bloom.c.copy(alpha = 0.55f), Color.Transparent),
            startX = 0f, endX = w,
        ),
        bloom,
    )
    printedGrain(grain, board.ink)
}

/** Shifts: one thick warped route ribbon with a bright inner current. */
private fun DrawScope.routeBloom(p: Float, board: BakiBoardColors, grain: List<FloatArray>) {
    val w = size.width
    val h = size.height
    val bloom = board.bloom
    val drift = sin(p) * h * 0.045f
    val pinch = cos(p * 0.8f) * h * 0.025f
    val path = Path().apply {
        moveTo(-w * 0.10f, h * 0.86f + drift)
        cubicTo(w * 0.28f, h * 0.62f + drift, w * 0.55f, h * 0.34f + pinch, w * 1.10f, h * 0.04f + drift)
    }
    chromaticStroke(
        path, h * 0.16f,
        Brush.linearGradient(
            colors = listOf(Color.Transparent, bloom.c.copy(alpha = 0.55f), bloom.a.copy(alpha = 0.55f), bloom.a.copy(alpha = 0.60f), Color.Transparent),
            start = Offset(0f, h), end = Offset(w, 0f),
        ),
        bloom,
    )
    val inner = Path().apply {
        moveTo(-w * 0.08f, h * 0.92f + drift)
        cubicTo(w * 0.30f, h * 0.67f + drift, w * 0.56f, h * 0.39f + pinch, w * 1.08f, h * 0.10f + drift)
    }
    drawPath(
        path = inner,
        brush = Brush.linearGradient(
            colors = listOf(Color.Transparent, bloom.cyan.copy(alpha = 0.55f), bloom.a.copy(alpha = 0.55f), Color.Transparent),
            start = Offset(0f, h), end = Offset(w, 0f),
        ),
        style = Stroke(width = h * 0.025f, cap = StrokeCap.Round),
        blendMode = BlendMode.Screen,
    )
    printedGrain(grain, board.ink)
}
