package app.baki

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * Pixel Screen-Time-style 4x2 Daily Pulse widget:
 * Safe to spend headline, Today's take pill, and 3 bottom capsules (Food left, Next due, + Log).
 * Light/Dark and Material You colors resolve natively via resource qualifiers.
 */
class BakiPulseWidget : AppWidgetProvider() {

    companion object {
        fun refresh(ctx: Context) {
            AppCtx.attach(ctx)
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, BakiPulseWidget::class.java))
            if (ids.isEmpty()) return
            ids.forEach { id -> runCatching { mgr.updateAppWidget(id, safeBuild(ctx)) } }
        }

        private fun safeBuild(ctx: Context): RemoteViews =
            runCatching { build(ctx) }.getOrElse { RemoteViews(ctx.packageName, R.layout.baki_pulse_widget) }

        private fun build(ctx: Context): RemoteViews {
            AppCtx.attach(ctx)
            val views = RemoteViews(ctx.packageName, R.layout.baki_pulse_widget)

            val today = todayIso()
            val summary = loadWidgetSummary() ?: runCatching { buildWidgetSummary(loadLocal(), today) }.getOrNull()
            val isToday = summary != null && summary.date == today
            val todayNet = if (isToday) summary!!.todayNetCents else 0L
            val safeCents = summary?.safeToSpendCents ?: 0L
            val foodCap = summary?.foodCapCents ?: 0L
            val foodLeft = if (isToday) summary!!.foodLeftCents else foodCap
            val nextBillName = summary?.nextObligationName ?: ""
            val nextBillCents = summary?.nextObligationCents ?: 0L
            val nextBillDue = summary?.nextObligationDue ?: ""

            views.setTextViewText(R.id.pulse_safe, "RM ${rmCompact(safeCents)}")
            views.setTextViewText(R.id.pulse_today_pill, "Today RM ${rmCompact(todayNet)}")
            views.setTextViewText(R.id.pulse_food_val, if (foodCap > 0L) "RM ${rmCompact(foodLeft)}" else "No cap")
            if (nextBillName.isNotBlank()) {
                views.setTextViewText(
                    R.id.pulse_bill_label,
                    if (nextBillDue.isNotBlank()) "$nextBillName · $nextBillDue" else nextBillName,
                )
                views.setTextViewText(R.id.pulse_bill_val, "RM ${rmCompact(nextBillCents)}")
            } else {
                views.setTextViewText(R.id.pulse_bill_label, "Next due")
                views.setTextViewText(R.id.pulse_bill_val, "All clear")
            }

            val open = PendingIntent.getActivity(
                ctx,
                30,
                Intent(ctx, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val quickAdd = PendingIntent.getActivity(
                ctx,
                31,
                Intent(ctx, MainActivity::class.java).apply {
                    action = "quick_add"
                    putExtra("scheme.action", "quick_add")
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.pulse_root, open)
            views.setOnClickPendingIntent(R.id.pulse_log_btn, quickAdd)
            return views
        }
    }

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> runCatching { mgr.updateAppWidget(id, safeBuild(ctx)) } }
    }
}
