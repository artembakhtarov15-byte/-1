package com.goblinvpn

import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class GoblinTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = if (XrayEngine.isRunning) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = "Goblin VPN"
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
                startService(
                    Intent(this, GoblinVpnService::class.java)
                        .putExtra(GoblinVpnService.EXTRA_PROFILE, profile)
                )
            }
        }
    }
}
