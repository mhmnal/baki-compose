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
            val dark = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            views.setInt(
                R.id.widget_root,
                "setBackgroundResource",
                if (dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light,
            )
            views.setInt(
                R.id.widget_action,
                "setBackgroundResource",
                if (dark) R.drawable.widget_inner_dark else R.drawable.widget_inner_light,
            )
            val heroInk = if (android.os.Build.VERSION.SDK_INT >= 31) {
                ctx.getColor(if (dark) android.R.color.system_accent1_200 else android.R.color.system_accent1_800)
            } else {
                ctx.getColor(if (dark) R.color.widget_ink_dark else R.color.widget_ink_light)
            }
            val mutedInk = if (android.os.Build.VERSION.SDK_INT >= 31) {
                ctx.getColor(if (dark) android.R.color.system_neutral1_200 else android.R.color.system_neutral1_700)
            } else {
                ctx.getColor(if (dark) R.color.widget_muted_dark else R.color.widget_muted_light)
            }
            views.setTextViewText(R.id.widget_label, "Today's take")
            views.setTextColor(R.id.widget_label, mutedInk)
            views.setTextColor(R.id.widget_amount, heroInk)
            views.setTextColor(R.id.widget_sub, mutedInk)
            views.setTextColor(R.id.widget_action_text, heroInk)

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
            val quickAdd = Intent(ctx, MainActivity::class.java).apply {
                action = "quick_add"
                putExtra("scheme.action", "quick_add")
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val quickAddPending = PendingIntent.getActivity(
                ctx, 2, quickAdd,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            views.setOnClickPendingIntent(R.id.widget_amount, pending)
            views.setOnClickPendingIntent(R.id.widget_label, pending)
            views.setOnClickPendingIntent(R.id.widget_action, quickAddPending)
            return views
        }
    }

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> runCatching { mgr.updateAppWidget(id, safeBuild(ctx)) } }
    }
}
