package app.baki

import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Widget and notification actions run without opening the app. The receiver runs in the app
 * process (or starts it), attaches the same encrypted store the UI uses, mutates live.json or
 * coverAnchorMs, and refreshes the live notification, widgets, and any mounted BakiRepo immediately.
 */
class WidgetActions : BroadcastReceiver() {

    companion object {
        const val ACTION_START_SHIFT = "app.baki.widget.START_SHIFT"
        const val ACTION_TOGGLE_PAUSE = "app.baki.widget.TOGGLE_PAUSE"
        const val ACTION_MARK_COVER = "app.baki.widget.MARK_COVER"
        const val ACTION_ADD_PAYOUT = "app.baki.widget.ADD_PAYOUT"
        const val KEY_PAYOUT_AMOUNT = "payout_amount"
    }

    override fun onReceive(ctx: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_START_SHIFT -> startShift(ctx)
            ACTION_TOGGLE_PAUSE -> togglePause(ctx)
            ACTION_MARK_COVER -> markCoverNow(ctx)
            ACTION_ADD_PAYOUT -> addInlinePayout(ctx, intent)
        }
    }

    private fun startShift(ctx: Context) {
        AppCtx.attach(ctx)
        val now = nowMillis()
        val started = updateLive { cur ->
            cur ?: LiveShift(id = newId("r"), start = now)
        } ?: return
        ActiveRepoHolder.current?.refreshLiveFromDisk()
        PlatformEffects.haptic(Haptic.Confirm)
        PlatformEffects.liveChanged(started.start, liveTotalCents(started))
    }

    private fun togglePause(ctx: Context) {
        AppCtx.attach(ctx)
        val now = nowMillis()
        val next = updateLive { cur ->
            if (cur == null) return@updateLive null
            if (isPaused(cur)) {
                cur.copy(
                    pauses = cur.pauses.mapIndexed { i, p ->
                        if (i == cur.pauses.lastIndex && p.to == null) p.copy(to = now) else p
                    },
                )
            } else {
                cur.copy(pauses = cur.pauses + LivePause(from = now))
            }
        } ?: return
        ActiveRepoHolder.current?.refreshLiveFromDisk()
        PlatformEffects.haptic(Haptic.Tick)
        PlatformEffects.liveChanged(next.start, liveTotalCents(next))
    }

    private fun markCoverNow(ctx: Context) {
        AppCtx.attach(ctx)
        val now = nowMillis()
        // Flip the widget immediately so 1-tap Cover feels instant on the home screen.
        updateWidgetCoverPaidUntil(now + DAY_MS)
        PlatformEffects.haptic(Haptic.Confirm)
        BakiLiveWidget.refresh(ctx)
        BakiPebbleWidget.refresh(ctx)

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val active = ActiveRepoHolder.current
                if (active != null) {
                    active.setCoverAnchor(now)
                } else {
                    val transient = BakiRepo()
                    try {
                        transient.setCoverAnchor(now)
                    } finally {
                        transient.close()
                    }
                }
                BakiLiveWidget.refresh(ctx)
                BakiPebbleWidget.refresh(ctx)
            } catch (_: Throwable) {
                // Optimistic widget summary already updated; next app open reconciles cleanly.
            } finally {
                pending.finish()
            }
        }
    }

    private fun addInlinePayout(ctx: Context, intent: Intent) {
        AppCtx.attach(ctx)
        val raw = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_PAYOUT_AMOUNT)?.toString().orEmpty()
        val cents = parseInlineRinggitToCents(raw)
        if (cents != null) {
            val next = updateLive { cur ->
                cur?.copy(payouts = cur.payouts + Payout(cents, nowMillis()))
            } ?: return
            ActiveRepoHolder.current?.refreshLiveFromDisk()
            PlatformEffects.haptic(Haptic.Confirm)
            PlatformEffects.liveChanged(next.start, liveTotalCents(next))
        } else {
            val live = loadLive() ?: return
            PlatformEffects.liveChanged(live.start, liveTotalCents(live))
        }
    }
}
