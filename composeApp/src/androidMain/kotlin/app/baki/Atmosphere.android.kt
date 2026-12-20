package app.baki

import android.Manifest
import android.app.Activity
import android.app.WallpaperManager
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.function.Consumer
import kotlin.math.roundToInt

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Apply or clear Android 12+ hardware window frost (`FLAG_BLUR_BEHIND` + `setBackgroundBlurRadius`)
 * and immediately nudge SurfaceFlinger via `updateViewLayout` + `invalidate` so the blur appears
 * on frame 1 instead of waiting for the user's first touch/scroll.
 */
internal fun applyHardwareWindowBlur(
    window: android.view.Window,
    enabled: Boolean,
    blurPx: Int,
    includeWallpaper: Boolean,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    runCatching {
        if (enabled) {
            if (includeWallpaper) {
                window.setFormat(PixelFormat.TRANSLUCENT)
                window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.setBackgroundBlurRadius(blurPx)
            val lp = window.attributes
            lp.blurBehindRadius = blurPx
            window.attributes = lp
        } else {
            window.setBackgroundBlurRadius(0)
            val lp = window.attributes
            lp.blurBehindRadius = 0
            window.attributes = lp
            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        }
        val decor = window.decorView
        decor.post {
            runCatching {
                if (decor.isAttachedToWindow) {
                    window.windowManager.updateViewLayout(decor, window.attributes)
                    decor.requestLayout()
                    decor.invalidate()
                }
            }
        }
    }
}

/**
 * Fullscreen wallpaper atmosphere.
 *
 * - **API 31+ (Android 12–17, Pixel 8a & Nothing 3a):** Uses Android's native SurfaceFlinger
 *   live-wallpaper compositor (`FLAG_SHOW_WALLPAPER` + `FLAG_BLUR_BEHIND` + `setBackgroundBlurRadius`
 *   + transparent window background). Works with zero storage permissions, supports live wallpapers,
 *   auto-updates immediately on wallpaper changes, and uses the exact same GPU blur engine as
 *   Android 17 Quick Settings.
 * - **Fallback (Battery Saver / cross-window blur off / API < 31):** Attempts legacy bitmap read on
 *   API < 31, or degrades cleanly to [AtmosphereFallback] color wash without nagging.
 */
@Composable
internal actual fun AtmosphereBackdrop(
    active: Boolean,
    dark: Boolean,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val blurPx = with(LocalDensity.current) { (34f * density).roundToInt().coerceIn(48, 120) }

    var crossWindowBlurEnabled by remember(context) {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
                }.getOrDefault(false)
            } else false,
        )
    }

    // Track live changes to cross-window blur (e.g., Battery Saver toggled on/off) on API 31+.
    DisposableEffect(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val wm = context.getSystemService(WindowManager::class.java)
            val listener = Consumer<Boolean> { enabled -> crossWindowBlurEnabled = enabled }
            runCatching { wm?.addCrossWindowBlurEnabledListener(context.mainExecutor, listener) }
            onDispose {
                runCatching { wm?.removeCrossWindowBlurEnabledListener(listener) }
            }
        } else {
            onDispose {}
        }
    }

    val useHardwareWallpaperFrost = active && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && crossWindowBlurEnabled && activity != null

    // Toggle SurfaceFlinger live-wallpaper frost on the Activity window cleanly.
    DisposableEffect(activity, useHardwareWallpaperFrost, blurPx) {
        val window = activity?.window
        if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            applyHardwareWindowBlur(
                window = window,
                enabled = useHardwareWallpaperFrost,
                blurPx = blurPx,
                includeWallpaper = true,
            )
        }
        onDispose {
            if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && useHardwareWallpaperFrost) {
                applyHardwareWindowBlur(
                    window = window,
                    enabled = false,
                    blurPx = 0,
                    includeWallpaper = true,
                )
            }
        }
    }

    if (!active) return

    val dynamic = LocalBakiDynamicColor.current
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme

    // Keep wallpaper color listener alive so Dynamic Color + Atmosphere refresh on wallpaper swap.
    DisposableEffect(active) {
        val wm = WallpaperManager.getInstance(context)
        val handler = Handler(Looper.getMainLooper())
        val listener = if (Build.VERSION.SDK_INT >= 27) {
            WallpaperManager.OnColorsChangedListener { _, _ -> AtmosphereRefresh.version++ }
        } else null
        if (listener != null) runCatching { wm.addOnColorsChangedListener(listener, handler) }
        onDispose {
            if (listener != null) runCatching { wm.removeOnColorsChangedListener(listener) }
        }
    }

    if (useHardwareWallpaperFrost) {
        // Real hardware-blurred live wallpaper is composited behind this transparent window.
        // Paint only the translucent QS-style frosted tint + depth vignette + fine grain on top.
        val frostedScrim = when {
            dynamic && dark -> lerp(Color(0xFF0A080A), scheme.background, 0.50f).copy(alpha = 0.56f)
            dynamic -> lerp(Color.White, scheme.background, 0.40f).copy(alpha = 0.64f)
            dark -> BraunCarbon.copy(alpha = 0.78f)
            else -> BraunChalk.copy(alpha = 0.74f)
        }
        Box(modifier) {
            Box(Modifier.fillMaxSize().background(frostedScrim))
            if (dynamic) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            listOf(
                                (if (dark) Color.Black else Color.White).copy(alpha = if (dark) 0.20f else 0.08f),
                                Color.Transparent,
                                (if (dark) Color.Black else scheme.primaryContainer).copy(alpha = if (dark) 0.26f else 0.08f),
                            ),
                        ),
                    ),
                )
            }
            AtmosphereGrainOverlay(dark = dark, modifier = Modifier.fillMaxSize())
        }
        return
    }

    // Legacy bitmap path (API < 31 or cross-window blur disabled in Battery Saver / Developer Options).
    val version = AtmosphereRefresh.version
    val image by produceState<ImageBitmap?>(initialValue = null, active, version) {
        value = withContext(Dispatchers.Default) { loadWallpaperAtmosphere(context) }
    }
    val bitmap = image
    if (bitmap == null) {
        AtmosphereFallback(dark, modifier)
        return
    }
    val desaturate = remember(dynamic, dark) {
        ColorFilter.colorMatrix(
            ColorMatrix().apply { setToSaturation(if (dynamic) (if (dark) 0.78f else 0.85f) else 0.45f) },
        )
    }
    Box(modifier.graphicsLayer {}) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            colorFilter = desaturate,
            modifier = if (Build.VERSION.SDK_INT >= 31) {
                Modifier.fillMaxSize().blur(36.dp, BlurredEdgeTreatment.Unbounded)
            } else {
                Modifier.fillMaxSize()
            },
        )
        val frostedScrim = when {
            dynamic && dark -> lerp(Color(0xFF0A080A), scheme.background, 0.55f).copy(alpha = 0.58f)
            dynamic -> lerp(Color.White, scheme.background, 0.45f).copy(alpha = 0.68f)
            dark -> BraunCarbon.copy(alpha = 0.86f)
            else -> BraunChalk.copy(alpha = 0.78f)
        }
        Box(Modifier.fillMaxSize().background(frostedScrim))
        AtmosphereGrainOverlay(dark = dark, modifier = Modifier.fillMaxSize())
    }
}

private fun hasMediaPermission(context: Context): Boolean {
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES
    else Manifest.permission.READ_EXTERNAL_STORAGE
    return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
}

private fun loadWallpaperAtmosphere(context: Context): ImageBitmap? {
    if (Build.VERSION.SDK_INT >= 34 || !hasMediaPermission(context)) return null
    return try {
        val drawable = WallpaperManager.getInstance(context).getDrawable() ?: return null
        val width = 180
        val height = (width * drawable.intrinsicHeight.toFloat() / drawable.intrinsicWidth.coerceAtLeast(1))
            .toInt().coerceIn(320, 600)
        val sharp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sharp)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(canvas)
        val tiny = Bitmap.createScaledBitmap(sharp, 90, (90 * height / width).coerceAtLeast(160), true)
        val soft = Bitmap.createScaledBitmap(tiny, width, height, true)
        sharp.recycle()
        tiny.recycle()
        soft.asImageBitmap()
    } catch (t: Throwable) {
        Log.e("BakiAtmosphere", "wallpaper unavailable: ${t.javaClass.simpleName}", t)
        null
    }
}
