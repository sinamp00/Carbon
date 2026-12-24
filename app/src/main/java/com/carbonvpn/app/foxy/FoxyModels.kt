package com.carbonvpn.app.foxy

import com.carbonvpn.core.config.builder.FoxyTunnelConfig

internal const val FOXY_FIREFOX_CLIENT_ID = "5882386c6d801776"
/** The sign-in that ends on a page of its own, for a browser outside Carbon. A token renews only under the id it was made for. */
internal const val FOXY_BROWSER_CLIENT_ID = "a2270f727f45f648"
internal const val FOXY_BROWSER_REDIRECT = "https://accounts.firefox.com/oauth/success/$FOXY_BROWSER_CLIENT_ID"
internal const val FOXY_OAUTH_SCOPE = "profile https://identity.mozilla.com/apps/vpn"
internal const val FOXY_FXA_PROTOCOL_VERSION = "identity.mozilla.com/picl/v1/"
internal const val FOXY_DEFAULT_EXIT_CHECK_URL = "https://www.cloudflare.com/cdn-cgi/trace"
internal const val FOXY_DEFAULT_LATENCY_PROBE_URL = "https://www.gstatic.com/generate_204"
internal const val FOXY_RECOMMENDED_COUNTRY = ""

enum class FoxyDnsProvider(
    val id: String,
    val label: String,
    val dohUrl: String,
    val bootstrapIp: String
) {
    CLOUDFLARE("CLOUDFLARE", "Cloudflare (1.1.1.1)", "https://1.1.1.1/dns-query", "1.1.1.1"),
    ALIDNS("ALIDNS", "AliDNS (223.5.5.5)", "https://223.5.5.5/dns-query", "223.5.5.5"),
    DNSPOD("DNSPOD", "DNSPod (1.12.12.12)", "https://1.12.12.12/dns-query", "1.12.12.12"),
    QUAD9("QUAD9", "Quad9 (9.9.9.9)", "https://9.9.9.9/dns-query", "9.9.9.9"),
    ADGUARD("ADGUARD", "AdGuard DNS", "https://dns.adguard-dns.com/dns-query", "94.140.14.14"),
    GOOGLE("GOOGLE", "Google (8.8.8.8)", "https://dns.google/dns-query", "8.8.8.8"),
    MOZILLA("MOZILLA", "Cloudflare Privacy DoH", "https://mozilla.cloudflare-dns.com/dns-query", "1.1.1.1"),
    DIRECT_SYSTEM("DIRECT_SYSTEM", "System / Direct DNS", "", "1.1.1.1"),
    CUSTOM("CUSTOM", "Custom DoH", "", "1.1.1.1");

    companion object {
        fun fromId(raw: String?): FoxyDnsProvider =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: CLOUDFLARE
    }
}

enum class FoxyTlsFragmentMode(val id: String, val label: String) {
    OFF("OFF", "Off"),
    RECORD("RECORD", "TLS Record Fragment"),
    PACKET("PACKET", "TCP Packet Fragment"),
    COMBINED("COMBINED", "Combined Fragment");

    companion object {
        fun fromId(raw: String?): FoxyTlsFragmentMode =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: OFF
    }
}

enum class FoxyUtlsFingerprint(val id: String, val label: String) {
    FIREFOX("firefox", "Firefox"),
    CHROME("chrome", "Chrome"),
    SAFARI("safari", "Safari"),
    IOS("ios", "iOS"),
    EDGE("edge", "Edge"),
    ANDROID("android", "Android"),
    RANDOM("random", "Randomized"),
    NONE("none", "Disabled");

    companion object {
        fun fromId(raw: String?): FoxyUtlsFingerprint =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: FIREFOX
    }
}

enum class FoxyHttpVersion(val id: String, val label: String) {
    HTTP_3("HTTP_3", "HTTP/3 (QUIC)"),
    HTTP_2("HTTP_2", "HTTP/2 (Multiplexed)"),
    HTTP_1_1("HTTP_1_1", "HTTP/1.1");

    companion object {
        fun fromId(raw: String?): FoxyHttpVersion =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: HTTP_3
    }
}

