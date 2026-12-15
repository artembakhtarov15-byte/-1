package com.goblinvpn.settings

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SettingsUiState(
    val proxyAppsEnabled: Boolean = false,
    val theme: String = "Зелёная",
    val materialYou: Boolean = false,
    val amoledBlack: Boolean = false,
    val textSize: Int = 1,
    val connectionStyle: String = "Классический",
    val pinConnectionButton: Boolean = true,
    val language: String = "Русский",
    val appIcon: String = "Default",
    val vibration: Boolean = true,
    val autoConnect: Boolean = false,
    val bootAutoConnect: Boolean = false,
    val killSwitch: Boolean = false,
    val allowLan: Boolean = true,
    val hotspotProxy: Boolean = false,
    val lanViaProxy: Boolean = false,
    val tunnelMode: String = "TUN + Proxy",
    val routingProfiles: Boolean = false,
    val notificationSpeed: Boolean = false,
    val wakelock: Boolean = false,
    val fragmentation: Boolean = false,
    val multiplexing: Boolean = false,
    val ipType: String = "Авто",
    val dnsMode: String = "Внутренний (скрытый)",
    val mtu: String = "Авто",
    val memoryLimit: Int = 100,
    val unlimitedMemory: Boolean = false,
    val hideProxyIcon: Boolean = false,
    val socksAuthEnabled: Boolean = true,
    val socksLogin: String = "incy_cb2d1c58",
    val socksPassword: String = "goblin_local",
    val socksAddress: String = "127.0.0.1",
    val socksPort: Int = 10808,
    val disableOnScreenLock: Boolean = false,
    val memoryMonitor: Boolean = false,
    val providerMode: String = "Авто",
    val pingMode: String = "incy",
    val idleTimeout: Int = 300,
    val tcpConnections: Int = 256,
    val udpConnections: Int = 128,
    val trafficAnalysis: Boolean = true,
    val excludedRoutes: Set<String> = emptySet(),
    val logPeriod: String = "1 час"
)

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("goblin_settings", Context.MODE_PRIVATE)
    private val appPrefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("goblin_app", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private val listener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> _state.value = readState() }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    private fun readState(): SettingsUiState = SettingsUiState(
        proxyAppsEnabled = prefs.getBoolean("proxy_apps", false),
        theme = prefs.getString("theme", "Зелёная") ?: "Зелёная",
        materialYou = prefs.getBoolean("material_you", false),
        amoledBlack = prefs.getBoolean("amoled", false),
        textSize = prefs.getInt("text_size", 1),
        connectionStyle = prefs.getString("connection_style", "Классический") ?: "Классический",
        pinConnectionButton = prefs.getBoolean("pin_connection", true),
        language = prefs.getString("language", "Русский") ?: "Русский",
        appIcon = prefs.getString("app_icon", "Default") ?: "Default",
        vibration = prefs.getBoolean("vibration", true),
        autoConnect = prefs.getBoolean("auto_connect", false),
        bootAutoConnect = prefs.getBoolean("boot_auto_connect", false),
        killSwitch = prefs.getBoolean("kill_switch", false),
        allowLan = prefs.getBoolean("allow_lan", true),
        hotspotProxy = prefs.getBoolean("hotspot_proxy", false),
        lanViaProxy = prefs.getBoolean("lan_via_proxy", false),
        tunnelMode = prefs.getString("tunnel_mode", "TUN + Proxy") ?: "TUN + Proxy",
        routingProfiles = prefs.getBoolean("routing_profiles", false),
        notificationSpeed = prefs.getBoolean("notification_speed", false),
        wakelock = prefs.getBoolean("wakelock", false),
        fragmentation = prefs.getBoolean("fragmentation", false),
        multiplexing = prefs.getBoolean("multiplexing", false),
        ipType = prefs.getString("ip_type", "Авто") ?: "Авто",
        dnsMode = prefs.getString("dns_mode", "Внутренний (скрытый)") ?: "Внутренний (скрытый)",
        mtu = prefs.getString("mtu", "Авто") ?: "Авто",
        memoryLimit = prefs.getInt("memory_limit", 100),
        unlimitedMemory = prefs.getBoolean("unlimited_memory", false),
        hideProxyIcon = prefs.getBoolean("hide_proxy_icon", false),
        socksAuthEnabled = prefs.getBoolean("socks_auth", true),
        socksLogin = prefs.getString("socks_login", "incy_cb2d1c58") ?: "incy_cb2d1c58",
        socksPassword = prefs.getString("socks_password", "goblin_local") ?: "goblin_local",
        socksAddress = prefs.getString("socks_address", "127.0.0.1") ?: "127.0.0.1",
        socksPort = prefs.getInt("socks_port", 10808),
        disableOnScreenLock = prefs.getBoolean("disable_on_screen_lock", false),
        memoryMonitor = prefs.getBoolean("memory_monitor", false),
        providerMode = prefs.getString("provider_mode", "Авто") ?: "Авто",
        pingMode = prefs.getString("ping_mode", "incy") ?: "incy",
        idleTimeout = prefs.getInt("idle_timeout", 300),
        tcpConnections = prefs.getInt("tcp_connections", 256),
        udpConnections = prefs.getInt("udp_connections", 128),
        trafficAnalysis = prefs.getBoolean("traffic_analysis", true),
        excludedRoutes = prefs.getStringSet("excluded_routes", emptySet()) ?: emptySet(),
        logPeriod = prefs.getString("log_period", "1 час") ?: "1 час"
    )

    fun setBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
        if (key == "auto_connect") {
            appPrefs.edit().putBoolean("auto_connect", value).apply()
        }
        if (key == "boot_auto_connect") {
            appPrefs.edit().putBoolean("boot_auto_connect", value).apply()
        }
        if (key == "kill_switch") {
            appPrefs.edit().putBoolean("kill_switch", value).apply()
        }
        if (key == "allow_lan") {
            appPrefs.edit().putBoolean("allow_lan", value).apply()
        }
    }
    fun setString(key: String, value: String) = prefs.edit().putString(key, value).apply()
    fun setInt(key: String, value: Int) = prefs.edit().putInt(key, value).apply()
    fun setStringSet(key: String, value: Set<String>) =
        prefs.edit().putStringSet(key, value).apply()

    fun reset() {
        prefs.edit().clear().apply()
    }

    fun exportJson(): String {
        val root = JSONObject()
        prefs.all.forEach { (key, value) ->
            when (value) {
                is Set<*> -> root.put(key, JSONArray(value.map { it.toString() }))
                else -> root.put(key, value)
            }
        }
        return root.toString(2)
    }

    fun importJson(raw: String): Boolean {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return false
        val editor = prefs.edit()
        root.keys().forEach { key ->
            when (val value = root.opt(key)) {
                is JSONObject -> Unit
                is JSONArray -> {
                    val set = buildSet {
                        for (index in 0 until value.length()) add(value.optString(index))
                    }
                    editor.putStringSet(key, set)
                }
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Double -> editor.putFloat(key, value.toFloat())
                is String -> editor.putString(key, value)
            }
        }
        editor.apply()
        return true
    }
}
