package com.personal.minimalistlauncher.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.personal.minimalistlauncher.MinimalistApp

/**
 * Quick Settings tile to toggle system monochrome / grayscale from anywhere on Android.
 */
class GrayscaleTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val app = MinimalistApp.instance
        if (!GrayscaleController.isSupported(this)) {
            qsTile?.apply {
                state = Tile.STATE_UNAVAILABLE
                subtitle = "Grant via ADB"
                updateTile()
            }
            return
        }
        val next = !GrayscaleController.isEnabled(this)
        GrayscaleController.setEnabled(this, next)
        app.store.update { it.copy(grayscaleManualEnabled = next) }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        if (!GrayscaleController.isSupported(this)) {
            tile.state = Tile.STATE_UNAVAILABLE
            tile.label = "Grayscale"
            tile.updateTile()
            return
        }
        val active = GrayscaleController.isEnabled(this)
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Grayscale"
        tile.updateTile()
    }
}