enum class FoxyIpMode(val id: String, val label: String, val hasIpv6: Boolean) {
    DUAL_STACK("DUAL_STACK", "Dual-Stack (IPv4 + IPv6)", true),
    PREFER_IPV4("PREFER_IPV4", "Prefer IPv4", true),
    IPV4_ONLY("IPV4_ONLY", "IPv4 Only", false),
    IPV6_ONLY("IPV6_ONLY", "IPv6 Only", true);

    companion object {
        fun fromId(raw: String?): FoxyIpMode =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: DUAL_STACK
    }
}

enum class FoxyRelayerProvider(val id: String, val label: String) {
    AUTOMATIC("AUTOMATIC", "Automatic (Failover on block / 451)"),
    CLOUDFLARE("CLOUDFLARE", "Cloudflare Workers"),
    VERCEL("VERCEL", "Vercel Edge"),
    CUSTOM("CUSTOM", "Custom Relayer URL"),
    DIRECT("DIRECT", "Direct Only (No Relayer)");

    companion object {
        fun fromId(raw: String?): FoxyRelayerProvider =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: AUTOMATIC
    }
}

enum class FoxyUpstreamProxyType(val id: String, val label: String) {
    SOCKS5("SOCKS5", "SOCKS5"),
    HTTP("HTTP", "HTTP");

    companion object {
        fun fromId(raw: String?): FoxyUpstreamProxyType =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: SOCKS5
    }
}

data class FoxyRuntimeAuth(
    val accessToken: String,
    val refreshToken: String?,
    val expiresAtEpochSeconds: Long,
    val email: String? = null,
    val clientId: String = FOXY_FIREFOX_CLIENT_ID
)

data class FoxyProxyPass(
    val token: String,
    val expiresAtEpochSeconds: Long?,
    val quotaLimit: Long? = null,
    val quotaRemaining: Long? = null
)

data class FoxyGuardianUsage(
    val unlimited: Boolean,
    val maxBytes: Long?,
    val remainingBytes: Long?
)

data class FoxyGuardianUserInfo(
    val email: String?,
    val quotaRemaining: Long?,
    val maxBytes: Long?,
    val limitedBandwidth: Boolean
)

data class FoxyProxyCandidate(
    val countryCode: String,
    val countryName: String,
    val cityCode: String,
    val cityName: String,
    val host: String,
    val hostname: String,
    val port: Int = FoxyTunnelConfig.DEFAULT_PROXY_PORT,
    val weight: Int = 100
) {
    val nodeKey: String
        get() = "${countryCode.lowercase()}_${cityCode.lowercase()}_${hostname.lowercase()}_$port"

    val displayName: String
        get() = "Carbon · ${countryCode.uppercase()} · $cityName"
}

data class FoxyCity(
    val code: String,
    val name: String,
    val hosts: List<FoxyProxyCandidate>
)

data class FoxyCountry(
    val code: String,
    val name: String,
    val cities: List<FoxyCity>
)

data class FoxyAccountSummary(
    val signedIn: Boolean = false,
    val email: String? = null,
    val quotaRemaining: Long? = null,
    val maxBytes: Long? = null,
    val isUnlimited: Boolean = false
)

