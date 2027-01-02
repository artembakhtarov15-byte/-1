package com.goblinvpn

import android.content.Intent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.net.IpPrefix
import android.os.ParcelFileDescriptor
import android.os.Build
import android.os.PowerManager
import android.util.Log
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

class GoblinVpnService : VpnService() {
    private var tunInterface: ParcelFileDescriptor? = null
    private var tunnelStarted = false
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastProfileUri: String = ""
    private var reconnectionNeeded = false
    private var activeProfileName = "Goblin VPN"
    private var sessionStartedAt = 0L
    private val notificationHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var previousTrafficStats = TunnelTrafficStats.ZERO
    private val notificationRefresh = object : Runnable {
        override fun run() {
            if (tunnelStarted) {
                updateForegroundNotification(activeProfileName, connected = true)
                notificationHandler.postDelayed(this, 10_000)
            }
        }
    }
    private val trafficSampler = object : Runnable {
        override fun run() {
            if (!tunnelStarted) return
            recordTrafficSample()
            notificationHandler.postDelayed(this, TRAFFIC_SAMPLE_INTERVAL_MS)
        }
    }
    private lateinit var sessionHistory: SessionHistory
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF &&
                getSharedPreferences("goblin_app", MODE_PRIVATE)
                    .getBoolean("disconnect_on_lock", false)
            ) {
                stop()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        sessionHistory = SessionHistory(applicationContext)
        val manager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) {
                if (tunnelStarted) {
                    reconnectionNeeded = true
                    broadcastStatus(false, "Сеть сменена или недоступна")
                    stop(false)
                }
            }
            override fun onAvailable(network: Network) {
                SubscriptionRefreshScheduler.enqueueIfStale(applicationContext)
                val prefs = getSharedPreferences("goblin_app", MODE_PRIVATE)
                val autoReconnect = prefs.getBoolean("auto_connect", false)
                val savedProfile = lastProfileUri.ifBlank {
                    prefs.getString("selected_profile_uri", "").orEmpty()
                }
                if (!tunnelStarted && savedProfile.isNotBlank() &&
                    (reconnectionNeeded || autoReconnect)
                ) {
                    reconnectionNeeded = false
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

        lastProfileUri = profileUri
        reconnectionNeeded = false
        val profile = VlessProfile.parse(profileUri)
        if (profile == null) {
            stop()
            return START_NOT_STICKY
        }

        activeProfileName = profile.name
        startForegroundNotification(profile.name, connected = false)
        tunInterface?.close()
        val prefs = getSharedPreferences("goblin_app", MODE_PRIVATE)
        val socksPort = prefs.getInt("socks_port", 10808).coerceIn(1024, 65535)
        val socksAuthEnabled = prefs.getBoolean("socks_auth_enabled", true)
        val hotspotAccess = prefs.getBoolean("hotspot_access", false)
        val socksUsername = SecureSettings.getSocksUsername(applicationContext)
        val socksPassword = SecureSettings.getSocksPassword(applicationContext)
        if (hotspotAccess && !socksAuthEnabled) {
            broadcastStatus(false, "Включите авторизацию SOCKS5 для доступа через хотспот")
            stop()
            return START_NOT_STICKY
        }
        if (socksAuthEnabled && (socksUsername.isBlank() || socksPassword.isBlank())) {
            broadcastStatus(false, "Укажите логин и пароль SOCKS5")
            stop()
            return START_NOT_STICKY
        }
        if (prefs.getBoolean("keep_awake", false)) {
            val powerManager = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GoblinVpn:Tunnel").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
        val dnsPrimary = prefs.getString("dns_primary", "1.1.1.1") ?: "1.1.1.1"
        val dnsSecondary = prefs.getString("dns_secondary", "1.0.0.1") ?: "1.0.0.1"
        val blockIpv6 = prefs.getBoolean("block_ipv6", true)
        val mtu = prefs.getString("tunnel_mtu", "Авто")?.toIntOrNull()?.coerceIn(576, 9000) ?: 1500
        val builder = Builder()
            .setSession("Goblin VPN")
            .setMtu(mtu)
            .setBlocking(false)
            .addAddress("10.0.0.2", 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer(dnsPrimary)
            .addDnsServer(dnsSecondary)
        if (!blockIpv6 || prefs.getString("tunnel_ip_type", "Авто") == "IPv6") {
            builder.addRoute("::", 0)
        }

        val excludedRoutes = buildList {
            if (prefs.getBoolean("allow_lan", true) &&
                !prefs.getBoolean("lan_via_proxy", false)
            ) {
                addAll(listOf("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "fc00::/7", "fe80::/10"))
            }
            if (prefs.getBoolean("routing_profiles_enabled", false)) {
                addAll(
                    prefs.getString("excluded_routes", "").orEmpty()
                        .lineSequence()
                        .filter(String::isNotBlank)
                        .toList()
                )
            }
        }.distinct()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            excludedRoutes.forEach { route ->
                runCatching {
                    val address = route.substringBefore("/")
                    val prefixLength = route.substringAfter("/", "32").toInt()
                    builder.excludeRoute(IpPrefix(java.net.InetAddress.getByName(address), prefixLength))
                }
                    .onFailure {
                        if (BuildConfig.DEBUG) Log.w("GoblinVpnService", "Invalid excluded route: $route", it)
                    }
            }
        } else if (excludedRoutes.isNotEmpty()) {
            if (BuildConfig.DEBUG) {
                Log.w("GoblinVpnService", "Route exclusions require Android 13 or newer")
            }
        }

        if (prefs.getBoolean("app_proxy_enabled", false)) {
            val selectedApps = prefs.getStringSet("proxied_apps", emptySet()).orEmpty()
                .filter { it != packageName }
            if (selectedApps.isEmpty()) {
                broadcastStatus(false, "Выберите приложения для прокси")
                stop()
                return START_NOT_STICKY
            }
            try {
                selectedApps.forEach { appPackage -> builder.addAllowedApplication(appPackage) }
            } catch (error: PackageManager.NameNotFoundException) {
                if (BuildConfig.DEBUG) {
                    Log.e("GoblinVpnService", "Selected proxy app is unavailable", error)
                }
                broadcastStatus(false, "Выбранное приложение недоступно")
                stop()
                return START_NOT_STICKY
            }
        } else {
            val excluded = prefs.getStringSet("excluded_apps", emptySet()) ?: emptySet()
            excluded.forEach { appPackage ->
                runCatching { builder.addDisallowedApplication(appPackage) }
            }
        }
        tunInterface = builder.establish()

        val fd = tunInterface?.fd
        if (fd == null) {
            stop()
            return START_NOT_STICKY
        }

        val socksAddress = if (hotspotAccess) "0.0.0.0" else "127.0.0.1"
        val config = try {
            XrayConfigBuilder.build(
                profile,
                XrayRuntimeOptions(
                    socksPort = socksPort,
                    socksAuthEnabled = socksAuthEnabled,
                    socksUsername = socksUsername,
                    socksPassword = socksPassword,
                    socksAddress = socksAddress,
                    sniffing = prefs.getBoolean("sniffing", true),
                    logLevel = if (BuildConfig.DEBUG) {
                        prefs.getString("log_level", "warning")?.lowercase() ?: "warning"
                    } else {
                        "none"
                    },
                    muxEnabled = prefs.getBoolean("mux", false),
                    lanViaProxy = prefs.getBoolean("lan_via_proxy", false)
                )
            )
        } catch (error: Exception) {
            if (BuildConfig.DEBUG) Log.e("GoblinVpnService", "Config build failed", error)
            CrashReporter.send(applicationContext, "vpn_config_failed", error.message ?: "Config build failed", error)
            broadcastStatus(false, error.message ?: "Профиль не поддерживается")
            stop()
            return START_NOT_STICKY
        }
        if (!XrayEngine.start(applicationContext, config, 0, socksPort)) {
            broadcastStatus(false, XrayEngine.lastError)
            stop()
        } else {
            if (!XrayEngine.waitForSocks(port = socksPort)) {
                broadcastStatus(false, XrayEngine.lastError)
                stop()
            } else if (Tun2SocksManager.start(
                    applicationContext,
                    fd,
                    socksPort,
                    if (socksAuthEnabled) socksUsername else null,
                    if (socksAuthEnabled) socksPassword else null
                )
            ) {
                tunnelStarted = true
                previousTrafficStats = Tun2SocksManager.stats()
                notificationHandler.removeCallbacks(trafficSampler)
                notificationHandler.postDelayed(trafficSampler, TRAFFIC_SAMPLE_INTERVAL_MS)
                sessionStartedAt = System.currentTimeMillis()
                sessionHistory.start(profile.name)
                updateForegroundNotification(profile.name, connected = true)
                notificationHandler.removeCallbacks(notificationRefresh)
                notificationHandler.postDelayed(notificationRefresh, 10_000)
                broadcastStatus(true, "Подключено")
            } else {
                broadcastStatus(false, "TUN-туннель не запустился")
                stop()
            }
        }
        return START_NOT_STICKY
    }

    private fun stop(disableReconnect: Boolean = true) {
        if (disableReconnect) reconnectionNeeded = false
        notificationHandler.removeCallbacks(notificationRefresh)
        notificationHandler.removeCallbacks(trafficSampler)
        if (tunnelStarted) recordTrafficSample()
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
        wakeLock?.let { lock ->
            if (lock.isHeld) lock.release()
        }
        wakeLock = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        broadcastStatus(false, "Отсоединён")
        stopSelf()
    }

    private fun recordTrafficSample() {
        val current = Tun2SocksManager.stats()
        val delta = current.deltaSince(previousTrafficStats)
        TrafficHistory(applicationContext).record(delta.uploadBytes, delta.downloadBytes)
        previousTrafficStats = current
    }

    private fun startForegroundNotification(profileName: String, connected: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(NOTIFICATION_CHANNEL, "Goblin VPN", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, GoblinVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(if (connected) "Goblin VPN подключён" else "Goblin VPN подключается")
            .setContentText(notificationStatus(profileName, connected))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Отключить", stopIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateForegroundNotification(profileName: String, connected: Boolean) {
        startForegroundNotification(profileName, connected)
    }

    private fun notificationStatus(profileName: String, connected: Boolean): String {
        val durationSeconds = if (connected && sessionStartedAt > 0) {
            ((System.currentTimeMillis() - sessionStartedAt) / 1000).coerceAtLeast(0)
        } else 0
        val duration = "%02d:%02d:%02d".format(
            durationSeconds / 3600,
            (durationSeconds % 3600) / 60,
            durationSeconds % 60
        )
        val traffic = XrayEngine.trafficStats().takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()
        return "$profileName · ${if (connected) duration else "устанавливается"}$traffic"
    }

    private fun broadcastStatus(connected: Boolean, message: String) {
        sendBroadcast(
            Intent(ACTION_STATUS)
                .setPackage(packageName)
                .putExtra(EXTRA_CONNECTED, connected)
                .putExtra(EXTRA_STATUS, message)
        )
    }

    override fun onRevoke() {
        reconnectionNeeded = false
        stop()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
            stop()
        }
    }

    override fun onDestroy() {
        reconnectionNeeded = false
        networkCallback?.let {
            runCatching {
                (getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(it)
            }
        }
        networkCallback = null
        runCatching { unregisterReceiver(screenOffReceiver) }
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
        private const val NOTIFICATION_CHANNEL = "goblin_vpn_tunnel"
        private const val TRAFFIC_SAMPLE_INTERVAL_MS = 5_000L
    }
}
