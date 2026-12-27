package com.goblinvpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = context.getSharedPreferences("goblin_app", Context.MODE_PRIVATE)
        val autoConnect = prefs.getBoolean(
            "auto_connect_on_boot",
            prefs.getBoolean("auto_connect", false)
        )
        if (!autoConnect) return
        if (VpnService.prepare(context) != null) return
        val profileUri = prefs.getString("selected_profile_uri", "") ?: ""
        if (profileUri.isBlank()) return
        context.startForegroundService(
            Intent(context, GoblinVpnService::class.java)
                .putExtra(GoblinVpnService.EXTRA_PROFILE, profileUri)
        )
    }
}
