package com.goblinvpn

import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal const val SUBSCRIPTION_NEVER_EXPIRES = "never"
// Provider sentinels and malformed millisecond timestamps must not become distant dates.
private const val MAX_EXPIRY_EPOCH_SECONDS = 4_102_444_800L


data class ServerItem(
    val id: String,
    val name: String,
    val countryCode: String? = null,
    val flagEmoji: String? = null,
    val protocolLabel: String,
    val host: String,
    val port: Int,
    val rawConfig: String,
    val pingMs: Int? = null,
    val isFavorite: Boolean = false
)

data class SubscriptionProfile(
    val id: String,
    val name: String,
    val url: String? = null,
    val servers: List<ServerItem>,
    val activeServerId: String? = null,
    val expiresAt: String? = null,
    val trafficUsedBytes: Long? = null,
    val trafficTotalBytes: Long? = null,
    val autoUpdateHours: Int? = null
)

data class SubscriptionUsage(
    val uploadBytes: Long,
    val downloadBytes: Long,
    val usedBytes: Long,
    val totalBytes: Long?,
    val expiresAt: String?
)

object SubscriptionParser {
    fun parseUserInfo(header: String?): SubscriptionUsage? {
        if (header.isNullOrBlank()) return null
        val rawValues = header.split(';').mapNotNull { entry ->
            val parts = entry.trim().split('=', limit = 2)
            if (parts.size == 2) parts[0].trim().lowercase() to parts[1].trim() else null
        }.toMap()
        val values = rawValues.mapNotNull { (key, value) ->
            value.toLongOrNull()?.let { key to it }
        }.toMap()
        val upload = (values["upload"] ?: 0L).coerceAtLeast(0L)
        val download = (values["download"] ?: 0L).coerceAtLeast(0L)
        val used = if (Long.MAX_VALUE - upload < download) Long.MAX_VALUE else upload + download
        val total = values["total"]?.takeIf { it > 0L }
        val expiry = rawValues["expire"]?.let { rawExpiry ->
            val epochSeconds = rawExpiry.toLongOrNull()
            val digits = rawExpiry.removePrefix("-").removePrefix("+")
            val numericButOutOfRange = digits.isNotEmpty() && digits.all { it in '0'..'9' }
            when {
                epochSeconds == null && numericButOutOfRange -> SUBSCRIPTION_NEVER_EXPIRES
                epochSeconds == null -> null
                epochSeconds <= 0L || epochSeconds > MAX_EXPIRY_EPOCH_SECONDS -> SUBSCRIPTION_NEVER_EXPIRES
                else -> SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
                    .format(Date(epochSeconds * 1000L))
            }
        }
        if (rawValues.keys.none { it in setOf("upload", "download", "total", "expire") }) return null
        return SubscriptionUsage(
            uploadBytes = upload,
            downloadBytes = download,
            usedBytes = used,
            totalBytes = total,
            expiresAt = expiry
        )
    }

    fun decodePayload(payload: String): String {
        val trimmed = payload.trim()
        return decodeBase64(trimmed) ?: trimmed
    }

