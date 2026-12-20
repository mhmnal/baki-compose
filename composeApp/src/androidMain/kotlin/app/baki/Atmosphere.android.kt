package app.baki

import android.Manifest
import android.app.WallpaperManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal actual fun AtmosphereBackdrop(
    active: Boolean,
    dark: Boolean,
    modifier: Modifier,
) {
    if (!active) return
    val context = LocalContext.current
    val version = AtmosphereRefresh.version
    val image by produceState<ImageBitmap?>(initialValue = null, active, version) {
        value = withContext(Dispatchers.Default) { loadWallpaperAtmosphere(context) }
    }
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
    val bitmap = image
    if (bitmap == null) {
        AtmosphereFallback(dark, modifier)
        return
    }
    val dynamic = LocalBakiDynamicColor.current
    val desaturate = androidx.compose.runtime.remember(dynamic, dark) {
        ColorFilter.colorMatrix(
            // Keep real wallpaper hues alive (like Android 17 Quick Settings frost) instead of washing them grey.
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
                // Heavier frosted-glass blur so wallpaper silhouettes & color glows breathe through cleanly.
                Modifier.fillMaxSize().blur(36.dp, BlurredEdgeTreatment.Unbounded)
            } else {
                Modifier.fillMaxSize()
            },
        )
        val scheme = androidx.compose.material3.MaterialTheme.colorScheme
        val frostedScrim = when {
            dynamic && dark -> androidx.compose.ui.graphics.lerp(Color(0xFF0A080A), scheme.background, 0.55f).copy(alpha = 0.58f)
            dynamic -> androidx.compose.ui.graphics.lerp(Color.White, scheme.background, 0.45f).copy(alpha = 0.68f)
            dark -> BraunCarbon.copy(alpha = 0.86f)
            else -> BraunChalk.copy(alpha = 0.78f)
        }
        Box(Modifier.fillMaxSize().background(frostedScrim))
        if (dynamic) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(
                            (if (dark) Color.Black else Color.White).copy(alpha = if (dark) 0.22f else 0.10f),
                            Color.Transparent,
                            (if (dark) Color.Black else scheme.primaryContainer).copy(alpha = if (dark) 0.28f else 0.10f),
                        ),
                    ),
                ),
            )
        }
        AtmosphereGrainOverlay(dark = dark, modifier = Modifier.fillMaxSize())
    }
}

private fun hasMediaPermission(context: Context): Boolean {
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES
    else Manifest.permission.READ_EXTERNAL_STORAGE
    return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
}

private fun loadWallpaperAtmosphere(context: Context): ImageBitmap? {
    if (!hasMediaPermission(context)) return null
    return try {
        val drawable = WallpaperManager.getInstance(context).getDrawable() ?: return null
        val width = if (Build.VERSION.SDK_INT >= 31) {
            drawable.intrinsicWidth.coerceIn(320, 480)
        } else {
            180
        }
        val height = (width * drawable.intrinsicHeight.toFloat() / drawable.intrinsicWidth.coerceAtLeast(1))
            .toInt().coerceIn(560, 1024)
        val sharp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sharp)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(canvas)
        if (Build.VERSION.SDK_INT >= 31) {
            // API 31+: one cached image, Gaussian blur applied by the render layer.
            sharp.asImageBitmap()
        } else {
            // API 24–30 fallback: downsample/upscale is cheaper than a software Gaussian.
            val tiny = Bitmap.createScaledBitmap(sharp, 90, (90 * height / width).coerceAtLeast(160), true)
            val soft = Bitmap.createScaledBitmap(tiny, width, height, true)
            sharp.recycle()
            tiny.recycle()
            soft.asImageBitmap()
        }
    } catch (t: Throwable) {
        Log.e("BakiAtmosphere", "wallpaper unavailable: ${t.javaClass.simpleName}", t)
        null
    }
}
