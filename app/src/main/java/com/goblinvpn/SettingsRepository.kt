package com.goblinvpn

import android.content.Context
import android.content.SharedPreferences
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.Locale
import java.util.concurrent.TimeUnit

data class SettingsUiState(
    val appProxyEnabled: Boolean = false,
    val proxiedApps: Set<String> = emptySet(),
    val theme: String = "Зелёная",
    val materialYou: Boolean = false,
    val amoledBlack: Boolean = false,
    val textSize: Int = 1,
    val connectionStyle: String = "Классический",
    val pinConnectButton: Boolean = true,
    val language: String = "Русский",
    val appIcon: String = "default",
    val vibration: Boolean = true,
    val autoConnect: Boolean = false,
    val autoConnectOnBoot: Boolean = false,
    val tileShowStatus: Boolean = true,
    val killSwitch: Boolean = false,
    val allowLan: Boolean = true,
    val hotspotAccess: Boolean = false,
    val lanViaProxy: Boolean = false,
    val tunnelMode: String = "TUN + Proxy",
    val routingProfilesEnabled: Boolean = false,
    val notificationSpeed: Boolean = false,
    val keepAwake: Boolean = false,
    val fragmentation: Boolean = false,
    val mux: Boolean = false,
    val blockIpv6: Boolean = true,
    val autoRefreshSubscription: Boolean = false,
    val subscriptionRefreshHours: Int = 6,
    val primaryDns: String = "1.1.1.1",
    val secondaryDns: String = "1.0.0.1",
    val ipType: String = "Авто",
    val dnsMode: String = "Внутренний (скрытый)",
    val tunnelMtu: String = "Авто",
    val memoryLimit: Int = 100,
    val unlimitedMemory: Boolean = false,
    val proxyOnly: Boolean = false,
    val socksAuthEnabled: Boolean = true,
    val socksUsername: String = "",
    val socksPassword: String = "",
    val socksAddress: String = "127.0.0.1",
    val socksPort: Int = 10808,
    val provider: String = "Авто",
    val pingProvider: String = "Cloudflare",
    val disconnectOnLock: Boolean = false,
    val memoryMonitoring: Boolean = false,
    val core: String = "Xray Core",
    val logLevel: String = "None",
    val logDuration: String = "1 час",
    val idleTimeout: Int = 300,
    val maxTcpConnections: Int = 256,
    val maxUdpConnections: Int = 128,
    val sniffing: Boolean = true,
    val excludedRoutes: String = ""
)

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepository(context: Context) {
    private val applicationContext = context.applicationContext
    private val preferences = applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    init {
        if (!preferences.contains(KEY_AUTO_CONNECT_ON_BOOT)) {
            preferences.edit()
                .putBoolean(KEY_AUTO_CONNECT_ON_BOOT, preferences.getBoolean(KEY_AUTO_CONNECT, false))
                .apply()
        }
        ensureSocksCredentials()
        SecureSettings.migrateSocksCredentials(applicationContext, preferences)
        ensureSocksCredentials()
    }

    val settings: Flow<SettingsUiState> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            trySend(readSettings())
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(readSettings())
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun setAppProxyEnabled(enabled: Boolean) = preferences.edit()
        .putBoolean(KEY_APP_PROXY_ENABLED, enabled)
        .apply()

    fun setProxiedApps(packages: Set<String>) = preferences.edit()
        .putStringSet(KEY_PROXIED_APPS, packages.toSet())
        .apply()

    fun setTheme(theme: String) = preferences.edit().putString(KEY_THEME, theme).apply()

    fun setBooleanOption(key: String, value: Boolean) = preferences.edit().putBoolean(key, value).apply()

    fun setStringOption(key: String, value: String) {
        when (key) {
            KEY_SOCKS_USERNAME -> SecureSettings.setSocksUsername(applicationContext, value)
            KEY_SOCKS_PASSWORD -> SecureSettings.setSocksPassword(applicationContext, value)
            else -> preferences.edit().putString(key, value).apply()
        }
    }

    fun setIntOption(key: String, value: Int) = preferences.edit().putInt(key, value).apply()

    fun setAutoConnect(enabled: Boolean) = preferences.edit()
        .putBoolean(KEY_AUTO_CONNECT, enabled)
        .apply()

    fun setBlockIpv6(enabled: Boolean) = preferences.edit()
        .putBoolean(KEY_BLOCK_IPV6, enabled)
        .apply()

    fun setAutoRefreshSubscription(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_AUTO_REFRESH_SUBSCRIPTION, enabled).apply()
        scheduleSubscriptionRefresh(enabled, preferences.getInt(KEY_SUBSCRIPTION_REFRESH_HOURS, 6))
    }

    fun setSubscriptionRefreshHours(hours: Int) {
        val validHours = hours.takeIf { it in setOf(1, 6, 12, 24) } ?: 6
        preferences.edit().putInt(KEY_SUBSCRIPTION_REFRESH_HOURS, validHours).apply()
        if (preferences.getBoolean(KEY_AUTO_REFRESH_SUBSCRIPTION, false)) {
            scheduleSubscriptionRefresh(true, validHours)
        }
    }

    private fun scheduleSubscriptionRefresh(enabled: Boolean, hours: Int) {
        val workManager = WorkManager.getInstance(applicationContext)
        if (enabled) {
            val request = PeriodicWorkRequestBuilder<SubscriptionRefreshWorker>(hours.toLong(), TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            workManager.enqueueUniquePeriodicWork(
                "subscription_refresh",
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        } else {
            workManager.cancelUniqueWork("subscription_refresh")
        }
    }

    fun setDns(primary: String, secondary: String) = preferences.edit()
        .putString(KEY_PRIMARY_DNS, primary)
        .putString(KEY_SECONDARY_DNS, secondary)
        .apply()

    fun setProvider(provider: String) = preferences.edit().putString(KEY_PROVIDER, provider).apply()

    fun setPingProvider(provider: String) = preferences.edit()
        .putString(KEY_PING_PROVIDER, provider)
        .apply()

    fun setDisconnectOnLock(enabled: Boolean) = preferences.edit()
        .putBoolean(KEY_DISCONNECT_ON_LOCK, enabled)
        .apply()

    fun setMemoryMonitoring(enabled: Boolean) = preferences.edit()
        .putBoolean(KEY_MEMORY_MONITORING, enabled)
        .apply()

    fun setCore(core: String) = preferences.edit().putString(KEY_CORE, core).apply()

    fun setLogLevel(level: String) = preferences.edit().putString(KEY_LOG_LEVEL, level).apply()

    fun setLogDuration(duration: String) = preferences.edit()
        .putString(KEY_LOG_DURATION, duration)
        .apply()

    fun addExcludedRoutes(routes: List<String>, applyNow: Boolean) {
        val current = preferences.getString(KEY_EXCLUDED_ROUTES, "").orEmpty()
            .lineSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
        val merged = (current + routes).distinct().joinToString("\n")
        preferences.edit()
            .putString(KEY_EXCLUDED_ROUTES, merged)
            .putBoolean(KEY_ROUTING_PROFILES_ENABLED, applyNow || preferences.getBoolean(KEY_ROUTING_PROFILES_ENABLED, false))
            .apply()
    }

    fun reset() {
        val editor = preferences.edit()
        SETTINGS_KEYS.forEach { key -> editor.remove(key) }
        editor.apply()
        SecureSettings.clear(applicationContext)
        ensureSocksCredentials()
        SecureSettings.migrateSocksCredentials(applicationContext, preferences)
        WorkManager.getInstance(applicationContext).apply {
            cancelUniqueWork("subscription_refresh")
            cancelUniqueWork("update_check")
        }
    }

    private fun readSettings() = SettingsUiState(
        appProxyEnabled = preferences.getBoolean(KEY_APP_PROXY_ENABLED, false),
        proxiedApps = preferences.getStringSet(KEY_PROXIED_APPS, emptySet())?.toSet().orEmpty(),
        theme = preferences.getString(KEY_THEME, "Зелёная") ?: "Зелёная",
        materialYou = preferences.getBoolean(KEY_MATERIAL_YOU, false),
        amoledBlack = preferences.getBoolean(KEY_AMOLED_BLACK, false),
        textSize = preferences.getInt(KEY_TEXT_SIZE, 1),
        connectionStyle = preferences.getString(KEY_CONNECTION_STYLE, "Классический") ?: "Классический",
        pinConnectButton = preferences.getBoolean(KEY_PIN_CONNECT_BUTTON, true),
        language = preferences.getString(
            KEY_LANGUAGE,
            if (Locale.getDefault().language == "en") "English" else "Русский"
        ) ?: "Русский",
        appIcon = preferences.getString(KEY_APP_ICON, "default") ?: "default",
        vibration = preferences.getBoolean(KEY_VIBRATION, true),
        autoConnect = preferences.getBoolean(KEY_AUTO_CONNECT, false),
        autoConnectOnBoot = preferences.getBoolean(KEY_AUTO_CONNECT_ON_BOOT, false),
        tileShowStatus = preferences.getBoolean(KEY_TILE_SHOW_STATUS, true),
        killSwitch = preferences.getBoolean(KEY_KILL_SWITCH, false),
        allowLan = preferences.getBoolean(KEY_ALLOW_LAN, true),
        hotspotAccess = preferences.getBoolean(KEY_HOTSPOT_ACCESS, false),
        lanViaProxy = preferences.getBoolean(KEY_LAN_VIA_PROXY, false),
        tunnelMode = preferences.getString(KEY_TUNNEL_MODE, "TUN + Proxy") ?: "TUN + Proxy",
        routingProfilesEnabled = preferences.getBoolean(KEY_ROUTING_PROFILES_ENABLED, false),
        notificationSpeed = preferences.getBoolean(KEY_NOTIFICATION_SPEED, false),
        keepAwake = preferences.getBoolean(KEY_KEEP_AWAKE, false),
        fragmentation = preferences.getBoolean(KEY_FRAGMENTATION, false),
        mux = preferences.getBoolean(KEY_MUX, false),
        blockIpv6 = preferences.getBoolean(KEY_BLOCK_IPV6, true),
        autoRefreshSubscription = preferences.getBoolean(KEY_AUTO_REFRESH_SUBSCRIPTION, false),
        subscriptionRefreshHours = preferences.getInt(KEY_SUBSCRIPTION_REFRESH_HOURS, 6)
            .takeIf { it in setOf(1, 6, 12, 24) } ?: 6,
        primaryDns = preferences.getString(KEY_PRIMARY_DNS, "1.1.1.1") ?: "1.1.1.1",
        secondaryDns = preferences.getString(KEY_SECONDARY_DNS, "1.0.0.1") ?: "1.0.0.1",
        ipType = preferences.getString(KEY_IP_TYPE, "Авто") ?: "Авто",
        dnsMode = preferences.getString(KEY_DNS_MODE, "Внутренний (скрытый)") ?: "Внутренний (скрытый)",
        tunnelMtu = preferences.getString(KEY_TUNNEL_MTU, "Авто") ?: "Авто",
        memoryLimit = preferences.getInt(KEY_MEMORY_LIMIT, 100),
        unlimitedMemory = preferences.getBoolean(KEY_UNLIMITED_MEMORY, false),
        proxyOnly = preferences.getBoolean(KEY_PROXY_ONLY, false),
        socksAuthEnabled = preferences.getBoolean(KEY_SOCKS_AUTH_ENABLED, true),
        socksUsername = SecureSettings.getSocksUsername(applicationContext),
        socksPassword = SecureSettings.getSocksPassword(applicationContext),
        socksAddress = preferences.getString(KEY_SOCKS_ADDRESS, "127.0.0.1") ?: "127.0.0.1",
        socksPort = preferences.getInt(KEY_SOCKS_PORT, 10808),
        provider = preferences.getString(KEY_PROVIDER, "Авто") ?: "Авто",
        pingProvider = preferences.getString(KEY_PING_PROVIDER, "Cloudflare")
            ?.takeIf { it == "Cloudflare" || it == "Google" } ?: "Cloudflare",
        disconnectOnLock = preferences.getBoolean(KEY_DISCONNECT_ON_LOCK, false),
        memoryMonitoring = preferences.getBoolean(KEY_MEMORY_MONITORING, false),
        core = preferences.getString(KEY_CORE, "Xray Core") ?: "Xray Core",
        logLevel = preferences.getString(KEY_LOG_LEVEL, "None") ?: "None",
        logDuration = preferences.getString(KEY_LOG_DURATION, "1 час") ?: "1 час",
        idleTimeout = preferences.getInt(KEY_IDLE_TIMEOUT, 300),
        maxTcpConnections = preferences.getInt(KEY_MAX_TCP_CONNECTIONS, 256),
        maxUdpConnections = preferences.getInt(KEY_MAX_UDP_CONNECTIONS, 128),
        sniffing = preferences.getBoolean(KEY_SNIFFING, true),
        excludedRoutes = preferences.getString(KEY_EXCLUDED_ROUTES, "").orEmpty()
    )

    private fun ensureSocksCredentials() {
        val editor = preferences.edit()
        var changed = false
        val savedUsername = preferences.getString(KEY_SOCKS_USERNAME, "").orEmpty()
        val legacyGeneratedUsername = savedUsername.matches(Regex("^[a-zA-Z]{4}_[0-9a-fA-F]{8}$"))
        if (savedUsername.isBlank() || legacyGeneratedUsername) {
            val suffix = savedUsername.substringAfter('_', "")
                .takeIf { it.matches(Regex("(?i)[0-9a-f]{8}")) }
                ?: java.util.UUID.randomUUID().toString().take(8)
            editor.putString(KEY_SOCKS_USERNAME, "goblin_$suffix")
            changed = true
        }
        if (!preferences.contains(KEY_SOCKS_PASSWORD)) {
            editor.putString(KEY_SOCKS_PASSWORD, java.util.UUID.randomUUID().toString().replace("-", ""))
            changed = true
        }
        if (!preferences.contains(KEY_SOCKS_ADDRESS)) {
            editor.putString(KEY_SOCKS_ADDRESS, "127.0.0.1")
            changed = true
        }
        if (!preferences.contains(KEY_SOCKS_PORT)) {
            editor.putInt(KEY_SOCKS_PORT, 10808)
            changed = true
        }
        if (changed) editor.apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "goblin_app"
        const val KEY_APP_PROXY_ENABLED = "app_proxy_enabled"
        const val KEY_PROXIED_APPS = "proxied_apps"
        const val KEY_THEME = "app_theme"
        const val KEY_MATERIAL_YOU = "material_you"
        const val KEY_AMOLED_BLACK = "amoled_black"
        const val KEY_TEXT_SIZE = "text_size"
        const val KEY_CONNECTION_STYLE = "connection_style"
        const val KEY_PIN_CONNECT_BUTTON = "pin_connect_button"
        const val KEY_LANGUAGE = "language"
        const val KEY_APP_ICON = "app_icon"
        const val KEY_VIBRATION = "vibration"
        const val KEY_AUTO_CONNECT = "auto_connect"
        const val KEY_AUTO_CONNECT_ON_BOOT = "auto_connect_on_boot"
        const val KEY_TILE_SHOW_STATUS = "tile_show_status"
        const val KEY_KILL_SWITCH = "kill_switch"
        const val KEY_ALLOW_LAN = "allow_lan"
        const val KEY_HOTSPOT_ACCESS = "hotspot_access"
        const val KEY_LAN_VIA_PROXY = "lan_via_proxy"
        const val KEY_TUNNEL_MODE = "tunnel_mode"
        const val KEY_ROUTING_PROFILES_ENABLED = "routing_profiles_enabled"
        const val KEY_NOTIFICATION_SPEED = "notification_speed"
        const val KEY_KEEP_AWAKE = "keep_awake"
        const val KEY_FRAGMENTATION = "fragmentation"
        const val KEY_MUX = "mux"
        const val KEY_BLOCK_IPV6 = "block_ipv6"
        const val KEY_AUTO_REFRESH_SUBSCRIPTION = "subscription_auto_refresh"
        const val KEY_SUBSCRIPTION_REFRESH_HOURS = "subscription_refresh_hours"
        const val KEY_PRIMARY_DNS = "dns_primary"
        const val KEY_SECONDARY_DNS = "dns_secondary"
        const val KEY_IP_TYPE = "tunnel_ip_type"
        const val KEY_DNS_MODE = "tunnel_dns_mode"
        const val KEY_TUNNEL_MTU = "tunnel_mtu"
        const val KEY_MEMORY_LIMIT = "memory_limit"
        const val KEY_UNLIMITED_MEMORY = "unlimited_memory"
        const val KEY_PROXY_ONLY = "proxy_only"
        const val KEY_SOCKS_AUTH_ENABLED = "socks_auth_enabled"
        const val KEY_SOCKS_USERNAME = "socks_username"
        const val KEY_SOCKS_PASSWORD = "socks_password"
        const val KEY_SOCKS_ADDRESS = "socks_address"
        const val KEY_SOCKS_PORT = "socks_port"
        const val KEY_PROVIDER = "provider_mode"
        const val KEY_PING_PROVIDER = "ping_provider"
        const val KEY_DISCONNECT_ON_LOCK = "disconnect_on_lock"
        const val KEY_MEMORY_MONITORING = "memory_monitoring"
        const val KEY_CORE = "core"
        const val KEY_LOG_LEVEL = "log_level"
        const val KEY_LOG_DURATION = "log_duration"
        const val KEY_IDLE_TIMEOUT = "idle_timeout"
        const val KEY_MAX_TCP_CONNECTIONS = "max_tcp_connections"
        const val KEY_MAX_UDP_CONNECTIONS = "max_udp_connections"
        const val KEY_SNIFFING = "sniffing"
        const val KEY_EXCLUDED_ROUTES = "excluded_routes"
        const val KEY_EXCLUDED_APPS = "excluded_apps"
        const val KEY_UPDATE_NOTIFICATIONS = "update_notifications"

        val SETTINGS_KEYS = listOf(
            KEY_APP_PROXY_ENABLED, KEY_PROXIED_APPS, KEY_THEME, KEY_MATERIAL_YOU,
            KEY_AMOLED_BLACK, KEY_TEXT_SIZE, KEY_CONNECTION_STYLE, KEY_PIN_CONNECT_BUTTON,
            KEY_LANGUAGE, KEY_APP_ICON, KEY_VIBRATION, KEY_AUTO_CONNECT, KEY_AUTO_CONNECT_ON_BOOT,
            KEY_TILE_SHOW_STATUS, KEY_KILL_SWITCH, KEY_ALLOW_LAN, KEY_HOTSPOT_ACCESS,
            KEY_LAN_VIA_PROXY, KEY_TUNNEL_MODE, KEY_ROUTING_PROFILES_ENABLED,
            KEY_NOTIFICATION_SPEED, KEY_KEEP_AWAKE, KEY_FRAGMENTATION, KEY_MUX,
            KEY_BLOCK_IPV6, KEY_AUTO_REFRESH_SUBSCRIPTION, KEY_SUBSCRIPTION_REFRESH_HOURS,
            KEY_PRIMARY_DNS, KEY_SECONDARY_DNS,
            KEY_IP_TYPE, KEY_DNS_MODE, KEY_TUNNEL_MTU, KEY_MEMORY_LIMIT, KEY_UNLIMITED_MEMORY,
            KEY_PROXY_ONLY, KEY_SOCKS_AUTH_ENABLED, KEY_SOCKS_USERNAME, KEY_SOCKS_PASSWORD,
            KEY_SOCKS_ADDRESS, KEY_SOCKS_PORT, KEY_PROVIDER, KEY_PING_PROVIDER,
            KEY_DISCONNECT_ON_LOCK, KEY_MEMORY_MONITORING, KEY_CORE, KEY_LOG_LEVEL,
            KEY_LOG_DURATION, KEY_IDLE_TIMEOUT, KEY_MAX_TCP_CONNECTIONS,
            KEY_MAX_UDP_CONNECTIONS, KEY_SNIFFING, KEY_EXCLUDED_ROUTES,
            KEY_EXCLUDED_APPS, KEY_UPDATE_NOTIFICATIONS
        )
    }
}

object SettingsKeys {
    const val MATERIAL_YOU = "material_you"
    const val AMOLED_BLACK = "amoled_black"
    const val TEXT_SIZE = "text_size"
    const val CONNECTION_STYLE = "connection_style"
    const val PIN_CONNECT_BUTTON = "pin_connect_button"
    const val LANGUAGE = "language"
    const val APP_ICON = "app_icon"
    const val VIBRATION = "vibration"
    const val AUTO_CONNECT = "auto_connect"
    const val AUTO_CONNECT_ON_BOOT = "auto_connect_on_boot"
    const val TILE_SHOW_STATUS = "tile_show_status"
    const val KILL_SWITCH = "kill_switch"
    const val ALLOW_LAN = "allow_lan"
    const val HOTSPOT_ACCESS = "hotspot_access"
    const val LAN_VIA_PROXY = "lan_via_proxy"
    const val TUNNEL_MODE = "tunnel_mode"
    const val ROUTING_PROFILES_ENABLED = "routing_profiles_enabled"
    const val NOTIFICATION_SPEED = "notification_speed"
    const val KEEP_AWAKE = "keep_awake"
    const val FRAGMENTATION = "fragmentation"
    const val MUX = "mux"
    const val IP_TYPE = "tunnel_ip_type"
    const val DNS_MODE = "tunnel_dns_mode"
    const val TUNNEL_MTU = "tunnel_mtu"
    const val MEMORY_LIMIT = "memory_limit"
    const val UNLIMITED_MEMORY = "unlimited_memory"
    const val PROXY_ONLY = "proxy_only"
    const val SOCKS_AUTH_ENABLED = "socks_auth_enabled"
    const val SOCKS_USERNAME = "socks_username"
    const val SOCKS_PASSWORD = "socks_password"
    const val SOCKS_ADDRESS = "socks_address"
    const val SOCKS_PORT = "socks_port"
    const val IDLE_TIMEOUT = "idle_timeout"
    const val MAX_TCP_CONNECTIONS = "max_tcp_connections"
    const val MAX_UDP_CONNECTIONS = "max_udp_connections"
    const val SNIFFING = "sniffing"
    const val EXCLUDED_ROUTES = "excluded_routes"
}
