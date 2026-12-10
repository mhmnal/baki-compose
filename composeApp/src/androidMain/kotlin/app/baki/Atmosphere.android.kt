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
    val desaturate = ColorFilter.colorMatrix(
        ColorMatrix().apply { setToSaturation(if (dynamic && dark) 0.38f else 0.58f) },
    )
    Box(modifier) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            colorFilter = desaturate,
            modifier = if (Build.VERSION.SDK_INT >= 31) {
                Modifier.fillMaxSize().blur(56.dp, BlurredEdgeTreatment.Unbounded)
            } else {
                Modifier.fillMaxSize()
            },
        )
        // Atmosphere follows the wallpaper's accent1, independently of the card accent.
        val wallpaperTint = Color(
            runCatching {
                context.getColor(if (dark) android.R.color.system_accent1_700 else android.R.color.system_accent1_100)
            }.getOrDefault(android.graphics.Color.TRANSPARENT)
        )
        val wallpaperAccent = Color(
            runCatching { context.getColor(android.R.color.system_accent1_500) }
                .getOrDefault(android.graphics.Color.TRANSPARENT)
        )
        val wallpaperDeep = Color(
            runCatching {
                context.getColor(if (dark) android.R.color.system_accent1_900 else android.R.color.system_accent1_50)
            }.getOrDefault(android.graphics.Color.TRANSPARENT)
        )
        Box(
            Modifier.fillMaxSize().background(
                if (dynamic && dark) wallpaperDeep.copy(alpha = 0.82f) else if (dark) Color.Black.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.50f),
            ),
        )
        if (dynamic) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(
                        listOf(
                            wallpaperTint.copy(alpha = if (dark) 0.26f else 0.28f),
                            wallpaperAccent.copy(alpha = if (dark) 0.08f else 0.12f),
                            wallpaperDeep.copy(alpha = if (dark) 0.48f else 0.22f),
                        ),
                    ),
                ),
            )
        } else {
            // Braun keeps its matte material identity: the photo is only a quiet undertone.
            Box(
                Modifier.fillMaxSize().background(
                    if (dark) BraunCarbon.copy(alpha = 0.64f) else BraunChalk.copy(alpha = 0.68f),
                ),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        if (dark) Color(0xFF07111D).copy(alpha = 0.56f) else Color.White.copy(alpha = 0.68f),
                        Color.Transparent,
                        if (dark) Color(0xFF05070B).copy(alpha = 0.30f) else Color.White.copy(alpha = 0.16f),
                    ),
                ),
            ),
        )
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
            drawable.intrinsicWidth.coerceIn(480, 720)
        } else {
            360
        }
        val height = (width * drawable.intrinsicHeight.toFloat() / drawable.intrinsicWidth.coerceAtLeast(1))
            .toInt().coerceIn(if (Build.VERSION.SDK_INT >= 31) 960 else 640, if (Build.VERSION.SDK_INT >= 31) 1600 else 900)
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
