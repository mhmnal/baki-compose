package app.baki

import androidx.compose.runtime.Composable

@Composable
actual fun rememberSheetBlurSupported(enabled: Boolean): Boolean = false

@Composable
actual fun PlatformApplySheetBlur(enabled: Boolean, blurRadiusDp: Float) {
    // Desktop uses a solid tonal sheet container without cross-window blur.
}
