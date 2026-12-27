package com.goblinvpn

import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class GoblinTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        val showStatus = getSharedPreferences("goblin_app", Context.MODE_PRIVATE)
            .getBoolean("tile_show_status", true)
        qsTile?.apply {
            state = if (XrayEngine.isRunning) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = "Goblin VPN"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subtitle = if (showStatus) {
                    if (XrayEngine.isRunning) "Connected" else "Disconnected"
                } else {
                    null
                }
            }
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (XrayEngine.isRunning) {
            startService(Intent(this, GoblinVpnService::class.java).setAction(GoblinVpnService.ACTION_STOP))
        } else {
            val profile = getSharedPreferences("goblin_app", Context.MODE_PRIVATE)
                .getString("selected_profile_uri", "")
                .orEmpty()
            if (profile.isNotBlank()) {
                val serviceIntent = Intent(this, GoblinVpnService::class.java)
                    .putExtra(GoblinVpnService.EXTRA_PROFILE, profile)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }
            }
        }
    }
}
