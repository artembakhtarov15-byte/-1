package com.goblinvpn

import android.content.Context
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import go.Seq
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean
import java.net.InetSocketAddress
import java.net.Socket

object XrayEngine {
    private const val TAG = "XrayEngine"
    private var controller: CoreController? = null
    private val initialized = AtomicBoolean(false)
    @Volatile var lastError: String = ""

    val isRunning: Boolean
        get() = controller?.isRunning == true

    fun start(context: Context, configJson: String, tunFd: Int, socksPort: Int = 10808): Boolean {
        stop()
        lastError = ""
        return try {
            initialize(context)
            val callback = object : CoreCallbackHandler {
                override fun startup(): Long {
                    if (BuildConfig.DEBUG) Log.i(TAG, "Xray core started")
                    TunnelLogStore.append(context, "Xray core started")
                    return 0
                }
                override fun shutdown(): Long {
                    if (BuildConfig.DEBUG) Log.i(TAG, "Xray core stopped")
                    TunnelLogStore.append(context, "Xray core stopped")
                    return 0
                }
                override fun onEmitStatus(status: Long, message: String?): Long {
                    if (BuildConfig.DEBUG) Log.i(TAG, "Xray status $status: $message")
                    TunnelLogStore.append(context, "Xray status $status: ${message.orEmpty()}")
                    return 0
                }
            }
            val nextController = Libv2ray.newCoreController(callback)
            nextController.startLoop(configJson, tunFd)
            if (!nextController.isRunning) {
                lastError = userMessage("Ядро Xray не запустилось")
                if (BuildConfig.DEBUG) Log.e(TAG, "Xray core did not start")
                TunnelLogStore.append(context, lastError)
                CrashReporter.send(context, "xray_socks_failed", lastError)
                false
            } else if (!waitForSocks(port = socksPort)) {
                if (BuildConfig.DEBUG) Log.e(TAG, "Xray SOCKS proxy did not become available")
                TunnelLogStore.append(context, lastError)
                CrashReporter.send(context, "xray_socks_failed", lastError)
                false
            } else {
                controller = nextController
                true
            }
        } catch (error: Throwable) {
            val rawError = error.message?.take(200)?.ifBlank { error.javaClass.simpleName }
                ?: error.javaClass.simpleName
            lastError = userMessage(rawError)
            if (BuildConfig.DEBUG) Log.e(TAG, "Xray start failed", error)
            TunnelLogStore.append(context, "Xray start failed: $lastError")
            CrashReporter.send(context, "xray_start_failed", lastError, error)
            false
        }
    }

    fun stop() {
        val existing = controller
        controller = null
        if (existing?.isRunning == true) {
            runCatching { existing.stopLoop() }
        }
    }

    fun userMessage(rawError: String): String {
        val normalized = rawError.lowercase()
        return when {
            "invalid xray.tun.fd" in normalized -> "Не удалось передать системный TUN-интерфейс ядру Xray. Переподключитесь или перезапустите приложение"
            "failed to start" in normalized || "startloop" in normalized -> "Ядро Xray не запустилось. Проверьте профиль и параметры транспортa"
            "socks" in normalized && "port" in normalized -> "Локальный SOCKS-порт недоступен. Проверьте настройки порта"
            "config" in normalized || "json" in normalized -> "Конфигурация профиля некорректна или неподдерживается"
            else -> rawError.take(200).ifBlank { "Неизвестная ошибка ядра Xray" }
        }
    }

    fun trafficStats(): String =
        runCatching { controller?.queryAllOutboundTrafficStats() ?: "" }.getOrDefault("")

    fun waitForSocks(timeoutMs: Long = 8000, port: Int = 10808): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val ready = runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("127.0.0.1", port), 500)
                    true
                }
            }.getOrDefault(false)
            if (ready) return true
            Thread.sleep(250)
        }
        lastError = userMessage("SOCKS-порт $port не стал доступен")
        return false
    }

    fun version(): String =
        runCatching { Libv2ray.checkVersionX() }.getOrDefault("Unknown")

    private fun initialize(context: Context) {
        if (initialized.compareAndSet(false, true)) {
            Seq.setContext(context.applicationContext)
            val assetsPath = context.getDir("xray-assets", Context.MODE_PRIVATE).absolutePath
            Libv2ray.initCoreEnv(assetsPath, "")
        }
    }
}
