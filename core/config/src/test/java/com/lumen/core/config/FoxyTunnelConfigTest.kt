package com.lumen.core.config

import com.lumen.core.config.builder.FoxyTunnelConfig
import com.lumen.core.config.parser.LinkParser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoxyTunnelConfigTest {

    @Test
    fun localH2RelayModeBuildsLoopbackSocksOutbound() {
        val cfg = FoxyTunnelConfig(
            edgeHost = "198.51.100.10",
            serverName = "de-fra.mozilla.org",
            serverPort = 443,
            proxyPassToken = "jwt.token.sig",
            tokenExpiresAtEpochSeconds = 1900000000L
        )
        val outbound = FoxyTunnelConfig.buildSingboxOutboundMap(cfg, localH2RelayPort = 18443)
        assertEquals("socks", outbound["type"])
        assertEquals("proxy", outbound["tag"])
        assertEquals("127.0.0.1", outbound["server"])
        assertEquals(18443, outbound["server_port"])
    }

    @Test
    fun directHttpOutboundIncludesProxyAuthorizationUtlsFragmentAndUpstreamDetour() {
        val cfg = FoxyTunnelConfig(
            edgeHost = "198.51.100.10",
            serverName = "de-fra.mozilla.org",
            serverPort = 443,
            proxyPassToken = "jwt.payload.sig",
            tokenExpiresAtEpochSeconds = 1900000000L,
            tlsFragmentMode = "COMBINED",
            fragmentFallbackDelayMs = 250,
            utlsFingerprint = "firefox",
            httpVersion = "HTTP_1_1",
            customEdgeAddress = "203.0.113.5",
            upstreamProxyEnabled = true,
            upstreamProxyType = "SOCKS5",
            upstreamProxyHost = "127.0.0.1",
            upstreamProxyPort = 9050,
            upstreamProxyUser = "alice",
            upstreamProxyPass = "secret"
        )
        val outbound = FoxyTunnelConfig.buildSingboxOutboundMap(cfg, localH2RelayPort = 0)
        assertEquals("http", outbound["type"])
        assertEquals("203.0.113.5", outbound["server"])
        assertEquals(443, outbound["server_port"])
        val headers = outbound["headers"] as Map<*, *>
        assertEquals("Bearer jwt.payload.sig", headers["Proxy-Authorization"])

        val tls = outbound["tls"] as Map<*, *>
        assertEquals(true, tls["enabled"])
        assertEquals("de-fra.mozilla.org", tls["server_name"])
        assertEquals(true, tls["fragment"])
        assertEquals(true, tls["record_fragment"])
        assertEquals("250ms", tls["fragment_fallback_delay"])
        val utls = tls["utls"] as Map<*, *>
        assertEquals(true, utls["enabled"])
        assertEquals("firefox", utls["fingerprint"])

        val upstream = outbound["lumen_proxy"] as Map<*, *>
        assertEquals("socks", upstream["type"])
        assertEquals("127.0.0.1", upstream["server"])
        assertEquals(9050, upstream["server_port"])
        assertEquals("alice", upstream["username"])
        assertEquals("secret", upstream["password"])
    }

    @Test
    fun metadataJsonRoundTripPreservesAllTunnelOptions() {
        val original = FoxyTunnelConfig(
            edgeHost = "198.51.100.20",
            serverName = "nl-ams.mozilla.org",
            serverPort = 443,
            proxyPassToken = "hdr.body.sig",
            tokenExpiresAtEpochSeconds = 1800000000L,
            dnsProvider = "ADGUARD",
            dnsUrl = "https://dns.adguard-dns.com/dns-query",
            bootstrapDnsIp = "94.140.14.14",
            tlsFragmentMode = "RECORD",
            fragmentFallbackDelayMs = 420,
            utlsFingerprint = "chrome",
            httpVersion = "HTTP_2",
            ipMode = "IPV4_ONLY",
            customEdgeAddress = "1.1.1.1",
            mtu = 1360,
            bypassLan = false,
            upstreamProxyEnabled = true,
            upstreamProxyType = "HTTP",
            upstreamProxyHost = "192.168.1.50",
            upstreamProxyPort = 8080,
            upstreamProxyUser = "u1",
            upstreamProxyPass = "p1",
            countryCode = "nl",
            cityCode = "ams"
        )
        val restored = FoxyTunnelConfig.fromMetadataJson(original.toMetadataJson())
        assertEquals(original, restored)
    }

    @Test
    fun linkParserAcceptsFoxySchemeLinks() {
        val (nodes, errors) = LinkParser.parseLinksText(
            "foxy://198.51.100.10:443?sni=de-fra.mozilla.org&country=de&city=fra#Foxy%20DE"
        )
        assertTrue(errors.toString(), errors.isEmpty())
        val node = nodes.single()
        assertEquals("foxy", node.scheme)
        assertEquals("198.51.100.10", node.server)
        assertEquals(443, node.port)
        val noUpstream = FoxyTunnelConfig.buildSingboxOutboundMap(
            FoxyTunnelConfig(edgeHost = "x", serverName = "x", proxyPassToken = "t")
        )
        assertFalse(noUpstream.containsKey("lumen_proxy"))
    }

    @Test
    fun foxyDefaultsUsePort2499WhenPortOmitted() {
        assertEquals(2499, FoxyTunnelConfig.DEFAULT_PROXY_PORT)

        val (nodes, errors) = LinkParser.parseLinksText(
            "foxy://198.51.100.10?sni=de-fra.mozilla.org&country=de&city=fra#Mozilla%20DE"
        )
        assertTrue(errors.toString(), errors.isEmpty())
        assertEquals(2499, nodes.single().port)

        val parsed = FoxyTunnelConfig.fromMetadataJson(
            JSONObject()
                .put("edgeHost", "de-fra.mozilla.org")
                .put("proxyPassToken", "jwt.token")
        )
        assertEquals(2499, parsed.serverPort)
    }

    @Test
    fun http3PreferenceEnablesRelayAttemptsAndMetadataRoundTrip() {
        val h3Config = FoxyTunnelConfig(
            edgeHost = "198.51.100.40",
            serverName = "us-nyc.mozilla.org",
            serverPort = 443,
            proxyPassToken = "hdr.payload.sig",
            httpVersion = "HTTP_3",
            tlsFragmentMode = "COMBINED"
        )
        assertTrue(h3Config.shouldAttemptHttp3Relay)
        assertTrue(h3Config.shouldAttemptRelay)
        assertFalse(h3Config.copy(upstreamProxyEnabled = true).shouldAttemptHttp3Relay)

        val h2Config = h3Config.copy(httpVersion = "HTTP_2", tlsFragmentMode = "OFF")
        assertFalse(h2Config.shouldAttemptHttp3Relay)
        assertTrue(h2Config.shouldAttemptHttp2Relay)
        assertTrue(h2Config.shouldAttemptRelay)

        val h1Config = h3Config.copy(httpVersion = "HTTP_1_1")
        assertFalse(h1Config.shouldAttemptHttp3Relay)
        assertFalse(h1Config.shouldAttemptRelay)

        val restored = FoxyTunnelConfig.fromMetadataJson(h3Config.toMetadataJson())
        assertEquals("HTTP_3", restored.httpVersion)

        val relayedOutbound = FoxyTunnelConfig.buildSingboxOutboundMap(h3Config, localH2RelayPort = 20443)
        assertEquals("socks", relayedOutbound["type"])
        assertEquals(20443, relayedOutbound["server_port"])
    }
}
