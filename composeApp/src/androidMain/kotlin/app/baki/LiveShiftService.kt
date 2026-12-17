package app.baki

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput as CompatRemoteInput
import androidx.core.content.ContextCompat

/**
 * Foreground service for an in-progress shift: a live chronometer in the shade with
 * Payout and End actions that deep-link back into the app.
 */
class LiveShiftService : Service() {

    companion object {
        private const val CHANNEL = "live_shift_v2"
        const val NOTIF_ID = 4211
        const val EXTRA_START = "start"
        const val EXTRA_TOTAL = "total"

        fun update(ctx: Context, startMs: Long, totalCents: Long) {
            val i = Intent(ctx, LiveShiftService::class.java)
                .putExtra(EXTRA_START, startMs)
                .putExtra(EXTRA_TOTAL, totalCents)
            try {
                ContextCompat.startForegroundService(ctx, i)
            } catch (e: Exception) {
                // Android 12+ blocks starting a FGS from the background; the in-app card still works
            }
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, LiveShiftService::class.java))
        }
    }

    private val refreshHandler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            val live = runCatching { loadLive() }.getOrNull() ?: return
            runCatching { startForeground(NOTIF_ID, build(live.start, liveTotalCents(live))) }
            refreshHandler.postDelayed(this, 15_000L)
        }
    }

    private fun startRefresh() {
        refreshHandler.removeCallbacks(refresh)
        refreshHandler.postDelayed(refresh, 15_000L)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // START_STICKY restarts the service with a null intent after the process is killed: rebuild
        // the notification from the stored shift instead of showing 00:00 / RM 0.00
        val stored = if (intent == null) runCatching { loadLive() }.getOrNull() else null
        if (intent == null && stored == null) { stopSelf(); return START_NOT_STICKY }
        val start = intent?.getLongExtra(EXTRA_START, 0L) ?: stored?.start ?: 0L
        val total = intent?.getLongExtra(EXTRA_TOTAL, 0L) ?: stored?.let { liveTotalCents(it) } ?: 0L
        ensureChannel()
        // a location-typed FGS needs the permission at this moment, or the start is refused
        runCatching { startForeground(NOTIF_ID, build(start, total)) }
        startRefresh()
        if (DistanceTracker.hasPermission(this)) {
            DistanceTracker.start(this)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        refreshHandler.removeCallbacks(refresh)
        DistanceTracker.stop()
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            // IMPORTANCE_DEFAULT (silent) allows Android 16/17 promoted Live Update chips.
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Live shift", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "The clock, earnings, and break-even progress for a shift in progress"
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                },
            )
        }
    }

    private fun inlinePayoutPendingIntent(): PendingIntent {
        val i = Intent(this, WidgetActions::class.java).apply {
            action = WidgetActions.ACTION_ADD_PAYOUT
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(this, WidgetActions.ACTION_ADD_PAYOUT.hashCode(), i, flags)
    }

    private fun togglePausePendingIntent(): PendingIntent {
        val i = Intent(this, WidgetActions::class.java).apply {
            action = WidgetActions.ACTION_TOGGLE_PAUSE
        }
        return PendingIntent.getBroadcast(
            this,
            WidgetActions.ACTION_TOGGLE_PAUSE.hashCode(),
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun action(action: String): PendingIntent {
        val i = Intent(this, MainActivity::class.java).apply {
            this.action = action
            putExtra("scheme.action", action)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this, action.hashCode(), i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun build(startMs: Long, totalCents: Long): Notification {
        val open = action("open")
        val live = runCatching { loadLive() }.getOrNull()
        val paused = live?.let { isPaused(it) } ?: false
        val summary = runCatching { loadWidgetSummary() }.getOrNull()
        val now = nowMillis()
        val metrics = live?.let { liveMetricsFromSummary(summary, it, now) }
        val detail = live?.let { liveNotificationLineFromSummary(summary, it, now) }
            ?: "since ${startClock(startMs)} — tap to open Baki"
        val chronoBase = live?.let { now - liveWorkedMs(it, now) } ?: startMs
        val progressPct = metrics?.combinedPct ?: 0
        val title = "RM ${rmCompact(totalCents)} · ${if (paused) "On break" else "Live shift"}"
        val subText = when {
            metrics?.coverRemMin != null && metrics.coverRemMin <= 30 ->
                "Cover renews in ${metrics.coverRemMin}m"
            metrics?.targetHit == true ->
                "Goal hit · RM ${rmCompact(metrics.netCents)} net"
            metrics?.breakEvenCovered == true ->
                "Break-even ✓ · Goal ${metrics.stage2Pct}%"
            metrics != null ->
                "Break-even ${metrics.breakEvenPct}%"
            else -> "Live shift"
        }
        val shortChip = when {
            metrics?.coverRemMin != null && metrics.coverRemMin <= 15 -> "Cover ${metrics.coverRemMin}m"
            else -> "RM ${rmCompact(totalCents)}"
        }

        // Android 16/17 (API 36+): promoted Live Update status-bar chip + 2-stage progress style
        // (Segment 1 = Break-even [0..50], Segment 2 = Daily take-home target [50..100]).
        if (Build.VERSION.SDK_INT >= 36) {
            val promoted = runCatching {
                val progressStyle = Notification.ProgressStyle()
                    .setProgress(progressPct)
                    .setStyledByProgress(true)
                    .setProgressSegments(
                        listOf(
                            Notification.ProgressStyle.Segment(50).setColor(getColor(android.R.color.system_accent3_400)),
                            Notification.ProgressStyle.Segment(50).setColor(getColor(android.R.color.system_accent1_400)),
                        ),
                    )
                val b = Notification.Builder(this, CHANNEL)
                    .setSmallIcon(R.drawable.ic_widget_play)
                    .setContentTitle(title)
                    .setContentText(detail)
                    .setSubText(subText)
                    .setShortCriticalText(shortChip)
                    .setStyle(progressStyle)
                    .setWhen(chronoBase)
                    .setUsesChronometer(!paused)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setRequestPromotedOngoing(true)
                    .setCategory(Notification.CATEGORY_STOPWATCH)
                    .setContentIntent(open)
                    .setColor(getColor(android.R.color.system_accent1_400))
                    .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                    .addAction(
                        Notification.Action.Builder(null, "+ Fare", inlinePayoutPendingIntent())
                            .addRemoteInput(
                                RemoteInput.Builder(WidgetActions.KEY_PAYOUT_AMOUNT)
                                    .setLabel("Fare RM (e.g. 18.50)")
                                    .build(),
                            )
                            .setAllowGeneratedReplies(false)
                            .build(),
                    )
                    .addAction(Notification.Action.Builder(null, if (paused) "Resume" else "Pause", togglePausePendingIntent()).build())
                    .addAction(Notification.Action.Builder(null, "+ Expense", action("quick_add")).build())
                b.build()
            }.getOrNull()
            if (promoted != null) return promoted
        }

        val compatInlineFare = NotificationCompat.Action.Builder(0, "+ Fare", inlinePayoutPendingIntent())
            .addRemoteInput(
                CompatRemoteInput.Builder(WidgetActions.KEY_PAYOUT_AMOUNT)
                    .setLabel("Fare RM (e.g. 18.50)")
                    .build(),
            )
            .setAllowGeneratedReplies(false)
            .build()

        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_widget_play)
            .setContentTitle(title)
            .setContentText(detail)
            .setSubText(subText)
            .setProgress(100, progressPct, false)
            .setWhen(chronoBase)
            .setUsesChronometer(!paused)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            // Android renders at most 3 actions; tapping the notification opens the live card / wrap-up.
            .addAction(compatInlineFare)
            .addAction(0, if (paused) "Resume" else "Pause", togglePausePendingIntent())
            .addAction(0, "+ Expense", action("quick_add"))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (Build.VERSION.SDK_INT >= 31) {
            runCatching { builder.setColor(getColor(android.R.color.system_accent1_400)) }
        }
        return builder.build()
    }
}
