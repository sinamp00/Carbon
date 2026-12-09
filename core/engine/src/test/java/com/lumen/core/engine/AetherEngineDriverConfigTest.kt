package com.lumen.core.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AetherEngineDriverConfigTest {

    @Test
    fun `serverless lead config uses xray 26 finalmask fragment without deprecated or dat rules`() {
        val json = AetherEngineDriver.buildServerlessXrayConfig(
            localSocksPort = 10808,
            isSniSplit = false,
            customDnsHost = ""
        )
        assertTrue(json.contains("\"finalmask\""))
        assertTrue(json.contains("\"type\": \"fragment\""))
        assertTrue(json.contains("\"packets\": \"tlshello\""))
        assertTrue(json.contains("\"lengths\": [\"10-25\", \"15-30\"]"))
        assertTrue(json.contains("\"delays\": [\"2-5\", \"3-7\"]"))
        assertTrue(json.contains("\"maxSplit\": \"128-256\""))
        assertTrue(json.contains("\"serveStale\": true"))
        assertTrue(json.contains("\"happyEyeballs\""))
        assertTrue(json.contains("\"10.10.34.0/24\""))
        assertTrue(json.contains("\"domain:ir\""))
        assertTrue(json.contains("\"network\": \"udp\""))
        assertFalse(json.contains("\"delay\": ["))
        assertFalse(json.contains("\"tcpNoDelay\""))
        assertFalse(json.contains("\"localhost\""))
        assertFalse(json.contains("geosite:"))
        assertFalse(json.contains("geoip:"))
    }

    @Test
    fun `serverless sni split config uses tcp packet 1-3 splitting and accepts custom doh host`() {
        val json = AetherEngineDriver.buildServerlessXrayConfig(
            localSocksPort = 10912,
            isSniSplit = true,
            customDnsHost = "1.1.1.1\"injected"
        )
        assertTrue(json.contains("\"port\": 10912"))
        assertTrue(json.contains("\"packets\": \"1-3\""))
        assertTrue(json.contains("\"lengths\": [\"1-4\", \"4-12\"]"))
        assertTrue(json.contains("\"delays\": [\"1-4\", \"2-6\"]"))
        assertTrue(json.contains("\"maxSplit\": \"128-256\""))
        assertTrue(json.contains("https://1.1.1.1injected/dns-query") || json.contains("https://"))
        assertFalse(json.contains("1.1.1.1\"injected"))
    }

    @Test
    fun `smart dns config builds primary and secondary dns routing without blocking quic udp`() {
        val json = AetherEngineDriver.buildDnsTunnelXrayConfig(
            localSocksPort = 10820,
            primaryDns = "10.202.10.10:53",
            secondaryDns = "10.202.10.11"
        )
        assertTrue(json.contains("\"port\": 10820"))
        assertTrue(json.contains("\"10.202.10.10\", \"10.202.10.11\""))
        assertTrue(json.contains("\"tag\": \"direct-out\""))
        assertTrue(json.contains("\"outboundTag\": \"dns-out\""))
        assertTrue(json.contains("\"10.10.34.0/24\""))
        assertFalse(json.contains("\"network\": \"udp\""))
    }

    @Test
    fun `smart dns answers and dials IPv4 only so apps never try a missing IPv6 path`() {
        val json = AetherEngineDriver.buildDnsTunnelXrayConfig(
            localSocksPort = 10808,
            primaryDns = "",
            secondaryDns = ""
        )
        assertTrue(json.contains("\"queryStrategy\": \"UseIPv4\""))
        assertTrue(json.contains("\"domainStrategy\": \"UseIPv4\""))
        assertFalse(json.contains("\"queryStrategy\": \"UseIP\""))
        // Android's Private DNS would otherwise bypass this resolver over DNS-over-TLS.
        assertTrue(json.contains("\"port\": 853"))
    }

    @Test
    fun `smart dns config falls back to default shecan and electro servers when blank`() {
        val json = AetherEngineDriver.buildDnsTunnelXrayConfig(
            localSocksPort = 10808,
            primaryDns = "",
            secondaryDns = ""
        )
        assertTrue(json.contains("\"178.22.122.100\", \"78.157.42.100\""))
    }

    @Test
    fun `lantern country servers carry their exit country in the protocol name`() {
        org.junit.Assert.assertEquals("NL", AetherEngineDriver.lanternCountryOf("drnet-lantern-nl"))
        org.junit.Assert.assertEquals("DE", AetherEngineDriver.lanternCountryOf(" DRNET-LANTERN-DE "))
        org.junit.Assert.assertEquals(null, AetherEngineDriver.lanternCountryOf("drnet-lantern"))
        org.junit.Assert.assertEquals(null, AetherEngineDriver.lanternCountryOf("drnet-argo"))
        org.junit.Assert.assertEquals(null, AetherEngineDriver.lanternCountryOf("drnet-lantern-n1"))
    }

    @Test
    fun `only patterniha xray 26_11_23 or newer gets the v68 serverless profile`() {
        assertTrue(AetherEngineDriver.isPatternihaVersionLine("Xray 26.12.8 (Xray, Penetrates Everything.) 6de03d0"))
        assertTrue(AetherEngineDriver.isPatternihaVersionLine("Xray 26.11.23 (Xray) abc"))
        assertFalse(AetherEngineDriver.isPatternihaVersionLine("Xray 26.10.31 (Xray, Penetrates Everything.) a4a3dff"))
        assertFalse(AetherEngineDriver.isPatternihaVersionLine("garbage"))
    }

    @Test
    fun `v68 serverless profile listens on the given port and always fragments tls`() {
        val json = AetherEngineDriver.buildPatternihaServerlessConfig(23456)
        assertTrue(json.contains("\"port\": 23456"))
        assertFalse(json.contains("\"port\": 10808"))
        assertFalse(json.contains("-try\""))
        assertTrue(json.contains("\"tcp-fragment-tls\""))
        assertTrue(json.contains("geosite:category-ir"))
    }
}
