package com.goblinvpn

import android.content.Context
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import go.Seq
import java.util.concurrent.atomic.AtomicBoolean

object XrayEngine {
    private var controller: CoreController? = null
    private val initialized = AtomicBoolean(false)

    val isRunning: Boolean
        get() = controller?.isRunning == true

    fun start(context: Context, configJson: String, tunFd: Int): Boolean {
        stop()
        return try {
            initialize(context)
            val callback = object : CoreCallbackHandler {
                override fun startup(): Long = 0
                override fun shutdown(): Long = 0
                override fun onEmitStatus(status: Long, message: String?): Long = 0
            }
            val nextController = Libv2ray.newCoreController(callback)
            nextController.startLoop(configJson, tunFd)
            if (!nextController.isRunning) {
                false
            } else {
                controller = nextController
                true
            }
        } catch (_: Exception) {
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
