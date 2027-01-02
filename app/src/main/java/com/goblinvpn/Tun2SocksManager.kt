package com.goblinvpn

import android.content.Context
import android.util.Log
import hev.htproxy.TProxyService
import java.io.File

object Tun2SocksManager {
    private const val TAG = "Tun2Socks"
    private var nativeLoaded = false
    private var started = false

    init {
        nativeLoaded = runCatching {
            System.loadLibrary("hev-socks5-tunnel")
            true
        }.getOrElse { error ->
            if (BuildConfig.DEBUG) Log.e(TAG, "Native tunnel is unavailable", error)
            false
        }
    }

    fun start(
        context: Context,
        tunFd: Int,
        socksPort: Int,
        username: String? = null,
        password: String? = null
    ): Boolean {
        if (!nativeLoaded) return false
        if (started) stop()

        val configFile = File(context.cacheDir, "tun2socks.yml")
        val authConfig = if (!username.isNullOrBlank() && !password.isNullOrBlank()) {
            "  username: '${username.toYamlString()}'\n  password: '${password.toYamlString()}'"
        } else {
            ""
        }
        val config = """
            misc:
              task-stack-size: 81920
              log-level: ${if (BuildConfig.DEBUG) "info" else "error"}
            tunnel:
              mtu: 1500
            socks5:
              port: $socksPort
              address: '127.0.0.1'
              udp: 'udp'
        $authConfig
        """.trimIndent()
        configFile.writeText(config)

        return runCatching {
            TProxyService.TProxyStartService(configFile.absolutePath, tunFd)
            started = true
            if (BuildConfig.DEBUG) Log.i(TAG, "TUN to SOCKS bridge started")
            true
        }.getOrElse { error ->
            if (BuildConfig.DEBUG) Log.e(TAG, "TUN to SOCKS bridge failed", error)
            false
        }
    }

    fun stop() {
        if (!started) return
        runCatching { TProxyService.TProxyStopService() }
            .onFailure { if (BuildConfig.DEBUG) Log.e(TAG, "Failed to stop TUN bridge", it) }
        started = false
    }

    fun stats(): TunnelTrafficStats {
        if (!nativeLoaded || !started) return TunnelTrafficStats.ZERO
        return try {
            TunnelTrafficStats.fromNativeCounters(TProxyService.TProxyGetStats())
        } catch (_: Exception) {
            TunnelTrafficStats.ZERO
        }
    }

    private fun String.toYamlString(): String = replace("'", "''")
}
