package com.goblinvpn

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder


data class ServerItem(
    val id: String,
    val name: String,
    val countryCode: String? = null,
    val flag: String? = null,
    val protocolLabel: String,
    val host: String,
    val port: Int,
    val rawConfig: String,
    val pingMs: Int? = null
)

data class SubscriptionProfile(
    val id: String,
    val name: String,
    val url: String? = null,
    val servers: List<ServerItem>,
    val activeServerId: String? = null,
    val expiresAt: String? = null,
    val autoUpdateHours: Int? = null
)

object SubscriptionParser {
    fun decodeAndParse(payload: String): List<ServerItem> {
        val trimmed = payload.trim()
        val decoded = try {
            val normalized = trimmed.replace('-', '+').replace('_', '/')
            String(java.util.Base64.getDecoder().decode(normalized), Charsets.UTF_8)
        } catch (_: Throwable) {
            trimmed
        }

        val candidates = buildList {
            if (trimmed.startsWith("{")) add(trimmed)
            if (decoded.startsWith("{")) add(decoded)
            addAll(decoded.lineSequence().map(String::trim).filter(String::isNotEmpty))
            addAll(trimmed.lineSequence().map(String::trim).filter(String::isNotEmpty))
        }.distinct()

        val result = mutableListOf<ServerItem>()
        candidates.forEach { candidate ->
            VlessProfile.parse(candidate)?.let { profile ->
                val (flag, countryCode, name) = serverNameParts(profile.name)
                val server = ServerItem(
                    id = rawServerId(candidate),
                    name = name,
                    countryCode = countryCode,
                    flag = flag,
                    protocolLabel = protocolLabel(profile),
                    host = profile.host,
                    port = profile.port,
                    rawConfig = candidate
                )
                if (result.none { it.rawConfig == candidate }) result.add(server)
            }
        }
        return result
    }

    fun protocolLabel(profile: VlessProfile): String {
        val protocol = profile.protocol.uppercase().replace("HY2", "HYSTERIA2")
        val params = profile.params
        val transport = params["type"]?.uppercase() ?: "TCP"
        val security = when (params["security"]?.lowercase()) {
            "reality" -> "REALITY"
            "tls" -> "TLS"
            "none", "", null -> null
            else -> params["security"]?.uppercase()
        }
        val extra = buildList {
            if (profile.protocol == "vmess") add("JSON")
            when (profile.protocol) {
                "hysteria", "hysteria2" -> add("HYSTERIA")
            }
        }
        return listOfNotNull(protocol, transport.takeIf { it != "TCP" }, security, extra.firstOrNull())
            .distinct()
            .joinToString(" | ")
    }

    private fun rawServerId(rawConfig: String): String {
        val sha = java.security.MessageDigest.getInstance("SHA-256")
            .digest(rawConfig.toByteArray(Charsets.UTF_8))
            .joinToString("", transform = { "%02x".format(it) })
        return sha.take(16)
    }

    private fun serverNameParts(rawName: String): Triple<String?, String?, String> {
        val name = rawName.trim().ifBlank { "Сервер" }
        val countryMap = mapOf(
            "франц" to ("FR" to "🇫🇷"), "france" to ("FR" to "🇫🇷"),
            "герман" to ("DE" to "🇩🇪"), "germany" to ("DE" to "🇩🇪"),
            "сша" to ("US" to "🇺🇸"), "usa" to ("US" to "🇺🇸"), "united states" to ("US" to "🇺🇸"),
            "нидерланд" to ("NL" to "🇳🇱"), "nether" to ("NL" to "🇳🇱"),
            "пол" to ("PL" to "🇵🇱"), "poland" to ("PL" to "🇵🇱"),
            "росси" to ("RU" to "🇷🇺"), "russia" to ("RU" to "🇷🇺")
        )
        val lower = name.lowercase()
        val match = countryMap.entries.firstOrNull { lower.contains(it.key) }?.value
        if (match != null) return Triple(match.second, match.first, name)
        val autoName = name.lowercase().let { if (it.contains("auto") || it.contains("авто")) "Автовыбор" else name }
        return Triple(null, null, autoName)
    }
}

object SubscriptionStore {
    private const val FILE = "goblin_subscriptions"
    private const val KEY = "subscriptions"

    fun load(context: Context): List<SubscriptionProfile> {
        val raw = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, "[]").orEmpty()
        val array = runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val servers = JSONArray(item.optString("servers")).let { serverArray ->
                    buildList {
                        for (j in 0 until serverArray.length()) {
                            val server = serverArray.optJSONObject(j) ?: continue
                            add(ServerItem(
                                id = server.optString("id"),
                                name = server.optString("name"),
                                countryCode = server.optString("countryCode").ifBlank { null },
                                flag = server.optString("flag").ifBlank { null },
                                protocolLabel = server.optString("protocolLabel"),
                                host = server.optString("host"),
                                port = server.optInt("port"),
                                rawConfig = server.optString("rawConfig"),
                                pingMs = server.opt("pingMs") as? Int
                            ))
                        }
                    }
                }
                add(SubscriptionProfile(
                    id = item.optString("id"),
                    name = item.optString("name"),
                    url = item.optString("url").ifBlank { null },
                    servers = servers,
                    activeServerId = item.optString("activeServerId").ifBlank { null },
                    expiresAt = item.optString("expiresAt").ifBlank { null },
                    autoUpdateHours = item.optInt("autoUpdateHours").takeIf { it > 0 }
                ))
            }
        }
    }

    fun save(context: Context, profiles: List<SubscriptionProfile>) {
        val array = JSONArray()
        profiles.forEach { profile ->
            val servers = JSONArray()
            profile.servers.forEach { server ->
                servers.put(JSONObject()
                    .put("id", server.id)
                    .put("name", server.name)
                    .put("countryCode", server.countryCode)
                    .put("flag", server.flag)
                    .put("protocolLabel", server.protocolLabel)
                    .put("host", server.host)
                    .put("port", server.port)
                    .put("rawConfig", server.rawConfig)
                    .put("pingMs", server.pingMs))
            }
            array.put(JSONObject()
                .put("id", profile.id)
                .put("name", profile.name)
                .put("url", profile.url)
                .put("servers", servers.toString())
                .put("activeServerId", profile.activeServerId)
                .put("expiresAt", profile.expiresAt)
                .put("autoUpdateHours", profile.autoUpdateHours ?: 0))
        }
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY, array.toString())
            .apply()
    }
}
