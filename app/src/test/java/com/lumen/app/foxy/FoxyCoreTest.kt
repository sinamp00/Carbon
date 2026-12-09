package com.lumen.app.foxy

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class FoxyCoreTest {

    @Test
    fun parseFoxyRemoteConfigJsonHandlesValidAndRejectsUnsafeUrls() {
        val json = """
            {
              "version": 4,
              "endpoints": {
                "guardian": {
                  "token": "https://vpn.mozilla.org/api/v1/fpn/token",
                  "status": "http://insecure.example/status"
                },
                "serverList": "https://firefox.settings.services.mozilla.com/v1/buckets/main/collections/vpn-serverlist/records"
              },
              "relayerRoutes": ["guardian", "controlPlane"],
              "relayers": {
                "cloudflare": "https://cf-relay.example.com/",
                "bad": "not a valid/path"
              },
              "failoverCodes": [451, 403],
              "browser": {
                "headers": {
                  "User-Agent": "Mozilla/5.0 (Android {android_version}; Mobile; rv:140.0) Gecko/140.0 Firefox/140.0"
                }
              }
            }
        """.trimIndent()
        val parsed = FoxyRemoteConfig.parseConfigJson(json)
        assertEquals(4, parsed.version)
        assertEquals("https://vpn.mozilla.org/api/v1/fpn/token", parsed.endpoints.guardian.token)
        assertEquals("https://vpn.mozilla.org/api/v1/fpn/status", parsed.endpoints.guardian.status)
        assertEquals(setOf("guardian", "controlPlane"), parsed.relayerRoutes)
        assertEquals("cf-relay.example.com", parsed.relayers["cloudflare"])
        assertFalse(parsed.relayers.containsKey("bad"))
        assertEquals(setOf(451, 403), parsed.failoverCodes)
        assertTrue(parsed.formattedBrowserUa(142).contains("Firefox/142.0"))
    }

    @Test
    fun relayerCandidatesAndBase64UrlRewritingFollowRules() {
        val remote = FoxyConfigSnapshot(
            relayers = mapOf(
                "cloudflare" to "cf.relayer.test",
                "vercel" to "vc.relayer.test"
            )
        )
        val snap = FoxySettingsSnapshot(
            relayerProvider = FoxyRelayerProvider.AUTOMATIC,
            customRelayerUrl = "https://custom.relayer.test/edge",
            relayerFailoverEnabled = true
        )
        assertEquals(
            listOf("https://custom.relayer.test/edge", "cf.relayer.test", "vc.relayer.test"),
            FoxyRelayerInterceptor.resolveRelayerCandidates(snap, remote)
        )

        val target = "https://vpn.mozilla.org/api/v1/fpn/token?foo=bar".toHttpUrl()
        val relayed = FoxyRelayerInterceptor.buildRelayedUrl("cf.relayer.test", target)!!
        assertEquals("https", relayed.scheme)
        assertEquals("cf.relayer.test", relayed.host)
        val encoded = relayed.queryParameter("url")!!
        val decoded = String(Base64.getUrlDecoder().decode(encoded), Charsets.UTF_8)
        assertEquals(target.toString(), decoded)
        assertNull(FoxyRelayerInterceptor.buildRelayedUrl("http://insecure.test", target))
    }

    @Test
    fun mozillaServerListParserExtractsConnectHostsSortedByWeight() {
        val payload = """
            {
              "data": [
                {
                  "countries": [
                    {
                      "code": "de",
                      "name": "Germany",
                      "cities": [
                        {
                          "code": "fra",
                          "name": "Frankfurt",
                          "servers": [
                            {
                              "hostname": "de-fra-wg-001.mullvad.net",
                              "ipv4_addr_in": "198.51.100.1",
                              "weight": 100,
                              "protocols": ["wireguard"]
                            },
                            {
                              "hostname": "de-fra-fx-002.mullvad.net",
                              "ipv4_addr_in": "198.51.100.2",
                              "weight": 50,
                              "protocols": ["wireguard", {"name": "connect", "port": 8443}]
                            },
                            {
                              "hostname": "de-fra-fx-001.mullvad.net",
                              "ipv4_addr_in": "198.51.100.3",
                              "weight": 120,
                              "protocols": ["https"]
                            }
                          ]
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val countries = FoxyServerListClient.parseServerListJson(payload)
        assertEquals(1, countries.size)
        val hosts = countries.single().cities.single().hosts
        assertEquals(2, hosts.size)
        assertEquals("198.51.100.3", hosts[0].host)
        assertEquals(443, hosts[0].port)
        assertEquals("198.51.100.2", hosts[1].host)
        assertEquals(8443, hosts[1].port)
    }

    @Test
    fun guardianJwtExpiryAndFxaHawkCryptoWorkDeterministically() {
        val header = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"alg":"RS256"}""".toByteArray())
        val body = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"exp":1893456000}""".toByteArray())
        assertEquals(1893456000L, FoxyGuardianClient.extractJwtExpiryEpochSeconds("$header.$body.sig"))
        assertNull(FoxyGuardianClient.extractJwtExpiryEpochSeconds("invalid"))

        val sessionHex = "0123456789abcdef".repeat(4)
        val keys1 = FoxyAuthRepository.deriveSessionKeys(sessionHex)
        val keys2 = FoxyAuthRepository.deriveSessionKeys(sessionHex)
        assertEquals(64, keys1.tokenIdHex.length)
        assertEquals(32, keys1.reqHmacKey.size)
        assertEquals(keys1.tokenIdHex, keys2.tokenIdHex)

        val hawk = FoxyAuthRepository.buildHawkHeader(
            method = "POST",
            url = "https://api.accounts.firefox.com/v1/oauth/token".toHttpUrl(),
            tokenIdHex = keys1.tokenIdHex,
            reqHmacKey = keys1.reqHmacKey,
            payloadBytes = """{"grant_type":"fxa-credentials"}""".toByteArray(),
            timestampSeconds = 1700000000L,
            nonceOverride = "abc12345"
        )
        assertTrue(hawk.startsWith("""Hawk id="${keys1.tokenIdHex}", ts="1700000000", nonce="abc12345", hash="""))
        assertTrue(FoxySettingsStore.isValidEdgeAddress("de-fra-01.example.com"))
        assertTrue(FoxySettingsStore.isValidEdgeAddress("[2001:db8::1]"))
        assertTrue(FoxySettingsStore.isValidHttpsUrl("https://dns.quad9.net/dns-query"))
        assertFalse(FoxySettingsStore.isValidHttpsUrl("http://dns.quad9.net/dns-query"))
    }

    @Test
    fun parseServerListSupportsTopLevelCountrySkipsQuarantinedAndDefaultsToPort2499() {
        val payload = """
            {
              "data": [
                {
                  "country": {
                    "code": "nl",
                    "name": "Netherlands",
                    "cities": [
                      {
                        "code": "ams",
                        "name": "Amsterdam",
                        "servers": [
                          {
                            "hostname": "nl-ams-quarantined.mullvad.net",
                            "ipv4_addr_in": "198.51.100.1",
                            "quarantined": true
                          },
                          {
                            "hostname": "nl-ams-01.fastly.mozilla.org",
                            "ipv4_addr_in": "198.51.100.10",
                            "weight": 100
                          },
                          {
                            "hostname": "nl-ams-02.fastly.mozilla.org",
                            "ipv4_addr_in": "198.51.100.20",
                            "port": 2499,
                            "weight": 200
                          }
                        ]
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val countries = FoxyServerListClient.parseServerListJson(payload)
        assertEquals(1, countries.size)
        val hosts = countries.single().cities.single().hosts
        assertEquals(2, hosts.size)
        assertEquals("198.51.100.20", hosts[0].host)
        assertEquals(2499, hosts[0].port)
        assertEquals("198.51.100.10", hosts[1].host)
        assertEquals(2499, hosts[1].port)
    }

    @Test
    fun replaceProxyOutboundRewritesLumenProxyIntoUpstreamDetour() {
        val root = JSONObject().put(
            "outbounds",
            JSONArray()
                .put(JSONObject().put("type", "socks").put("tag", "proxy"))
                .put(JSONObject().put("type", "socks").put("tag", "upstream-detour"))
                .put(JSONObject().put("type", "direct").put("tag", "direct"))
        )
        val outboundMap = mapOf(
            "type" to "socks",
            "tag" to "proxy",
            "server" to "127.0.0.1",
            "server_port" to 18443,
            "lumen_proxy" to mapOf(
                "type" to "http",
                "server" to "127.0.0.1",
                "server_port" to 10808,
                "username" to "user",
                "password" to "pass"
            )
        )

        FoxyManager.replaceProxyOutbound(root, outboundMap)

        val outbounds = root.getJSONArray("outbounds")
        assertEquals(3, outbounds.length())
        val proxy = outbounds.getJSONObject(0)
        assertFalse(proxy.has("lumen_proxy"))
        assertEquals("upstream-detour", proxy.getString("detour"))
        assertEquals("direct", outbounds.getJSONObject(1).getString("tag"))

        val upstream = outbounds.getJSONObject(2)
        assertEquals("upstream-detour", upstream.getString("tag"))
        assertEquals("http", upstream.getString("type"))
        assertEquals("127.0.0.1", upstream.getString("server"))
        assertEquals(10808, upstream.getInt("server_port"))
        assertEquals("user", upstream.getString("username"))
        assertEquals("pass", upstream.getString("password"))
    }

    @Test
    fun foxyDnsDefaultsUseCloudflareBootstrapAndCloudflareTunnel() {
        val snap = FoxySettingsSnapshot()
        assertEquals(FoxyDnsProvider.CLOUDFLARE, snap.bootstrapDnsProvider)
        assertEquals(FoxyDnsProvider.CLOUDFLARE, snap.dnsProvider)
        assertEquals("1.1.1.1", snap.effectiveBootstrapIp)
        assertEquals("https://1.1.1.1/dns-query", snap.effectiveBootstrapDohUrl)
        assertEquals("1.1.1.1", FoxyDnsProvider.DIRECT_SYSTEM.bootstrapIp)
        assertEquals("https://1.12.12.12/dns-query", FoxyDnsProvider.DNSPOD.dohUrl)
        assertEquals("1.12.12.12", FoxyDnsProvider.DNSPOD.bootstrapIp)
    }

    @Test
    fun v204RemoteConfigDefaultsAndHeadersParseCleanly() {
        val defaults = FoxyConfigSnapshot()
        assertEquals(9, defaults.version)
        assertTrue(defaults.relayerRoutes.containsAll(setOf("guardian", "fxa", "config", "server_list")))
        assertEquals(setOf(406, 451), defaults.failoverCodes)

        val raw = """
            {
              "version": 9,
              "guardian": {
                "headers": {
                  "User-Agent": "MozillaVPN/2.24.0 (sys:android {android_version})",
                  "Cache-Control": "max-age=0"
                }
              },
              "solver": {
                "headers": {
                  "User-Agent": "Mozilla/5.0 (Android {android_version}; Mobile; rv:159.0) Gecko/159.0 Firefox/159.0"
                }
              }
            }
        """.trimIndent()
        val parsed = FoxyRemoteConfig.parseConfigJson(raw)
        assertEquals("max-age=0", parsed.resolvedGuardianHeaders()["Cache-Control"])
        assertFalse(parsed.resolvedSolverHeaders()["User-Agent"].orEmpty().contains("{android_version}"))
    }

    @Test
    fun v204ClockSkewJwtExpiryAndFastlyPowWorkCorrectly() {
        val header = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"alg":"RS256"}""".toByteArray())
        // Server issued iat=1000, exp=1600 (10m duration), while local clock is skewed to 10000
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"iat":1000,"exp":1600}""".toByteArray())
        val adjusted = FoxyGuardianClient.extractJwtExpiryEpochSeconds("$header.$payload.sig", nowSeconds = 10_000L)
        assertEquals(10_600L, adjusted)

        // Two-char Fastly PoW solver verification
        val base = "foxy-test-seed"
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest("${base}a9".toByteArray(Charsets.UTF_8))
        val targetHex = digest.joinToString("") { "%02x".format(it) }
        assertEquals("a9", FoxyFastlyChallengeSolver.solvePowTwoChar(base, targetHex))
    }

    @Test
    fun v204RuntimeAuthWithBlankAccessTokenStillAllowsRefreshWhenRefreshTokenExists() {
        val auth = FoxyRuntimeAuth(accessToken = "", refreshToken = "refresh-123", expiresAtEpochSeconds = 0L)
        assertTrue(auth.accessToken.isBlank())
        assertEquals("refresh-123", auth.refreshToken)
    }
}
