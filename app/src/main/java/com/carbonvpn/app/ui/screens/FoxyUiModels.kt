package com.carbonvpn.app.ui.screens

import androidx.compose.runtime.Immutable

// Carbon Global (Foxy) state, carried over from Carbon 3.
@Immutable
data class FoxyServerUi(
    val host: String,
    val hostname: String,
    val port: Int,
    val countryCode: String,
    val countryName: String,
    val cityCode: String,
    val cityName: String
)

@Immutable
data class FoxyCityUi(
    val code: String,
    val name: String,
    val hosts: List<FoxyServerUi>,
    val pingMs: Int? = null,
    val isPinging: Boolean = false,
    /** OPEN, VIA_BRIDGE, FILTERED or UNKNOWN on the current network. */
    val status: String = "UNKNOWN",
    val checkedAtMs: Long = 0L
)

@Immutable
data class FoxyCountryUi(
    val code: String,
    val name: String,
    val cities: List<FoxyCityUi>
)

@Immutable
data class FoxyUiState(
    val isHydrated: Boolean = false,
    val signedIn: Boolean = false,
    val email: String? = null,
    val quotaRemainingBytes: Long? = null,
    val quotaMaxBytes: Long? = null,
    val isUnlimitedQuota: Boolean = false,
    val isRefreshingAccount: Boolean = false,
    val isSyncingConfig: Boolean = false,
    val isLoadingServers: Boolean = false,
    val configVersion: Int = 3,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val countries: List<FoxyCountryUi> = emptyList(),
    val selectedCountryCode: String = "",
    val selectedCityCode: String = "",
    val selectedHost: String = "",
    val selectedHostname: String = "",
    val selectedPort: Int = 2499,
    val isCarbonFoxyActive: Boolean = false,
    /** "Fastest here" is the selected location. */
    val autoFastest: Boolean = false,
    val isFindingFastest: Boolean = false,
    // Settings snapshot rendered directly
    val relayerProvider: String = "AUTOMATIC",
    val customRelayerUrl: String = "",
    val relayerFailoverEnabled: Boolean = true,
    val relayedEndpoints: Set<String> = emptySet(),
    val dnsProvider: String = "CLOUDFLARE",
    val customDohUrl: String = "",
    val bootstrapDnsProvider: String = "ALIDNS",
    val customBootstrapDohUrl: String = "",
    val tlsFragmentMode: String = "OFF",
    val fragmentFallbackDelayMs: Int = 300,
    val utlsFingerprint: String = "firefox",
    val httpVersion: String = "HTTP_3",
    val ipMode: String = "DUAL_STACK",
    val customEdgeAddress: String = "",
    val mtu: Int = 1280,
    val bypassLocalNetwork: Boolean = true,
    val localProxyEnabled: Boolean = false,
    val localProxyPort: Int = 10808,
    val latencyProbeUrl: String = "https://www.gstatic.com/generate_204",
    val upstreamProxyEnabled: Boolean = false,
    val upstreamProxyType: String = "SOCKS5",
    val upstreamProxyHost: String = "",
    val upstreamProxyPort: Int = 1080,
    val upstreamProxyUsername: String = "",
    val upstreamProxyPassword: String = ""
)
