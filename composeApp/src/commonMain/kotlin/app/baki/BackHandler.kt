package app.baki

import androidx.compose.runtime.Composable

/** Android's back gesture; a no-op on desktop. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/** Android 14+ predictive back gesture with live progress (0f..1f); no-op on desktop. */
@Composable
expect fun PlatformPredictiveBackHandler(
    enabled: Boolean,
    onProgress: (Float) -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit,
)
