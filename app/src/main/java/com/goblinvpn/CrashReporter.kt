package com.goblinvpn

import android.content.Context
import android.os.Build
import java.io.File
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object CrashReporter {
    private const val PREFS = "goblin_privacy"
    private const val CONSENT = "crash_reports_consent"
    private const val ENDPOINT = "crash_report_endpoint"

    private var originalHandler: Thread.UncaughtExceptionHandler? = null

    fun consentEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(CONSENT, false)

    fun setConsent(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(CONSENT, enabled)
            .apply()
    }

    fun endpoint(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(ENDPOINT, "")
            .orEmpty()

    fun setEndpoint(context: Context, endpoint: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(ENDPOINT, endpoint.trim())
            .apply()
    }

    fun install(context: Context) {
        if (originalHandler != null) return
        val appContext = context.applicationContext
        originalHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                saveLastCrash(appContext, thread, throwable)
                send(appContext, "uncaught", throwable.message ?: throwable.javaClass.simpleName, throwable)
            } finally {
                originalHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun send(context: Context, reportType: String, message: String, throwable: Throwable? = null) {
        if (!consentEnabled(context)) return
        val endpoint = endpoint(context).trim()
        if (endpoint.isBlank() || !endpoint.startsWith("https://", ignoreCase = true)) return

        val stack = throwable?.stackTraceToString().orEmpty()
        val payload = JSONObject()
            .put("app_version", appVersion(context))
            .put("android_version", Build.VERSION.RELEASE)
            .put("report_type", sanitize(reportType).take(64))
            .put("message", sanitize(message).take(500))
            .put("stack", sanitize(stack).take(8000))
            .toString()

        Thread {
            runCatching {
                OkHttpClient.Builder()
                    .callTimeout(8, TimeUnit.SECONDS)
                    .connectTimeout(8, TimeUnit.SECONDS)
                    .build()
                    .newCall(
                        Request.Builder()
                            .url(endpoint)
                            .post(payload.toRequestBody("application/json".toMediaType()))
                            .build()
                    )
                    .execute()
                    .close()
            }
        }.start()
    }

    fun sanitize(value: String): String {
        var clean = value
        clean = Regex("(?i)(vless|vmess|trojan|ss|hysteria2?)://[^\\s]+").replace(clean, "$1://[hidden]")
        clean = Regex("(?i)(uuid|password|secret|subscription)[\"'=:\\s]+[^\\s,&]+").replace(clean, "$1=[hidden]")
        clean = Regex("\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b").replace(clean, "[ip-hidden]")
        clean = Regex("[\\w.-]+@[\\w.-]+").replace(clean, "[email-hidden]")
        return clean
    }

    fun lastCrash(context: Context): String? {
        val file = crashFile(context)
        return file.takeIf { it.isFile }?.readText(Charsets.UTF_8)
    }

    private fun saveLastCrash(context: Context, thread: Thread, throwable: Throwable) {
        val file = crashFile(context)
        file.parentFile?.mkdirs()
        file.writeText(
            buildString {
                append("Thread: ").append(thread.name).append('\n')
                append("Time: ").append(System.currentTimeMillis()).append('\n')
                append(sanitize(throwable.stackTraceToString()))
            },
            Charsets.UTF_8
        )
    }

    private fun crashFile(context: Context): File =
        File(File(context.filesDir, "crash"), "last_crash.txt")

    private fun appVersion(context: Context): String =
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
        }.getOrDefault("unknown")
}
