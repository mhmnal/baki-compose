package app.baki

import androidx.compose.runtime.Composable

/** True when the platform can render native hardware blur behind a modal sheet window. */
@Composable
expect fun rememberSheetBlurSupported(enabled: Boolean): Boolean

/** Applies native hardware blur behind the enclosing modal bottom sheet window when active. */
@Composable
expect fun PlatformApplySheetBlur(enabled: Boolean, blurRadiusDp: Float = 22f)
