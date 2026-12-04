package app.baki

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Single motion token registry matching DESIGN_LAW.md.
 * Centralizes durations and reduced-motion-aware helpers so animations never drift or ignore
 * LocalReducedMotion.
 */
object BakiMotion {
    const val TabFadeMs = 160
    const val GaugeMs = 260
    const val CollapseMs = 170
    const val ReceiptRiseMs = 280
    const val ReceiptLineMs = 220
    const val ReceiptStaggerMs = 45
    const val SealDelayMs = 180
    const val CoverEdgeMs = 360
    const val HoverMs = 120

    @Composable
    fun <T> tweenOrSnap(ms: Int): androidx.compose.animation.core.FiniteAnimationSpec<T> =
        if (LocalReducedMotion.current) snap() else tween(ms, easing = FastOutSlowInEasing)

    fun <T> tweenSpec(ms: Int): TweenSpec<T> = tween(ms, easing = FastOutSlowInEasing)
}

/** Tactile 0.97× press squish for non-cover chips/buttons; automatically disabled under reduced motion. */
fun Modifier.bakiPressSquish(interactionSource: InteractionSource): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (!reduced && pressed) 0.97f else 1f,
        animationSpec = BakiMotion.tweenOrSnap(90),
        label = "bakiPressSquish",
    )
    if (reduced) this else this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
