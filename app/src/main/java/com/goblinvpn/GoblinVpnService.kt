package com.goblinvpn

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Log
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest

class GoblinVpnService : VpnService() {
    private var tunInterface: ParcelFileDescriptor? = null
    private var tunnelStarted = false
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private lateinit var sessionHistory: SessionHistory

    override fun onCreate() {
        super.onCreate()
        sessionHistory = SessionHistory(applicationContext)
        val manager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) {
                if (tunnelStarted) {
                    stop(unregisterNetworkCallback = false, status = "Переподключение")
                }
            }
            override fun onAvailable(network: Network) {
                val prefs = getSharedPreferences("goblin_app", MODE_PRIVATE)
                val autoReconnect = prefs.getBoolean("auto_connect", false)
                val savedProfile = prefs.getString("selected_profile_uri", "").orEmpty()
                if (autoReconnect && savedProfile.isNotBlank() && !tunnelStarted) {
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        startService(
                            Intent(applicationContext, GoblinVpnService::class.java)
                                .putExtra(EXTRA_PROFILE, savedProfile)
                        )
                    }, 1500)
                }
            }
        }
        networkCallback = callback
        manager.registerNetworkCallback(
            NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build(),
            callback
        )
    }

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

        tunInterface?.close()
        val prefs = getSharedPreferences("goblin_app", MODE_PRIVATE)
        val dnsPrimary = prefs.getString("dns_primary", "1.1.1.1") ?: "1.1.1.1"
        val dnsSecondary = prefs.getString("dns_secondary", "1.0.0.1") ?: "1.0.0.1"
        val blockIpv6 = prefs.getBoolean("block_ipv6", true)
        val builder = Builder()
            .setSession("Goblin VPN")
            .setMtu(1500)
            .setBlocking(false)
            .addAddress("10.0.0.2", 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer(dnsPrimary)
            .addDnsServer(dnsSecondary)
        if (!blockIpv6) builder.addRoute("::", 0)

        val excluded = prefs.getStringSet("excluded_apps", emptySet()) ?: emptySet()
        excluded.forEach { packageName ->
            runCatching { builder.addDisallowedApplication(packageName) }
        }
        tunInterface = builder.establish()

        val fd = tunInterface?.fd
        if (fd == null) {
            stop()
            return START_NOT_STICKY
        }

        val config = try {
            XrayConfigBuilder.build(profile)
        } catch (error: Exception) {
            Log.e("GoblinVpnService", "Config build failed", error)
            CrashReporter.send(applicationContext, "vpn_config_failed", error.message ?: "Config build failed", error)
            broadcastStatus(false, error.message ?: "Профиль не поддерживается")
            stop()
            return START_NOT_STICKY
        }
        if (!XrayEngine.start(applicationContext, config, 0)) {
            broadcastStatus(false, XrayEngine.lastError)
            stop()
        } else {
            if (!XrayEngine.waitForSocks()) {
                broadcastStatus(false, XrayEngine.lastError)
                stop()
            } else if (Tun2SocksManager.start(applicationContext, fd, 10808)) {
                tunnelStarted = true
                sessionHistory.start(profile.name)
                broadcastStatus(true, "Подключено")
            } else {
                broadcastStatus(false, "TUN-туннель не запустился")
                stop()
            }
        }
        return START_NOT_STICKY
    }

    private fun stop(
        unregisterNetworkCallback: Boolean = true,
        status: String = "Отсоединён"
    ) {
        if (::sessionHistory.isInitialized && tunnelStarted) {
            sessionHistory.stop("Отсоединено")
        }
        if (tunnelStarted) {
            Tun2SocksManager.stop()
            tunnelStarted = false
        }
        XrayEngine.stop()
        tunInterface?.close()
        tunInterface = null
        if (unregisterNetworkCallback) {
            networkCallback?.let {
                runCatching {
                    (getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(it)
                }
            }
            networkCallback = null
        }
        broadcastStatus(false, status)
        if (unregisterNetworkCallback) stopSelf()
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

    companion object {
        const val EXTRA_PROFILE = "profile"
        const val ACTION_STOP = "com.goblinvpn.ACTION_STOP"
        const val ACTION_STATUS = "com.goblinvpn.ACTION_STATUS"
        const val EXTRA_CONNECTED = "connected"
        const val EXTRA_STATUS = "status"
        private const val NOTIFICATION_ID = 1
    }
}
