package app.baki

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Bumped when the wallpaper or media permission changes, so the backdrop reloads. */
internal object AtmosphereRefresh {
    var version by mutableIntStateOf(0)
}

/**
 * Fullscreen wallpaper atmosphere. Android draws a cached, downsampled wallpaper; desktop and
 * permission-denied states use a palette-derived wash instead of a fake photo.
 */
@Composable
internal expect fun AtmosphereBackdrop(
    active: Boolean,
    dark: Boolean,
    modifier: Modifier,
)

@Composable
internal fun AtmosphereFallback(dark: Boolean, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .background(scheme.surfaceDim)
            .background(
                Brush.verticalGradient(
                    listOf(
                        scheme.primaryContainer.copy(alpha = if (dark) 0.16f else 0.12f),
                        Color.Transparent,
                    ),
                ),
            ),
    ) {
        AtmosphereGrainOverlay(dark = dark, modifier = Modifier.fillMaxSize())
    }
}

/** Lightweight tiled monochrome grain over the blurred/tinted backdrop (eliminates OLED banding). */
@Composable
internal fun AtmosphereGrainOverlay(dark: Boolean, modifier: Modifier = Modifier) {
    val alpha = if (dark) 0.045f else 0.03f
    androidx.compose.foundation.Canvas(modifier) {
        val step = 3.dp.toPx().coerceAtLeast(2f)
        val dot = 1.dp.toPx().coerceAtLeast(1f)
        var seed = 0x517CC1B7L
        var y = 0f
        while (y < size.height) {
            var x = 0f
            while (x < size.width) {
                seed = seed * 6364136223846793005L + 1442695040888963407L
                val v = ((seed ushr 33) and 0xFFL).toInt()
                if (v > 180) {
                    drawRect(
                        color = Color.White.copy(alpha = alpha * ((v - 180) / 75f)),
                        topLeft = androidx.compose.ui.geometry.Offset(x, y),
                        size = androidx.compose.ui.geometry.Size(dot, dot),
                    )
                }
                x += step
            }
            y += step
        }
    }
}
