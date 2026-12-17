package app.baki

import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Widget and notification actions run without opening the app. The receiver runs in the app
 * process (or starts it), attaches the same encrypted store the UI uses, mutates live.json,
 * and refreshes the live notification, widgets, and any mounted BakiRepo immediately.
 */
class WidgetActions : BroadcastReceiver() {

    companion object {
        const val ACTION_TOGGLE_PAUSE = "app.baki.widget.TOGGLE_PAUSE"
        const val ACTION_ADD_PAYOUT = "app.baki.widget.ADD_PAYOUT"
        const val KEY_PAYOUT_AMOUNT = "payout_amount"
    }

    override fun onReceive(ctx: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_TOGGLE_PAUSE -> togglePause(ctx)
            ACTION_ADD_PAYOUT -> addInlinePayout(ctx, intent)
        }
    }

    private fun togglePause(ctx: Context) {
        AppCtx.ctx = ctx.applicationContext
        LocalStore.attach(ctx.filesDir)

        val live = loadLive() ?: return
        val now = nowMillis()
        val next = if (isPaused(live)) {
            live.copy(
                pauses = live.pauses.mapIndexed { i, p ->
                    if (i == live.pauses.lastIndex && p.to == null) p.copy(to = now) else p
                },
            )
        } else {
            live.copy(pauses = live.pauses + LivePause(from = now))
        }
        saveLive(next)
        ActiveRepoHolder.current?.refreshLiveFromDisk()
        PlatformEffects.haptic(Haptic.Tick)
        // the notification and all widgets must agree with the new state
        PlatformEffects.liveChanged(next.start, liveTotalCents(next))
        BakiLiveWidget.refresh(ctx)
        BakiWidget.refresh(ctx)
        BakiPebbleWidget.refresh(ctx)
        BakiPulseWidget.refresh(ctx)
    }

    private fun addInlinePayout(ctx: Context, intent: Intent) {
        AppCtx.ctx = ctx.applicationContext
        LocalStore.attach(ctx.filesDir)

        val raw = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_PAYOUT_AMOUNT)?.toString().orEmpty()
        val cents = parseInlineRinggitToCents(raw)
        val live = loadLive() ?: return
        if (cents != null) {
            val next = live.copy(payouts = live.payouts + Payout(cents, nowMillis()))
            saveLive(next)
            ActiveRepoHolder.current?.refreshLiveFromDisk()
            PlatformEffects.haptic(Haptic.Confirm)
            PlatformEffects.liveChanged(next.start, liveTotalCents(next))
            BakiLiveWidget.refresh(ctx)
            BakiWidget.refresh(ctx)
            BakiPebbleWidget.refresh(ctx)
            BakiPulseWidget.refresh(ctx)
        } else {
            // Re-post current notification so Android clears the RemoteInput spinner cleanly.
            PlatformEffects.liveChanged(live.start, liveTotalCents(live))
        }
    }
}
