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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalInspectionMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Six bloom plates cut from the same ink: day horizon, spend outflow, shift diagonal, live shift, foil strip, and multicolor vault. */
enum class BloomKind { TODAY, SPEND, SHIFTS, LIVE, STRIP, VAULT }

/** Emotional / state tint for the Botanical Prism shader without breaking rest-state legibility. */
enum class BloomMood { NORMAL, TARGET_HIT, NEGATIVE, PAUSED }

@Composable
fun CoverBloom(
    kind: BloomKind,
    modifier: Modifier = Modifier,
    mood: BloomMood = BloomMood.NORMAL,
    interactiveTilt: Boolean = true,
    hoverTilt: Offset = Offset.Zero,
) {
    val board = LocalBakiBoard.current
    val reduced = LocalReducedMotion.current
    val inspection = LocalInspectionMode.current
    var phase by remember { mutableFloatStateOf(0.32f) }
    val frozen = reduced || inspection || mood == BloomMood.PAUSED
    LaunchedEffect(frozen) {
        if (frozen) {
            phase = 0.32f
        } else {
            while (true) {
                withInfiniteAnimationFrameNanos { nanos ->
                    phase = ((nanos / 1_000_000_000.0) % 20.0 / 20.0).toFloat()
                }
            }
        }
    }
    val platformTilt = rememberPlatformTilt(enabled = interactiveTilt && !frozen)
    val tilt = if (platformTilt != Offset.Zero) platformTilt else if (interactiveTilt && !frozen) hoverTilt else Offset.Zero
    val semanticBoard = boardFor(kind, mood).copy(ink = board.ink)
    PlatformBloom(kind, phase, semanticBoard, modifier, tilt = tilt, mood = mood)
}

/**
 * Soft multi-stop radial bloom fallback for desktop, older Android, or a rejected shader.
 * Mirrors the 3 Android AGSL uKind ribbon placements in the same Botanical Prism ink palette.
 */
@Composable
fun CanvasBloom(kind: BloomKind, phase: Float, board: BakiBoardColors, modifier: Modifier = Modifier) {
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
        val p = phase * 2f * PI.toFloat()
        val dx = cos(p) * size.width * 0.03f
        val dy = sin(p) * size.height * 0.04f
        val bloom = board.bloom
        when (kind) {
            BloomKind.TODAY -> {
                // Top-right bloom + bottom-left horizon sweep
                softRibbonGlow(
                    center = Offset(size.width * 0.86f + dx, size.height * 0.22f + dy),
                    radius = size.maxDimension * 0.56f,
                    bloom = bloom,
                    intensity = 0.92f,
                )
                softRibbonGlow(
                    center = Offset(size.width * 0.28f - dx, size.height * 1.04f - dy * 0.6f),
                    radius = size.maxDimension * 0.50f,
                    bloom = bloom,
                    intensity = 0.78f,
                )
            }
            BloomKind.SPEND -> {
                // Opposing top-left & bottom-right outflow currents
                softRibbonGlow(
                    center = Offset(size.width * 0.24f + dx, size.height * 0.06f + dy * 0.6f),
                    radius = size.maxDimension * 0.54f,
                    bloom = bloom,
                    intensity = 0.88f,
                )
                softRibbonGlow(
                    center = Offset(size.width * 0.80f - dx, size.height * 0.94f - dy * 0.6f),
                    radius = size.maxDimension * 0.56f,
                    bloom = bloom,
                    intensity = 0.90f,
                )
            }
            BloomKind.SHIFTS, BloomKind.LIVE -> {
                // Sweeping bottom-left -> top-right diagonal road + lower-right slipstream
                softRibbonGlow(
                    center = Offset(size.width * 0.14f + dx * 0.7f, size.height * 0.88f + dy),
                    radius = size.maxDimension * 0.48f,
                    bloom = bloom,
                    intensity = 0.82f,
                )
                softRibbonGlow(
                    center = Offset(size.width * 0.82f - dx * 0.7f, size.height * 0.16f - dy),
                    radius = size.maxDimension * 0.56f,
                    bloom = bloom,
                    intensity = 0.92f,
                )
                softRibbonGlow(
                    center = Offset(size.width * 0.90f, size.height * 0.82f + dy * 0.5f),
                    radius = size.maxDimension * 0.36f,
                    bloom = bloom,
                    intensity = 0.60f,
                )
            }
            BloomKind.STRIP -> {
                // Horizontal holographic foil ribbon
                softRibbonGlow(
                    center = Offset(size.width * 0.25f + dx, size.height * 0.5f),
                    radius = size.width * 0.42f,
                    bloom = bloom,
                    intensity = 0.78f,
                )
                softRibbonGlow(
                    center = Offset(size.width * 0.78f - dx, size.height * 0.5f),
                    radius = size.width * 0.36f,
                    bloom = bloom,
                    intensity = 0.85f,
                )
            }
            BloomKind.VAULT -> {
                // Multicolor opposing diagonal ribbons for Cash on Hand
                softRibbonGlow(
                    center = Offset(size.width * 0.18f + dx, size.height * 0.20f + dy),
                    radius = size.maxDimension * 0.58f,
                    bloom = bloom,
                    intensity = 0.90f,
                )
                softRibbonGlow(
                    center = Offset(size.width * 0.84f - dx, size.height * 0.84f - dy),
                    radius = size.maxDimension * 0.58f,
                    bloom = bloom,
                    intensity = 0.94f,
                )
            }
        }
        if (kind != BloomKind.STRIP) {
            // Center legibility pocket behind the hero digits (matches AGSL numCentre keepout).
            drawRect(
                Brush.radialGradient(
                    colors = listOf(board.face.copy(alpha = 0.72f), board.face.copy(alpha = 0.38f), Color.Transparent),
                    center = Offset(size.width * 0.48f, size.height * 0.52f),
                    radius = size.maxDimension * 0.44f,
                ),
            )
        }
        printedGrain(grain, board.ink)
    }
}

@Composable
expect fun rememberPlatformTilt(enabled: Boolean): Offset

@Composable
expect fun PlatformBloom(
    kind: BloomKind,
    phase: Float,
    board: BakiBoardColors,
    modifier: Modifier = Modifier,
    tilt: Offset = Offset.Zero,
    mood: BloomMood = BloomMood.NORMAL,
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
    grain.forEach { g ->
        drawCircle(
            color = ink.copy(alpha = 0.045f),
            radius = g[3] * density,
            center = Offset(g[0] * size.width, g[1] * size.height),
        )
    }
}
