package com.personal.minimalistlauncher.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.personal.minimalistlauncher.MinimalistApp

/**
 * Quick Settings tile for one-tap Dumb Phone Mode (2-hour essential-apps-only lockdown)
 * straight from the notification shade.
 */
class FocusTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val app = MinimalistApp.instance
        val active = app.store.config.value.isDumbPhoneActive()
        app.store.update { cfg ->
            if (active) {
                cfg.copy(dumbPhoneUntilEpochMs = 0L)
            } else {
                cfg.copy(dumbPhoneUntilEpochMs = System.currentTimeMillis() + 2 * 60 * 60_000L)
            }
        }
        if (!active && PermissionUtils.hasUsageStats(this) && !PermissionUtils.isAccessibilityEnabled(this)) {
            UsageGuardService.start(this)
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val active = MinimalistApp.instance.store.config.value.isDumbPhoneActive()
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (active) "Dumb Phone ON" else "Dumb Phone"
        tile.updateTile()
    }
}