data class FoxySettingsSnapshot(
    val dnsProvider: FoxyDnsProvider = FoxyDnsProvider.CLOUDFLARE,
    val customDohUrl: String = "",
    val bootstrapDnsProvider: FoxyDnsProvider = FoxyDnsProvider.CLOUDFLARE,
    val customBootstrapDohUrl: String = "",
    val relayerProvider: FoxyRelayerProvider = FoxyRelayerProvider.AUTOMATIC,
    val customRelayerUrl: String = "",
    val relayerFailoverEnabled: Boolean = true,
    val relayedEndpoints: Set<String> = emptySet(),
    val tlsFragmentMode: FoxyTlsFragmentMode = FoxyTlsFragmentMode.OFF,
    val fragmentFallbackDelayMs: Int = 300,
    val utlsFingerprint: FoxyUtlsFingerprint = FoxyUtlsFingerprint.FIREFOX,
    val httpVersion: FoxyHttpVersion = FoxyHttpVersion.HTTP_3,
    val ipMode: FoxyIpMode = FoxyIpMode.DUAL_STACK,
    val customEdgeAddress: String = "",
    val mtu: Int = 1280,
    val bypassLocalNetwork: Boolean = true,
    val h3PoolSize: Int = 2,
    /** AUTO, ALWAYS or OFF: whether Mozilla may be reached from inside Cloudflare ([FoxyFastPath]). */
    val fastPath: String = "AUTO",
    val udpRelay: Boolean = true,
    val skipFrontCore: Boolean = false,
    val localProxyEnabled: Boolean = false,
    val localProxyPort: Int = 10808,
    val latencyProbeUrl: String = FOXY_DEFAULT_LATENCY_PROBE_URL,
    val upstreamProxyEnabled: Boolean = false,
    val upstreamProxyType: FoxyUpstreamProxyType = FoxyUpstreamProxyType.SOCKS5,
    val upstreamProxyHost: String = "",
    val upstreamProxyPort: Int = 1080,
    val upstreamProxyUsername: String = "",
    val upstreamProxyPassword: String = "",
    val selectedCountryCode: String = "",
    val selectedCityCode: String = "",
    val selectedHost: String = "",
    val selectedHostname: String = "",
    val selectedPort: Int = FoxyTunnelConfig.DEFAULT_PROXY_PORT,
    /** "Fastest here": the selected city was found by speed and may be replaced by a faster one. */
    val autoFastest: Boolean = false,
    val account: FoxyAccountSummary = FoxyAccountSummary()
) {
    val effectiveDohUrl: String
        get() = when (dnsProvider) {
            FoxyDnsProvider.DIRECT_SYSTEM -> ""
            FoxyDnsProvider.CUSTOM -> customDohUrl.trim().ifEmpty { FoxyDnsProvider.CLOUDFLARE.dohUrl }
            else -> dnsProvider.dohUrl
        }

    val effectiveBootstrapDohUrl: String
        get() = when (bootstrapDnsProvider) {
            FoxyDnsProvider.DIRECT_SYSTEM -> ""
            FoxyDnsProvider.CUSTOM -> customBootstrapDohUrl.trim().ifEmpty { FoxyDnsProvider.CLOUDFLARE.dohUrl }
            else -> bootstrapDnsProvider.dohUrl
        }

    val effectiveBootstrapIp: String
        get() = when (bootstrapDnsProvider) {
            FoxyDnsProvider.DIRECT_SYSTEM -> "1.1.1.1"
            else -> bootstrapDnsProvider.bootstrapIp
        }

    fun toTunnelConfig(
        candidate: FoxyProxyCandidate,
        proxyPassToken: String,
        expiresAtEpochSeconds: Long
    ): FoxyTunnelConfig = FoxyTunnelConfig(
        edgeHost = candidate.host,
        serverName = candidate.hostname,
        serverPort = candidate.port,
        proxyPassToken = proxyPassToken,
        tokenExpiresAtEpochSeconds = expiresAtEpochSeconds,
        dnsProvider = dnsProvider.id,
        dnsUrl = effectiveDohUrl,
        bootstrapDnsIp = effectiveBootstrapIp,
        tlsFragmentMode = tlsFragmentMode.id,
        fragmentFallbackDelayMs = fragmentFallbackDelayMs,
        utlsFingerprint = utlsFingerprint.id,
        httpVersion = httpVersion.id,
        ipMode = ipMode.id,
        customEdgeAddress = customEdgeAddress.trim(),
        mtu = mtu,
        bypassLan = bypassLocalNetwork,
        upstreamProxyEnabled = upstreamProxyEnabled,
        upstreamProxyType = upstreamProxyType.id,
        upstreamProxyHost = upstreamProxyHost.trim(),
        upstreamProxyPort = upstreamProxyPort,
        upstreamProxyUser = upstreamProxyUsername,
        upstreamProxyPass = upstreamProxyPassword,
        countryCode = candidate.countryCode,
        cityCode = candidate.cityCode
    )
}

sealed interface FoxyLoginEvent {
    data class PendingVerification(val email: String?) : FoxyLoginEvent
    data class Authenticated(val email: String?) : FoxyLoginEvent
    data class Failed(val message: String) : FoxyLoginEvent
}
