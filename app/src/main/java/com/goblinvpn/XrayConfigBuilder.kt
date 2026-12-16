package com.goblinvpn

import com.google.gson.GsonBuilder

data class XrayRuntimeOptions(
    val socksPort: Int = 10808,
    val socksAuthEnabled: Boolean = false,
    val socksUsername: String = "",
    val socksPassword: String = "",
    val socksAddress: String = "127.0.0.1",
    val sniffing: Boolean = true,
    val logLevel: String = "warning",
    val muxEnabled: Boolean = false,
    val lanViaProxy: Boolean = false
)

object XrayConfigBuilder {
    fun build(profile: VlessProfile, options: XrayRuntimeOptions = XrayRuntimeOptions()): String {
        val params = profile.params
        val security = params["security"] ?: "none"
        val network = params["type"] ?: "tcp"
        val serverName = params["sni"] ?: params["host"] ?: profile.host
        val fingerprint = params["fp"]?.takeIf { it.isNotBlank() }
        val alpn = params["alpn"]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?: emptyList()

        val outbound = linkedMapOf<String, Any>("tag" to "proxy")
        if (profile.protocol == "vmess") {
            val user = linkedMapOf(
                "id" to profile.uuid,
                "alterId" to 0,
                "security" to (params["cipher"] ?: "auto")
            )
            outbound["protocol"] = "vmess"
            outbound["settings"] = linkedMapOf("vnext" to listOf(
                linkedMapOf("address" to profile.host, "port" to profile.port, "users" to listOf(user))
            ))
        } else if (profile.protocol == "trojan") {
            outbound["protocol"] = "trojan"
            outbound["settings"] = linkedMapOf("servers" to listOf(
                linkedMapOf("address" to profile.host, "port" to profile.port,
                    "password" to (params["password"] ?: profile.uuid))
            ))
        } else if (profile.protocol == "shadowsocks") {
            outbound["protocol"] = "shadowsocks"
            outbound["settings"] = linkedMapOf("servers" to listOf(
                linkedMapOf("address" to profile.host, "port" to profile.port,
                    "method" to (params["method"] ?: "aes-256-gcm"),
                    "password" to (params["password"] ?: profile.uuid))
            ))
        } else if (profile.protocol == "hysteria2") {
            outbound["protocol"] = "hysteria2"
            outbound["settings"] = linkedMapOf(
                "servers" to listOf(
                    linkedMapOf(
                        "address" to profile.host,
                        "port" to profile.port,
                        "password" to (params["password"] ?: profile.uuid),
                        "sni" to (params["sni"] ?: profile.host),
                        "insecure" to (params["insecure"]?.toBooleanStrictOrNull() ?: false)
                    )
                )
            )
        } else {
            val user = linkedMapOf<String, Any>(
                "id" to profile.uuid,
                "encryption" to (params["encryption"] ?: "none")
            )
            params["flow"]?.takeIf { it.isNotBlank() }?.let { user["flow"] = it }
            outbound["protocol"] = "vless"
            outbound["settings"] = linkedMapOf(
                "vnext" to listOf(
                    linkedMapOf(
                        "address" to profile.host,
                        "port" to profile.port,
                        "users" to listOf(user)
                    )
                )
            )
        }

        val streamSettings = linkedMapOf<String, Any>(
            "network" to network,
            "security" to security
        )

        if (security == "tls") {
            val tlsSettings = linkedMapOf<String, Any>(
                "serverName" to serverName,
                "allowInsecure" to (params["allowInsecure"]?.toBooleanStrictOrNull() ?: false)
            )
            fingerprint?.let { tlsSettings["fingerprint"] = it }
            if (alpn.isNotEmpty()) {
                tlsSettings["alpn"] = alpn
            }
            streamSettings["tlsSettings"] = tlsSettings
        } else if (security == "reality") {
            val realitySettings = linkedMapOf<String, Any>("serverName" to serverName)
            fingerprint?.let { realitySettings["fingerprint"] = it }
            params["pbk"]?.takeIf { it.isNotBlank() }?.let { realitySettings["publicKey"] = it }
            params["sid"]?.takeIf { it.isNotBlank() }?.let { realitySettings["shortId"] = it }
            params["spiderX"]?.takeIf { it.isNotBlank() }?.let { realitySettings["spiderX"] = it }
            streamSettings["realitySettings"] = realitySettings
        }

        when (network) {
            "ws" -> {
                val wsHeaders = linkedMapOf<String, Any>()
                params["host"]?.takeIf { it.isNotBlank() }?.let { wsHeaders["Host"] = it }
                streamSettings["wsSettings"] = linkedMapOf(
                    "path" to (params["path"] ?: "/"),
                    "headers" to wsHeaders
                )
            }
            "grpc" -> {
                streamSettings["grpcSettings"] = linkedMapOf(
                    "serviceName" to (params["serviceName"] ?: ""),
                    "multiMode" to (params["mode"] == "multi")
                )
            }
            "xhttp" -> {
                streamSettings["xhttpSettings"] = linkedMapOf(
                    "path" to (params["path"] ?: "/")
                )
            }
            "tcp" -> {
                val headerType = params["headerType"] ?: "none"
                if (headerType != "none") {
                    streamSettings["tcpSettings"] = linkedMapOf(
                        "header" to linkedMapOf("type" to headerType)
                    )
                }
            }
        }
        outbound["streamSettings"] = streamSettings
        if (options.muxEnabled) {
            outbound["mux"] = linkedMapOf("enabled" to true, "concurrency" to -1)
        }

        val socksSettings = linkedMapOf<String, Any>(
            "auth" to if (options.socksAuthEnabled) "password" else "noauth",
            "udp" to true
        )
        if (options.socksAuthEnabled) {
            socksSettings["accounts"] = listOf(
                linkedMapOf("user" to options.socksUsername, "pass" to options.socksPassword)
            )
        }
        val inbound = linkedMapOf<String, Any>(
            "tag" to "socks-in",
            "listen" to options.socksAddress,
            "port" to options.socksPort,
            "protocol" to "socks",
            "settings" to socksSettings,
            "sniffing" to linkedMapOf(
                "enabled" to options.sniffing,
                "destOverride" to listOf("http", "tls", "quic")
            )
        )

        val routingRules = mutableListOf<Map<String, Any>>()
        if (!options.lanViaProxy) {
            routingRules += linkedMapOf(
                "type" to "field",
                "ip" to listOf("10.0.0.0/8", "127.0.0.0/8", "192.168.0.0/16", "172.16.0.0/12"),
                "outboundTag" to "direct"
            )
        }
        routingRules += listOf(
            linkedMapOf("type" to "field", "network" to "tcp", "outboundTag" to "proxy"),
            linkedMapOf("type" to "field", "network" to "udp", "outboundTag" to "proxy")
        )

        val config = linkedMapOf<String, Any>(
            "log" to linkedMapOf("loglevel" to options.logLevel.lowercase()),
            "dns" to linkedMapOf(
                "servers" to listOf("1.1.1.1", "8.8.8.8"),
                "queryStrategy" to "UseIPv4"
            ),
            "inbounds" to listOf(inbound),
            "outbounds" to listOf(
                outbound,
                linkedMapOf("protocol" to "freedom", "tag" to "direct")
            ),
            "routing" to linkedMapOf(
                "domainStrategy" to "IPIfNonMatch",
                "rules" to routingRules
            )
        )
        return GsonBuilder().setPrettyPrinting().create().toJson(config)
    }

    private fun String.toBooleanStrictOrNull(): Boolean? =
        when (lowercase()) {
            "true" -> true
            "false" -> false
            else -> null
        }
}
