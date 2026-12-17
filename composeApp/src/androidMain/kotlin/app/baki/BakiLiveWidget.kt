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
 * The shift in progress, on the home screen.
 *
 * Uses native Light/Dark & Material You resource qualifiers (auto-updates on system theme toggle)
 * and Android 12+ responsive RemoteViews so 4x1 stays zero-clip while 4x2..8x2 expand with
 * break-even status, earnings, rate, and + Payout / Pause controls.
 */
class BakiLiveWidget : AppWidgetProvider() {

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
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, BakiLiveWidget::class.java))
            if (ids.isEmpty()) return
            ids.forEach { id -> runCatching { mgr.updateAppWidget(id, safeBuild(ctx, mgr.getAppWidgetOptions(id))) } }
        }

        private fun safeBuild(ctx: Context, options: Bundle? = null): RemoteViews =
            runCatching { buildResponsive(ctx, options) }.getOrElse { fallback(ctx) }

        private fun buildResponsive(ctx: Context, options: Bundle?): RemoteViews {
            val compact = buildSingle(ctx, R.layout.baki_live_widget, expanded = false)
            if (Build.VERSION.SDK_INT >= 31) {
                val expanded = buildSingle(ctx, R.layout.baki_live_widget_expanded, expanded = true)
                return RemoteViews(
                    mapOf(
                        SizeF(220f, 56f) to compact,
                        SizeF(220f, 118f) to expanded,
                    ),
                )
            }
            val minH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) ?: 0
            return if (minH >= 110) buildSingle(ctx, R.layout.baki_live_widget_expanded, expanded = true) else compact
        }

        private fun fallback(ctx: Context): RemoteViews {
            val views = RemoteViews(ctx.packageName, R.layout.baki_live_widget)
            views.setTextViewText(R.id.live_label, "Baki shift")
            views.setTextViewText(R.id.live_idle, "Open Baki")
            views.setViewVisibility(R.id.live_clock, View.GONE)
            views.setViewVisibility(R.id.live_money, View.GONE)
            views.setViewVisibility(R.id.live_toggle, View.GONE)
            views.setViewVisibility(R.id.live_idle, View.VISIBLE)
            views.setOnClickPendingIntent(R.id.live_root, openApp(ctx))
            return views
        }

        private fun buildSingle(ctx: Context, layoutRes: Int, expanded: Boolean): RemoteViews {
            AppCtx.attach(ctx)
            val views = RemoteViews(ctx.packageName, layoutRes)
            val live = loadLive()

            if (live == null) {
                views.setTextViewText(R.id.live_label, "Baki shift")
                views.setViewVisibility(R.id.live_clock, View.GONE)
                views.setViewVisibility(R.id.live_idle, View.VISIBLE)
                views.setTextViewText(R.id.live_idle, if (expanded) "Ready to drive" else "Start a shift")
                views.setProgressBar(R.id.live_progress, 100, 0, false)
                views.setViewVisibility(R.id.live_toggle, View.VISIBLE)
                views.setImageViewResource(R.id.live_toggle, R.drawable.ic_widget_play)
                if (expanded) {
                    views.setTextViewText(R.id.live_breakeven_pill, "Offline")
                    views.setTextViewText(R.id.live_earned_big, "Start live shift")
                    views.setViewVisibility(R.id.live_money, View.VISIBLE)
                    views.setTextViewText(R.id.live_money, "Tap to track time, GPS & break-even")
                    views.setTextViewText(R.id.live_payout_btn, "+ Log")
                    views.setOnClickPendingIntent(R.id.live_payout_btn, quickAction(ctx, "quick_add", 3))
                } else {
                    val summary = runCatching { loadWidgetSummary() }.getOrNull()
                    val idleHint = if (summary != null && summary.date == todayIso() && summary.todayNetCents != 0L) {
                        val sign = if (summary.todayNetCents < 0L) "−" else ""
                        "Today ${sign}RM ${rmCompact(kotlin.math.abs(summary.todayNetCents))} · tap play"
                    } else {
                        "Tap play to track time & GPS"
                    }
                    views.setViewVisibility(R.id.live_money, View.VISIBLE)
                    views.setTextViewText(R.id.live_money, idleHint)
                }
                val startIntent = quickAction(ctx, "start_shift", 4)
                views.setOnClickPendingIntent(R.id.live_root, openApp(ctx))
                views.setOnClickPendingIntent(R.id.live_toggle, startIntent)
                return views
            }

            views.setViewVisibility(R.id.live_idle, View.GONE)
            views.setViewVisibility(R.id.live_money, View.VISIBLE)
            views.setViewVisibility(R.id.live_clock, View.VISIBLE)
            views.setViewVisibility(R.id.live_toggle, View.VISIBLE)

            val be = runCatching { liveBreakEven(loadLocal(), live, nowMillis()) }.getOrNull()
            val progressPct = when {
                be == null -> 0
                be.costs <= 0.01 -> if (be.earned > 0.0) 100 else 0
                else -> ((be.earned / be.costs) * 100.0).toInt().coerceIn(0, 100)
            }
            views.setProgressBar(R.id.live_progress, 100, progressPct, false)

            val base = android.os.SystemClock.elapsedRealtime() - liveWorkedMs(live)
            views.setChronometer(R.id.live_clock, base, null, !isPaused(live))
            views.setTextViewText(R.id.live_label, if (isPaused(live)) "ON BREAK" else "LIVE SHIFT")

            val total = liveTotalCents(live)
            val elapsed = liveWorkedMs(live) / 3_600_000.0
            val rate = if (elapsed > 0.05) total / 100.0 / elapsed else 0.0

            if (expanded) {
                views.setTextViewText(
                    R.id.live_breakeven_pill,
                    if (progressPct >= 100) "Covered" else "Break-even $progressPct%",
                )
                views.setTextViewText(R.id.live_earned_big, "RM ${rmCompact(total)}")
                views.setTextViewText(
                    R.id.live_money,
                    buildString {
                        if (rate > 0) append("RM ${"%.2f".format(rate)}/hr")
                        if (isNotEmpty()) append(" · ")
                        append(if (isPaused(live)) "paused" else "since ${startClock(live.start)}")
                    },
                )
                views.setTextViewText(R.id.live_payout_btn, "+ Payout")
                views.setOnClickPendingIntent(R.id.live_payout_btn, quickAction(ctx, "payout", 2))
            } else {
                views.setTextViewText(
                    R.id.live_money,
                    buildString {
                        append("RM ${rmCompact(total)}")
                        if (rate > 0) append(" · RM ${"%.1f".format(rate)}/h")
                        append(if (isPaused(live)) " · paused" else " · ${progressPct}%")
                    },
                )
            }

            views.setImageViewResource(
                R.id.live_toggle,
                if (isPaused(live)) R.drawable.ic_widget_play else R.drawable.ic_widget_pause,
            )
            views.setOnClickPendingIntent(R.id.live_root, openApp(ctx))
            views.setOnClickPendingIntent(R.id.live_toggle, togglePause(ctx))
            return views
        }

        private fun openApp(ctx: Context): PendingIntent {
            val i = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                ctx, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun quickAction(ctx: Context, action: String, reqCode: Int): PendingIntent {
            val i = Intent(ctx, MainActivity::class.java).apply {
                this.action = action
                putExtra("scheme.action", action)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                ctx, reqCode, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun togglePause(ctx: Context): PendingIntent {
            val i = Intent(ctx, WidgetActions::class.java).setAction(WidgetActions.ACTION_TOGGLE_PAUSE)
            return PendingIntent.getBroadcast(
                ctx, 1, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
