package app.baki

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews

/**
 * Pixel Weather-style 2x2 sculptural pebble widget showing Today's Take with a one-tap + Log pill.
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
            val dark = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            views.setImageViewResource(
                R.id.pebble_bg,
                if (dark) R.drawable.widget_pebble_dark else R.drawable.widget_pebble_light,
            )
            views.setInt(
                R.id.pebble_add,
                "setBackgroundResource",
                if (dark) R.drawable.widget_pill_accent_dark else R.drawable.widget_pill_accent_light,
            )

            val heroInk = if (Build.VERSION.SDK_INT >= 31) {
                ctx.getColor(if (dark) android.R.color.system_accent1_200 else android.R.color.system_accent1_800)
            } else {
                ctx.getColor(if (dark) R.color.widget_ink_dark else R.color.widget_ink_light)
            }
            val mutedInk = if (Build.VERSION.SDK_INT >= 31) {
                ctx.getColor(if (dark) android.R.color.system_neutral1_200 else android.R.color.system_neutral1_700)
            } else {
                ctx.getColor(if (dark) R.color.widget_muted_dark else R.color.widget_muted_light)
            }
            val onAccent = if (Build.VERSION.SDK_INT >= 31) {
                ctx.getColor(if (dark) android.R.color.system_accent1_900 else android.R.color.system_neutral1_50)
            } else {
                ctx.getColor(if (dark) R.color.widget_ink_light else R.color.widget_ink_dark)
            }

            views.setTextColor(R.id.pebble_label, mutedInk)
            views.setTextColor(R.id.pebble_amount, heroInk)
            views.setTextColor(R.id.pebble_sub, mutedInk)
            views.setTextColor(R.id.pebble_add, onAccent)

            val today = todayIso()
            val summary = loadWidgetSummary() ?: runCatching { buildWidgetSummary(loadLocal(), today) }.getOrNull()
            val isToday = summary != null && summary.date == today
            val net = if (isToday) summary!!.todayNetCents else 0L
            val entries = if (isToday) summary!!.todayEntries else 0
            val shifts = if (isToday) summary!!.todayShifts else 0

            views.setTextViewText(R.id.pebble_label, "Today")
            views.setTextViewText(R.id.pebble_amount, "RM ${rmCompact(net)}")
            views.setTextViewText(
                R.id.pebble_sub,
                when {
                    shifts > 0 -> "$shifts ${if (shifts == 1) "shift" else "shifts"} · $entries lines"
                    entries > 0 -> "$entries ${if (entries == 1) "entry" else "entries"}"
                    else -> "Clean slate"
                },
            )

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
