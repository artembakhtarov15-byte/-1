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
                    Log.i(TAG, "Xray core started")
                    return 0
                }
                override fun shutdown(): Long {
                    Log.i(TAG, "Xray core stopped")
                    return 0
                }
                override fun onEmitStatus(status: Long, message: String?): Long {
                    Log.i(TAG, "Xray status $status: $message")
                    return 0
                }
            }
            val nextController = Libv2ray.newCoreController(callback)
            nextController.startLoop(configJson, tunFd)
            if (!nextController.isRunning) {
                lastError = "Ядро Xray не запустилось"
                Log.e(TAG, lastError)
                CrashReporter.send(context, "xray_socks_failed", lastError)
                false
            } else if (!waitForSocks(port = socksPort)) {
                Log.e(TAG, lastError)
                CrashReporter.send(context, "xray_socks_failed", lastError)
                false
            } else {
                controller = nextController
                true
            }
        } catch (error: Throwable) {
            lastError = error.message?.take(200)?.ifBlank { error.javaClass.simpleName }
                ?: error.javaClass.simpleName
            Log.e(TAG, "Xray start failed: $lastError", error)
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
        lastError = "SOCKS-порт $port не стал доступен"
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
