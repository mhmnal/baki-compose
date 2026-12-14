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

/**
 * Cached tiled monochrome grain over the blurred/tinted backdrop (eliminates OLED banding).
 * Pre-renders a single 128x128 tile once and draws it in 1 GPU quad via ImageShader.
 */
@Composable
internal fun AtmosphereGrainOverlay(dark: Boolean, modifier: Modifier = Modifier) {
    val grainBrush = androidx.compose.runtime.remember(dark) {
        val tileSize = 128
        val alpha = if (dark) 0.045f else 0.03f
        val tile = androidx.compose.ui.graphics.ImageBitmap(tileSize, tileSize)
        val canvas = androidx.compose.ui.graphics.Canvas(tile)
        val paint = androidx.compose.ui.graphics.Paint()
        var seed = 0x517CC1B7L
        for (y in 0 until tileSize step 2) {
            for (x in 0 until tileSize step 2) {
                seed = seed * 6364136223846793005L + 1442695040888963407L
                val v = ((seed ushr 33) and 0xFFL).toInt()
                if (v > 180) {
                    paint.color = Color.White.copy(alpha = alpha * ((v - 180) / 75f))
                    canvas.drawRect(
                        left = x.toFloat(),
                        top = y.toFloat(),
                        right = (x + 1).toFloat(),
                        bottom = (y + 1).toFloat(),
                        paint = paint,
                    )
                }
            }
        }
        androidx.compose.ui.graphics.ShaderBrush(
            androidx.compose.ui.graphics.ImageShader(
                image = tile,
                tileModeX = androidx.compose.ui.graphics.TileMode.Repeated,
                tileModeY = androidx.compose.ui.graphics.TileMode.Repeated,
            ),
        )
    }
    Box(modifier.background(grainBrush))
}
