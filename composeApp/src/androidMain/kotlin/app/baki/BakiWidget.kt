package app.baki

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * Home-screen widget: today's kept amount, read straight from the same store.json the app uses.
 * Tapping opens the app.
 */
class BakiWidget : AppWidgetProvider() {

    companion object {
        fun refresh(ctx: Context) {
            AppCtx.attach(ctx)
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, BakiWidget::class.java))
            if (ids.isEmpty()) return
            ids.forEach { id -> runCatching { mgr.updateAppWidget(id, safeBuild(ctx)) } }
        }

        private fun safeBuild(ctx: Context): RemoteViews =
            runCatching { build(ctx) }.getOrElse { fallback(ctx) }

        private fun fallback(ctx: Context): RemoteViews {
            val views = RemoteViews(ctx.packageName, R.layout.baki_widget)
            views.setTextViewText(R.id.widget_amount, "RM —")
            views.setTextViewText(R.id.widget_sub, "Tap to open Baki")
            val open = Intent(ctx, MainActivity::class.java)
            val pending = PendingIntent.getActivity(
                ctx, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_amount, pending)
            views.setOnClickPendingIntent(R.id.widget_label, pending)
            return views
        }

        private fun build(ctx: Context): RemoteViews {
            AppCtx.attach(ctx)
            val views = RemoteViews(ctx.packageName, R.layout.baki_widget)
            val today = todayIso()
            val summary = loadWidgetSummary()
            val (net, entryCount, shiftCount) = when {
                summary != null && summary.date == today ->
                    Triple(summary.todayNetCents, summary.todayEntries, summary.todayShifts)
                summary != null ->
                    // New calendar day before app opened today: today's totals start at zero
                    Triple(0L, 0, 0)
                else -> {
                    val totals = dayTotals(loadLocal(), today)
                    Triple(totals.net, totals.entryCount, totals.shiftCount)
                }
            }

            views.setTextViewText(R.id.widget_amount, "RM ${rm(net)}")
            views.setTextViewText(R.id.widget_sub, "$entryCount entries · $shiftCount shifts")

            val open = Intent(ctx, MainActivity::class.java)
            val pending = PendingIntent.getActivity(
                ctx, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_amount, pending)
            views.setOnClickPendingIntent(R.id.widget_label, pending)
            return views
        }
    }

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> runCatching { mgr.updateAppWidget(id, safeBuild(ctx)) } }
    }
}
