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
import androidx.compose.ui.graphics.toArgb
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
 * Configure Android 12–17's native `BackgroundBlurDrawable` + `FLAG_BLUR_BEHIND` on an Activity
 * window. Per AOSP `PhoneWindow`, `window.setBackgroundDrawable(...)` MUST receive a **non-zero-alpha**
 * translucent drawable *before* `window.setBackgroundBlurRadius(blurPx)` so SurfaceFlinger never
 * skips the blur pass on launch, idle, or resume frames.
 */
internal fun applyHardwareWallpaperFrost(
    window: android.view.Window,
    enabled: Boolean,
    blurPx: Int,
    frostedTintArgb: Int,
    opaqueFallbackArgb: Int,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    runCatching {
        if (enabled) {
            window.setFormat(PixelFormat.TRANSLUCENT)
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            // Order matters in AOSP PhoneWindow: non-zero-alpha drawable FIRST, then blur radius!
            window.setBackgroundDrawable(ColorDrawable(frostedTintArgb))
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
            window.setBackgroundDrawable(ColorDrawable(opaqueFallbackArgb or (0xFF shl 24)))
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
 * - **API 31+ (Android 12–17, Pixel 8a & Nothing 3a):** Uses declarative `windowIsTranslucent=true` +
 *   `windowShowWallpaper=true` + `windowBackgroundBlurRadius` backed by a non-zero-alpha tinted
 *   `ColorDrawable` in `PhoneWindow`'s `BackgroundBlurDrawable`. Shows real frosted wallpaper
 *   silhouettes from frame 0 with zero storage permissions and auto-updates live on wallpaper swap.
 * - **Fallback (Battery Saver / Reduce Blur / API < 31):** Immediately switches the window background
 *   to opaque and renders [AtmosphereFallback] so raw unblurred wallpaper can never leak through.
 */
@Composable
internal actual fun AtmosphereBackdrop(
    active: Boolean,
    dark: Boolean,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val blurPx = with(LocalDensity.current) { (36f * density).roundToInt().coerceIn(56, 128) }
    val dynamic = LocalBakiDynamicColor.current
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme

    var crossWindowBlurEnabled by remember(context) {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
                }.getOrDefault(false)
            } else false,
        )
    }

    // Track live changes to cross-window blur (Battery Saver or "Reduce Blur" in Accessibility).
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

    // Single translucent QS-grade tint applied directly onto the window's BackgroundBlurDrawable
    // (alpha > 0 guarantees SurfaceFlinger always composites the hardware blur pass).
    val frostedWindowTint = when {
        dynamic && dark -> lerp(Color(0xFF0A080A), scheme.background, 0.50f).copy(alpha = 0.52f)
        dynamic -> lerp(Color.White, scheme.background, 0.40f).copy(alpha = 0.60f)
        dark -> BraunCarbon.copy(alpha = 0.76f)
        else -> BraunChalk.copy(alpha = 0.72f)
    }
    val frostedTintArgb = frostedWindowTint.toArgb()
    val opaqueFallbackArgb = scheme.surface.toArgb()

    DisposableEffect(activity, useHardwareWallpaperFrost, blurPx, frostedTintArgb, opaqueFallbackArgb) {
        val window = activity?.window
        if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            applyHardwareWallpaperFrost(
                window = window,
                enabled = useHardwareWallpaperFrost,
                blurPx = blurPx,
                frostedTintArgb = frostedTintArgb,
                opaqueFallbackArgb = opaqueFallbackArgb,
            )
        }
        onDispose {}
    }

    if (!active) return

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
        // The window's BackgroundBlurDrawable already renders the frosted live wallpaper + tint.
        // Add only a subtle vertical depth vignette + fine grain so silhouettes stay crisp and alive.
        Box(modifier) {
            if (dynamic) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            listOf(
                                (if (dark) Color.Black else Color.White).copy(alpha = if (dark) 0.18f else 0.08f),
                                Color.Transparent,
                                (if (dark) Color.Black else scheme.primaryContainer).copy(alpha = if (dark) 0.24f else 0.08f),
                            ),
                        ),
                    ),
                )
            }
            AtmosphereGrainOverlay(dark = dark, modifier = Modifier.fillMaxSize())
        }
        return
    }

    // Fallback when cross-window blur is off (Battery Saver / Accessibility Reduce Blur / API < 31).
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
        val fallbackScrim = when {
            dynamic && dark -> lerp(Color(0xFF0A080A), scheme.background, 0.55f).copy(alpha = 0.58f)
            dynamic -> lerp(Color.White, scheme.background, 0.45f).copy(alpha = 0.68f)
            dark -> BraunCarbon.copy(alpha = 0.86f)
            else -> BraunChalk.copy(alpha = 0.78f)
        }
        Box(Modifier.fillMaxSize().background(fallbackScrim))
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
