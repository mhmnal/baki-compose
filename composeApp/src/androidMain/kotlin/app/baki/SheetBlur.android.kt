package app.baki

import android.os.Build
import androidx.compose.runtime.Composable

/**
 * Android 12+ supports GPU RenderEffect `Modifier.blur()` directly in Compose without relying
 * on flaky cross-window `FLAG_BLUR_BEHIND` (which conflicts with Activity wallpaper blur and
 * often delays until scroll).
 */
@Composable
actual fun rememberSheetBlurSupported(enabled: Boolean): Boolean =
    enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Sheet blur is applied directly in-app on Compose's GPU via [BakiSheetOverlayState]. */
@Composable
actual fun PlatformApplySheetBlur(enabled: Boolean, blurRadiusDp: Float) = Unit
