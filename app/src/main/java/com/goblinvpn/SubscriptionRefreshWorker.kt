package com.goblinvpn

import android.content.Context
import androidx.work.CoroutineWorker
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
        val body = response.use { it.body.string() }
        if (!response.isSuccessful) return@withContext Result.retry()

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
                expiresAt = existing?.expiresAt,
                autoUpdateHours = existing?.autoUpdateHours
            )
            SubscriptionStore.save(applicationContext,
                existingSubscriptions.filterNot { it.id == updated.id } + updated)
        }
        Result.success()
    }
}
