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
 * Pixel Battery-style 4x1 Money Bar widget:
 * Left capsule: Safe to spend · Right capsule: Food cap left · Circular + Quick Log pill.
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
            views.setTextViewText(R.id.widget_sub, "RM —")
            views.setViewVisibility(R.id.widget_food_bar, android.view.View.GONE)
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

        private fun build(ctx: Context): RemoteViews {
            AppCtx.attach(ctx)
            val views = RemoteViews(ctx.packageName, R.layout.baki_widget)
            val dark = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val innerBg = if (dark) R.drawable.widget_inner_dark else R.drawable.widget_inner_light
            views.setInt(R.id.widget_root, "setBackgroundResource", if (dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light)
            views.setInt(R.id.widget_left_cell, "setBackgroundResource", innerBg)
            views.setInt(R.id.widget_right_cell, "setBackgroundResource", innerBg)
            views.setInt(
                R.id.widget_action,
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

            views.setTextColor(R.id.widget_label, mutedInk)
            views.setTextColor(R.id.widget_amount, heroInk)
            views.setTextColor(R.id.widget_sub_label, mutedInk)
            views.setTextColor(R.id.widget_sub, heroInk)
            views.setTextColor(R.id.widget_action_text, onAccent)

            val today = todayIso()
            val summary = loadWidgetSummary() ?: runCatching { buildWidgetSummary(loadLocal(), today) }.getOrNull()
            val safeCents = summary?.safeToSpendCents ?: 0L
            val foodLeft = if (summary != null && summary.date == today) summary.foodLeftCents else summary?.foodCapCents ?: 0L
            val foodCap = summary?.foodCapCents ?: 0L

            views.setTextViewText(R.id.widget_label, "Safe to spend")
            views.setTextViewText(R.id.widget_amount, "RM ${rmCompact(safeCents)}")
            views.setTextViewText(R.id.widget_sub_label, if (foodCap > 0L) "Food left" else "Today")
            views.setTextViewText(
                R.id.widget_sub,
                if (foodCap > 0L) "RM ${rmCompact(foodLeft)}" else "RM ${rmCompact(summary?.todayNetCents ?: 0L)}",
            )
            if (foodCap > 0L) {
                views.setViewVisibility(R.id.widget_food_bar, android.view.View.VISIBLE)
                views.setProgressBar(R.id.widget_food_bar, 100, foodCapRemainingPct(foodLeft, foodCap), false)
            } else {
                views.setViewVisibility(R.id.widget_food_bar, android.view.View.GONE)
            }

            val open = openPending(ctx)
            views.setOnClickPendingIntent(R.id.widget_root, open)
            views.setOnClickPendingIntent(R.id.widget_left_cell, open)
            views.setOnClickPendingIntent(R.id.widget_right_cell, open)
            views.setOnClickPendingIntent(R.id.widget_action, quickAddPending(ctx))
            return views
        }
    }

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> runCatching { mgr.updateAppWidget(id, safeBuild(ctx)) } }
    }
}