    fun decodeAndParse(payload: String): List<ServerItem> {
        val trimmed = payload.trim()
        val decoded = decodePayload(trimmed)
        val candidates = (extractCandidates(trimmed) + extractCandidates(decoded)).distinct()

        val result = mutableListOf<ServerItem>()
        candidates.forEach { candidate ->
            VlessProfile.parse(candidate)?.let { profile ->
                val (flag, countryCode, name) = serverNameParts(profile.name)
                val server = ServerItem(
                    id = rawServerId(candidate),
                    name = name,
                    countryCode = countryCode,
                    flagEmoji = flag,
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

    fun candidateCount(payload: String): Int {
        val trimmed = payload.trim()
        val decoded = decodePayload(trimmed)
        return (extractCandidates(trimmed) + extractCandidates(decoded)).distinct().size
    }

    fun protocolLabel(profile: VlessProfile): String {
        val protocol = when (profile.protocol.lowercase()) {
            "hy2", "hysteria2" -> "HYSTERIA2"
            else -> profile.protocol.uppercase()
        }
        val params = profile.params
        val transport = params["type"]?.uppercase()?.takeIf { it !in setOf("TCP", "") }
        val security = when (params["security"]?.lowercase()) {
            "reality" -> "REALITY"
            "tls" -> "TLS"
            "none", "", null -> if (profile.protocol.startsWith("hysteria")) "TLS" else null
            else -> params["security"]?.uppercase()
        }
        val parts = buildList {
            add(protocol)
            if (profile.protocol.startsWith("hysteria")) add("HYSTERIA")
            transport?.let(::add)
            security?.let(::add)
            if (profile.protocol == "vmess" || profile.protocol.startsWith("hysteria")) add("JSON")
        }
        return parts.joinToString(" | ")
    }

    private fun decodeBase64(value: String): String? {
        if (value.startsWith("{") || value.contains("://")) return null
        val compact = value.filterNot(Char::isWhitespace)
        if (compact.length < 8) return null
        return Base64Codec.decode(compact)
            ?.let { String(it, Charsets.UTF_8) }
            ?.takeIf { decoded -> decoded.any { it.isLetterOrDigit() } }
    }

    private fun extractCandidates(payload: String): List<String> {
        val candidates = linkedSetOf<String>()
        val uriPattern = Regex("(?i)(?:vless|vmess|trojan|hysteria2?|hy2|ss)://[^\\s\\\"'<>]+")
        uriPattern.findAll(payload).forEach { candidates += it.value.trimEnd(',', ';', ')', ']', '}') }
        payload.lineSequence()
            .map(String::trim)
            .filter { line -> line.startsWith("vless://", true) || line.startsWith("vmess://", true) ||
                line.startsWith("trojan://", true) || line.startsWith("hysteria://", true) ||
                line.startsWith("hysteria2://", true) || line.startsWith("hy2://", true) ||
                line.startsWith("ss://", true)
            }
            .forEach(candidates::add)

        runCatching { JsonParser.parseString(payload) }
            .getOrNull()
            ?.let { collectJsonStrings(it, candidates) }
        return candidates.toList()
    }

    private fun collectJsonStrings(value: JsonElement, candidates: MutableSet<String>) {
        when (value) {
            else -> when {
                value.isJsonObject -> value.asJsonObject.entrySet().forEach { (_, child) ->
                    collectJsonStrings(child, candidates)
                }
                value.isJsonArray -> value.asJsonArray.forEach { child -> collectJsonStrings(child, candidates) }
                value.isJsonPrimitive && value.asJsonPrimitive.isString -> {
                    val text = value.asString
                    if (text.contains("://")) extractCandidates(text).forEach(candidates::add)
                }
            }
        }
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
        val codePoints = name.codePoints().toArray()
        val flagIndex = codePoints.indices.firstOrNull { index ->
            codePoints[index] in 0x1F1E6..0x1F1FF &&
                codePoints.getOrNull(index + 1) in 0x1F1E6..0x1F1FF
        }
        if (flagIndex != null) {
            val first = codePoints[flagIndex]
            val second = codePoints[flagIndex + 1]
            val embeddedFlag = String(Character.toChars(first)) + String(Character.toChars(second))
            val code = charArrayOf(
                (first - 0x1F1E6 + 'A'.code).toChar(),
                (second - 0x1F1E6 + 'A'.code).toChar()
            ).concatToString()
            return Triple(embeddedFlag, code, name)
        }
        val autoName = name.lowercase().let {
            if (it.contains("auto") || it.contains("авто")) "Автовыбор" else name
        }
        if (autoName == "Автовыбор") return Triple("🔵", null, autoName)
        return Triple(null, null, autoName)
    }
}

object SubscriptionStore {
    const val ACTION_UPDATED = "com.goblinvpn.action.SUBSCRIPTIONS_UPDATED"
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
                                flagEmoji = server.optString("flagEmoji").ifBlank {
                                    server.optString("flag").ifBlank { null }
                                },
                                protocolLabel = server.optString("protocolLabel"),
                                host = server.optString("host"),
                                port = server.optInt("port"),
                                rawConfig = server.optString("rawConfig"),
                                pingMs = server.opt("pingMs") as? Int,
                                isFavorite = server.optBoolean("isFavorite", false)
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
                    trafficUsedBytes = item.optLong("trafficUsedBytes").takeIf { item.has("trafficUsedBytes") },
                    trafficTotalBytes = item.optLong("trafficTotalBytes").takeIf { item.has("trafficTotalBytes") },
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
                    .put("flagEmoji", server.flagEmoji)
                    .put("protocolLabel", server.protocolLabel)
                    .put("host", server.host)
                    .put("port", server.port)
                    .put("rawConfig", server.rawConfig)
                    .put("pingMs", server.pingMs)
                    .put("isFavorite", server.isFavorite))
            }
            array.put(JSONObject()
                .put("id", profile.id)
                .put("name", profile.name)
                .put("url", profile.url)
                .put("servers", servers.toString())
                .put("activeServerId", profile.activeServerId)
                .put("expiresAt", profile.expiresAt)
                .put("trafficUsedBytes", profile.trafficUsedBytes)
                .put("trafficTotalBytes", profile.trafficTotalBytes)
                .put("autoUpdateHours", profile.autoUpdateHours ?: 0))
        }
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY, array.toString())
            .apply()
        context.sendBroadcast(Intent(ACTION_UPDATED).setPackage(context.packageName))
    }
}
