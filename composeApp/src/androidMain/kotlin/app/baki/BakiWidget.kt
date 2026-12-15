package app.baki

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews

/**
 * Pixel Battery-style responsive Money Bar widget:
 * - Compact 4x1: Safe to spend · Food left + fill bar · + Quick Log pill
 * - Expanded 4x2..8x2: Safe to spend headline + 3 capsules (Food left + bar, Today's take, Grab cover)
 *
 * Light/Dark and Material You colors resolve natively via values(-night)(-v31)/widget_colors.xml.
 */
class BakiWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        AppCtx.attach(ctx)
        ids.forEach { id -> runCatching { mgr.updateAppWidget(id, safeBuild(ctx, mgr.getAppWidgetOptions(id))) } }
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        AppCtx.attach(ctx)
        runCatching { mgr.updateAppWidget(appWidgetId, safeBuild(ctx, newOptions)) }
    }

    companion object {
        fun refresh(ctx: Context) {
            AppCtx.attach(ctx)
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, BakiWidget::class.java))
            if (ids.isEmpty()) return
            ids.forEach { id -> runCatching { mgr.updateAppWidget(id, safeBuild(ctx, mgr.getAppWidgetOptions(id))) } }
        }

        private fun safeBuild(ctx: Context, options: Bundle? = null): RemoteViews =
            runCatching { buildResponsive(ctx, options) }.getOrElse { fallback(ctx) }

        private fun buildResponsive(ctx: Context, options: Bundle?): RemoteViews {
            val compact = buildSingle(ctx, R.layout.baki_widget, expanded = false)
            if (Build.VERSION.SDK_INT >= 31) {
                val expanded = buildSingle(ctx, R.layout.baki_widget_expanded, expanded = true)
                return RemoteViews(
                    mapOf(
                        SizeF(220f, 56f) to compact,
                        SizeF(220f, 118f) to expanded,
                    ),
                )
            }
            val minH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) ?: 0
            return if (minH >= 110) buildSingle(ctx, R.layout.baki_widget_expanded, expanded = true) else compact
        }

        private fun fallback(ctx: Context): RemoteViews {
            val views = RemoteViews(ctx.packageName, R.layout.baki_widget)
            views.setTextViewText(R.id.widget_amount, "RM —")
            views.setTextViewText(R.id.widget_sub, "RM —")
            views.setViewVisibility(R.id.widget_food_bar, View.GONE)
            views.setOnClickPendingIntent(R.id.widget_root, openPending(ctx))
            return views
        }

        private fun openPending(ctx: Context): PendingIntent {
            val open = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                ctx, 10, open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun quickAddPending(ctx: Context): PendingIntent {
            val quickAdd = Intent(ctx, MainActivity::class.java).apply {
                action = "quick_add"
                putExtra("scheme.action", "quick_add")
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                ctx, 11, quickAdd,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun buildSingle(ctx: Context, layoutRes: Int, expanded: Boolean): RemoteViews {
            AppCtx.attach(ctx)
            val views = RemoteViews(ctx.packageName, layoutRes)

            val today = todayIso()
            val summary = loadWidgetSummary() ?: runCatching { buildWidgetSummary(loadLocal(), today) }.getOrNull()
            val isToday = summary != null && summary.date == today
            val safeCents = summary?.safeToSpendCents ?: 0L
            val todayNet = if (isToday) summary!!.todayNetCents else 0L
            val foodCap = summary?.foodCapCents ?: 0L
            val foodLeft = if (isToday) summary!!.foodLeftCents else foodCap
            val now = nowMillis()
            val paidUntil = summary?.paidUntilMs?.takeIf { it > now }

            views.setTextViewText(R.id.widget_label, "Safe to spend")
            views.setTextViewText(R.id.widget_amount, "RM ${rmCompact(safeCents)}")
            views.setTextViewText(R.id.widget_sub_label, if (foodCap > 0L) "Food left" else "Today")
            views.setTextViewText(
                R.id.widget_sub,
                if (foodCap > 0L) "RM ${rmCompact(foodLeft)}" else "RM ${rmCompact(todayNet)}",
            )
            if (foodCap > 0L) {
                views.setViewVisibility(R.id.widget_food_bar, View.VISIBLE)
                views.setProgressBar(R.id.widget_food_bar, 100, foodCapRemainingPct(foodLeft, foodCap), false)
            } else {
                views.setViewVisibility(R.id.widget_food_bar, View.GONE)
            }

            if (expanded) {
                views.setTextViewText(R.id.widget_today_val, "RM ${rmCompact(todayNet)}")
                views.setTextViewText(
                    R.id.widget_cover_val,
                    paidUntil?.let { "Until ${clockOf(it)}" } ?: "Not active",
                )
            }

            val open = openPending(ctx)
            views.setOnClickPendingIntent(R.id.widget_root, open)
            views.setOnClickPendingIntent(R.id.widget_left_cell, open)
            views.setOnClickPendingIntent(R.id.widget_right_cell, open)
            views.setOnClickPendingIntent(R.id.widget_action, quickAddPending(ctx))
            return views
        }
    }
}
