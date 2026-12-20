package app.baki

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * Pixel Weather-style 2x2 sculptural pebble widget showing Today's Take with a one-tap + Log pill.
 * Colors and pebble silhouette resolve natively via values(-night)(-v31)/widget_colors.xml.
 */
class BakiPebbleWidget : AppWidgetProvider() {

    companion object {
        fun refresh(ctx: Context) {
            AppCtx.attach(ctx)
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, BakiPebbleWidget::class.java))
            if (ids.isEmpty()) return
            ids.forEach { id -> runCatching { mgr.updateAppWidget(id, safeBuild(ctx)) } }
        }

        private fun safeBuild(ctx: Context): RemoteViews =
            runCatching { build(ctx) }.getOrElse { RemoteViews(ctx.packageName, R.layout.baki_pebble_widget) }

        private fun build(ctx: Context): RemoteViews {
            AppCtx.attach(ctx)
            val views = RemoteViews(ctx.packageName, R.layout.baki_pebble_widget)

            val today = todayIso()
            val summary = loadWidgetSummary() ?: runCatching { buildWidgetSummary(loadLocal(), today) }.getOrNull()
            val isToday = summary != null && summary.date == today
            val net = if (isToday) summary!!.todayNetCents else 0L

            views.setTextViewText(R.id.pebble_label, "Today")
            val bmp = runCatching {
                WidgetTypography.renderHeroAmount(ctx, net, wholeSp = 36f, maxWidthDp = 148f)
            }.getOrNull()
            if (bmp != null) {
                views.setImageViewBitmap(R.id.pebble_amount_img, bmp)
                views.setViewVisibility(R.id.pebble_amount_img, android.view.View.VISIBLE)
                views.setViewVisibility(R.id.pebble_amount, android.view.View.GONE)
            } else {
                views.setTextViewText(R.id.pebble_amount, "RM ${rmCompact(net)}")
                views.setViewVisibility(R.id.pebble_amount_img, android.view.View.GONE)
                views.setViewVisibility(R.id.pebble_amount, android.view.View.VISIBLE)
            }

            val open = PendingIntent.getActivity(
                ctx,
                20,
                Intent(ctx, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val quickAdd = PendingIntent.getActivity(
                ctx,
                21,
                Intent(ctx, MainActivity::class.java).apply {
                    action = "quick_add"
                    putExtra("scheme.action", "quick_add")
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.pebble_root, open)
            views.setOnClickPendingIntent(R.id.pebble_add, quickAdd)
            return views
        }
    }

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> runCatching { mgr.updateAppWidget(id, safeBuild(ctx)) } }
    }
}
