package com.lumen.core.vpn

import org.junit.Assert.assertEquals
import org.junit.Test

class CustomEngineDnsSelectionTest {

    @Test
    fun `smart dns config overrides tun dns servers with configured numeric ips`() {
        val config = """
            {"protocol":"drnet-dns","peer":"178.22.122.100:53","secondary_dns":"185.51.200.2"}
        """.trimIndent()
        assertEquals(
            listOf("178.22.122.100", "185.51.200.2"),
            LumenVpnService.customEngineDnsServers(config)
        )
    }

    @Test
    fun `non dns custom engines retain default fallback dns servers`() {
        val serverlessConfig = """{"protocol":"drnet-serverless-lead","peer":"8.8.8.8:443"}"""
        assertEquals(
            listOf("1.1.1.1", "8.8.8.8", "1.0.0.1", "8.8.4.4"),
            LumenVpnService.customEngineDnsServers(serverlessConfig)
        )
    }

    @Test
    fun `smart dns falls back cleanly if peer is not numeric`() {
        val dohConfig = """{"protocol":"drnet-dns","peer":"https://dns.google/dns-query"}"""
        assertEquals(
            listOf("1.1.1.1", "8.8.8.8", "1.0.0.1", "8.8.4.4"),
            LumenVpnService.customEngineDnsServers(dohConfig)
        )
    }
}
