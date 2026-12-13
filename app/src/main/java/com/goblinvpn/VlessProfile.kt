package com.goblinvpn

import java.net.URI
import java.net.URLDecoder

data class VlessProfile(
    val uuid: String,
    val host: String,
    val port: Int,
    val name: String,
    val rawUri: String,
    val params: Map<String, String>
) {
    companion object {
        fun parse(uri: String): VlessProfile? {
            val trimmed = uri.trim()
            if (!trimmed.startsWith("vless://", ignoreCase = true)) return null

            val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return null
            val uuid = parsed.userInfo?.takeIf { it.isNotBlank() } ?: return null
            val host = parsed.host?.takeIf { it.isNotBlank() } ?: return null
            val port = parsed.port.takeIf { it > 0 } ?: return null
            val fragment = parsed.rawFragment
                ?.takeIf { it.isNotBlank() }
                ?.let { URLDecoder.decode(it, Charsets.UTF_8.name()) }
            val name = fragment?.takeIf { it.isNotBlank() } ?: "$host:$port"
            val params = parsed.rawQuery
                ?.split("&")
                ?.mapNotNull { item ->
                    val parts = item.split("=", limit = 2)
                    if (parts.isEmpty()) null
                    else parts[0] to URLDecoder.decode(
                        parts.getOrElse(1) { "" },
                        Charsets.UTF_8.name()
                    )
                }
                ?.associate { it }
                ?: emptyMap()

            return VlessProfile(
                uuid = uuid,
                host = host,
                port = port,
                name = name,
                rawUri = trimmed,
                params = params
            )
        }
    }
}
