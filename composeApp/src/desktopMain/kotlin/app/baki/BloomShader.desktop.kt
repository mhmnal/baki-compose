package app.baki

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
actual fun PlatformBloom(
    kind: BloomKind,
    phase: () -> Float,
    liveBoost: () -> Float,
    pulse: () -> Float,
    board: BakiBoardColors,
    modifier: Modifier,
) {
    CanvasBloom(kind, phase, liveBoost, pulse, board, modifier)
}
