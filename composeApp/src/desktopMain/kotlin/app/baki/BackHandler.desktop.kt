package app.baki

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

@Composable
actual fun PlatformPredictiveBackHandler(
    enabled: Boolean,
    onProgress: (Float) -> Unit,
    onEdge: (Int) -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit,
) = Unit
