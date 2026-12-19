package com.notifvault.app.service

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.notifvault.app.data.SettingsStore

/**
 * Android Quick Settings tile letting users pause or resume Noticifai capture
 * straight from the notification shade without opening the app.
 */
class CaptureTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val settings = SettingsStore.get(this)
        settings.masterEnabled = !settings.masterEnabled
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val enabled = SettingsStore.get(this).masterEnabled
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Noticifai"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (enabled) "Saving" else "Paused"
        }
        tile.updateTile()
    }
}
