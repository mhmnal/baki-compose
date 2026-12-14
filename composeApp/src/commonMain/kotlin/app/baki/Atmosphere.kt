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
    )
}
