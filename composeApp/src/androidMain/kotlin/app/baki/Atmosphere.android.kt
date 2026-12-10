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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
    Box(modifier) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                if (dark) Color.Black.copy(alpha = 0.48f) else Color.White.copy(alpha = 0.52f),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        if (dark) Color(0xFF0A1018).copy(alpha = 0.20f) else Color.White.copy(alpha = 0.10f),
                        Color.Transparent,
                        if (dark) Color(0xFF05070B).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.16f),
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
        val width = 360
        val height = (width * drawable.intrinsicHeight.toFloat() / drawable.intrinsicWidth.coerceAtLeast(1))
            .toInt().coerceIn(640, 900)
        val sharp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sharp)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(canvas)
        // Deliberate downsample/upscale: a cached soft blur without per-frame GPU cost.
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
