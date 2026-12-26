package com.goblinvpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VlessProfileTest {
    @Test
    fun parsesVlessRealityLink() {
        val link = "vless://550e8400-e29b-41d4-a716-446655440000@example.com:443" +
            "?security=reality&encryption=none&type=tcp&sni=example.com&fp=chrome&pbk=public-key&sid=1234abcd#Server"

        val profile = VlessProfile.parse(link)

        assertNotNull(profile)
        assertEquals("550e8400-e29b-41d4-a716-446655440000", profile!!.uuid)
        assertEquals("example.com", profile.host)
        assertEquals(443, profile.port)
        assertEquals("Server", profile.name)
        assertEquals("reality", profile.params["security"])
        assertEquals("public-key", profile.params["pbk"])
    }

    @Test
    fun buildsXrayConfigWithReality() {
        val profile = VlessProfile.parse(
            "vless://550e8400-e29b-41d4-a716-446655440000@example.com:443" +
                "?security=reality&encryption=none&type=tcp&sni=example.com&fp=chrome&pbk=public-key&sid=1234abcd#Server"
        )!!

        val config = XrayConfigBuilder.build(profile)

        assertTrue(config.contains("\"protocol\": \"vless\""))
        assertTrue(config.contains("\"address\": \"example.com\""))
        assertTrue(config.contains("\"security\": \"reality\""))
    }

    @Test
    fun rejectsInvalidLink() {
        assertEquals(null, VlessProfile.parse("https://example.com"))
        assertEquals(null, VlessProfile.parse("vless://550e8400-e29b-41d4-a716-446655440000/example.com:443"))
        assertEquals(null, VlessProfile.parse("vless://550e8400-e29b-41d4-a716-446655440000@example.com:70000"))
        assertEquals(null, VlessProfile.parse("vless://550e8400-e29b-41d4-a716-446655440000@bad host:443"))
    }

    @Test
    fun parsesSubscriptionBase64Servers() {
        val payload = listOf(
            "vless://550e8400-e29b-41d4-a716-446655440000@fr.example.com:443?security=tls&type=ws&sni=fr.example.com#France%20%F0%9F%94%A5",
            "hysteria2://password@us.example.com:8443?security=tls&sni=us.example.com#USA%20Auto"
        ).joinToString("\n")
        val encoded = java.util.Base64.getEncoder().encodeToString(payload.toByteArray(Charsets.UTF_8))

        val servers = SubscriptionParser.decodeAndParse(encoded)

        assertEquals(2, servers.size)
        assertTrue(servers.any { it.flagEmoji == "🇫🇷" || it.countryCode == "FR" })
        assertTrue(servers.any { it.protocolLabel.contains("HYSTERIA") })
    }

    @Test
    fun parsesSingleServerFromNestedJsonSubscription() {
        val uri = "vless://550e8400-e29b-41d4-a716-446655440000@fr.example.com:443" +
            "?security=tls&type=ws#%F0%9F%87%AB%F0%9F%87%B7%20France%20%F0%9F%94%A5"
        val json = "{\"subscription\":{\"servers\":[{\"rawConfig\":\"$uri\"}]}}"

        val servers = SubscriptionParser.decodeAndParse(json)

        assertEquals(1, servers.size)
        assertEquals("FR", servers.single().countryCode)
        assertEquals("🇫🇷", servers.single().flagEmoji)
        assertEquals("VLESS | WS | TLS", servers.single().protocolLabel)
        assertTrue(servers.single().name.contains("France"))
    }

    @Test
    fun parsesVmessTrojanAndHysteria2SubscriptionEntries() {
        val vmessConfig = """{"add":"vmess.example.com","port":"443","id":"vmess-id","ps":"VMess"}"""
        val vmessLink = "vmess://" + java.util.Base64.getEncoder()
            .encodeToString(vmessConfig.toByteArray(Charsets.UTF_8))
        val payload = listOf(
            vmessLink,
            "trojan://secret@trojan.example.com:443#Trojan",
            "hysteria2://secret@hy2.example.com:443#Hysteria"
        ).joinToString("\n")

        val servers = SubscriptionParser.decodeAndParse(payload)

        assertEquals(3, servers.size)
        assertTrue(servers.any { it.protocolLabel.startsWith("VMESS") })
        assertTrue(servers.any { it.protocolLabel.startsWith("TROJAN") })
        assertTrue(servers.any { it.protocolLabel.startsWith("HYSTERIA2") })
    }

    @Test
    fun keepsValidSubscriptionEntriesAndCountsMalformedOnes() {
        val payload = listOf(
            "vless://550e8400-e29b-41d4-a716-446655440000@valid.example.com:443#Valid",
            "vless://broken-config"
        ).joinToString("\n")

        assertEquals(2, SubscriptionParser.candidateCount(payload))
        assertEquals(1, SubscriptionParser.decodeAndParse(payload).size)
    }

    @Test
    fun labelsHysteriaAndMarksAutoSelection() {
        val hysteria = SubscriptionParser.decodeAndParse(
            "hysteria2://secret@auto.example.com:443#Auto"
        ).single()

        assertEquals("Автовыбор", hysteria.name)
        assertEquals("🔵", hysteria.flagEmoji)
        assertTrue(hysteria.protocolLabel.startsWith("HYSTERIA2 | HYSTERIA"))
        assertTrue(hysteria.protocolLabel.endsWith("TLS | JSON"))
    }

    @Test
    fun extractsCountryCodeFromFlagOnlyRemark() {
        val server = SubscriptionParser.decodeAndParse(
            "trojan://secret@jp.example.com:443#%F0%9F%87%AF%F0%9F%87%B5"
        ).single()

        assertEquals("JP", server.countryCode)
        assertEquals("🇯🇵", server.flagEmoji)
    }

    @Test
    fun parsesSubscriptionUserInfoQuotaAndExpiry() {
        val usage = SubscriptionParser.parseUserInfo(
            "upload=1024; download=2048; total=8192; expire=1900000000"
        )

        assertNotNull(usage)
        assertEquals(1024L, usage!!.uploadBytes)
        assertEquals(2048L, usage.downloadBytes)
        assertEquals(3072L, usage.usedBytes)
        assertEquals(8192L, usage.totalBytes)
        assertNotNull(usage.expiresAt)
        assertTrue(usage.expiresAt!!.matches(Regex("""\d{2}\.\d{2}\.\d{4}""")))
    }

    @Test
    fun treatsNonPositiveAndUnreasonablyLargeSubscriptionExpiryAsNever() {
        listOf(
            "expire=0",
            "expire=-1",
            "expire=9999999999",
            "expire=9223372036854775807",
            "expire=999999999999999999999999999"
        )
            .forEach { header ->
                assertEquals(
                    SUBSCRIPTION_NEVER_EXPIRES,
                    SubscriptionParser.parseUserInfo(header)?.expiresAt
                )
            }
    }

    @Test
    fun translatesInvalidTunFdError() {
        val message = XrayEngine.userMessage("invalid xray.tun.fd: bad file descriptor")
        assertTrue(message.contains("TUN-интерфейс"))
        assertTrue(message.contains("Xray"))
    }

    @Test
    fun buildsXrayConfigWithRuntimeOptions() {
        val profile = VlessProfile.parse(
            "vless://550e8400-e29b-41d4-a716-446655440000@example.com:443" +
                "?security=tls&encryption=none&type=tcp&sni=example.com#Server"
        )!!

        val config = XrayConfigBuilder.build(
            profile,
            XrayRuntimeOptions(
                socksPort = 20808,
                socksAuthEnabled = true,
                socksUsername = "goblin_test",
                socksPassword = "secret",
                sniffing = false,
                muxEnabled = true
            )
        )

        assertTrue(config.contains("\"port\": 20808"))
        assertTrue(config.contains("\"auth\": \"password\""))
        assertTrue(config.contains("\"user\": \"goblin_test\""))
        assertTrue(config.contains("\"enabled\": false"))
        assertTrue(config.contains("\"enabled\": true"))
    }

    @Test
    fun buildsXrayConfigWithMuxAndDirectLanRoutes() {
        val profile = VlessProfile.parse(
            "vless://550e8400-e29b-41d4-a716-446655440000@example.com:443" +
                "?security=tls&encryption=none&type=tcp&sni=example.com#Server"
        )!!

        val config = XrayConfigBuilder.build(
            profile,
            XrayRuntimeOptions(muxEnabled = true, lanViaProxy = false)
        )

        assertTrue(config.contains("\"protocol\": \"socks\""))
        assertTrue(config.contains("\"mux\""))
        assertTrue(config.contains("\"concurrency\": -1"))
        assertTrue(config.contains("10.0.0.0/8"))
        assertTrue(config.contains("\"outboundTag\": \"direct\""))
    }

    @Test
    fun omitsDirectLanRoutingWhenLanProxyIsEnabled() {
        val profile = VlessProfile.parse(
            "vless://550e8400-e29b-41d4-a716-446655440000@example.com:443#Server"
        )!!

        val config = XrayConfigBuilder.build(
            profile,
            XrayRuntimeOptions(lanViaProxy = true)
        )

        assertFalse(config.contains("10.0.0.0/8"))
        assertTrue(config.contains("\"outboundTag\": \"proxy\""))
    }
}
