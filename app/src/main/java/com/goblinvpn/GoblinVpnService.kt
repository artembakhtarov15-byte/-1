package com.goblinvpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import android.util.Log

class GoblinVpnService : VpnService() {
    private var tunInterface: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stop()
            return START_NOT_STICKY
        }

        val profileUri = intent?.getStringExtra(EXTRA_PROFILE)
        if (profileUri.isNullOrBlank()) {
            stop()
            return START_NOT_STICKY
        }

        val profile = VlessProfile.parse(profileUri)
        if (profile == null) {
            stop()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, createNotification("Подключение"))
        tunInterface?.close()
        tunInterface = Builder()
            .setSession("Goblin VPN")
            .setMtu(1500)
            .setBlocking(false)
            .addAddress("10.0.0.2", 32)
            .addRoute("0.0.0.0", 0)
            .addRoute("::", 0)
            .addDnsServer("1.1.1.1")
            .addDnsServer("8.8.8.8")
            .establish()

        val fd = tunInterface?.fd
        if (fd == null) {
            stop()
            return START_NOT_STICKY
        }

        val config = try {
            XrayConfigBuilder.build(profile)
        } catch (error: Exception) {
            Log.e("GoblinVpnService", "Config build failed", error)
            broadcastStatus(false, error.message ?: "Профиль не поддерживается")
            stop()
            return START_NOT_STICKY
        }
        if (!XrayEngine.start(applicationContext, config, fd)) {
            broadcastStatus(false, XrayEngine.lastError)
            stop()
        } else {
            broadcastStatus(true, "Подключено")
            val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(NOTIFICATION_ID, createNotification("Подключено"))
        }
        return START_NOT_STICKY
    }

    private fun stop() {
        XrayEngine.stop()
        tunInterface?.close()
        tunInterface = null
        broadcastStatus(false, "Отсоединён")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun broadcastStatus(connected: Boolean, message: String) {
        sendBroadcast(
            Intent(ACTION_STATUS)
                .setPackage(packageName)
                .putExtra(EXTRA_CONNECTED, connected)
                .putExtra(EXTRA_STATUS, message)
        )
    }

    override fun onDestroy() {
        stop()
        super.onDestroy()
    }

    private fun createNotification(text: String): Notification {
        val channelId = "goblin_vpn"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Goblin VPN",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_secure)
            .setContentTitle("Goblin VPN")
            .setContentText(text)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val EXTRA_PROFILE = "profile"
        const val ACTION_STOP = "com.goblinvpn.ACTION_STOP"
        const val ACTION_STATUS = "com.goblinvpn.ACTION_STATUS"
        const val EXTRA_CONNECTED = "connected"
        const val EXTRA_STATUS = "status"
        private const val NOTIFICATION_ID = 1
    }
}
