package com.goblinvpn

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class SessionRecord(
    val profileName: String,
    val startedAt: Long,
    val endedAt: Long?,
    val status: String
)

class SessionHistory(context: Context) {
    private val prefs = context.getSharedPreferences("goblin_sessions", Context.MODE_PRIVATE)

    fun start(profileName: String): Long {
        val startedAt = System.currentTimeMillis()
        prefs.edit().putLong("current_start", startedAt)
            .putString("current_profile", profileName)
            .apply()
        return startedAt
    }

    fun stop(status: String) {
        val startedAt = prefs.getLong("current_start", 0L)
        if (startedAt == 0L) return
        val profileName = prefs.getString("current_profile", "Goblin VPN") ?: "Goblin VPN"
        val record = JSONObject()
            .put("profile", profileName)
            .put("startedAt", startedAt)
            .put("endedAt", System.currentTimeMillis())
            .put("status", status)
        val history = allRaw().toMutableList()
        history.add(0, record)
        prefs.edit()
            .putString("history", JSONArray(history.take(100)).toString())
            .remove("current_start")
            .remove("current_profile")
            .apply()
    }

    fun all(): List<SessionRecord> =
        allRaw().mapNotNull { item ->
            if (!item.has("startedAt")) null
            else SessionRecord(
                item.optString("profile"),
                item.optLong("startedAt"),
                item.optLong("endedAt").takeIf { it > 0 },
                item.optString("status")
            )
        }

    private fun allRaw(): List<JSONObject> {
        val raw = prefs.getString("history", "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        return buildList {
            for (index in 0 until array.length()) {
                array.optJSONObject(index)?.let(::add)
            }
        }
    }
}
