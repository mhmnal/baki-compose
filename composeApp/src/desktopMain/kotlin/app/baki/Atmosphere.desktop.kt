package app.baki

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal actual fun AtmosphereBackdrop(
    active: Boolean,
    dark: Boolean,
    modifier: Modifier,
) {
    if (!active) return
    AtmosphereFallback(dark, modifier)
}
