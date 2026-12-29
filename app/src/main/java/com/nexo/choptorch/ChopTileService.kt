package com.nexo.choptorch

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class ChopTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val prefs = Preferences(this)
        val enable = !ServiceState.isRunning.value
        prefs.enabled = enable
        if (enable) {
            ChopService.start(this)
        } else {
            ChopService.stop(this)
        }
        syncTile(enable)
    }

    private fun syncTile(forceActive: Boolean? = null) {
        val tile = qsTile ?: return
        val active = forceActive ?: ServiceState.isRunning.value
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        tile.subtitle = if (active) "Listening" else "Paused"
        tile.updateTile()
    }
}
