package app.baki

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Quick Settings tile: start a shift, or pause/resume the one running — without opening the app.
 * Ending a shift stays in the app, because it writes a record and pushes it.
 */
class BakiTile : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        AppCtx.attach(this)
        refresh()
    }

    override fun onClick() {
        super.onClick()
        val action = Runnable {
            AppCtx.attach(this)
            val now = nowMillis()
            val updated = updateLive { cur ->
                when {
                    cur == null -> LiveShift(id = newId("r"), start = now)
                    isPaused(cur) -> cur.copy(
                        pauses = cur.pauses.mapIndexed { i, p ->
                            if (i == cur.pauses.lastIndex && p.to == null) p.copy(to = now) else p
                        },
                    )
                    else -> cur.copy(pauses = cur.pauses + LivePause(from = now))
                }
            }
            if (updated != null && DistanceTracker.hasPermission(this)) {
                LiveShiftService.update(this, updated.start, liveTotalCents(updated))
            }
            ActiveRepoHolder.current?.refreshLiveFromDisk()
            BakiLiveWidget.refresh(this)
            BakiWidget.refresh(this)
            BakiPebbleWidget.refresh(this)
            BakiPulseWidget.refresh(this)
            refresh()
        }
        if (isLocked) unlockAndRun(action) else action.run()
    }

    private fun closeOpen(l: LiveShift): List<LivePause> {
        val now = nowMillis()
        return l.pauses.mapIndexed { i, p ->
            if (i == l.pauses.lastIndex && p.to == null) p.copy(to = now) else p
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val live = loadLive()
        tile.state = when {
            live == null -> Tile.STATE_INACTIVE
            isPaused(live) -> Tile.STATE_INACTIVE
            else -> Tile.STATE_ACTIVE
        }
        tile.label = when {
            live == null -> "Start shift"
            isPaused(live) -> "Resume"
            else -> "Pause"
        }
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_baki)
        tile.contentDescription = tile.label
        tile.updateTile()
    }
}
