package app.baki

import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import kotlin.math.roundToInt

@Composable
actual fun rememberSheetBlurSupported(enabled: Boolean): Boolean {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val context = LocalContext.current
    return remember(context, enabled) {
        runCatching {
            val wm = context.getSystemService(WindowManager::class.java)
            wm?.isCrossWindowBlurEnabled == true
        }.getOrDefault(false)
    }
}

@Composable
actual fun PlatformApplySheetBlur(enabled: Boolean, blurRadiusDp: Float) {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val view = LocalView.current
    val blurPx = with(LocalDensity.current) { (blurRadiusDp * density).roundToInt().coerceIn(8, 120) }
    DisposableEffect(view, enabled, blurPx) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            runCatching {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                val lp = window.attributes
                lp.blurBehindRadius = blurPx
                window.attributes = lp
            }
        }
        onDispose {
            if (window != null) {
                runCatching {
                    val lp = window.attributes
                    lp.blurBehindRadius = 0
                    window.attributes = lp
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                }
            }
        }
    }
}
