package com.goblinvpn

import android.content.Context
import android.util.Base64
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

        val decoded = runCatching {
            String(Base64.decode(body.trim(), Base64.DEFAULT), Charsets.UTF_8)
        }.getOrDefault(body)
        val profiles = decoded.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { VlessProfile.parse(it) }
        if (profiles.isEmpty()) return@withContext Result.success()

        val store = ProfileStore(applicationContext)
        store.replaceSubscription(url, profiles)
        Result.success()
    }
}
