package com.goblinvpn

import java.net.URI
import java.net.URLDecoder
import com.google.gson.JsonObject
import com.google.gson.JsonParser

data class VlessProfile(
    val uuid: String,
    val host: String,
    val port: Int,
    val name: String,
    val rawUri: String,
    val params: Map<String, String>,
    val protocol: String = "vless"
) {
    companion object {
        fun parse(uri: String): VlessProfile? {
            val trimmed = uri.trim()
            return when {
                trimmed.startsWith("vless://", ignoreCase = true) -> parseVless(trimmed)
                trimmed.startsWith("trojan://", ignoreCase = true) -> parseStandard(trimmed, "trojan")
                trimmed.startsWith("hysteria2://", ignoreCase = true) ||
                    trimmed.startsWith("hy2://", ignoreCase = true) -> parseStandard(trimmed, "hysteria2")
                trimmed.startsWith("hysteria://", ignoreCase = true) -> parseStandard(trimmed, "hysteria")
                trimmed.startsWith("vmess://", ignoreCase = true) -> parseVmess(trimmed)
                trimmed.startsWith("ss://", ignoreCase = true) -> parseShadowsocks(trimmed)
                else -> null
            }
        }

        private fun parseVless(uri: String): VlessProfile? {
            val parsed = runCatching { URI(uri) }.getOrNull() ?: return null
            val uuid = parsed.userInfo?.takeIf { it.isNotBlank() } ?: return null
            val host = parsed.host?.takeIf(::isValidHost) ?: return null
            val port = parsed.port.takeIf { it in 1..65535 } ?: return null
            val name = parsed.rawFragment?.takeIf { it.isNotBlank() }
                ?.let { URLDecoder.decode(it, Charsets.UTF_8.name()) } ?: "$host:$port"
            return VlessProfile(uuid, host, port, name, uri, queryParams(parsed), "vless")
        }

        private fun parseStandard(uri: String, protocol: String): VlessProfile? {
            val parsed = runCatching { URI(uri) }.getOrNull() ?: return null
            val secret = parsed.userInfo?.takeIf { it.isNotBlank() }
                ?: parsed.rawUserInfo?.takeIf { it.isNotBlank() }
            val host = parsed.host?.takeIf(::isValidHost) ?: return null
            val port = parsed.port.takeIf { it in 1..65535 } ?: return null
            val name = parsed.rawFragment?.takeIf { it.isNotBlank() }
                ?.let { URLDecoder.decode(it, Charsets.UTF_8.name()) } ?: "$host:$port"
            val params = queryParams(parsed).toMutableMap()
            if (!secret.isNullOrBlank()) params["password"] = secret
            return VlessProfile(secret ?: "", host, port, name, uri, params, protocol)
        }

        private fun parseVmess(uri: String): VlessProfile? {
            val encoded = uri.substringAfter("://")
            val bytes = decodeBase64(encoded) ?: return null
            val json = runCatching {
                JsonParser.parseString(String(bytes, Charsets.UTF_8)).asJsonObject
            }.getOrNull() ?: return null
            val host = json.string("add").takeIf(::isValidHost) ?: return null
            val port = json.string("port").toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
            val uuid = json.string("id")
            val name = json.string("ps").takeIf { it.isNotBlank() } ?: "$host:$port"
            val params = mutableMapOf(
                "security" to json.string("tls").ifBlank { "none" },
                "type" to json.string("net").ifBlank { "tcp" },
                "path" to json.string("path").ifBlank { "/" },
                "host" to json.string("host").ifBlank { host },
                "sni" to json.string("sni").ifBlank { json.string("host").ifBlank { host } },
                "cipher" to json.string("scy").ifBlank { "auto" }
            )
            return VlessProfile(uuid, host, port, name, uri, params, "vmess")
        }

        private fun parseShadowsocks(uri: String): VlessProfile? {
            val parsed = runCatching { URI(uri) }.getOrNull() ?: return null
            val name = parsed.rawFragment?.takeIf { it.isNotBlank() }
                ?.let { URLDecoder.decode(it, Charsets.UTF_8.name()) } ?: parsed.host.orEmpty()
            val credentials = parsed.userInfo?.takeIf { it.isNotBlank() }
                ?: uri.substringAfter("://").substringBefore("@")
            val decoded = String(decodeBase64(credentials) ?: return null, Charsets.UTF_8)
            val method = decoded.substringBefore(":").takeIf { it.isNotBlank() } ?: return null
            val password = decoded.substringAfter(":", "").takeIf { it.isNotBlank() } ?: return null
            val host = parsed.host?.takeIf(::isValidHost)
                ?: uri.substringAfter("@").substringBefore(":").takeIf(::isValidHost)
                ?: return null
            val port = parsed.port.takeIf { it in 1..65535 }
                ?: uri.substringAfter("@").substringAfter(":").substringBefore("#").toIntOrNull()
                ?: return null
            return VlessProfile(password, host, port, name, uri,
                mapOf("method" to method, "password" to password), "shadowsocks")
        }

        private fun isValidHost(host: String): Boolean =
            host.isNotBlank() &&
                host.length <= 253 &&
                host.none { it.isWhitespace() || it == '/' || it == '\\' }

        private fun decodeBase64(value: String): ByteArray? {
            return Base64Codec.decode(value)
        }

        private fun JsonObject.string(key: String): String =
            runCatching { get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty() }
                .getOrDefault("")

        private fun queryParams(parsed: URI): Map<String, String> =
            parsed.rawQuery?.split("&")?.mapNotNull { item ->
                val parts = item.split("=", limit = 2)
                if (parts.isEmpty()) null
                else parts[0] to URLDecoder.decode(parts.getOrElse(1) { "" }, Charsets.UTF_8.name())
            }?.associate { it } ?: emptyMap()
    }
}
