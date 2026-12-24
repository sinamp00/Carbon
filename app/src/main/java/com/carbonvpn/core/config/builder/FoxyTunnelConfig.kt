package com.carbonvpn.core.config.builder

import org.json.JSONObject

data class FoxyTunnelConfig(
    val edgeHost: String,
    val serverName: String = edgeHost,
    val serverPort: Int = DEFAULT_PROXY_PORT,
    val proxyPassToken: String,
    val tokenExpiresAtEpochSeconds: Long = 0L,
    val dnsProvider: String = "CLOUDFLARE",
    val dnsUrl: String = "https://1.1.1.1/dns-query",
    val bootstrapDnsIp: String = "1.1.1.1",
    val tlsFragmentMode: String = "OFF",
    val fragmentFallbackDelayMs: Int = 300,
    val utlsFingerprint: String = "firefox",
    val httpVersion: String = "HTTP_3",
    val ipMode: String = "DUAL_STACK",
    val customEdgeAddress: String = "",
    val mtu: Int = 1280,
    val bypassLan: Boolean = true,
    val upstreamProxyEnabled: Boolean = false,
    val upstreamProxyType: String = "SOCKS5",
    val upstreamProxyHost: String = "",
    val upstreamProxyPort: Int = 1080,
    val upstreamProxyUser: String = "",
    val upstreamProxyPass: String = "",
    val countryCode: String = "",
    val cityCode: String = ""
) {
    val effectiveServerHost: String
        get() = customEdgeAddress.trim().takeIf { it.isNotEmpty() } ?: edgeHost

    val shouldAttemptHttp2Relay: Boolean
        get() = httpVersion == "HTTP_2" && tlsFragmentMode == "OFF" && !upstreamProxyEnabled

    val shouldAttemptHttp3Relay: Boolean
        get() = httpVersion == "HTTP_3" && !upstreamProxyEnabled

    val shouldAttemptRelay: Boolean
        get() = shouldAttemptHttp3Relay || shouldAttemptHttp2Relay

    fun toMetadataJson(): JSONObject = JSONObject().apply {
        put("edgeHost", edgeHost)
        put("serverName", serverName)
        put("serverPort", serverPort)
        put("proxyPassToken", proxyPassToken)
        put("tokenExpiresAtEpochSeconds", tokenExpiresAtEpochSeconds)
        put("dnsProvider", dnsProvider)
        put("dnsUrl", dnsUrl)
        put("bootstrapDnsIp", bootstrapDnsIp)
        put("tlsFragmentMode", tlsFragmentMode)
        put("fragmentFallbackDelayMs", fragmentFallbackDelayMs)
        put("utlsFingerprint", utlsFingerprint)
        put("httpVersion", httpVersion)
        put("ipMode", ipMode)
        put("customEdgeAddress", customEdgeAddress)
        put("mtu", mtu)
        put("bypassLan", bypassLan)
        put("upstreamProxyEnabled", upstreamProxyEnabled)
        put("upstreamProxyType", upstreamProxyType)
        put("upstreamProxyHost", upstreamProxyHost)
        put("upstreamProxyPort", upstreamProxyPort)
        put("upstreamProxyUser", upstreamProxyUser)
        put("upstreamProxyPass", upstreamProxyPass)
        put("countryCode", countryCode)
        put("cityCode", cityCode)
    }

    companion object {
        const val META_KEY = "_carbon_foxy"
        const val DEFAULT_PROXY_PORT = 2499

        fun fromMetadataJson(obj: JSONObject): FoxyTunnelConfig = FoxyTunnelConfig(
            edgeHost = obj.optString("edgeHost", ""),
            serverName = obj.optString("serverName", obj.optString("edgeHost", "")),
            serverPort = obj.optInt("serverPort", DEFAULT_PROXY_PORT),
            proxyPassToken = obj.optString("proxyPassToken", ""),
            tokenExpiresAtEpochSeconds = obj.optLong("tokenExpiresAtEpochSeconds", 0L),
            dnsProvider = obj.optString("dnsProvider", "CLOUDFLARE"),
            dnsUrl = obj.optString("dnsUrl", "https://1.1.1.1/dns-query"),
            bootstrapDnsIp = obj.optString("bootstrapDnsIp", "1.1.1.1"),
            tlsFragmentMode = obj.optString("tlsFragmentMode", "OFF"),
            fragmentFallbackDelayMs = obj.optInt("fragmentFallbackDelayMs", 300),
            utlsFingerprint = obj.optString("utlsFingerprint", "firefox"),
            httpVersion = obj.optString("httpVersion", "HTTP_3"),
            ipMode = obj.optString("ipMode", "DUAL_STACK"),
            customEdgeAddress = obj.optString("customEdgeAddress", ""),
            mtu = obj.optInt("mtu", 1280),
            bypassLan = obj.optBoolean("bypassLan", true),
            upstreamProxyEnabled = obj.optBoolean("upstreamProxyEnabled", false),
            upstreamProxyType = obj.optString("upstreamProxyType", "SOCKS5"),
            upstreamProxyHost = obj.optString("upstreamProxyHost", ""),
            upstreamProxyPort = obj.optInt("upstreamProxyPort", 1080),
            upstreamProxyUser = obj.optString("upstreamProxyUser", ""),
            upstreamProxyPass = obj.optString("upstreamProxyPass", ""),
            countryCode = obj.optString("countryCode", ""),
            cityCode = obj.optString("cityCode", "")
        )

        /**
         * Builds the `singbox` outbound map consumed by [SingboxConfigBuilder].
         * When [localH2RelayPort] > 0, points the core outbound to the local HTTP/2 CONNECT
         * loopback relay; otherwise builds a direct sing-box TLS HTTP CONNECT outbound
         * with uTLS, TLS fragmentation, Bearer ProxyPass JWT, and optional upstream detour.
         */
        fun buildSingboxOutboundMap(
            foxy: FoxyTunnelConfig,
            localH2RelayPort: Int = 0
        ): Map<String, Any?> {
            if (localH2RelayPort in 1..65535) {
                return mutableMapOf<String, Any?>(
                    "type" to "socks",
                    "tag" to "proxy",
                    "server" to "127.0.0.1",
                    "server_port" to localH2RelayPort
                )
            }

            val tlsMap = mutableMapOf<String, Any?>(
                "enabled" to true,
                "server_name" to foxy.serverName,
                "alpn" to listOf("http/1.1")
            )
            if (foxy.utlsFingerprint.isNotBlank() && !foxy.utlsFingerprint.equals("none", ignoreCase = true)) {
                tlsMap["utls"] = mapOf(
                    "enabled" to true,
                    "fingerprint" to foxy.utlsFingerprint
                )
            }
            when (foxy.tlsFragmentMode.uppercase()) {
                "RECORD" -> {
                    tlsMap["record_fragment"] = true
                }
                "PACKET" -> {
                    tlsMap["fragment"] = true
                    tlsMap["fragment_fallback_delay"] = "${foxy.fragmentFallbackDelayMs.coerceIn(50, 2000)}ms"
                }
                "COMBINED" -> {
                    tlsMap["fragment"] = true
                    tlsMap["record_fragment"] = true
                    tlsMap["fragment_fallback_delay"] = "${foxy.fragmentFallbackDelayMs.coerceIn(50, 2000)}ms"
                }
            }

            val outbound = mutableMapOf<String, Any?>(
                "type" to "http",
                "tag" to "proxy",
                "server" to foxy.effectiveServerHost,
                "server_port" to foxy.serverPort,
                "headers" to mapOf(
                    "Proxy-Authorization" to "Bearer ${foxy.proxyPassToken}"
                ),
                "tls" to tlsMap
            )

            if (foxy.upstreamProxyEnabled &&
                foxy.upstreamProxyHost.isNotBlank() &&
                foxy.upstreamProxyPort in 1..65535
            ) {
                outbound["carbon_proxy"] = mapOf(
                    "type" to if (foxy.upstreamProxyType.equals("HTTP", ignoreCase = true)) "http" else "socks",
                    "server" to foxy.upstreamProxyHost,
                    "server_port" to foxy.upstreamProxyPort,
                    "username" to foxy.upstreamProxyUser,
                    "password" to foxy.upstreamProxyPass
                )
            }
            return outbound
        }
    }
}
