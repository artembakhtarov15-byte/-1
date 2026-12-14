package com.goblinvpn

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class ProfileStore(context: Context) {
    private val preferences = context.getSharedPreferences("goblin_profiles", Context.MODE_PRIVATE)
    private val qrPreferences = context.getSharedPreferences("goblin_qr_history", Context.MODE_PRIVATE)
    private val subscriptionPreferences =
        context.getSharedPreferences("goblin_subscriptions", Context.MODE_PRIVATE)

    fun all(): List<VlessProfile> {
        val raw = preferences.getString("profiles", "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                VlessProfile(
                    uuid = item.optString("uuid"),
                    host = item.optString("host"),
                    port = item.optInt("port"),
                    name = item.optString("name"),
                    rawUri = item.optString("rawUri"),
                    params = item.optJSONObject("params")?.let { params ->
                        buildMap {
                            params.keys().forEach { key -> put(key, params.optString(key)) }
                        }
                    } ?: emptyMap(),
                    protocol = item.optString("protocol").ifBlank { "vless" }
                ).takeIf { it.uuid.isNotBlank() && it.host.isNotBlank() && it.port > 0 }
                    ?.let(::add)
            }
        }
    }

    fun add(profile: VlessProfile) {
        val profiles = all().filterNot { it.rawUri == profile.rawUri }.toMutableList()
        profiles.add(0, profile)

        val array = JSONArray()
        profiles.forEach {
            array.put(
                JSONObject()
                    .put("uuid", it.uuid)
                    .put("host", it.host)
                    .put("port", it.port)
                    .put("name", it.name)
                    .put("rawUri", it.rawUri)
                    .put("protocol", it.protocol)
                    .put("params", JSONObject(it.params))
            )
        }
        preferences.edit().putString("profiles", array.toString()).apply()
    }

    fun remove(profile: VlessProfile) {
        val profiles = all().filterNot { it.rawUri == profile.rawUri }
        val array = JSONArray()
        profiles.forEach {
            array.put(
                JSONObject()
                    .put("uuid", it.uuid)
                    .put("host", it.host)
                    .put("port", it.port)
                    .put("name", it.name)
                    .put("rawUri", it.rawUri)
                    .put("protocol", it.protocol)
                    .put("params", JSONObject(it.params))
            )
        }
        preferences.edit().putString("profiles", array.toString()).apply()
    }

    fun replaceSubscription(url: String, profiles: List<VlessProfile>) {
        val previousUris = subscriptionPreferences.getStringSet(url, emptySet()).orEmpty()
        val nextProfiles = all().filterNot { it.rawUri in previousUris }.toMutableList()

        profiles.forEach { profile ->
            nextProfiles.removeAll { it.rawUri == profile.rawUri }
            nextProfiles.add(0, profile)
        }

        val array = JSONArray()
        nextProfiles.forEach {
            array.put(
                JSONObject()
                    .put("uuid", it.uuid)
                    .put("host", it.host)
                    .put("port", it.port)
                    .put("name", it.name)
                    .put("rawUri", it.rawUri)
                    .put("protocol", it.protocol)
                    .put("params", JSONObject(it.params))
            )
        }
        preferences.edit().putString("profiles", array.toString()).apply()
        subscriptionPreferences.edit()
            .putStringSet(url, profiles.mapTo(mutableSetOf()) { it.rawUri })
            .putLong("updated_${url.hashCode()}", System.currentTimeMillis())
            .putString("last_url", url)
            .apply()
    }

    fun subscriptionUris(url: String): Set<String> =
        subscriptionPreferences.getStringSet(url, emptySet()).orEmpty()

    fun recordQr(value: String) {
        val history = qrHistory().toMutableList()
        history.removeAll { it == value }
        history.add(0, value)
        qrPreferences.edit()
            .putString("history", JSONArray(history).toString())
            .apply()
    }

    fun qrHistory(): List<String> {
        val raw = qrPreferences.getString("history", "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        return buildList {
            for (index in 0 until array.length()) {
                val value = array.optString(index)
                if (value.isNotBlank()) add(value)
            }
        }.take(20)
    }

    fun exportJson(): String {
        val array = JSONArray()
        all().forEach { profile ->
            array.put(
                JSONObject()
                    .put("uuid", profile.uuid)
                    .put("host", profile.host)
                    .put("port", profile.port)
                    .put("name", profile.name)
                    .put("rawUri", profile.rawUri)
                    .put("protocol", profile.protocol)
                    .put("params", JSONObject(profile.params))
            )
        }
        return JSONObject().put("profiles", array).toString(2)
    }

    fun importJson(raw: String): Int {
        val root = runCatching { JSONObject(raw) }.getOrNull()
            ?: return 0
        val array = root.optJSONArray("profiles") ?: JSONArray()
        var added = 0
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val uri = item.optString("rawUri")
            val profile = VlessProfile.parse(uri)
            if (profile != null) {
                add(profile)
                added++
            }
        }
        return added
    }
}
