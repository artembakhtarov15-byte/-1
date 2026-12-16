package com.goblinvpn

import org.junit.Assert.assertEquals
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
        assertTrue(servers.any { it.flag == "🇫🇷" || it.countryCode == "FR" })
        assertTrue(servers.any { it.protocolLabel.contains("HYSTERIA") })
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
                socksUsername = "incy_test",
                socksPassword = "secret",
                sniffing = false,
                muxEnabled = true
            )
        )

        assertTrue(config.contains("\"port\": 20808"))
        assertTrue(config.contains("\"auth\": \"password\""))
        assertTrue(config.contains("\"user\": \"incy_test\""))
        assertTrue(config.contains("\"enabled\": false"))
        assertTrue(config.contains("\"enabled\": true"))
    }
}
