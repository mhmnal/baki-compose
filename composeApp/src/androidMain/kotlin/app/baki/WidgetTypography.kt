package app.baki

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Renders hero money figures for Android RemoteViews widgets using Baki's bundled
 * Bricolage Grotesque variable display typeface so widgets match the in-app HeroAmount
 * typography instead of falling back to cramped system Roboto Bold.
 */
internal object WidgetTypography {
    private const val DISPLAY_ASSET =
        "composeResources/baki_compose.composeapp.generated.resources/font/bricolage_grotesque_variable.ttf"

    @Volatile
    private var cachedDisplay: Typeface? = null

    private fun displayTypeface(ctx: Context): Typeface {
        cachedDisplay?.let { return it }
        val loaded = runCatching {
            if (Build.VERSION.SDK_INT >= 26) {
                Typeface.Builder(ctx.assets, DISPLAY_ASSET)
                    .setFontVariationSettings("'wght' 750, 'wdth' 94, 'opsz' 48")
                    .build()
            } else {
                Typeface.createFromAsset(ctx.assets, DISPLAY_ASSET)
            }
        }.getOrNull() ?: Typeface.create("sans-serif-medium", Typeface.BOLD)
        cachedDisplay = loaded
        return loaded
    }

    /**
     * Render a crisp transparent bitmap of a ringgit hero amount (e.g. `RM 15.72` or `−RM 105.20`)
     * with smaller `RM` prefix, sculptural geometric whole-ringgit digits, and tucked `.cc` decimals.
     */
    fun renderHeroAmount(
        ctx: Context,
        cents: Long,
        wholeSp: Float = 36f,
        maxWidthDp: Float = 152f,
        colorRes: Int = R.color.widget_ink,
    ): Bitmap {
        val dm = ctx.resources.displayMetrics
        val tf = displayTypeface(ctx)
        val ink = ContextCompat.getColor(ctx, colorRes)
        val neg = cents < 0L
        val absCents = abs(cents)
        val whole = (absCents / 100L).toString()
        val frac = ".%02d".format(absCents % 100L)
        val prefix = if (neg) "−RM " else "RM "

        val maxWidthPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, maxWidthDp, dm)
        var scale = 1f

        fun paintFor(sp: Float, alpha: Int = 255): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = tf
            color = ink
            this.alpha = alpha
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp * scale, dm)
            letterSpacing = -0.03f
        }

        // Shrink gracefully if a 4- or 5-digit balance exceeds the widget's safe width.
        var pPrefix = paintFor(wholeSp * 0.34f, alpha = 205)
        var pWhole = paintFor(wholeSp)
        var pFrac = paintFor(wholeSp * 0.50f, alpha = 225)
        var totalW = pPrefix.measureText(prefix) + pWhole.measureText(whole) + pFrac.measureText(frac)
        if (totalW > maxWidthPx && totalW > 0f) {
            scale = (maxWidthPx / totalW).coerceIn(0.55f, 1f)
            pPrefix = paintFor(wholeSp * 0.34f, alpha = 205)
            pWhole = paintFor(wholeSp)
            pFrac = paintFor(wholeSp * 0.50f, alpha = 225)
            totalW = pPrefix.measureText(prefix) + pWhole.measureText(whole) + pFrac.measureText(frac)
        }

        val fm = pWhole.fontMetrics
        val padX = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 2f, dm)
        val w = ceil(totalW + padX * 2f).toInt().coerceAtLeast(1)
        val h = ceil(fm.descent - fm.ascent).toInt().coerceAtLeast(1)
        val baseline = -fm.ascent

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        var x = padX
        canvas.drawText(prefix, x, baseline, pPrefix)
        x += pPrefix.measureText(prefix)
        canvas.drawText(whole, x, baseline, pWhole)
        x += pWhole.measureText(whole)
        canvas.drawText(frac, x, baseline, pFrac)
        return bmp
    }
}
