package com.lumen.app.foxy

import android.content.Context
import android.net.Network
import android.net.VpnService
import com.lumen.core.config.builder.FoxyTunnelConfig
import com.lumen.core.config.builder.SingboxConfigBuilder
import com.lumen.core.config.builder.SingboxConfigOptions
import com.lumen.core.config.parser.LinkParser
import com.lumen.core.config.parser.ParsedNode
import com.lumen.core.vpn.FoxyRuntimeBridge
import com.lumen.core.vpn.FoxyTokenRenewal
import com.lumen.core.vpn.VpnLogBus
import com.lumen.ui.screens.FoxyCityUi
import com.lumen.ui.screens.FoxyCountryUi
import com.lumen.ui.screens.FoxyServerUi
import com.lumen.ui.screens.FoxyUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.Socket
import java.net.URI
import java.net.URLEncoder

class FoxyManager(
    context: Context
) : FoxyRuntimeBridge {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settingsStore = FoxySettingsStore(appContext)
    val tokenStore = FoxyTokenStore(appContext)
    val http = FoxyControlPlaneHttp(settingsStore)
    val authRepository = FoxyAuthRepository(http, tokenStore, settingsStore)
    val guardianClient = FoxyGuardianClient(http)
    private val bridge = FoxyBridge(appContext)

    init {
        http.edgeMemory = FoxyEdgeMemory(appContext)
    }
    val serverListClient = FoxyServerListClient(appContext, http, bridgeFor = ::bridgeSocketFor)
    @Volatile
    private var bridgeLeased = false

    /** Bridge socket factory for an edge the user's network cannot reach directly. */
    private fun bridgeSocketFor(sniHost: String, address: java.net.InetAddress, port: Int): (() -> java.net.Socket)? {
        if (!http.isEdgeBlocked(sniHost, port)) return null
        return bridge.socketFactory(java.net.InetSocketAddress(address, port), sniHost, http.networkTag())
    }

    private var relay: FoxyConnectRelay? = null
    private val relayLock = Any()
    private val relayAuthRefreshLock = Any()
    @Volatile
    private var boundUnderlyingNetworkProvider: (() -> Network?)? = null
    private val probeSemaphore = Semaphore(24)

    private val countriesCache = MutableStateFlow<List<FoxyCountry>>(emptyList())
    private val cityPings = MutableStateFlow<Map<String, Int?>>(emptyMap())
    private val pingingCities = MutableStateFlow<Set<String>>(emptySet())
    private val isCarbonActive = MutableStateFlow(false)

    private val _uiState = MutableStateFlow(buildUiState())
    val uiState: StateFlow<FoxyUiState> = _uiState.asStateFlow()

    @Volatile private var cachedNetworkTag: Pair<Long, String>? = null

    /**
     * The physical network the edges are reached over: the mobile operator (MCC+MNC of the data
     * SIM) or the Wi-Fi network. Clean edge addresses differ per ISP, so edge caches are per tag.
     */
    private fun physicalNetworkTag(): String {
        val now = System.currentTimeMillis()
        cachedNetworkTag?.takeIf { now - it.first < 3_000L }?.let { return it.second }
        val tag = runCatching {
            val cm = appContext.getSystemService(android.net.ConnectivityManager::class.java)
            @Suppress("DEPRECATION")
            val physical = cm.allNetworks.mapNotNull { n -> cm.getNetworkCapabilities(n)?.let { n to it } }
                .filter { (_, caps) ->
                    caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                }
                .sortedByDescending { (_, caps) -> caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) }
                .firstOrNull()
            when {
                physical == null -> "none"
                physical.second.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> {
                    val tm = appContext.getSystemService(android.telephony.TelephonyManager::class.java)
                    val sub = android.telephony.SubscriptionManager.getDefaultDataSubscriptionId()
                    val operator = (if (sub >= 0) tm.createForSubscriptionId(sub) else tm).networkOperator
                    "cell:${operator.ifBlank { physical.first.networkHandle.toString() }}"
                }
                else -> "net:${physical.first.networkHandle}"
            }
        }.getOrDefault("default")
        cachedNetworkTag = now to tag
        return tag
    }

    init {
        http.networkTag = ::physicalNetworkTag
        FoxyRemoteConfig.init(appContext)
        countriesCache.value = serverListClient.loadCachedCountries()
        http.sameCountryEdgeHosts = { edgeHost ->
            countriesCache.value
                .firstOrNull { country ->
                    country.cities.any { city -> city.hosts.any { it.hostname.equals(edgeHost, ignoreCase = true) } }
                }
                ?.cities
                ?.flatMap { city -> city.hosts.map { it.hostname } }
                .orEmpty()
        }
        scope.launch {
            refreshUiSnapshot()
            prewarmSessionAndEdgeAsync()
            settingsStore.settings.collect { refreshUiSnapshot() }
        }
        scope.launch {
            tokenStore.storageError.collect { err ->
                if (!err.isNullOrBlank()) {
                    _uiState.update { it.copy(errorMessage = err) }
                }
            }
        }
    }

    private fun prewarmSessionAndEdgeAsync() {
        scope.launch {
            runCatching {
                val snap = settingsStore.current
                if (snap.account.signedIn && tokenStore.hasStoredSession()) {
                    val nowSec = System.currentTimeMillis() / 1000L
                    val cachedPass = tokenStore.loadCachedProxyPass()
                    if (cachedPass == null ||
                        cachedPass.expiresAtEpochSeconds == null ||
                        cachedPass.expiresAtEpochSeconds - nowSec <= 240L
                    ) {
                        val accessToken = authRepository.currentAccessToken()
                        if (!accessToken.isNullOrBlank()) {
                            val minted = guardianClient.mintProxyPass(accessToken)
                            tokenStore.saveCachedProxyPass(minted)
                        }
                    }
                }
                val candidate = resolveActiveCandidate()
                val edgeHost = snap.customEdgeAddress.trim()
                    .ifEmpty { candidate?.host.orEmpty() }
                    .removePrefix("[")
                    .removeSuffix("]")
                if (edgeHost.isNotEmpty() && !isIpLiteral(edgeHost)) {
                    http.resolveHost(edgeHost)
                }
                if (candidate != null && snap.customEdgeAddress.isBlank()) prewarmEdgePath(candidate)
            }
        }
    }

    private val edgePrewarmRunning = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Finds a reachable edge for the selected city before the user taps Connect: the direct
     * address, a clean alternate, or (on a filtered network) the bridge first hop. On a cold
     * start this search took ~12 s inside connect; done here, the relay finds it cached
     * (edge health lasts 10 min, an idle bridge 4 min). Only runs while a Carbon Global server
     * is the selected one, so other servers never start the bridge.
     */
    private fun prewarmEdgePath(candidate: FoxyProxyCandidate) {
        if (!isCarbonActive.value || !edgePrewarmRunning.compareAndSet(false, true)) return
        try {
            val addresses = http.resolveEdge(candidate.host, candidate.hostname, candidate.port)
            val first = addresses.filterIsInstance<java.net.Inet4Address>().firstOrNull() ?: addresses.firstOrNull()
            // Starts the bridge only when the city's edges are blocked on this network.
            if (first != null) bridgeSocketFor(candidate.hostname, first, candidate.port)
        } catch (_: Exception) {
        } finally {
            edgePrewarmRunning.set(false)
        }
    }

    fun setCarbonFoxyActive(active: Boolean) {
        val becameActive = active && !isCarbonActive.value
        isCarbonActive.value = active
        refreshUiSnapshot()
        if (becameActive) prewarmSessionAndEdgeAsync()
    }

    fun refreshUiSnapshot(
        statusMessage: String? = _uiState.value.statusMessage,
        errorMessage: String? = _uiState.value.errorMessage
    ) {
        val snap = settingsStore.current
        val pings = cityPings.value
        val activePings = pingingCities.value
        val mappedCountries = countriesCache.value.map { c ->
            FoxyCountryUi(
                code = c.code,
                name = c.name,
                cities = c.cities.map { city ->
                    val key = "${c.code}:${city.code}"
                    FoxyCityUi(
                        code = city.code,
                        name = city.name,
                        hosts = city.hosts.map { h ->
                            FoxyServerUi(
                                host = h.host,
                                hostname = h.hostname,
                                port = h.port,
                                countryCode = h.countryCode,
                                countryName = h.countryName,
                                cityCode = h.cityCode,
                                cityName = h.cityName
                            )
                        },
                        pingMs = pings[key],
                        isPinging = key in activePings
                    )
                }
            )
        }
        _uiState.update { prev ->
            prev.copy(
                isHydrated = true,
                signedIn = snap.account.signedIn && tokenStore.hasStoredSession(),
                email = snap.account.email ?: tokenStore.loadAuth()?.email,
                quotaRemainingBytes = snap.account.quotaRemaining,
                quotaMaxBytes = snap.account.maxBytes,
                isUnlimitedQuota = snap.account.isUnlimited,
                configVersion = FoxyRemoteConfig.snapshot.version,
                statusMessage = statusMessage,
                errorMessage = errorMessage,
                countries = mappedCountries,
                selectedCountryCode = snap.selectedCountryCode,
                selectedCityCode = snap.selectedCityCode,
                selectedHost = snap.selectedHost,
                selectedHostname = snap.selectedHostname,
                selectedPort = snap.selectedPort,
                isCarbonFoxyActive = isCarbonActive.value,
                relayerProvider = snap.relayerProvider.id,
                customRelayerUrl = snap.customRelayerUrl,
                relayerFailoverEnabled = snap.relayerFailoverEnabled,
                relayedEndpoints = snap.relayedEndpoints,
                dnsProvider = snap.dnsProvider.id,
                customDohUrl = snap.customDohUrl,
                bootstrapDnsProvider = snap.bootstrapDnsProvider.id,
                customBootstrapDohUrl = snap.customBootstrapDohUrl,
                tlsFragmentMode = snap.tlsFragmentMode.id,
                fragmentFallbackDelayMs = snap.fragmentFallbackDelayMs,
                utlsFingerprint = snap.utlsFingerprint.id,
                httpVersion = snap.httpVersion.id,
                ipMode = snap.ipMode.id,
                customEdgeAddress = snap.customEdgeAddress,
                mtu = snap.mtu,
                bypassLocalNetwork = snap.bypassLocalNetwork,
                localProxyEnabled = snap.localProxyEnabled,
                localProxyPort = snap.localProxyPort,
                latencyProbeUrl = snap.latencyProbeUrl,
                upstreamProxyEnabled = snap.upstreamProxyEnabled,
                upstreamProxyType = snap.upstreamProxyType.id,
                upstreamProxyHost = snap.upstreamProxyHost,
                upstreamProxyPort = snap.upstreamProxyPort,
                upstreamProxyUsername = snap.upstreamProxyUsername,
                upstreamProxyPassword = snap.upstreamProxyPassword
            )
        }
    }

    private fun buildUiState(): FoxyUiState = FoxyUiState(
        signedIn = settingsStore.current.account.signedIn
    )

    fun hasPersistedSession(): Boolean =
        settingsStore.current.account.signedIn && tokenStore.hasStoredSession()

    fun syncRemoteConfig(onDone: (Boolean) -> Unit = {}) {
        scope.launch {
            _uiState.update { it.copy(isSyncingConfig = true, errorMessage = null) }
            val ok = runCatching { FoxyRemoteConfig.sync(http.client) }.getOrDefault(false)
            _uiState.update {
                it.copy(
                    isSyncingConfig = false,
                    configVersion = FoxyRemoteConfig.snapshot.version,
                    statusMessage = if (ok) "Carbon Config v${FoxyRemoteConfig.snapshot.version} synced" else null,
                    errorMessage = if (ok) null else "Could not reach Carbon Global config mirrors"
                )
            }
            withContext(Dispatchers.Main) { onDone(ok) }
        }
    }

    fun refreshAccountAndServers() {
        refreshAccount()
        refreshServers()
    }

    fun refreshAccount() {
        scope.launch {
            _uiState.update { it.copy(isRefreshingAccount = true, errorMessage = null) }
            try {
                val accessToken = authRepository.currentAccessToken()
                if (accessToken.isNullOrBlank()) {
                    _uiState.update { it.copy(isRefreshingAccount = false) }
                    return@launch
                }
                val info = guardianClient.fetchUserInfo(accessToken)
                val hasKnownQuota = info.quotaRemaining != null || info.maxBytes != null
                val isUnlimited = !info.limitedBandwidth && !hasKnownQuota
                settingsStore.saveAccountQuota(isUnlimited, info.quotaRemaining, info.maxBytes)
                if (!info.email.isNullOrBlank()) {
                    settingsStore.saveAccountSignedIn(info.email)
                }
                _uiState.update { it.copy(isRefreshingAccount = false, errorMessage = null) }
                refreshUiSnapshot()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        isRefreshingAccount = false,
                        errorMessage = err.message ?: "Could not refresh Carbon Global session"
                    )
                }
            }
        }
    }

    fun refreshServers() {
        scope.launch {
            _uiState.update { it.copy(isLoadingServers = true, errorMessage = null) }
            try {
                val fetched = serverListClient.fetchCountries()
                countriesCache.value = fetched
                ensureDefaultCandidateSelected(fetched)
                prewarmSessionAndEdgeAsync()
                _uiState.update { it.copy(isLoadingServers = false, errorMessage = null) }
                refreshUiSnapshot()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingServers = false,
                        errorMessage = err.message ?: "Could not load Carbon Global server list"
                    )
                }
            }
        }
    }

    private fun ensureDefaultCandidateSelected(countries: List<FoxyCountry>) {
        val snap = settingsStore.current
        if (snap.selectedHost.isBlank() && countries.isNotEmpty()) {
            val first = countries.firstNotNullOfOrNull { it.cities.firstOrNull()?.hosts?.firstOrNull() }
            if (first != null) {
                settingsStore.setSelectedServer(first)
            }
        }
    }

    fun pingCity(countryCode: String, cityCode: String) {
        val key = "$countryCode:$cityCode"
        val candidate = findCandidate(countryCode, cityCode) ?: return
        scope.launch {
            pingingCities.update { it + key }
            refreshUiSnapshot()
            val ping = probeSemaphore.withPermit {
                serverListClient.probeCandidateLatencyMs(candidate)
            }
            cityPings.update { it + (key to ping) }
            pingingCities.update { it - key }
            refreshUiSnapshot()
        }
    }

    fun pingAllCities() {
        val list = countriesCache.value
        list.forEach { country ->
            country.cities.forEach { city ->
                pingCity(country.code, city.code)
            }
        }
    }

    fun selectBestServer() {
        val countries = countriesCache.value
        val pings = cityPings.value
        val bestByPing = countries.flatMap { c ->
            c.cities.mapNotNull { city ->
                val ping = pings["${c.code}:${city.code}"]
                val host = city.hosts.firstOrNull()
                if (ping != null && host != null) ping to host else null
            }
        }.minByOrNull { it.first }?.second

        val chosen = bestByPing ?: countries.firstNotNullOfOrNull { it.cities.firstOrNull()?.hosts?.firstOrNull() }
        if (chosen != null) {
            settingsStore.setSelectedServer(chosen)
            prewarmSessionAndEdgeAsync()
        }
        refreshUiSnapshot(statusMessage = chosen?.let { "Selected ${it.countryName} · ${it.cityName}" })
    }

    fun selectCity(countryCode: String, cityCode: String): FoxyProxyCandidate? {
        val chosen = findCandidate(countryCode, cityCode) ?: return null
        settingsStore.setSelectedServer(chosen)
        refreshUiSnapshot(statusMessage = "${chosen.countryName} · ${chosen.cityName}")
        prewarmSessionAndEdgeAsync()
        return chosen
    }

    fun signOut(onDone: () -> Unit = {}) {
        scope.launch {
            stopRelay()
            authRepository.signOut()
            _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
            refreshUiSnapshot()
            withContext(Dispatchers.Main) { onDone() }
        }
    }

    fun buildCarbonFoxyLinkAndDisplay(): Triple<String, String, Int>? {
        val candidate = resolveActiveCandidate()
        val snap = settingsStore.current
        val serverHost = snap.customEdgeAddress.trim().ifEmpty { candidate?.host ?: "vpn.mozilla.org" }
        val uriHost = if (serverHost.contains(':') && !serverHost.startsWith("[")) "[$serverHost]" else serverHost
        val sni = candidate?.hostname ?: serverHost
        val port = candidate?.port ?: FoxyTunnelConfig.DEFAULT_PROXY_PORT
        val label = if (candidate != null) candidate.displayName else "Carbon · Auto"
        val encodedLabel = URLEncoder.encode(label, "UTF-8").replace("+", "%20")
        val link = buildString {
            append("foxy://").append(uriHost).append(':').append(port)
            append("?sni=").append(URLEncoder.encode(sni, "UTF-8"))
            if (!candidate?.countryCode.isNullOrBlank()) {
                append("&country=").append(candidate?.countryCode)
            }
            if (!candidate?.cityCode.isNullOrBlank()) {
                append("&city=").append(candidate?.cityCode)
            }
            append("#").append(encodedLabel)
        }
        return Triple(link, serverHost, port)
    }

    /**
     * Resolves or syncs Mozilla endpoints, ensures Firefox session & Guardian ProxyPass JWT,
     * and returns a complete Carbon sing-box config JSON containing `FoxyTunnelConfig.META_KEY`.
     */
    suspend fun buildTunnelConfigJson(baseOptions: SingboxConfigOptions): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val accessToken = authRepository.currentAccessToken()
                    ?: throw IllegalStateException("Please sign in to Carbon Global settings first.")

                if (countriesCache.value.isEmpty()) {
                    runCatching {
                        val fetched = serverListClient.fetchCountries()
                        if (fetched.isNotEmpty()) countriesCache.value = fetched
                    }
                }
                val candidate = resolveActiveCandidate()
                    ?: throw IllegalStateException("No Carbon Global servers available. Sync servers first.")

                val nowSec = System.currentTimeMillis() / 1000L
                val cachedPass = tokenStore.loadCachedProxyPass()
                val proxyPass = if (
                    cachedPass != null &&
                    cachedPass.expiresAtEpochSeconds != null &&
                    cachedPass.expiresAtEpochSeconds - nowSec > 120L
                ) {
                    cachedPass
                } else {
                    val minted = try {
                        guardianClient.mintProxyPass(accessToken)
                    } catch (invalid: FoxyTokenInvalidError) {
                        val refreshed = authRepository.currentAccessToken(forceRefresh = true)
                            ?: throw invalid
                        guardianClient.mintProxyPass(refreshed)
                    }
                    tokenStore.saveCachedProxyPass(minted)
                    minted
                }
                val expiry = proxyPass.expiresAtEpochSeconds ?: (nowSec + 600L)

                val foxyConfig = settingsStore.current.toTunnelConfig(
                    candidate = candidate,
                    proxyPassToken = proxyPass.token,
                    expiresAtEpochSeconds = expiry
                )

                val node = ParsedNode(
                    name = candidate.displayName,
                    scheme = "foxy",
                    server = foxyConfig.effectiveServerHost,
                    port = foxyConfig.serverPort,
                    link = buildCarbonFoxyLinkAndDisplay()?.first ?: "foxy://${foxyConfig.effectiveServerHost}:${foxyConfig.serverPort}",
                    outbound = mapOf("singbox" to FoxyTunnelConfig.buildSingboxOutboundMap(foxyConfig))
                )

                val useDirectSystemDns = foxyConfig.dnsUrl.isBlank()
                val effectiveDnsHost = foxyConfig.dnsUrl.takeIf { it.isNotBlank() } ?: baseOptions.proxyDnsServer
                val effectiveDnsServers = if (!useDirectSystemDns) {
                    buildList {
                        add(effectiveDnsHost)
                        if (foxyConfig.dnsProvider != FoxyDnsProvider.CUSTOM.id) {
                            val backup = if (effectiveDnsHost == FoxyDnsProvider.CLOUDFLARE.dohUrl) {
                                FoxyDnsProvider.GOOGLE.dohUrl
                            } else {
                                FoxyDnsProvider.CLOUDFLARE.dohUrl
                            }
                            if (backup !in this) add(backup)
                        }
                    }
                } else {
                    baseOptions.dnsProxyServers
                }
                val effectiveStrategy = when (foxyConfig.ipMode) {
                    "IPV4_ONLY" -> "ipv4_only"
                    "IPV6_ONLY" -> "ipv6_only"
                    "PREFER_IPV4" -> "prefer_ipv4"
                    else -> "prefer_ipv4"
                }
                val pinnedIps = buildPinnedServerIps(
                    foxy = foxyConfig,
                    effectiveDnsUrl = effectiveDnsHost,
                    existing = baseOptions.pinnedServerIps
                )
                http.seedResolvedHosts(pinnedIps)
                val mergedOptions = baseOptions.copy(
                    dnsMode = if (useDirectSystemDns) "android" else "automatic",
                    proxyDnsServer = effectiveDnsHost,
                    dnsProxyServers = effectiveDnsServers,
                    dnsProxyType = if (!useDirectSystemDns) "https" else baseOptions.dnsProxyType,
                    directDnsServer = foxyConfig.bootstrapDnsIp.ifBlank { baseOptions.directDnsServer },
                    dnsDirectServers = foxyConfig.bootstrapDnsIp.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: baseOptions.dnsDirectServers,
                    bypassLan = foxyConfig.bypassLan,
                    tcpOnlyProxy = true,
                    sniffTimeoutMs = 5,
                    pinnedServerIps = pinnedIps,
                    tunMtu = foxyConfig.mtu.coerceIn(1200, 1500),
                    preferIpv6 = foxyConfig.ipMode == "IPV6_ONLY",
                    dnsProxyIpv4Only = foxyConfig.ipMode == "IPV4_ONLY" || foxyConfig.ipMode == "PREFER_IPV4",
                    dnsProxyStrategy = effectiveStrategy,
                    dnsDirectStrategy = effectiveStrategy
                )

                val rawJson = SingboxConfigBuilder.buildConfig(listOf(node), node, mergedOptions)
                val root = JSONObject(rawJson)
                root.put(FoxyTunnelConfig.META_KEY, foxyConfig.toMetadataJson())
                root.toString()
            }
        }

    suspend fun measureSelectedEdgePing(): Int = withContext(Dispatchers.IO) {
        val candidate = resolveActiveCandidate() ?: return@withContext -1
        serverListClient.probeCandidateLatencyMs(candidate) ?: -1
    }

    suspend fun measureCandidateLatency(
        host: String,
        hostname: String,
        port: Int,
        countryCode: String,
        cityCode: String
    ): Int = withContext(Dispatchers.IO) {
        if (host.isBlank() || host.equals("vpn.mozilla.org", ignoreCase = true)) {
            return@withContext measureSelectedEdgePing()
        }
        val candidate = FoxyProxyCandidate(
            countryCode = countryCode,
            countryName = countryCode.uppercase(java.util.Locale.US),
            cityCode = cityCode,
            cityName = cityCode.uppercase(java.util.Locale.US),
            host = host,
            hostname = hostname.ifBlank { host },
            port = port
        )
        serverListClient.probeCandidateLatencyMs(candidate) ?: -1
    }

    fun countriesSnapshot(): List<FoxyCountry> = countriesCache.value

    fun buildCarbonFoxyLinkForCandidate(candidate: FoxyProxyCandidate): String {
        val uriHost = if (candidate.host.contains(':')) "[${candidate.host}]" else candidate.host
        val label = java.net.URLEncoder.encode(candidate.displayName, "UTF-8").replace("+", "%20")
        val sni = java.net.URLEncoder.encode(candidate.hostname, "UTF-8")
        val country = java.net.URLEncoder.encode(candidate.countryCode, "UTF-8")
        val city = java.net.URLEncoder.encode(candidate.cityCode, "UTF-8")
        return "foxy://$uriHost:${candidate.port}?sni=$sni&country=$country&city=$city#$label"
    }

    // ---- FoxyRuntimeBridge implementation ----

    override fun bindService(service: VpnService?, underlyingNetwork: () -> Network?) {
        boundUnderlyingNetworkProvider = if (service != null) underlyingNetwork else null
        http.bindVpnService(service, underlyingNetwork)
    }

    override fun prepareRuntimeConfig(service: VpnService, rawConfigJson: String): String {
        val root = runCatching { JSONObject(rawConfigJson) }.getOrNull() ?: return rawConfigJson
        val metaObj = root.optJSONObject(FoxyTunnelConfig.META_KEY)
        if (metaObj == null) {
            stopRelay()
            return rawConfigJson
        }
        var foxy = FoxyTunnelConfig.fromMetadataJson(metaObj)
        val nowSec = System.currentTimeMillis() / 1000L
        if (foxy.shouldAttemptRelay &&
            foxy.tokenExpiresAtEpochSeconds > 0L &&
            foxy.tokenExpiresAtEpochSeconds - nowSec <= 120L
        ) {
            val refreshedJwt = refreshProxyPassForRelay(foxy.proxyPassToken)
            val refreshedPass = tokenStore.loadCachedProxyPass()
            if (!refreshedJwt.isNullOrBlank()) {
                foxy = foxy.copy(
                    proxyPassToken = refreshedJwt,
                    tokenExpiresAtEpochSeconds = refreshedPass?.expiresAtEpochSeconds ?: (nowSec + 600L)
                )
                root.put(FoxyTunnelConfig.META_KEY, foxy.toMetadataJson())
            }
        }
        var relayPort = 0
        if (foxy.shouldAttemptHttp3Relay) {
            relayPort = tryStartHttp3Relay(service, foxy)
                ?: run {
                    VpnLogBus.warning("CARBON", "HTTP/3 relay unavailable; falling back to HTTP/2 relay")
                    tryStartHttp2Relay(service, foxy) ?: 0
                }
        } else if (foxy.shouldAttemptHttp2Relay) {
            relayPort = tryStartHttp2Relay(service, foxy) ?: 0
        } else if (!foxy.upstreamProxyEnabled && foxy.customEdgeAddress.isBlank() &&
            !http.isPublishedEdgeReachable(foxy.effectiveServerHost, foxy.serverName, foxy.serverPort)
        ) {
            // TLS fragmentation and HTTP/1.1 go to the edge's own address directly. A network that
            // filters that address per IP (Irancell filters every city edge) drops the connection
            // whatever the ClientHello looks like, so carry it through the relay and the bridge,
            // as the ping already does, instead of failing to connect.
            VpnLogBus.info("CARBON", "${foxy.serverName} is filtered on this network; " +
                "using the relay instead of the direct (${foxy.httpVersion}, fragment ${foxy.tlsFragmentMode}) path")
            relayPort = tryStartHttp2Relay(service, foxy) ?: 0
        } else {
            stopRelay()
        }

        val outboundMap = FoxyTunnelConfig.buildSingboxOutboundMap(foxy, localH2RelayPort = relayPort)
        replaceProxyOutbound(root, outboundMap)
        root.put("_lumen_foxy_relay_ready", relayPort > 0)
        return root.toString()
    }

    /** Custom edge addresses are the user's explicit choice; never replace those. */
    private fun resolveRelayEdge(host: String, foxy: FoxyTunnelConfig): List<java.net.InetAddress> =
        if (foxy.customEdgeAddress.isNotBlank()) http.resolveHost(host)
        else http.resolveEdge(host, foxy.serverName, foxy.serverPort)

    private fun tryStartHttp3Relay(service: VpnService, foxy: FoxyTunnelConfig): Int? = runCatching {
        val newRelay = FoxyHttp3Relay(
            hostResolver = { host -> resolveRelayEdge(host, foxy) },
            onAuthRejected = { rejectedJwt -> refreshProxyPassForRelay(rejectedJwt) }
        ) { dgram -> protectDatagramSocket(service, dgram) }
        val boundPort = newRelay.start(foxy)
        synchronized(relayLock) {
            relay?.stop()
            relay = newRelay
        }
        boundPort
    }.onFailure { err ->
        VpnLogBus.warning("CARBON", "HTTP/3 relay start failed: ${err.message}")
    }.getOrNull()

    private fun tryStartHttp2Relay(service: VpnService, foxy: FoxyTunnelConfig): Int? = runCatching {
        val newRelay = FoxyHttp2Relay(
            hostResolver = { host -> resolveRelayEdge(host, foxy) },
            onAuthRejected = { rejectedJwt -> refreshProxyPassForRelay(rejectedJwt) },
            maxPoolSessions = 4,
            targetStreamsPerSession = 2,
            prewarmSessions = 2,
            bridgeFor = { cfg, address ->
                if (cfg.customEdgeAddress.isNotBlank()) null
                else bridgeSocketFor(cfg.serverName, address, cfg.serverPort)?.also {
                    synchronized(relayLock) { if (!bridgeLeased) { bridge.acquire(); bridgeLeased = true } }
                }
            }
        ) { sock -> protectTcpSocket(service, sock) }
        val boundPort = newRelay.start(foxy)
        synchronized(relayLock) {
            relay?.stop()
            relay = newRelay
        }
        boundPort
    }.onFailure { err ->
        VpnLogBus.warning("CARBON", "HTTP/2 relay start failed: ${err.message}")
    }.getOrNull()

    private fun buildPinnedServerIps(
        foxy: FoxyTunnelConfig,
        effectiveDnsUrl: String,
        existing: Map<String, List<String>>
    ): Map<String, List<String>> {
        val out = existing.toMutableMap()
        out.putIfAbsent("cloudflare-dns.com", listOf("1.1.1.1", "1.0.0.1"))
        out.putIfAbsent("mozilla.cloudflare-dns.com", listOf("1.1.1.1", "1.0.0.1"))
        out.putIfAbsent("dns.google", listOf("8.8.8.8", "8.8.4.4"))
        out.putIfAbsent("dns.quad9.net", listOf("9.9.9.9", "149.112.112.112"))
        out.putIfAbsent("dns.adguard-dns.com", listOf("94.140.14.14", "94.140.15.15"))

        val hostsToPin = linkedSetOf<String>()
        val edgeHost = foxy.effectiveServerHost.trim().removePrefix("[").removeSuffix("]")
        if (edgeHost.isNotEmpty()) {
            if (!isIpLiteral(edgeHost)) hostsToPin += edgeHost
        } else {
            val fallbackHost = foxy.serverName.trim().removePrefix("[").removeSuffix("]")
            if (fallbackHost.isNotEmpty() && !isIpLiteral(fallbackHost)) hostsToPin += fallbackHost
        }
        runCatching { URI(effectiveDnsUrl).host }
            .getOrNull()
            ?.trim()
            ?.removePrefix("[")
            ?.removeSuffix("]")
            ?.takeIf { it.isNotEmpty() && !isIpLiteral(it) }
            ?.let { hostsToPin += it }

        for (host in hostsToPin) {
            if (out.containsKey(host)) continue
            val resolved = runCatching { http.resolveHost(host) }.getOrNull().orEmpty()
            val ordered = if (foxy.ipMode == "IPV6_ONLY") {
                resolved.filter { it.hostAddress?.contains(':') == true } + resolved.filterIsInstance<Inet4Address>()
            } else {
                resolved.filterIsInstance<Inet4Address>() + resolved.filter { it !is Inet4Address }
            }
            val ips = ordered.mapNotNull { it.hostAddress }.distinct()
            if (ips.isNotEmpty()) {
                out[host] = ips
            }
        }
        return out
    }

    private fun isIpLiteral(host: String): Boolean =
        host.all { it.isDigit() || it == '.' } || host.contains(':')

    private fun protectTcpSocket(service: VpnService, sock: Socket): Boolean {
        val bound = boundUnderlyingNetworkProvider?.invoke()?.let { network ->
            runCatching { network.bindSocket(sock); true }.getOrDefault(false)
        } ?: false
        val protected = runCatching { service.protect(sock) }.getOrDefault(false)
        return protected || bound
    }

    private fun protectDatagramSocket(service: VpnService, dgram: DatagramSocket): Boolean {
        val bound = boundUnderlyingNetworkProvider?.invoke()?.let { network ->
            runCatching { network.bindSocket(dgram); true }.getOrDefault(false)
        } ?: false
        val protected = runCatching { service.protect(dgram) }.getOrDefault(false)
        return protected || bound
    }

    private fun refreshProxyPassForRelay(rejectedJwt: String): String? = synchronized(relayAuthRefreshLock) {
        val nowSec = System.currentTimeMillis() / 1000L
        val cached = tokenStore.loadCachedProxyPass()
        if (
            cached != null &&
            cached.token != rejectedJwt &&
            cached.expiresAtEpochSeconds != null &&
            cached.expiresAtEpochSeconds - nowSec > 90L
        ) {
            return@synchronized cached.token
        }
        return@synchronized runCatching {
            kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                val accessToken = authRepository.currentAccessToken() ?: return@runBlocking null
                val freshPass = try {
                    guardianClient.mintProxyPass(accessToken)
                } catch (_: FoxyTokenInvalidError) {
                    val refreshed = authRepository.currentAccessToken(forceRefresh = true)
                        ?: return@runBlocking null
                    guardianClient.mintProxyPass(refreshed)
                }
                tokenStore.saveCachedProxyPass(freshPass)
                freshPass.token
            }
        }.getOrNull()
    }

    override suspend fun renewConfigIfNeeded(sourceConfigJson: String): FoxyTokenRenewal? =
        withContext(Dispatchers.IO) {
            val root = runCatching { JSONObject(sourceConfigJson) }.getOrNull() ?: return@withContext null
            val metaObj = root.optJSONObject(FoxyTunnelConfig.META_KEY) ?: return@withContext null
            val foxy = FoxyTunnelConfig.fromMetadataJson(metaObj)
            val nowSec = System.currentTimeMillis() / 1000L
            if (foxy.tokenExpiresAtEpochSeconds > 0L && foxy.tokenExpiresAtEpochSeconds - nowSec > 120L) {
                return@withContext null
            }

            val cached = tokenStore.loadCachedProxyPass()
            val freshPass = if (
                cached != null &&
                cached.token != foxy.proxyPassToken &&
                cached.expiresAtEpochSeconds != null &&
                cached.expiresAtEpochSeconds - nowSec > 120L
            ) {
                cached
            } else {
                val accessToken = authRepository.currentAccessToken() ?: return@withContext null
                val minted = try {
                    guardianClient.mintProxyPass(accessToken)
                } catch (_: FoxyTokenInvalidError) {
                    val refreshed = authRepository.currentAccessToken(forceRefresh = true) ?: return@withContext null
                    guardianClient.mintProxyPass(refreshed)
                }
                tokenStore.saveCachedProxyPass(minted)
                minted
            }
            val newExpiry = freshPass.expiresAtEpochSeconds ?: (nowSec + 600L)

            val updatedFoxy = foxy.copy(
                proxyPassToken = freshPass.token,
                tokenExpiresAtEpochSeconds = newExpiry
            )
            root.put(FoxyTunnelConfig.META_KEY, updatedFoxy.toMetadataJson())

            val activeRelay = synchronized(relayLock) { relay }
            if (activeRelay != null && activeRelay.isRunning && updatedFoxy.shouldAttemptRelay) {
                activeRelay.updateJwt(freshPass.token)
                return@withContext FoxyTokenRenewal(
                    newJwt = freshPass.token,
                    newExpiresAtEpochSeconds = newExpiry,
                    updatedSourceConfigJson = root.toString(),
                    hotSwappedInRelay = true
                )
            }

            val updatedOutbound = FoxyTunnelConfig.buildSingboxOutboundMap(updatedFoxy, localH2RelayPort = 0)
            replaceProxyOutbound(root, updatedOutbound)
            FoxyTokenRenewal(
                newJwt = freshPass.token,
                newExpiresAtEpochSeconds = newExpiry,
                updatedSourceConfigJson = root.toString(),
                hotSwappedInRelay = false
            )
        }

    override fun stopRelay() {
        synchronized(relayLock) {
            runCatching { relay?.stop() }
            relay = null
            if (bridgeLeased) { bridge.release(); bridgeLeased = false }
        }
    }

    private fun resolveActiveCandidate(): FoxyProxyCandidate? {
        val snap = settingsStore.current
        if (snap.selectedCountryCode.isNotBlank() && snap.selectedCityCode.isNotBlank()) {
            findCandidate(snap.selectedCountryCode, snap.selectedCityCode)?.let { return it }
        }
        if (snap.selectedHost.isNotBlank()) {
            return FoxyProxyCandidate(
                countryCode = snap.selectedCountryCode.ifEmpty { "auto" },
                countryName = snap.selectedCountryCode.uppercase().ifEmpty { "Auto" },
                cityCode = snap.selectedCityCode.ifEmpty { "auto" },
                cityName = snap.selectedCityCode.uppercase().ifEmpty { "Edge" },
                host = snap.selectedHost,
                hostname = snap.selectedHostname.ifEmpty { snap.selectedHost },
                port = snap.selectedPort
            )
        }
        return countriesCache.value.firstNotNullOfOrNull { it.cities.firstOrNull()?.hosts?.firstOrNull() }
    }

    private fun normalizeCountryKey(raw: String): String =
        when (val lower = raw.trim().lowercase()) {
            "uk" -> "gb"
            else -> lower
        }

    private fun findCandidate(countryCode: String, cityCode: String): FoxyProxyCandidate? {
        val targetCountry = normalizeCountryKey(countryCode)
        val country = countriesCache.value.firstOrNull { normalizeCountryKey(it.code) == targetCountry }
            ?: return null
        val city = country.cities.firstOrNull { it.code.equals(cityCode, ignoreCase = true) }
            ?: if (cityCode.isBlank()) country.cities.firstOrNull() else null
        return city?.hosts?.firstOrNull()
    }

    companion object {
        @Volatile
        private var instance: FoxyManager? = null

        fun getInstance(context: Context): FoxyManager {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: FoxyManager(context.applicationContext).also { instance = it }
            }
        }

        internal fun replaceProxyOutbound(root: JSONObject, outboundMap: Map<String, Any?>) {
            val outbounds = root.optJSONArray("outbounds") ?: return
            val newOutbound = anyToJson(outboundMap) as? JSONObject ?: return
            val lumenProxy = newOutbound.optJSONObject("lumen_proxy")
            newOutbound.remove("lumen_proxy")

            var detourObj: JSONObject? = null
            if (lumenProxy != null) {
                val host = lumenProxy.optString("server").trim()
                val port = lumenProxy.optInt("server_port", 1080)
                if (host.isNotEmpty() && port in 1..65535) {
                    newOutbound.put("detour", "upstream-detour")
                    detourObj = JSONObject().apply {
                        put("type", if (lumenProxy.optString("type").equals("http", ignoreCase = true)) "http" else "socks")
                        put("tag", "upstream-detour")
                        put("server", host)
                        put("server_port", port)
                        lumenProxy.optString("username").takeIf { it.isNotBlank() }?.let { put("username", it) }
                        lumenProxy.optString("password").takeIf { it.isNotBlank() }?.let { put("password", it) }
                    }
                }
            }

            for (i in 0 until outbounds.length()) {
                val obj = outbounds.optJSONObject(i) ?: continue
                if (obj.optString("tag") == "proxy") {
                    outbounds.put(i, newOutbound)
                    break
                }
            }

            val cleanedOutbounds = JSONArray()
            for (i in 0 until outbounds.length()) {
                val obj = outbounds.optJSONObject(i) ?: continue
                if (obj.optString("tag") != "upstream-detour") {
                    cleanedOutbounds.put(obj)
                }
            }
            if (detourObj != null) {
                cleanedOutbounds.put(detourObj)
            }
            root.put("outbounds", cleanedOutbounds)
        }

        internal fun anyToJson(value: Any?): Any = when (value) {
            null -> JSONObject.NULL
            is Map<*, *> -> JSONObject().apply {
                value.forEach { (k, v) ->
                    if (k != null) put(k.toString(), anyToJson(v))
                }
            }
            is Iterable<*> -> JSONArray().apply {
                value.forEach { item -> put(anyToJson(item)) }
            }
            is Array<*> -> JSONArray().apply {
                value.forEach { item -> put(anyToJson(item)) }
            }
            else -> value
        }
    }
}
