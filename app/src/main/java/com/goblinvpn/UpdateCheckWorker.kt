package com.goblinvpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val prefs = applicationContext.getSharedPreferences("goblin_app", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("update_notifications", false)) return@withContext Result.success()

        val response = runCatching {
            OkHttpClient().newCall(
                Request.Builder()
                    .url("https://api.github.com/repos/artembakhtarov15-byte/-1/releases/latest")
                    .header("Accept", "application/vnd.github+json")
                    .build()
            ).execute()
        }.getOrElse { return@withContext Result.retry() }

        val body = response.use { it.body.string() }
        if (!response.isSuccessful) return@withContext Result.retry()

        val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrElse {
            return@withContext Result.success()
        }
        val tag = root.get("tag_name")?.asString ?: ""
        val htmlUrl = root.get("html_url")?.asString
            ?: "https://github.com/artembakhtarov15-byte/-1/releases/latest"
        val current = applicationContext.packageManager
            .getPackageInfo(applicationContext.packageName, 0)
            .versionName
            .orEmpty()

        if (tag.removePrefix("v") != current && isNewer(tag, current)) {
            showUpdateNotification(tag, htmlUrl)
        }
        Result.success()
    }

    private fun isNewer(latest: String, current: String): Boolean {
        fun parts(value: String): List<Int> =
            value.removePrefix("v").split(".").mapNotNull { it.toIntOrNull() }
        val a = parts(latest)
        val b = parts(current)
        for (index in 0 until maxOf(a.size, b.size)) {
            val left = a.getOrElse(index) { 0 }
            val right = b.getOrElse(index) { 0 }
            if (left != right) return left > right
        }
        return false
    }

    private fun showUpdateNotification(tag: String, url: String) {
        val channelId = "goblin_updates"
        val notificationManager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Обновления Goblin VPN",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            notificationManager.createNotificationChannel(channel)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            applicationContext.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            action = MainActivity.ACTION_CHECK_UPDATES
            putExtra("update_tag", tag)
            putExtra("update_url", url)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            tag.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Доступно обновление Goblin VPN")
            .setContentText("Новая версия $tag готова к установке")
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(1001, notification)
    }
}
