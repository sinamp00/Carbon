package com.carbonvpn.app.foxy

import android.content.Context
import android.net.Network
import android.net.VpnService
import com.carbonvpn.core.config.builder.FoxyTunnelConfig
import com.carbonvpn.core.vpn.FoxyRuntimeBridge
import com.carbonvpn.core.vpn.FoxyTokenRenewal
import com.carbonvpn.core.vpn.VpnLogBus
import com.carbonvpn.app.ui.screens.FoxyCityUi
import com.carbonvpn.app.ui.screens.FoxyCountryUi
import com.carbonvpn.app.ui.screens.FoxyServerUi
import com.carbonvpn.app.ui.screens.FoxyUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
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

    /** Whether Mozilla gives its servers to this sign-in; asked before it replaces the account in use. */
    internal suspend fun accepts(accessToken: String) {
        try {
            guardianClient.mintProxyPass(accessToken)
        } catch (_: FoxyQuotaExceededError) {
            // Known and accepted, only out of data for this month.
        }
    }

    val settingsStore = FoxySettingsStore(appContext)
    val tokenStore = FoxyTokenStore(appContext)
    val http = FoxyControlPlaneHttp(settingsStore)
    val authRepository = FoxyAuthRepository(http, tokenStore, settingsStore)
    val guardianClient = FoxyGuardianClient(http)
    private val bridge = FoxyBridge(appContext)

    /** The user's own Google Apps Script relay for Mozilla's control calls. */
    val scriptRelay = FoxyAppsScriptRelay(appContext) { http.createProtectedRawSocket() }
    /** The user's own Cloudflare Worker bridge to edges and Mozilla hosts this network drops. */
    val workerBridge = FoxyWorkerBridge(appContext) { http.protectedSocketFactory() }

    private val dohMemory = appContext.getSharedPreferences("foxy_doh_memory", Context.MODE_PRIVATE)
    private val _liveStatus = MutableStateFlow<FoxyLiveStatus?>(null)
    val liveStatus: StateFlow<FoxyLiveStatus?> = _liveStatus.asStateFlow()
    @Volatile private var liveStatusOwner: Any? = null

    /**
     * A relay's status callback. A relay that replaced another starts (and reports) before the old
     * one is stopped, and the old one clears its status when it stops: only the relay that set the
     * shown status may clear it.
     */
    private fun liveStatusSink(): (FoxyLiveStatus?) -> Unit {
        val token = Any()
        return { status ->
            if (status != null) {
                liveStatusOwner = token
                _liveStatus.value = status
            } else if (liveStatusOwner === token) {
                liveStatusOwner = null
                _liveStatus.value = null
            }
        }
    }

    init {
        http.edgeMemory = FoxyEdgeMemory(appContext)
        http.scriptRelay = scriptRelay
        http.workerSocksPort = { workerBridge.socksPort() }
        http.recallDohWinner = { tag ->
            val key = "doh_$tag"
            val url = dohMemory.getString(key, null)?.takeIf { it.isNotBlank() }
            if (url == null) null
            else url to dohMemory.getString("${key}_ip", null)?.takeIf { it.isNotBlank() }
        }
        http.onDohWinner = { tag, url, ip ->
            val key = "doh_$tag"
            dohMemory.edit().apply {
                putString(key, url)
                if (!ip.isNullOrBlank()) putString("${key}_ip", ip) else remove("${key}_ip")
            }.apply()
        }
    }
    val serverListClient = FoxyServerListClient(appContext, http, bridgeFor = ::bridgeSocketFor)
    @Volatile
    private var bridgeLeased = false

    /** Bridge socket factory for an edge the user's network cannot reach directly. */
    private fun bridgeSocketFor(sniHost: String, address: java.net.InetAddress, port: Int): (() -> java.net.Socket)? {
        if (workerBridge.forced) workerBridge.socketFactoryFor(java.net.InetSocketAddress(address, port))?.let { return it }
        if (!http.isEdgeBlocked(sniHost, port)) return null
        // The user's own Worker first: it is theirs, starts instantly and needs no core.
        workerBridge.socketFactoryFor(java.net.InetSocketAddress(address, port))?.let { return it }
        return bridge.socketFactory(java.net.InetSocketAddress(address, port), sniHost, http.networkTag())
    }

    private var relay: FoxyConnectRelay? = null
    @Volatile private var relayService: VpnService? = null

    /** A quicker way to Mozilla's servers where the network slows them down. */
    internal val fastPath = FoxyFastPath(
        appContext,
        chosen = { settingsStore.current.fastPath },
        network = { http.networkTag() },
        main = { synchronized(relayLock) { relay } },
        relayThrough = { cfg, socksPort ->
            FoxyHttp2Relay(
                hostResolver = { host -> resolveRelayEdge(host, cfg) },
                onAuthRejected = { rejectedJwt -> refreshProxyPassForRelay(rejectedJwt) },
                // One big download to a session: they share a session's queue otherwise, and a page
                // waits behind a video. What is on the way stays near what the road holds.
                maxPoolSessions = 8,
                targetStreamsPerSession = 1,
                prewarmSessions = 3,
                streamWindow = 3 * 1024 * 1024,
                sessionWindow = 4 * 1024 * 1024,
                bridgeFor = { _, _ -> { java.net.Socket(java.net.Proxy(java.net.Proxy.Type.SOCKS, java.net.InetSocketAddress(java.net.InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), socksPort))) } },
            ) { sock -> relayService?.let { protectTcpSocket(it, sock) } ?: true }
        },
        uploadRelayThrough = { cfg, socksPort ->
            FoxyHttp1Relay(
                hostResolver = { host -> resolveRelayEdge(host, cfg) },
                onAuthRejected = { rejectedJwt -> refreshProxyPassForRelay(rejectedJwt) },
                bridgeFor = { _, _ -> { java.net.Socket(java.net.Proxy(java.net.Proxy.Type.SOCKS, java.net.InetSocketAddress(java.net.InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), socksPort))) } },
            ) { sock -> relayService?.let { protectTcpSocket(it, sock) } ?: true }
        },
    )
    private val relayLock = Any()
    private val relayAuthRefreshLock = Any()
    @Volatile
    private var boundUnderlyingNetworkProvider: (() -> Network?)? = null
    private val probeSemaphore = Semaphore(24)

    private val countriesCache = MutableStateFlow<List<FoxyCountry>>(emptyList())

    /** Mozilla's countries and cities as last fetched (cached on disk). */
    val countries: kotlinx.coroutines.flow.StateFlow<List<FoxyCountry>> get() = countriesCache
    /** Probe results per network tag, then per city key (see [FoxyLocationPlanner.cityKey]). */
    private val cityProbesByNetwork = java.util.concurrent.ConcurrentHashMap<String, Map<String, FoxyCityProbe>>()
    private val probePrefs = appContext.getSharedPreferences("foxy_city_probes", Context.MODE_PRIVATE)
    private val isFindingFastest = MutableStateFlow(false)
    private val healthMonitor = FoxyRelayHealthMonitor()
    /** nodeKey -> when a server last failed on this network; drives failover order. */
    private val failedHosts = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /** city key -> nodeKey of the server that last worked there. */
    private val lastGoodHost = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** network tag -> epoch ms until which HTTP/3 (UDP/QUIC) is skipped on that network. */
    private val h3BlockedUntilByNetwork = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /** network tag -> HTTP/3 starts that failed in a row there (reset by one that works). */
    private val h3FailStreakByNetwork = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val directOnlyDepth = java.util.concurrent.atomic.AtomicInteger(0)
    private val _events = kotlinx.coroutines.flow.MutableSharedFlow<FoxyEvent>(
        extraBufferCapacity = 8,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    /** Selection changes made by Carbon itself (failover, "Fastest here", the filtered alert). */
    val events: kotlinx.coroutines.flow.SharedFlow<FoxyEvent> = _events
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
            if (physical == null) "none"
            // A Wi-Fi network keeps its key across reconnects: the handle Android gives it does
            // not, which threw the edge cache away on every reconnect to the same router.
            else FoxyNetworkIdentity.keyOf(FoxyNetworkIdentity.factsOf(appContext, cm, physical.first, physical.second))
        }.getOrDefault("default")
        val previous = cachedNetworkTag?.second
        cachedNetworkTag = now to tag
        if (previous != null && previous != tag) onNetworkChanged(tag)
        return tag
    }

    init {
        http.networkTag = ::physicalNetworkTag
        http.tunnelProxyPort = ::tunnelRoutePort
        FoxySiteUsage.attach(java.io.File(appContext.filesDir, "foxy_site_usage.json"))
        FoxyRemoteConfig.init(appContext)
        countriesCache.value = FoxyDoors.withDoors(serverListClient.loadCachedCountries())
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
     * (edge health lasts 10 min, an idle bridge 4 min). Only runs while a Mozilla server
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
        val probes = currentProbes()
        val activePings = pingingCities.value
        val mappedCountries = countriesCache.value.map { c ->
            FoxyCountryUi(
                code = c.code,
                name = c.name,
                cities = c.cities.map { city ->
                    val key = FoxyLocationPlanner.cityKey(c.code, city.code)
                    val probe = probes[key]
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
                        pingMs = probe?.pingMs,
                        isPinging = key in activePings,
                        status = FoxyLocationPlanner.statusOf(probe).name,
                        checkedAtMs = probe?.checkedAtMs ?: 0L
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
                autoFastest = snap.autoFastest,
                isFindingFastest = isFindingFastest.value,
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
                    errorMessage = if (ok) null else "Could not reach Mozilla config mirrors"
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
                // /fpn/status has the limit but not what is left; the token endpoint's headers have both.
                val usage = runCatching { guardianClient.fetchUsage(accessToken) }
                    .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                    .getOrNull()
                val remaining = usage?.remainingBytes ?: info.quotaRemaining
                val maxBytes = usage?.maxBytes ?: info.maxBytes
                val hasKnownQuota = remaining != null || maxBytes != null
                val isUnlimited = usage?.unlimited ?: (!info.limitedBandwidth && !hasKnownQuota)
                settingsStore.saveAccountQuota(isUnlimited, remaining, maxBytes)
                if (!info.email.isNullOrBlank()) {
                    settingsStore.saveAccountSignedIn(info.email)
                }
                _uiState.update { it.copy(isRefreshingAccount = false, errorMessage = null) }
                refreshUiSnapshot()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        isRefreshingAccount = false,
                        errorMessage = err.message ?: "Could not refresh Mozilla session"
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
                countriesCache.value = FoxyDoors.withDoors(fetched)
                ensureDefaultCandidateSelected(fetched)
                prewarmSessionAndEdgeAsync()
                _uiState.update { it.copy(isLoadingServers = false, errorMessage = null) }
                refreshUiSnapshot()
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingServers = false,
                        errorMessage = err.message ?: "Could not load Mozilla server list"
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
        scope.launch { pingCityNow(countryCode, cityCode) }
    }

    /** Probes one city now and records the result for the current network. */
    private suspend fun pingCityNow(countryCode: String, cityCode: String): FoxyCityProbe? {
        val key = FoxyLocationPlanner.cityKey(countryCode, cityCode)
        val candidate = findCandidate(countryCode, cityCode) ?: return null
        var claimed = false
        pingingCities.update { current ->
            // update() may run this more than once under contention; decide on the last run.
            claimed = key !in current
            if (claimed) current + key else current
        }
        if (!claimed) return null
        scheduleUiRefresh()
        val probe = try {
            val ping = probeSemaphore.withPermit { serverListClient.probeCandidateLatencyMs(candidate) }
            FoxyCityProbe(
                pingMs = ping,
                viaBridge = ping != null && http.isEdgeBlocked(candidate.hostname, candidate.port),
                checkedAtMs = System.currentTimeMillis()
            )
        } finally {
            pingingCities.update { it - key }
        }
        recordProbe(key, probe)
        scheduleUiRefresh()
        return probe
    }

    fun pingAllCities() {
        scope.launch { pingAllCitiesNow() }
    }

    private suspend fun pingAllCitiesNow() = kotlinx.coroutines.coroutineScope {
        countriesCache.value.flatMap { country -> country.cities.map { country.code to it.code } }
            .map { (cc, city) -> async { pingCityNow(cc, city) } }
            .forEach { it.await() }
    }

    private fun currentProbes(): Map<String, FoxyCityProbe> {
        val tag = runCatching { http.networkTag() }.getOrDefault("default")
        return cityProbesByNetwork[tag] ?: loadProbes(tag).also { cityProbesByNetwork[tag] = it }
    }

    private fun recordProbe(key: String, probe: FoxyCityProbe) {
        val tag = runCatching { http.networkTag() }.getOrDefault("default")
        val updated = (cityProbesByNetwork[tag] ?: loadProbes(tag)) + (key to probe)
        cityProbesByNetwork[tag] = updated
        saveProbes(tag, updated)
    }

    private fun loadProbes(tag: String): Map<String, FoxyCityProbe> = runCatching {
        val raw = probePrefs.getString(tag, null) ?: return@runCatching emptyMap()
        val obj = JSONObject(raw)
        val out = HashMap<String, FoxyCityProbe>()
        for (key in obj.keys()) {
            val o = obj.optJSONObject(key) ?: continue
            val at = o.optLong("at")
            if (System.currentTimeMillis() - at > PROBE_KEEP_MS) continue
            out[key] = FoxyCityProbe(
                pingMs = if (o.has("ms")) o.optInt("ms") else null,
                viaBridge = o.optBoolean("br"),
                checkedAtMs = at
            )
        }
        out
    }.getOrDefault(emptyMap())

    private fun saveProbes(tag: String, probes: Map<String, FoxyCityProbe>) {
        runCatching {
            val obj = JSONObject()
            probes.forEach { (key, p) ->
                obj.put(key, JSONObject().apply {
                    p.pingMs?.let { put("ms", it) }
                    put("br", p.viaBridge)
                    put("at", p.checkedAtMs)
                })
            }
            probePrefs.edit().putString(tag, obj.toString()).apply()
        }
    }

    /**
     * The phone moved to another network (Wi-Fi <-> mobile, another Wi-Fi). The relay's sessions
     * are bound to the old one and only time out 30-40 s later (QUIC idle, H2 keepalive), so every
     * connection stalled meanwhile: reopen them on the new network now. Called by the VPN service
     * after the network settles.
     */
    fun onUnderlyingNetworkChanged() {
        scope.launch(Dispatchers.IO) {
            cachedNetworkTag = null
            physicalNetworkTag()
            val active = synchronized(relayLock) { relay } ?: return@launch
            val cfg = active.currentConfig ?: return@launch
            if (!active.isRunning) return@launch
            val started = System.currentTimeMillis()
            fastPath.stop()
            runCatching { active.retarget(cfg) }
                .onSuccess {
                    if (!workerBridge.forced) fastPath.begin()
                    VpnLogBus.info("CARBON", "Network changed: relay sessions reopened in ${System.currentTimeMillis() - started} ms")
                }
                .onFailure {
                    VpnLogBus.warning("CARBON", "Network changed: reopening relay sessions failed (${it.message})")
                }
        }
    }

    private fun onNetworkChanged(newTag: String) {
        // Another network filters other edges: forget what failed on the old one.
        failedHosts.clear()
        lastGoodHost.clear()
        h3BlockedUntilByNetwork.clear()
        h3FailStreakByNetwork.clear()
        FoxyHttp3Relay.clearCachedTickets()
        healthMonitor.reset()
        VpnLogBus.info("CARBON", "Network identity is now $newTag")
        scheduleUiRefresh()
    }

    private val uiRefreshPending = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * "Ping all" finishes dozens of cities within a second or two, and each rebuilt the whole
     * country list (twice) and recomposed the screen, which made the list stutter. Coalesce them.
     */
    private fun scheduleUiRefresh() {
        if (!uiRefreshPending.compareAndSet(false, true)) return
        scope.launch {
            kotlinx.coroutines.delay(120L)
            uiRefreshPending.set(false)
            refreshUiSnapshot()
        }
    }

    fun selectBestServer() {
        scope.launch { selectFastest() }
    }

    /**
     * "Fastest here": measures the cities again when what is known is stale, then selects the
     * quickest reachable one and keeps "Fastest here" as the choice. Null when nothing answered.
     */
    suspend fun selectFastest(): FoxyProxyCandidate? = withContext(Dispatchers.IO) {
        if (!isFindingFastest.compareAndSet(false, true)) {
            isFindingFastest.first { !it }
            return@withContext resolveActiveCandidate()
        }
        refreshUiSnapshot()
        try {
            if (countriesCache.value.isEmpty()) {
                runCatching { serverListClient.fetchCountries() }.getOrNull()
                    ?.takeIf { it.isNotEmpty() }?.let { countriesCache.value = FoxyDoors.withDoors(it) }
            }
            val keys = allCityKeys()
            val now = System.currentTimeMillis()
            if (FoxyLocationPlanner.needsFreshProbes(keys, currentProbes(), now)) {
                kotlinx.coroutines.withTimeoutOrNull(FASTEST_PROBE_BUDGET_MS) { pingAllCitiesNow() }
            }
            val order = FoxyLocationPlanner.fastestOrder(keys, currentProbes(), System.currentTimeMillis())
            val best = order.firstOrNull { currentProbes()[it]?.pingMs != null }
                ?.let { key -> findCandidate(key.substringBefore(':'), key.substringAfter(':')) }
            if (best != null) {
                settingsStore.setSelectedServer(best, autoFastest = true)
                prewarmSessionAndEdgeAsync()
                _events.tryEmit(FoxyEvent.SelectionChanged(best, FoxySelectionReason.FASTEST))
            }
            best
        } finally {
            isFindingFastest.value = false
            refreshUiSnapshot()
        }
    }

    private fun allCityKeys(): List<String> = countriesCache.value.flatMap { country ->
        country.cities.map { FoxyLocationPlanner.cityKey(country.code, it.code) }
    }

    /**
     * [keepFastestIfSame] is for re-applying the stored selection (connecting, tapping the
     * country row): when it names the city "Fastest here" already chose, that mode stays on.
     */
    fun selectCity(countryCode: String, cityCode: String, keepFastestIfSame: Boolean = false): FoxyProxyCandidate? {
        val chosen = findCandidate(countryCode, cityCode) ?: return null
        val snap = settingsStore.current
        val sameCity = FoxyLocationPlanner.cityKey(snap.selectedCountryCode, snap.selectedCityCode) ==
            FoxyLocationPlanner.cityKey(chosen.countryCode, chosen.cityCode)
        if (keepFastestIfSame && sameCity && snap.autoFastest) {
            // Keep the server failover found for this city rather than resetting to the first.
            if (snap.selectedHost.isBlank()) settingsStore.setSelectedServer(chosen, autoFastest = true)
            return chosen
        }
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

    /**
     * Starts Mozilla for the new app's engine bridge: refreshes the pass when it is about to
     * run out, picks [countryCode]/[cityCode] (or the saved choice), and starts the HTTP/3 or HTTP/2
     * relay. Returns the relay's loopback SOCKS5 port; the service carries the tunnel over it.
     * [needUdp] is for a tunnel dialled through the relay: only HTTP/3 will do, whatever the setting.
     */
    suspend fun startEngine(service: VpnService, countryCode: String = "", cityCode: String = "", needUdp: Boolean = false): Int =
        withContext(Dispatchers.IO) {
            if (tokenStore.loadAuth() == null) throw IllegalStateException("Sign in to Mozilla first.")
            bindService(service) { null }
            if (countriesCache.value.isEmpty()) {
                runCatching {
                    val fetched = serverListClient.fetchCountries()
                    if (fetched.isNotEmpty()) countriesCache.value = FoxyDoors.withDoors(fetched)
                }
            }
            // Mozilla Auto tries Belgium and the Netherlands first (the faster of the two that
            // answers), then the fastest city anywhere.
            val candidate = (if (countryCode.isNotBlank()) findCandidate(countryCode, cityCode)
                else preferredAutoCandidate() ?: runCatching { selectFastest() }.getOrNull())
                ?: resolveActiveCandidate()
                ?: throw IllegalStateException("No Mozilla servers yet. Sync the servers first.")
            val nowSec = System.currentTimeMillis() / 1000L
            val cached = tokenStore.loadCachedProxyPass()
            val pass = if (cached?.expiresAtEpochSeconds != null && cached.expiresAtEpochSeconds - nowSec > 120L) {
                cached
            } else {
                val access = authRepository.currentAccessToken()
                    ?: throw IllegalStateException("Sign in to Mozilla first.")
                val minted = try {
                    guardianClient.mintProxyPass(access)
                } catch (invalid: FoxyTokenInvalidError) {
                    guardianClient.mintProxyPass(authRepository.currentAccessToken(forceRefresh = true) ?: throw invalid)
                }
                tokenStore.saveCachedProxyPass(minted)
                rememberPassQuota(minted)
                minted
            }
            val foxy = settingsStore.current.toTunnelConfig(
                candidate = candidate,
                proxyPassToken = pass.token,
                expiresAtEpochSeconds = pass.expiresAtEpochSeconds ?: (nowSec + 600L)
            )
            // Disconnect pressed during the first attempt: do not go on to the fallback protocol
            // (it used to open an HTTP/2 relay for a tunnel that was already gone).
            val generation = stopGeneration.get()
            fun stillWanted() = stopGeneration.get() == generation
            if (needUdp) {
                if (FoxyTlsSupport.hasUpstreamProxy(foxy)) throw IllegalStateException("Mozilla MASQUE does not work with an upstream proxy.")
                h3BlockedUntilByNetwork.remove(runCatching { http.networkTag() }.getOrDefault("default"))
                val udpPort = startHttp3RelayWithFailover(service, foxy.copy(httpVersion = "HTTP_3"))?.first
                    ?: throw if (stillWanted()) IllegalStateException("Mozilla MASQUE needs HTTP/3, which did not connect on this network.")
                        else kotlinx.coroutines.CancellationException("Mozilla start cancelled")
                if (synchronized(relayLock) { relay }?.carriesUdp != true) {
                    stopRelay()
                    throw IllegalStateException("This Mozilla server carries no UDP.")
                }
                setCarbonFoxyActive(true)
                return@withContext udpPort
            }
            val port = when (foxy.httpVersion) {
                "HTTP_3" -> if (FoxyTlsSupport.hasUpstreamProxy(foxy)) {
                    VpnLogBus.info("CARBON", "HTTP/3 skipped because upstream proxy is enabled; using HTTP/2")
                    startHttp2RelayWithFailover(service, foxy)?.first
                } else {
                    startHttp3RelayWithFailover(service, foxy)?.first
                        ?: if (stillWanted()) startHttp2RelayWithFailover(service, foxy)?.first else null
                }
                "HTTP_1_1" -> startHttp1RelayWithFailover(service, foxy)?.first
                    ?: if (stillWanted()) startHttp2RelayWithFailover(service, foxy)?.first else null
                else -> startHttp2RelayWithFailover(service, foxy)?.first
            } ?: throw if (stillWanted()) IllegalStateException("No Mozilla server could be reached.")
                else kotlinx.coroutines.CancellationException("Mozilla start cancelled")
            setCarbonFoxyActive(true)
            relayService = service
            if (!workerBridge.forced) fastPath.begin()
            port
        }

    /** Belgium or the Netherlands, whichever answers faster; null when neither does. */
    private suspend fun preferredAutoCandidate(): FoxyProxyCandidate? = kotlinx.coroutines.coroutineScope {
        PREFERRED_AUTO.mapNotNull { cc -> findCandidate(cc, "") }
            .map { c -> async { c to (runCatching { serverListClient.probeCandidateLatencyMs(c) }.getOrNull() ?: -1) } }
            .map { it.await() }
            .filter { it.second > 0 }
            .minByOrNull { it.second }?.first
    }

    /** Delay to the edge for [countryCode] (blank: the saved choice), or -1. */
    suspend fun pingFor(countryCode: String, cityCode: String = ""): Int = withContext(Dispatchers.IO) {
        if (countriesCache.value.isEmpty()) runCatching {
            val fetched = serverListClient.fetchCountries()
            if (fetched.isNotEmpty()) countriesCache.value = FoxyDoors.withDoors(fetched)
        }
        val c = (if (countryCode.isBlank()) resolveActiveCandidate() else findCandidate(countryCode, cityCode))
            ?: return@withContext -1
        serverListClient.probeCandidateLatencyMs(c)?.toInt() ?: -1
    }

    /** True while a relay is up. */
    val isRelayRunning: Boolean get() = synchronized(relayLock) { relay != null }

    /** UDP ports the running relay proxies (web, QUIC, STUN/TURN), or empty when it carries none. */
    val relayUdpPorts: Set<Int>
        get() = if (settingsStore.udpRelay && synchronized(relayLock) { relay }?.carriesUdp == true) {
            FoxyUdpAssociation.ALLOWED_PORTS
        } else emptySet()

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
        // A start from the tile, a widget, boot or Always-On (and a reconnect after a network change)
        // reuses the stored config, whose 10-minute pass is usually long expired. The direct path
        // (TLS fragment / HTTP/1.1) has no relay to catch the 401, so every connection failed until
        // the renewal loop reloaded the core; refresh it here for every mode.
        if (foxy.tokenExpiresAtEpochSeconds > 0L &&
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
            relayPort = startHttp3RelayWithFailover(service, foxy)?.let { (port, used) -> foxy = used; port }
                ?: run {
                    VpnLogBus.warning("CARBON", "HTTP/3 relay unavailable; falling back to HTTP/2 relay")
                    startHttp2RelayWithFailover(service, foxy)?.let { (port, used) -> foxy = used; port } ?: 0
                }
        } else if (foxy.shouldAttemptHttp2Relay) {
            relayPort = startHttp2RelayWithFailover(service, foxy)?.let { (port, used) -> foxy = used; port } ?: 0
        } else if (!foxy.upstreamProxyEnabled && foxy.customEdgeAddress.isBlank() &&
            !http.isPublishedEdgeReachable(foxy.effectiveServerHost, foxy.serverName, foxy.serverPort)
        ) {
            // TLS fragmentation and HTTP/1.1 go to the edge's own address directly. A network that
            // filters that address per IP (Irancell filters every city edge) drops the connection
            // whatever the ClientHello looks like, so carry it through the relay and the bridge,
            // as the ping already does, instead of failing to connect.
            VpnLogBus.info("CARBON", "${foxy.serverName} is filtered on this network; " +
                "using the relay instead of the direct (${foxy.httpVersion}, fragment ${foxy.tlsFragmentMode}) path")
            relayPort = startHttp2RelayWithFailover(service, foxy)?.let { (port, used) -> foxy = used; port } ?: 0
        } else {
            stopRelay()
        }

        // A failover may have moved to another server: keep the source config in step so a later
        // reload (network change, pass renewal) starts from the server that works.
        root.put(FoxyTunnelConfig.META_KEY, foxy.toMetadataJson())
        val outboundMap = FoxyTunnelConfig.buildSingboxOutboundMap(foxy, localH2RelayPort = relayPort)
        replaceProxyOutbound(root, outboundMap)
        root.put("_carbon_foxy_relay_ready", relayPort > 0)
        return root.toString()
    }

    /**
     * Starts the HTTP/2 relay on the selected server and, when that server cannot be reached,
     * on the city's other servers and (with "Fastest here") the next fastest cities. Returns
     * the bound port and the config of the server that worked.
     */
    private fun startHttp2RelayWithFailover(service: VpnService, foxy: FoxyTunnelConfig): Pair<Int, FoxyTunnelConfig>? {
        val plan = failoverConfigs(foxy).take(MAX_FAILOVER_ATTEMPTS)
        // The app gives a connection 45 s; leave the core and the data-path check their share.
        val deadline = System.currentTimeMillis() + FAILOVER_BUDGET_MS
        val generation = stopGeneration.get()
        for ((index, cfg) in plan.withIndex()) {
            // Disconnect pressed while servers were being tried: stop trying at once.
            if (stopGeneration.get() != generation) return null
            if (index > 0 && System.currentTimeMillis() > deadline) {
                VpnLogBus.warning("CARBON", "No time left to try more servers")
                break
            }
            if (index > 0) VpnLogBus.info("CARBON", "Trying ${cfg.serverName} (${cfg.countryCode.uppercase()}·${cfg.cityCode}) instead")
            val port = tryStartHttp2Relay(service, cfg)
            if (port != null && stopGeneration.get() != generation) {
                stopRelay()
                return null
            }
            if (port != null) {
                noteServerWorked(cfg)
                if (index > 0) onFailedOver(foxy, cfg)
                return port to cfg
            }
            noteServerFailed(cfg)
        }
        return null
    }

    /** The selected server first, then where a failover may go, as tunnel configs. */
    private fun failoverConfigs(foxy: FoxyTunnelConfig): List<FoxyTunnelConfig> {
        if (foxy.customEdgeAddress.isNotBlank()) return listOf(foxy)
        val now = System.currentTimeMillis()
        val cityKey = FoxyLocationPlanner.cityKey(foxy.countryCode, foxy.cityCode)
        val country = countriesCache.value.firstOrNull {
            FoxyLocationPlanner.normalizeCountry(it.code) == FoxyLocationPlanner.normalizeCountry(foxy.countryCode)
        }
        val city = country?.cities?.firstOrNull { it.code.equals(foxy.cityCode, ignoreCase = true) }
        val out = LinkedHashMap<String, FoxyTunnelConfig>()
        fun key(cfg: FoxyTunnelConfig) = "${cfg.edgeHost}|${cfg.serverName}|${cfg.serverPort}"
        out[key(foxy)] = foxy
        if (city != null) {
            FoxyLocationPlanner.failoverOrder(
                city.hosts, { it.nodeKey }, { it.weight }, lastGoodHost[cityKey], failedHosts, now
            ).forEach { host -> foxy.forCandidate(host).let { out.putIfAbsent(key(it), it) } }
        }
        if (settingsStore.current.autoFastest) {
            val probes = currentProbes()
            FoxyLocationPlanner.fastestOrder(allCityKeys().filter { it != cityKey }, probes, now)
                .filter { probes[it]?.pingMs != null }
                .take(3)
                .mapNotNull { k -> findCandidate(k.substringBefore(':'), k.substringAfter(':')) }
                .forEach { host -> foxy.forCandidate(host).let { out.putIfAbsent(key(it), it) } }
        }
        return out.values.toList()
    }

    private fun FoxyTunnelConfig.forCandidate(host: FoxyProxyCandidate): FoxyTunnelConfig = copy(
        edgeHost = host.host,
        serverName = host.hostname,
        serverPort = host.port,
        countryCode = host.countryCode,
        cityCode = host.cityCode
    )

    private fun candidateOf(cfg: FoxyTunnelConfig): FoxyProxyCandidate? {
        val country = countriesCache.value.firstOrNull {
            FoxyLocationPlanner.normalizeCountry(it.code) == FoxyLocationPlanner.normalizeCountry(cfg.countryCode)
        } ?: return null
        val city = country.cities.firstOrNull { it.code.equals(cfg.cityCode, ignoreCase = true) } ?: return null
        return city.hosts.firstOrNull {
            it.host == cfg.edgeHost && it.hostname.equals(cfg.serverName, ignoreCase = true) && it.port == cfg.serverPort
        } ?: city.hosts.firstOrNull { it.hostname.equals(cfg.serverName, ignoreCase = true) }
    }

    private fun noteServerWorked(cfg: FoxyTunnelConfig) {
        val candidate = candidateOf(cfg) ?: return
        failedHosts.remove(candidate.nodeKey)
        lastGoodHost[FoxyLocationPlanner.cityKey(cfg.countryCode, cfg.cityCode)] = candidate.nodeKey
    }

    private fun noteServerFailed(cfg: FoxyTunnelConfig) {
        candidateOf(cfg)?.let { failedHosts[it.nodeKey] = System.currentTimeMillis() }
    }

    /** A connection or a running relay moved from [from] to [to]: remember and tell the app. */
    private fun onFailedOver(from: FoxyTunnelConfig, to: FoxyTunnelConfig) {
        VpnLogBus.warning(
            "CARBON",
            "${from.serverName} did not answer; connected through ${to.serverName} (${to.countryCode.uppercase()}·${to.cityCode})"
        )
        val candidate = candidateOf(to) ?: return
        val sameCity = FoxyLocationPlanner.cityKey(from.countryCode, from.cityCode) ==
            FoxyLocationPlanner.cityKey(to.countryCode, to.cityCode)
        // Another server of the same city is an implementation detail; a different city is a
        // new selection the server list has to show.
        if (!sameCity) {
            settingsStore.setSelectedServer(candidate, autoFastest = settingsStore.current.autoFastest)
            _events.tryEmit(FoxyEvent.SelectionChanged(candidate, FoxySelectionReason.FAILOVER))
            refreshUiSnapshot()
        }
    }

    private val relayHealthListener = object : FoxyRelayHealthListener {
        override fun onSessionOpened(config: FoxyTunnelConfig) {
            healthMonitor.onSessionOpened()
            noteServerWorked(config)
        }

        override fun onSessionFailed(config: FoxyTunnelConfig, error: Throwable) {
            if (!healthMonitor.onSessionFailed()) return
            noteServerFailed(config)
            candidateOf(config)?.let { candidate ->
                recordProbe(
                    FoxyLocationPlanner.cityKey(candidate.countryCode, candidate.cityCode),
                    FoxyCityProbe(pingMs = null, viaBridge = false, checkedAtMs = System.currentTimeMillis())
                )
            }
            VpnLogBus.warning("CARBON", "${config.serverName} keeps failing (${error.message}); it looks filtered")
            FoxyAlerts.showServerFiltered(appContext, displayNameOf(config))
            scheduleUiRefresh()
        }
    }

    private fun displayNameOf(cfg: FoxyTunnelConfig): String {
        val candidate = candidateOf(cfg)
        return candidate?.let { "${it.countryName} · ${it.cityName}" } ?: cfg.serverName
    }

    /**
     * The filtered alert's button: moves the running relay to the best server that answers,
     * without restarting the tunnel. Returns what it switched to, or null when nothing answered
     * (or no relay is running, in which case the caller reconnects through the app).
     */
    suspend fun switchToHealthyServer(): FoxySwitchResult? = withContext(Dispatchers.IO) {
        val active = synchronized(relayLock) { relay }
        val currentCfg = active?.currentConfig
        val current = currentCfg?.let(::candidateOf) ?: resolveActiveCandidate() ?: return@withContext null
        val order = FoxyLocationPlanner.replacementOrder(
            current, countriesCache.value, currentProbes(), failedHosts, System.currentTimeMillis()
        ).take(MAX_SWITCH_ATTEMPTS)
        for (candidate in order) {
            if (active != null && active.isRunning && currentCfg != null) {
                val target = currentCfg.forCandidate(candidate)
                val moved = runCatching { active.retarget(target) }
                if (moved.isSuccess) {
                    fastPath.retarget(target)
                    noteServerWorked(target)
                    healthMonitor.onSessionOpened()
                    settingsStore.setSelectedServer(candidate, autoFastest = settingsStore.current.autoFastest)
                    _events.tryEmit(FoxyEvent.SelectionChanged(candidate, FoxySelectionReason.SWITCHED))
                    FoxyAlerts.cancelServerFiltered(appContext)
                    refreshUiSnapshot()
                    return@withContext FoxySwitchResult(candidate, needsReconnect = false)
                }
                noteServerFailed(target)
            } else {
                // No relay to move (direct mode or not connected): pick one that answers a probe.
                if (serverListClient.probeCandidateLatencyMs(candidate) != null) {
                    settingsStore.setSelectedServer(candidate, autoFastest = settingsStore.current.autoFastest)
                    _events.tryEmit(FoxyEvent.SelectionChanged(candidate, FoxySelectionReason.SWITCHED, needsReconnect = true))
                    refreshUiSnapshot()
                    return@withContext FoxySwitchResult(candidate, needsReconnect = true)
                }
                failedHosts[candidate.nodeKey] = System.currentTimeMillis()
            }
        }
        null
    }

    /**
     * The relay's loopback port when control-plane requests may ride the tunnel: a relay is
     * running and its pass is valid, so the Mozilla proxy will accept the CONNECT. Renewing
     * the relay's own pass always goes direct, or the request would wait on itself.
     */
    private fun tunnelRoutePort(): Int? {
        if (directOnlyDepth.get() > 0) return null
        val active = synchronized(relayLock) { relay } ?: return null
        if (!active.isRunning) return null
        val pass = tokenStore.loadCachedProxyPass() ?: return null
        val expires = pass.expiresAtEpochSeconds ?: return null
        if (expires - System.currentTimeMillis() / 1000L < 60L) return null
        return active.localPort.takeIf { it in 1..65535 }
    }

    /** Custom edge addresses are the user's explicit choice; never replace those. */
    private fun resolveRelayEdge(host: String, foxy: FoxyTunnelConfig): List<java.net.InetAddress> =
        if (foxy.customEdgeAddress.isNotBlank()) http.resolveHost(host)
        else http.resolveEdge(host, foxy.serverName, foxy.serverPort)

    private fun startHttp3RelayWithFailover(service: VpnService, foxy: FoxyTunnelConfig): Pair<Int, FoxyTunnelConfig>? {
        val tag = runCatching { http.networkTag() }.getOrDefault("default")
        val now = System.currentTimeMillis()
        if (workerBridge.forced) {
            VpnLogBus.info("CARBON", "HTTP/3 skipped: the Worker carries TCP only")
            return null
        }
        val blockedUntil = h3BlockedUntilByNetwork[tag] ?: 0L
        if (blockedUntil > now) {
            VpnLogBus.info("CARBON", "HTTP/3 skipped on $tag (UDP unavailable recently); using HTTP/2")
            return null
        }
        val plan = failoverConfigs(foxy).take(MAX_H3_FAILOVER_ATTEMPTS)
        val deadline = now + FAILOVER_BUDGET_MS
        val generation = stopGeneration.get()
        for ((index, cfg) in plan.withIndex()) {
            if (stopGeneration.get() != generation) return null
            if (index > 0 && System.currentTimeMillis() > deadline) {
                VpnLogBus.warning("CARBON", "No time left to try more H3 servers")
                break
            }
            if (index > 0) VpnLogBus.info("CARBON", "Trying H3 on ${cfg.serverName} (${cfg.countryCode.uppercase()}·${cfg.cityCode}) instead")
            val port = tryStartHttp3Relay(service, cfg)
            if (port != null && stopGeneration.get() != generation) {
                stopRelay()
                return null
            }
            if (port != null) {
                h3BlockedUntilByNetwork.remove(tag)
                h3FailStreakByNetwork.remove(tag)
                noteServerWorked(cfg)
                if (index > 0) onFailedOver(foxy, cfg)
                return port to cfg
            }
        }
        if (stopGeneration.get() == generation) {
            // One failed start is often a reconnect racing the old tunnel's teardown, not a network
            // that drops UDP; skipping HTTP/3 for 5 minutes after it left a working H3 on HTTP/2.
            val streak = h3FailStreakByNetwork.merge(tag, 1, Int::plus) ?: 1
            if (streak >= H3_FAILS_BEFORE_SKIP) {
                h3BlockedUntilByNetwork[tag] = System.currentTimeMillis() + H3_BLOCKED_TTL_MS
                VpnLogBus.warning("CARBON", "HTTP/3 failed $streak times on $tag; using HTTP/2 there for 5 min")
            } else {
                VpnLogBus.info("CARBON", "HTTP/3 did not connect on $tag ($streak of $H3_FAILS_BEFORE_SKIP before skipping it)")
            }
        }
        return null
    }

    private fun startHttp1RelayWithFailover(service: VpnService, foxy: FoxyTunnelConfig): Pair<Int, FoxyTunnelConfig>? {
        val plan = failoverConfigs(foxy).take(MAX_FAILOVER_ATTEMPTS)
        val deadline = System.currentTimeMillis() + FAILOVER_BUDGET_MS
        val generation = stopGeneration.get()
        for ((index, cfg) in plan.withIndex()) {
            if (stopGeneration.get() != generation) return null
            if (index > 0 && System.currentTimeMillis() > deadline) {
                VpnLogBus.warning("CARBON", "No time left to try more H1 servers")
                break
            }
            if (index > 0) VpnLogBus.info("CARBON", "Trying H1 on ${cfg.serverName} (${cfg.countryCode.uppercase()}·${cfg.cityCode}) instead")
            val port = tryStartHttp1Relay(service, cfg)
            if (port != null && stopGeneration.get() != generation) {
                stopRelay()
                return null
            }
            if (port != null) {
                noteServerWorked(cfg)
                if (index > 0) onFailedOver(foxy, cfg)
                return port to cfg
            }
            noteServerFailed(cfg)
        }
        return null
    }

    private fun tryStartHttp1Relay(service: VpnService, foxy: FoxyTunnelConfig): Int? {
        var acquiredBridgeHere = false
        return runCatching {
            val newRelay = FoxyHttp1Relay(
                hostResolver = { host -> resolveRelayEdge(host, foxy) },
                onAuthRejected = { rejectedJwt -> refreshProxyPassForRelay(rejectedJwt) },
                bridgeFor = { cfg, address ->
                    if (cfg.customEdgeAddress.isNotBlank()) null
                    else bridgeSocketFor(cfg.serverName, address, cfg.serverPort)?.also {
                        synchronized(relayLock) {
                            if (!bridgeLeased) {
                                bridge.acquire()
                                bridgeLeased = true
                                acquiredBridgeHere = true
                            }
                        }
                    }
                },
                onLiveStatus = liveStatusSink()
            ) { sock -> protectTcpSocket(service, sock) }
            val boundPort = newRelay.start(foxy)
            newRelay.healthListener = relayHealthListener
            synchronized(relayLock) {
                relay?.stop()
                relay = newRelay
            }
            boundPort
        }.onFailure { err ->
            if (acquiredBridgeHere) {
                synchronized(relayLock) {
                    if (relay == null && bridgeLeased) {
                        runCatching { bridge.release() }
                        bridgeLeased = false
                    }
                }
            }
            VpnLogBus.warning("CARBON", "HTTP/1.1 relay start failed: ${err.message}")
        }.getOrNull()
    }

    private fun tryStartHttp3Relay(service: VpnService, foxy: FoxyTunnelConfig): Int? = runCatching {
        val newRelay = FoxyHttp3Relay(
            hostResolver = { host -> resolveRelayEdge(host, foxy) },
            onAuthRejected = { rejectedJwt -> refreshProxyPassForRelay(rejectedJwt) },
            maxPoolSessions = settingsStore.h3PoolSize,
            targetStreamsPerSession = 2,
            onLiveStatus = liveStatusSink()
        ) { dgram -> protectDatagramSocket(service, dgram) }
        newRelay.networkTag = { runCatching { http.networkTag() }.getOrDefault("") }
        val boundPort = newRelay.start(foxy)
        newRelay.healthListener = relayHealthListener
        synchronized(relayLock) {
            relay?.stop()
            relay = newRelay
        }
        boundPort
    }.onFailure { err ->
        VpnLogBus.warning("CARBON", "HTTP/3 relay start failed: ${err.message}")
    }.getOrNull()

    private fun tryStartHttp2Relay(service: VpnService, foxy: FoxyTunnelConfig): Int? {
        var acquiredBridgeHere = false
        return runCatching {
            val newRelay = FoxyHttp2Relay(
                hostResolver = { host -> resolveRelayEdge(host, foxy) },
                onAuthRejected = { rejectedJwt -> refreshProxyPassForRelay(rejectedJwt) },
                maxPoolSessions = 4,
                targetStreamsPerSession = 2,
                prewarmSessions = 2,
                bridgeFor = { cfg, address ->
                    if (cfg.customEdgeAddress.isNotBlank()) null
                    else bridgeSocketFor(cfg.serverName, address, cfg.serverPort)?.also {
                        synchronized(relayLock) {
                            if (!bridgeLeased) {
                                bridge.acquire()
                                bridgeLeased = true
                                acquiredBridgeHere = true
                            }
                        }
                    }
                },
                onLiveStatus = liveStatusSink()
            ) { sock -> protectTcpSocket(service, sock) }
            // Start failures are the failover's business; only a running relay reports health.
            val boundPort = newRelay.start(foxy)
            newRelay.healthListener = relayHealthListener
            synchronized(relayLock) {
                relay?.stop()
                relay = newRelay
            }
            boundPort
        }.onFailure { err ->
            if (acquiredBridgeHere) {
                synchronized(relayLock) {
                    if (relay == null && bridgeLeased) {
                        runCatching { bridge.release() }
                        bridgeLeased = false
                    }
                }
            }
            VpnLogBus.warning("CARBON", "HTTP/2 relay start failed: ${err.message}")
        }.getOrNull()
    }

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

    private fun refreshProxyPassForRelay(rejectedJwt: String): String? {
        directOnlyDepth.incrementAndGet()
        try {
            return refreshProxyPassForRelayLocked(rejectedJwt)
        } finally {
            directOnlyDepth.decrementAndGet()
        }
    }

    private fun refreshProxyPassForRelayLocked(rejectedJwt: String): String? = synchronized(relayAuthRefreshLock) {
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

    /**
     * Proactively refreshes and hot-swaps the active relay's ProxyPass JWT when fewer than 2 minutes
     * remain before expiry, avoiding mid-connection 401 pauses.
     */
    suspend fun refreshActiveRelayJwtIfExpiring() = withContext(Dispatchers.IO) {
        val active = synchronized(relayLock) { relay } ?: return@withContext
        if (!active.isRunning) return@withContext
        val nowSec = System.currentTimeMillis() / 1000L
        val cached = tokenStore.loadCachedProxyPass()
        // A pass without a known expiry would be re-minted on every tick (once a minute); leave
        // that one to the relay's own 401 refresh.
        val expiresAt = cached?.expiresAtEpochSeconds ?: return@withContext
        if (expiresAt - nowSec > 120L) return@withContext
        val oldJwt = cached?.token.orEmpty()
        val fresh = refreshProxyPassForRelay(oldJwt)
        if (!fresh.isNullOrBlank()) {
            active.updateJwt(fresh)
            fastPath.updateJwt(fresh)
            VpnLogBus.info("CARBON", "Proactively refreshed Mozilla ProxyPass JWT")
        }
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
            if (activeRelay != null && activeRelay.isRunning && (updatedFoxy.shouldAttemptRelay || activeRelay is FoxyHttp1Relay)) {
                activeRelay.updateJwt(freshPass.token)
                fastPath.updateJwt(freshPass.token)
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

    /** Bumped by every [stopRelay], so a failover in progress notices the user stopped. */
    private val stopGeneration = java.util.concurrent.atomic.AtomicInteger(0)

    override fun stopRelay() {
        stopGeneration.incrementAndGet()
        fastPath.stop()
        synchronized(relayLock) {
            runCatching { relay?.stop() }
            relay = null
            if (bridgeLeased) { bridge.release(); bridgeLeased = false }
        }
        healthMonitor.reset()
        _liveStatus.value = null
        FoxyAlerts.cancelServerFiltered(appContext)
        scope.launch { FoxySiteUsage.flush() }
    }

    /** A freshly minted pass carries the quota headers too: keep the account card current without a refresh. */
    private fun rememberPassQuota(pass: FoxyProxyPass) {
        val remaining = pass.quotaRemaining ?: return
        val acct = settingsStore.current.account
        if (acct.isUnlimited) return
        settingsStore.saveAccountQuota(false, remaining, pass.quotaLimit ?: acct.maxBytes)
        refreshUiSnapshot()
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
        /** Mozilla Auto's first choices. */
        val PREFERRED_AUTO = listOf("be", "nl")
        private const val MAX_FAILOVER_ATTEMPTS = 5
        private const val MAX_H3_FAILOVER_ATTEMPTS = 2
        private const val H3_BLOCKED_TTL_MS = 5 * 60_000L
        private const val H3_FAILS_BEFORE_SKIP = 2
        private const val FAILOVER_BUDGET_MS = 22_000L
        private const val MAX_SWITCH_ATTEMPTS = 6
        private const val FASTEST_PROBE_BUDGET_MS = 25_000L
        private const val PROBE_KEEP_MS = 24 * 60 * 60_000L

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
            val carbonProxy = newOutbound.optJSONObject("carbon_proxy")
            newOutbound.remove("carbon_proxy")

            var detourObj: JSONObject? = null
            if (carbonProxy != null) {
                val host = carbonProxy.optString("server").trim()
                val port = carbonProxy.optInt("server_port", 1080)
                if (host.isNotEmpty() && port in 1..65535) {
                    newOutbound.put("detour", "upstream-detour")
                    detourObj = JSONObject().apply {
                        put("type", if (carbonProxy.optString("type").equals("http", ignoreCase = true)) "http" else "socks")
                        put("tag", "upstream-detour")
                        put("server", host)
                        put("server_port", port)
                        carbonProxy.optString("username").takeIf { it.isNotBlank() }?.let { put("username", it) }
                        carbonProxy.optString("password").takeIf { it.isNotBlank() }?.let { put("password", it) }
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
