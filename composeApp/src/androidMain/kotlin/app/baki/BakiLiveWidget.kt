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
 * break-even status, earnings, rate, and direct-action Start/Pause/Cover controls that run
 * without opening the app.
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
                        SizeF(220f, 140f) to expanded,
                    ),
                )
            }
            val minH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) ?: 0
            return if (minH >= 132) buildSingle(ctx, R.layout.baki_live_widget_expanded, expanded = true) else compact
        }

        private fun fallback(ctx: Context): RemoteViews {
            val views = RemoteViews(ctx.packageName, R.layout.baki_live_widget)
            views.setTextViewText(R.id.live_label, "Baki shift")
            views.setTextViewText(R.id.live_idle, "Open Baki")
            views.setViewVisibility(R.id.live_clock, View.GONE)
            views.setViewVisibility(R.id.live_money, View.GONE)
            views.setViewVisibility(R.id.live_cover_btn, View.GONE)
            views.setViewVisibility(R.id.live_toggle, View.GONE)
            views.setViewVisibility(R.id.live_idle, View.VISIBLE)
            views.setOnClickPendingIntent(R.id.live_root, openApp(ctx))
            return views
        }

        private fun bindCoverButton(ctx: Context, views: RemoteViews, paidUntilMs: Long?, nowMs: Long, expanded: Boolean) {
            views.setViewVisibility(R.id.live_cover_btn, View.VISIBLE)
            val remaining = formatCoverRemaining(paidUntilMs, nowMs, compact = !expanded)
            if (remaining != null) {
                views.setTextViewText(R.id.live_cover_btn, if (expanded) "Cover · $remaining" else remaining)
                views.setOnClickPendingIntent(R.id.live_cover_btn, quickAction(ctx, "adjust_cover", 6))
            } else {
                views.setTextViewText(R.id.live_cover_btn, if (expanded) "Cover now" else "Cover")
                views.setOnClickPendingIntent(R.id.live_cover_btn, broadcastAction(ctx, WidgetActions.ACTION_MARK_COVER, 5))
            }
        }

        private fun buildSingle(ctx: Context, layoutRes: Int, expanded: Boolean): RemoteViews {
            AppCtx.attach(ctx)
            val views = RemoteViews(ctx.packageName, layoutRes)
            val live = loadLive()
            val nowMs = nowMillis()
            val summary = runCatching { loadWidgetSummary() }.getOrNull()

            bindCoverButton(ctx, views, summary?.paidUntilMs, nowMs, expanded)

            if (live == null) {
                views.setTextViewText(R.id.live_label, "BAKI SHIFT")
                views.setViewVisibility(R.id.live_clock, View.GONE)
                views.setViewVisibility(R.id.live_idle, View.VISIBLE)
                views.setTextViewText(R.id.live_idle, if (expanded) "Ready to drive" else "Start shift")
                views.setProgressBar(R.id.live_progress, 100, 0, false)
                views.setViewVisibility(R.id.live_toggle, View.VISIBLE)
                views.setImageViewResource(R.id.live_toggle, R.drawable.ic_widget_play)
                if (expanded) {
                    views.setTextViewText(R.id.live_breakeven_pill, "Offline")
                    views.setViewVisibility(R.id.live_earned_img, View.GONE)
                    views.setViewVisibility(R.id.live_earned_big, View.VISIBLE)
                    views.setTextViewText(R.id.live_earned_big, "Start live shift")
                    views.setViewVisibility(R.id.live_money, View.VISIBLE)
                    val todayHint = if (summary != null && summary.date == todayIso() && summary.todayNetCents != 0L) {
                        val sign = if (summary.todayNetCents < 0L) "−" else ""
                        "Today ${sign}RM ${rmCompact(kotlin.math.abs(summary.todayNetCents))} · tap play"
                    } else {
                        "Tap play to track time, GPS & break-even"
                    }
                    views.setTextViewText(R.id.live_money, todayHint)
                    views.setTextViewText(R.id.live_payout_btn, "+ Log")
                    views.setOnClickPendingIntent(R.id.live_payout_btn, quickAction(ctx, "quick_add", 3))
                } else {
                    val idleHint = if (summary != null && summary.date == todayIso() && summary.todayNetCents != 0L) {
                        val sign = if (summary.todayNetCents < 0L) "−" else ""
                        "Today ${sign}RM ${rmCompact(kotlin.math.abs(summary.todayNetCents))}"
                    } else {
                        "Tap play to start"
                    }
                    views.setViewVisibility(R.id.live_money, View.VISIBLE)
                    views.setTextViewText(R.id.live_money, idleHint)
                }
                views.setOnClickPendingIntent(R.id.live_root, openApp(ctx))
                // Play runs directly in WidgetActions without launching the app.
                views.setOnClickPendingIntent(R.id.live_toggle, broadcastAction(ctx, WidgetActions.ACTION_START_SHIFT, 4))
                return views
            }

            views.setViewVisibility(R.id.live_idle, View.GONE)
            views.setViewVisibility(R.id.live_money, View.VISIBLE)
            views.setViewVisibility(R.id.live_clock, View.VISIBLE)
            views.setViewVisibility(R.id.live_toggle, View.VISIBLE)

            val metrics = liveMetricsFromSummary(summary, live, nowMs)
            val progressPct = metrics.combinedPct
            views.setProgressBar(R.id.live_progress, 100, progressPct, false)

            val base = android.os.SystemClock.elapsedRealtime() - metrics.workedMs
            views.setChronometer(R.id.live_clock, base, null, !isPaused(live))
            views.setTextViewText(R.id.live_label, if (isPaused(live)) "ON BREAK" else "LIVE SHIFT")

            val total = metrics.earnedCents
            val netRate = metrics.netPerHour

            if (expanded) {
                views.setTextViewText(
                    R.id.live_breakeven_pill,
                    when {
                        metrics.coverRemMin != null && metrics.coverRemMin <= 30 -> "Cover ${metrics.coverRemMin}m"
                        metrics.targetHit -> "Goal hit ✓"
                        metrics.breakEvenCovered -> "Goal ${metrics.stage2Pct}%"
                        else -> "Break-even ${metrics.breakEvenPct}%"
                    },
                )
                val earnedBmp = runCatching {
                    WidgetTypography.renderHeroAmount(ctx, total, wholeSp = 24f, maxWidthDp = 156f)
                }.getOrNull()
                if (earnedBmp != null) {
                    views.setImageViewBitmap(R.id.live_earned_img, earnedBmp)
                    views.setViewVisibility(R.id.live_earned_img, View.VISIBLE)
                    views.setViewVisibility(R.id.live_earned_big, View.GONE)
                } else {
                    views.setViewVisibility(R.id.live_earned_img, View.GONE)
                    views.setViewVisibility(R.id.live_earned_big, View.VISIBLE)
                    views.setTextViewText(R.id.live_earned_big, "RM ${rmCompact(total)}")
                }
                views.setTextViewText(
                    R.id.live_money,
                    buildString {
                        if (netRate != null) append("RM ${"%.2f".format(netRate)}/h net")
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
                        if (netRate != null) append(" · RM ${"%.1f".format(netRate)}/h")
                        append(if (isPaused(live)) " · paused" else " · ${progressPct}%")
                    },
                )
            }

            views.setImageViewResource(
                R.id.live_toggle,
                if (isPaused(live)) R.drawable.ic_widget_play else R.drawable.ic_widget_pause,
            )
            views.setOnClickPendingIntent(R.id.live_root, openApp(ctx))
            views.setOnClickPendingIntent(R.id.live_toggle, broadcastAction(ctx, WidgetActions.ACTION_TOGGLE_PAUSE, 1))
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

        private fun broadcastAction(ctx: Context, action: String, reqCode: Int): PendingIntent {
            val i = Intent(ctx, WidgetActions::class.java).setAction(action)
            return PendingIntent.getBroadcast(
                ctx, reqCode, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
