package com.goblinvpn

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class ServerMemory(context: Context) {
    private val prefs = context.getSharedPreferences("goblin_server_memory", Context.MODE_PRIVATE)

    fun record(uri: String, latencyMs: Long, success: Boolean) {
        val records = allRaw().associateByTo(mutableMapOf()) { it.optString("uri") }
        val record = records[uri] ?: JSONObject().put("uri", uri)
        val failures = record.optInt("failures")
        record.put("latency", if (success) latencyMs.coerceAtLeast(1) else record.optLong("latency"))
        record.put("failures", if (success) 0 else failures + 1)
        record.put("successes", record.optInt("successes") + if (success) 1 else 0)
        record.put("updatedAt", System.currentTimeMillis())
        records[uri] = record
        prefs.edit().putString("servers", JSONArray(records.values).toString()).apply()
    }

    fun fastest(profiles: List<VlessProfile>): VlessProfile? =
        profiles.minWithOrNull(
            compareBy<VlessProfile> { profile ->
                allRaw().firstOrNull { it.optString("uri") == profile.rawUri }
                    ?.let { it.optInt("failures") * 100000L + it.optLong("latency") }
                    ?: Long.MAX_VALUE
            }
        )

    private fun allRaw(): List<JSONObject> {
        val raw = prefs.getString("servers", "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        return buildList {
            for (index in 0 until array.length()) array.optJSONObject(index)?.let(::add)
        }
    }
}
