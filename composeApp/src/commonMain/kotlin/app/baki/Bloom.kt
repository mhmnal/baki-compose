package app.baki

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalInspectionMode
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Three bloom plates cut from the same ink: day horizon, spend outflow, shift diagonal. */
enum class BloomKind { TODAY, SPEND, SHIFTS }

@Composable
fun CoverBloom(
    kind: BloomKind,
    modifier: Modifier = Modifier,
    live: Boolean = false,
    stampKey: Int = 0,
) {
    val board = LocalBakiBoard.current
    val reduced = LocalReducedMotion.current
    val inspection = LocalInspectionMode.current
    val phaseState = remember { mutableFloatStateOf(0.32f) }
    val liveBoost = remember { Animatable(if (live && !reduced) 1f else 0f) }
    val pulse = remember { Animatable(0f) }

    LaunchedEffect(live, reduced) {
        if (reduced) {
            liveBoost.snapTo(0f)
        } else {
            liveBoost.animateTo(if (live) 1f else 0f, tween(420, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(stampKey, reduced) {
        if (!reduced && stampKey > 0) {
            pulse.snapTo(1f)
            pulse.animateTo(0f, tween(650, easing = FastOutSlowInEasing))
        } else {
            pulse.snapTo(0f)
        }
    }
    LaunchedEffect(reduced, inspection) {
        if (reduced || inspection) {
            phaseState.floatValue = 0.32f
        } else {
            var lastTickNs = 0L
            while (true) {
                withInfiniteAnimationFrameNanos { nanos ->
                    // Throttle ambient 20s drift to ~30 fps so GPU/CPU wakeups drop without visible stepping.
                    if (lastTickNs == 0L || nanos - lastTickNs >= 33_000_000L) {
                        lastTickNs = nanos
                        phaseState.floatValue = ((nanos / 1_000_000_000.0) % 20.0 / 20.0).toFloat()
                    }
                }
                delay(16)
            }
        }
    }
    PlatformBloom(
        kind = kind,
        phase = { phaseState.floatValue },
        liveBoost = { liveBoost.value },
        pulse = { pulse.value },
        board = board,
        modifier = modifier,
    )
}

/**
 * Soft multi-stop radial bloom fallback for desktop, older Android, or a rejected shader.
 * Mirrors the 3 Android AGSL uKind ribbon placements in the same Botanical Prism ink palette.
 */
@Composable
fun CanvasBloom(
    kind: BloomKind,
    phase: () -> Float,
    liveBoost: () -> Float = { 0f },
    pulse: () -> Float = { 0f },
    board: BakiBoardColors,
    modifier: Modifier = Modifier,
) {
    val grain = remember {
        val random = Random(13)
        List(180) {
            floatArrayOf(
                random.nextFloat(), random.nextFloat(),
                random.nextFloat(), 0.55f + random.nextFloat() * 1.15f,
            )
        }
    }
    Canvas(modifier) {
        val p = phase() * 2f * PI.toFloat()
        val dx = cos(p) * size.width * 0.03f
        val dy = sin(p) * size.height * 0.04f
        val gain = 1f + 0.10f * liveBoost() + 0.14f * pulse()
        val bloom = board.bloom
        when (kind) {
            BloomKind.TODAY -> {
                // Top-right bloom + bottom-left horizon sweep
                softRibbonGlow(
                    center = Offset(size.width * 0.86f + dx, size.height * 0.22f + dy),
                    radius = size.maxDimension * 0.56f,
                    bloom = bloom,
                    intensity = 0.92f * gain,
                )
                softRibbonGlow(
                    center = Offset(size.width * 0.28f - dx, size.height * 1.04f - dy * 0.6f),
                    radius = size.maxDimension * 0.50f,
                    bloom = bloom,
                    intensity = 0.78f * gain,
                )
            }
            BloomKind.SPEND -> {
                // Opposing top-left & bottom-right outflow currents
                softRibbonGlow(
                    center = Offset(size.width * 0.24f + dx, size.height * 0.06f + dy * 0.6f),
                    radius = size.maxDimension * 0.54f,
                    bloom = bloom,
                    intensity = 0.88f * gain,
                )
                softRibbonGlow(
                    center = Offset(size.width * 0.80f - dx, size.height * 0.94f - dy * 0.6f),
                    radius = size.maxDimension * 0.56f,
                    bloom = bloom,
                    intensity = 0.90f * gain,
                )
            }
            BloomKind.SHIFTS -> {
                // Sweeping bottom-left -> top-right diagonal road + lower-right slipstream
                softRibbonGlow(
                    center = Offset(size.width * 0.14f + dx * 0.7f, size.height * 0.88f + dy),
                    radius = size.maxDimension * 0.48f,
                    bloom = bloom,
                    intensity = 0.82f * gain,
                )
                softRibbonGlow(
                    center = Offset(size.width * 0.82f - dx * 0.7f, size.height * 0.16f - dy),
                    radius = size.maxDimension * 0.56f,
                    bloom = bloom,
                    intensity = 0.92f * gain,
                )
                softRibbonGlow(
                    center = Offset(size.width * 0.90f, size.height * 0.82f + dy * 0.5f),
                    radius = size.maxDimension * 0.36f,
                    bloom = bloom,
                    intensity = 0.60f * gain,
                )
            }
        }
        // Center legibility pocket behind the hero digits (matches AGSL numCentre keepout).
        drawRect(
            Brush.radialGradient(
                colors = listOf(board.face.copy(alpha = 0.74f), board.face.copy(alpha = 0.40f), Color.Transparent),
                center = Offset(size.width * 0.52f, size.height * 0.52f),
                radius = size.maxDimension * 0.48f,
            ),
        )
        // Subtle top-right pocket behind BakiSeal
        drawRect(
            Brush.radialGradient(
                colors = listOf(board.face.copy(alpha = 0.36f), Color.Transparent),
                center = Offset(size.width * 0.90f, size.height * 0.16f),
                radius = size.maxDimension * 0.18f,
            ),
        )
        printedGrain(grain, board.ink)
    }
}

@Composable
expect fun PlatformBloom(
    kind: BloomKind,
    phase: () -> Float,
    liveBoost: () -> Float = { 0f },
    pulse: () -> Float = { 0f },
    board: BakiBoardColors,
    modifier: Modifier = Modifier,
)

private fun DrawScope.softRibbonGlow(
    center: Offset,
    radius: Float,
    bloom: BakiBloom,
    intensity: Float,
) {
    // Wide botanical emerald wash
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                bloom.b.copy(alpha = 0.72f * intensity),
                bloom.b.copy(alpha = 0.28f * intensity),
                Color.Transparent,
            ),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
    // Mid-band Baki lime luminance
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                bloom.a.copy(alpha = 0.62f * intensity),
                bloom.c.copy(alpha = 0.26f * intensity),
                Color.Transparent,
            ),
            center = center,
            radius = radius * 0.58f,
        ),
        radius = radius * 0.58f,
        center = center,
    )
    // Warm cream-gold core highlight
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                bloom.core.copy(alpha = 0.45f * intensity),
                bloom.a.copy(alpha = 0.14f * intensity),
                Color.Transparent,
            ),
            center = center,
            radius = radius * 0.28f,
        ),
        radius = radius * 0.28f,
        center = center,
    )
}

private fun DrawScope.printedGrain(grain: List<FloatArray>, ink: Color) {
    val points = grain.map { g -> Offset(g[0] * size.width, g[1] * size.height) }
    drawPoints(
        points = points,
        pointMode = PointMode.Points,
        color = ink.copy(alpha = 0.045f),
        strokeWidth = 1.4f * density,
        cap = StrokeCap.Round,
    )
}
