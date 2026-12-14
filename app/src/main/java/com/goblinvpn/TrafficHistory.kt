package com.goblinvpn

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TrafficRecord(
    val date: String,
    val uploadBytes: Long,
    val downloadBytes: Long
)

class TrafficHistory(context: Context) {
    private val prefs = context.getSharedPreferences("goblin_traffic", Context.MODE_PRIVATE)
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun record(uploadDelta: Long, downloadDelta: Long) {
        val date = dateFormat.format(Date())
        val records = allRaw().toMutableList()
        val index = records.indexOfFirst { it.optString("date") == date }
        val record = if (index >= 0) records[index] else JSONObject().put("date", date)
        record.put("upload", record.optLong("upload").coerceAtLeast(0) + uploadDelta.coerceAtLeast(0))
        record.put("download", record.optLong("download").coerceAtLeast(0) + downloadDelta.coerceAtLeast(0))
        if (index >= 0) records[index] = record else records.add(0, record)
        prefs.edit().putString("history", JSONArray(records.take(90)).toString()).apply()
    }

    fun all(): List<TrafficRecord> =
        allRaw().map {
            TrafficRecord(it.optString("date"), it.optLong("upload"), it.optLong("download"))
        }

    fun totals(days: Int): TrafficRecord {
        val records = all().take(days)
        return TrafficRecord(
            dateFormat.format(Date()),
            records.sumOf { it.uploadBytes },
            records.sumOf { it.downloadBytes }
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
