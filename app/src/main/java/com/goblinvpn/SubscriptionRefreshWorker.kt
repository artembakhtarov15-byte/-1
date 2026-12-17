package com.goblinvpn

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class SubscriptionRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val url = applicationContext
            .getSharedPreferences("goblin_app", Context.MODE_PRIVATE)
            .getString("subscription_url", "")
            .orEmpty()
        if (url.isBlank()) return@withContext Result.success()

        val response = runCatching {
            OkHttpClient().newCall(Request.Builder().url(url).build()).execute()
        }.getOrElse { return@withContext Result.retry() }
        val successful = response.isSuccessful
        val subscriptionUsage = SubscriptionParser.parseUserInfo(response.header("Subscription-Userinfo"))
        val body = response.use { it.body.string() }
        if (!successful) return@withContext Result.retry()

        val decoded = SubscriptionParser.decodePayload(body)
        val servers = SubscriptionParser.decodeAndParse(decoded)
        if (servers.isEmpty()) return@withContext Result.success()

        val store = ProfileStore(applicationContext)
        servers.mapNotNull { VlessProfile.parse(it.rawConfig) }.forEach(store::add)

        val existingSubscriptions = SubscriptionStore.load(applicationContext)
        val existing = existingSubscriptions.firstOrNull { it.url == url }
        val activeUri = applicationContext
            .getSharedPreferences("goblin_app", Context.MODE_PRIVATE)
            .getString("selected_profile_uri", "")
            .orEmpty()
        val activeServerId = servers.firstOrNull { it.rawConfig == activeUri }?.id
            ?: existing?.activeServerId?.takeIf { id -> servers.any { it.id == id } }
            ?: servers.firstOrNull()?.id
        if (servers.isNotEmpty()) {
            val updated = SubscriptionProfile(
                id = existing?.id ?: java.util.UUID.nameUUIDFromBytes(url.toByteArray()).toString(),
                name = existing?.name ?: "Подписка",
                url = url,
                servers = servers,
                activeServerId = activeServerId,
                expiresAt = subscriptionUsage?.expiresAt ?: existing?.expiresAt,
                trafficUsedBytes = subscriptionUsage?.usedBytes ?: existing?.trafficUsedBytes,
                trafficTotalBytes = subscriptionUsage?.totalBytes ?: existing?.trafficTotalBytes,
                autoUpdateHours = existing?.autoUpdateHours
            )
            SubscriptionStore.save(applicationContext,
                existingSubscriptions.filterNot { it.id == updated.id } + updated)
        }
        applicationContext.getSharedPreferences("goblin_app", Context.MODE_PRIVATE)
            .edit()
            .putLong("last_subscription_refresh_millis", System.currentTimeMillis())
            .apply()
        Result.success()
    }
}

object SubscriptionRefreshScheduler {
    fun enqueueIfStale(context: Context) {
        val prefs = context.getSharedPreferences("goblin_app", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("subscription_auto_refresh", false)) return
        if (prefs.getString("subscription_url", "").isNullOrBlank()) return
        val intervalHours = prefs.getInt("subscription_refresh_hours", 6)
            .takeIf { it in setOf(1, 6, 12, 24) } ?: 6
        val lastRefresh = prefs.getLong("last_subscription_refresh_millis", 0L)
        if (System.currentTimeMillis() - lastRefresh < intervalHours * 60L * 60L * 1000L) return

        val request = OneTimeWorkRequestBuilder<SubscriptionRefreshWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "subscription_refresh_on_network",
            ExistingWorkPolicy.KEEP,
            request
        )
    }
}
