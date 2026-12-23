package com.carbonvpn.app.foxy

import android.net.ConnectivityManager
import android.net.Network
import android.net.VpnService
import android.webkit.CookieManager
import com.carbonvpn.app.vm.ServerAddressPinner
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Authenticator
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Credentials
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.net.SocketFactory
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class FoxyControlPlaneHttp(
    private val settingsStore: FoxySettingsStore
) {
    private val serviceRef = AtomicReference<VpnService?>(null)
    private val networkProviderRef = AtomicReference<(() -> Network?)?>(null)
    private val lastBoundNetworkRef = AtomicReference<Network?>(null)
    /** The user's own Apps Script relay, set by [FoxyManager]; Mozilla's control calls fall back to it. */
    @Volatile
    var scriptRelay: FoxyAppsScriptRelay? = null
    /** The user's Worker bridge's loopback SOCKS port, when one is set up; set by [FoxyManager]. */
    @Volatile
    var workerSocksPort: (() -> Int?)? = null
    private val relayerInterceptor = FoxyRelayerInterceptor(settingsStore) { scriptRelay }
    private val cookieJar = InMemoryCookieJar()

    private val protectingSocketFactory = object : SocketFactory() {
        override fun createSocket(): Socket {
            val network = networkProviderRef.get()?.invoke()
            val socket = runCatching { network?.socketFactory?.createSocket() }.getOrNull() ?: Socket()
            if (serviceRef.get() != null) {
                runCatching {
                    if (!socket.isBound) socket.bind(InetSocketAddress(0))
                }
                protectIfBound(socket)
            }
            return socket
        }

        override fun createSocket(host: String, port: Int): Socket =
            createSocket().apply { connect(InetSocketAddress(host, port), 15_000) }

        override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
            createSocket().apply {
                bind(InetSocketAddress(localHost, localPort))
                connect(InetSocketAddress(host, port), 15_000)
            }

        override fun createSocket(host: InetAddress, port: Int): Socket =
            createSocket().apply { connect(InetSocketAddress(host, port), 15_000) }

        override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
            createSocket().apply {
                bind(InetSocketAddress(localAddress, localPort))
                connect(InetSocketAddress(address, port), 15_000)
            }
    }

    private val sharedConnectionPool = okhttp3.ConnectionPool(32, 5, TimeUnit.MINUTES)
    private val sharedDispatcher = okhttp3.Dispatcher().apply {
        maxRequests = 128
        maxRequestsPerHost = 64
    }
    private val dnsRaceExecutor = java.util.concurrent.Executors.newCachedThreadPool { r ->
        Thread(r, "carbon-doh-race").apply { isDaemon = true }
    }
    private val workingDohRef = AtomicReference<Pair<HttpUrl, InetAddress?>?>(null)
    private val dohUnavailableUntilMs = java.util.concurrent.atomic.AtomicLong(0L)
    /** Persisted winning DoH per network tag (set by FoxyManager) for instant cold start. */
    @Volatile
    var onDohWinner: ((tag: String, url: String, ip: String?) -> Unit)? = null
    @Volatile
    var recallDohWinner: ((tag: String) -> Pair<String, String?>?)? = null

    private val bootstrapHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(sharedConnectionPool)
            .dispatcher(sharedDispatcher)
            .socketFactory(protectingSocketFactory)
            .connectTimeout(900, TimeUnit.MILLISECONDS)
            .readTimeout(1_100, TimeUnit.MILLISECONDS)
            .writeTimeout(1_100, TimeUnit.MILLISECONDS)
            .build()
    }

    private data class CachedDnsEntry(
        val addresses: List<InetAddress>,
        val expiresAtMs: Long
    )

    private val dohCache = ConcurrentHashMap<String, DnsOverHttps>()
    private val dnsResultCache = ConcurrentHashMap<String, CachedDnsEntry>()

    private fun cachedDoh(url: HttpUrl, bootstrapHost: InetAddress?, includeIpv6: Boolean): DnsOverHttps {
        val key = "${url}|${bootstrapHost?.hostAddress.orEmpty()}|$includeIpv6"
        return dohCache.getOrPut(key) {
            DnsOverHttps.Builder()
                .client(bootstrapHttpClient)
                .url(url)
                .apply {
                    if (bootstrapHost != null) bootstrapDnsHosts(bootstrapHost)
                }
                .includeIPv6(includeIpv6)
                .build()
        }
    }

    private fun lookupViaDoh(
        url: HttpUrl,
        bootstrapHost: InetAddress?,
        includeIpv6: Boolean,
        hostname: String
    ): List<InetAddress>? = runCatching {
        cachedDoh(url, bootstrapHost, includeIpv6).lookup(hostname)
            .filterNot { ServerAddressPinner.isBogusEndpointAddress(it) }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    private val dynamicDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val cleanHost = hostname.trim()
            if (isNumericAddress(cleanHost)) {
                runCatching {
                    return listOf(InetAddress.getByName(cleanHost.trim('[', ']')))
                }
            }
            val snap = settingsStore.current
            val includeIpv6 = snap.ipMode.hasIpv6
            val primaryUrl = snap.effectiveBootstrapDohUrl.toHttpUrlOrNull()
            val cacheKey = "${cleanHost.lowercase()}|$includeIpv6|${snap.bootstrapDnsProvider.id}|${primaryUrl?.toString().orEmpty()}"
            val nowMs = System.currentTimeMillis()
            dnsResultCache[cacheKey]?.takeIf { it.expiresAtMs > nowMs && it.addresses.isNotEmpty() }?.let {
                return it.addresses
            }

            var resolved = resolveUncached(cleanHost, snap, includeIpv6, primaryUrl)
            // OkHttp's DoH client sends the A and AAAA queries in parallel and returns whatever
            // answered. On lossy networks the A query often times out while AAAA succeeds, which
            // left an IPv6-only answer here; on an IPv4-only network every relay dial then failed
            // with ENETUNREACH. Ask for IPv4 explicitly before accepting an IPv6-only answer.
            if (includeIpv6 && snap.ipMode != FoxyIpMode.IPV6_ONLY && resolved.none { it is Inet4Address }) {
                val v4 = runCatching { resolveUncached(cleanHost, snap, false, primaryUrl) }
                    .getOrDefault(emptyList())
                    .filterIsInstance<Inet4Address>()
                if (v4.isNotEmpty()) resolved = v4 + resolved
            }
            // Never pin an IPv6-only answer for five minutes unless the user asked for IPv6 only:
            // one lost A query would otherwise break every reconnect until the cache expires.
            val cacheable = resolved.any { it is Inet4Address } || snap.ipMode == FoxyIpMode.IPV6_ONLY
            if (resolved.isNotEmpty() && cacheable) {
                dnsResultCache[cacheKey] = CachedDnsEntry(
                    addresses = resolved,
                    expiresAtMs = nowMs + DNS_CACHE_TTL_MS
                )
            }
            return resolved
        }

        private fun resolveUncached(
            hostname: String,
            snap: FoxySettingsSnapshot,
            includeIpv6: Boolean,
            primaryUrl: HttpUrl?
        ): List<InetAddress> {
            if (snap.bootstrapDnsProvider == FoxyDnsProvider.DIRECT_SYSTEM) {
                lookupPhysicalNetworkDns(hostname)?.let { return it }
            } else if (System.currentTimeMillis() < dohUnavailableUntilMs.get()) {
                // Every DoH resolver failed moments ago (filtered network). Waiting on them again for
                // each host blew OkHttp's 30 s call budget before the relayer was even tried.
                lookupPhysicalNetworkDns(hostname)?.let { return it }
                // Skip the slow DoH fallbacks during the cooldown; same last resort as below.
                return Dns.SYSTEM.lookup(hostname)
                    .filterNot { ServerAddressPinner.isBogusEndpointAddress(it) }
                    .ifEmpty { Dns.SYSTEM.lookup(hostname) }
            } else {
                // Fast path: reuse whichever DoH endpoint already proved reachable on this network
                // (in-memory first, then persisted across restarts).
                if (workingDohRef.get() == null) {
                    runCatching { recallDohWinner?.invoke(networkTag()) }.getOrNull()?.let { (urlStr, ipStr) ->
                        urlStr.toHttpUrlOrNull()?.let { u ->
                            workingDohRef.compareAndSet(null, u to ipStr?.let(::parseNumericIp))
                        }
                    }
                }
                workingDohRef.get()?.let { (winnerUrl, winnerIp) ->
                    lookupViaDoh(winnerUrl, winnerIp, includeIpv6, hostname)?.let { return it }
                    workingDohRef.compareAndSet(winnerUrl to winnerIp, null)
                }

                // First lookup on cold start: race configured bootstrap against Cloudflare & Google DoH
                // in parallel so a blocked regional bootstrap (e.g. AliDNS) never stalls 30+ servers.
                val raceCandidates = buildList<Pair<HttpUrl, InetAddress?>> {
                    if (primaryUrl != null) {
                        add(primaryUrl to parseNumericIp(snap.effectiveBootstrapIp))
                    }
                    listOf(
                        FoxyDnsProvider.CLOUDFLARE,
                        FoxyDnsProvider.GOOGLE,
                        FoxyDnsProvider.QUAD9,
                        FoxyDnsProvider.MOZILLA,
                        FoxyDnsProvider.ALIDNS,
                        FoxyDnsProvider.DNSPOD
                    ).forEach { p ->
                        val u = p.dohUrl.toHttpUrlOrNull()
                        if (u != null && none { it.first == u }) {
                            add(u to parseNumericIp(p.bootstrapIp))
                        }
                    }
                }
                if (raceCandidates.isNotEmpty()) {
                    val completion = java.util.concurrent.ExecutorCompletionService<Pair<Pair<HttpUrl, InetAddress?>, List<InetAddress>>?>(dnsRaceExecutor)
                    val futures = raceCandidates.map { candidate ->
                        completion.submit {
                            lookupViaDoh(candidate.first, candidate.second, includeIpv6, hostname)
                                ?.let { candidate to it }
                        }
                    }
                    // One shared deadline for the whole race: polling each slot for 1.5 s let a
                    // fully filtered network cost ~10 s here before the fallbacks even started.
                    val deadline = System.currentTimeMillis() + DOH_RACE_BUDGET_MS
                    try {
                        repeat(futures.size) {
                            val left = deadline - System.currentTimeMillis()
                            if (left <= 0) return@repeat
                            val finished = completion.poll(left, TimeUnit.MILLISECONDS)?.get()
                            if (finished != null && finished.second.isNotEmpty()) {
                                workingDohRef.set(finished.first)
                                runCatching {
                                    onDohWinner?.invoke(
                                        networkTag(),
                                        finished.first.first.toString(),
                                        finished.first.second?.hostAddress
                                    )
                                }
                                dohUnavailableUntilMs.set(0L)
                                return finished.second
                            }
                        }
                    } catch (_: Exception) {
                    } finally {
                        futures.forEach { it.cancel(true) }
                    }
                }
                // Every resolver in the race failed; all fallback providers were part of it, so go
                // straight to the physical network's resolver (bogus sinkhole answers are dropped).
                dohUnavailableUntilMs.set(System.currentTimeMillis() + DOH_COOLDOWN_MS)
                lookupPhysicalNetworkDns(hostname)?.let { return it }
            }

            val fallbacks = listOf(
                FoxyDnsProvider.CLOUDFLARE,
                FoxyDnsProvider.GOOGLE,
                FoxyDnsProvider.QUAD9,
                FoxyDnsProvider.MOZILLA,
                FoxyDnsProvider.ALIDNS,
                FoxyDnsProvider.DNSPOD
            )
            for (fb in fallbacks) {
                val fbUrl = fb.dohUrl.toHttpUrlOrNull() ?: continue
                val fbBootstrap = parseNumericIp(fb.bootstrapIp)
                lookupViaDoh(fbUrl, fbBootstrap, includeIpv6, hostname)?.let {
                    workingDohRef.set(fbUrl to fbBootstrap)
                    return it
                }
            }
            if (snap.bootstrapDnsProvider != FoxyDnsProvider.DIRECT_SYSTEM) {
                lookupPhysicalNetworkDns(hostname)?.let { return it }
            }
            return Dns.SYSTEM.lookup(hostname)
                .filterNot { ServerAddressPinner.isBogusEndpointAddress(it) }
                .ifEmpty { Dns.SYSTEM.lookup(hostname) }
        }

        private fun lookupPhysicalNetworkDns(hostname: String): List<InetAddress>? {
            val provider = networkProviderRef.get()
            // No VPN bound (e.g. building the config before connecting): the system resolver is
            // the physical network's resolver.
            val net = provider?.invoke()
                ?: return if (serviceRef.get() == null) {
                    runCatching { Dns.SYSTEM.lookup(hostname) }.getOrNull()
                        ?.filterNot { ServerAddressPinner.isBogusEndpointAddress(it) }
                        ?.takeIf { it.isNotEmpty() }
                } else null
            return runCatching { net.getAllByName(hostname)?.toList() }.getOrNull()
                ?.filterNot { ServerAddressPinner.isBogusEndpointAddress(it) }
                ?.takeIf { it.isNotEmpty() }
        }
    }

    fun bindVpnService(service: VpnService?, underlyingNetwork: () -> Network?) {
        serviceRef.set(service)
        networkProviderRef.set(if (service == null) null else underlyingNetwork)
        if (service == null) return
        val currentNetwork = runCatching { underlyingNetwork() }.getOrNull()
        val previousNetwork = lastBoundNetworkRef.getAndSet(currentNetwork)
        if (previousNetwork != null && currentNetwork != null && previousNetwork != currentNetwork) {
            dnsResultCache.clear()
            workingDohRef.set(null)
            scanners.values.forEach { it.clear() }
            edgeHealth.clear()
            blockedEdges.clear()
            dohUnavailableUntilMs.set(0L)
        }
    }

    fun seedResolvedHosts(pinned: Map<String, List<String>>) {
        if (pinned.isEmpty()) return
        val snap = settingsStore.current
        val includeIpv6 = snap.ipMode.hasIpv6
        val primaryUrl = snap.effectiveBootstrapDohUrl.toHttpUrlOrNull()
        val expiresAtMs = System.currentTimeMillis() + DNS_CACHE_TTL_MS
        for ((host, rawIps) in pinned) {
            val cleanHost = host.trim().lowercase()
            if (cleanHost.isEmpty() || isNumericAddress(cleanHost)) continue
            val addresses = rawIps.mapNotNull(::parseNumericIp)
                .filterNot { ServerAddressPinner.isBogusEndpointAddress(it) }
            if (addresses.isNotEmpty()) {
                val cacheKey = "$cleanHost|$includeIpv6|${snap.bootstrapDnsProvider.id}|${primaryUrl?.toString().orEmpty()}"
                dnsResultCache.putIfAbsent(cacheKey, CachedDnsEntry(addresses, expiresAtMs))
            }
        }
    }

    fun protectSocket(socket: Socket): Boolean {
        val svc = serviceRef.get() ?: return true
        return runCatching { svc.protect(socket) }.getOrDefault(true)
    }

    private fun protectIfBound(socket: Socket) {
        serviceRef.get()?.let { svc ->
            runCatching { svc.protect(socket) }
        }
    }

    fun buildClient(
        withRelayer: Boolean = true,
        connectTimeoutMs: Long = 15_000L,
        readTimeoutMs: Long = 20_000L
    ): OkHttpClient {
        val snap = settingsStore.current
        val builder = OkHttpClient.Builder()
            .connectionPool(sharedConnectionPool)
            .dispatcher(sharedDispatcher)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .socketFactory(protectingSocketFactory)
            .dns(dynamicDns)
            .cookieJar(cookieJar)
            .connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
            .writeTimeout(15_000L, TimeUnit.MILLISECONDS)
            .callTimeout(30_000L, TimeUnit.MILLISECONDS)

        if (withRelayer) {
            builder.addInterceptor(relayerInterceptor)
        }
        val upstreamConfigured = snap.upstreamProxyEnabled &&
            snap.upstreamProxyHost.isNotBlank() &&
            snap.upstreamProxyPort in 1..65535
        val tunnelPort = if (upstreamConfigured) null else runCatching { tunnelProxyPort() }.getOrNull()
        val workerProvider = if (upstreamConfigured) null else workerSocksPort
        val hasTunnel = tunnelPort != null && tunnelPort in 1..65535
        if (hasTunnel || workerProvider != null) {
            // While Carbon Global is connected, account and pass requests ride the tunnel, so a
            // filtered Mozilla account server cannot break renewal. OkHttp tries the proxies in
            // order, so a refused tunnel route falls back to the direct path on its own, and a
            // blocked direct path to the user's own Worker bridge last.
            val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
            val tunnelProxy = if (hasTunnel) Proxy(Proxy.Type.SOCKS, InetSocketAddress(loopback, tunnelPort!!)) else null
            builder.proxySelector(object : java.net.ProxySelector() {
                override fun select(uri: java.net.URI?): List<Proxy> {
                    val host = uri?.host?.lowercase().orEmpty()
                    val worker = if (host in FoxyWorkerBridge.CONTROL_HOSTS) workerProvider?.invoke() else null
                    return listOfNotNull(
                        tunnelProxy,
                        Proxy.NO_PROXY,
                        worker?.let { Proxy(Proxy.Type.SOCKS, InetSocketAddress(loopback, it)) }
                    )
                }
                override fun connectFailed(uri: java.net.URI?, sa: java.net.SocketAddress?, ioe: java.io.IOException?) {
                    com.carbonvpn.core.vpn.VpnLogBus.info("CARBON", "Route ${sa} for ${uri?.host} failed (${ioe?.message}); trying the next")
                }
            })
        }
        if (snap.upstreamProxyEnabled &&
            snap.upstreamProxyHost.isNotBlank() &&
            snap.upstreamProxyPort in 1..65535
        ) {
            val type = if (snap.upstreamProxyType == FoxyUpstreamProxyType.HTTP) {
                Proxy.Type.HTTP
            } else {
                Proxy.Type.SOCKS
            }
            builder.proxy(
                Proxy(type, InetSocketAddress.createUnresolved(snap.upstreamProxyHost, snap.upstreamProxyPort))
            )
            if (snap.upstreamProxyType == FoxyUpstreamProxyType.HTTP && snap.upstreamProxyUsername.isNotEmpty()) {
                val credential = Credentials.basic(snap.upstreamProxyUsername, snap.upstreamProxyPassword)
                builder.proxyAuthenticator(Authenticator { _, response ->
                    if (response.request.header("Proxy-Authorization") != null) return@Authenticator null
                    response.request.newBuilder()
                        .header("Proxy-Authorization", credential)
                        .build()
                })
            }
        }
        return builder.build()
    }

    val client: OkHttpClient
        get() = buildClient(withRelayer = true)

    fun createProtectedRawSocket(): Socket = protectingSocketFactory.createSocket()

    /** Sockets that stay outside Carbon's tunnel, for clients of Carbon's own (the Worker bridge). */
    fun protectedSocketFactory(): SocketFactory = protectingSocketFactory

    /**
     * Resolves a relay edge host. IPv6 answers are dropped when the physical network has no
     * routable IPv6 address, because dialing them can only fail with ENETUNREACH.
     */
    fun resolveHost(host: String): List<InetAddress> {
        val all = dynamicDns.lookup(host)
        if (underlyingNetworkHasIpv6() != false) return all
        return all.filterIsInstance<Inet4Address>().ifEmpty { all }
    }

    /**
     * Identity of the physical network (the mobile operator, or the Wi-Fi network), set by
     * FoxyManager. Clean edge addresses are per ISP: what Hamrah-e Aval lets through, Irancell
     * may filter, so every edge cache below is kept per network.
     */
    @Volatile
    var networkTag: () -> String = { "default" }

    /**
     * Local SOCKS port that carries control-plane requests through the connected tunnel, or
     * null to go direct (set by FoxyManager).
     */
    @Volatile
    var tunnelProxyPort: () -> Int? = { null }
    private val scanners = ConcurrentHashMap<String, FoxyEdgeScanner>()
    private val edgeScanner: FoxyEdgeScanner
        get() = scanners.getOrPut(networkTag()) { FoxyEdgeScanner(socketFactory = { createProtectedRawSocket() }) }

    /** Edge check results kept across app restarts (set by FoxyManager). */
    @Volatile
    var edgeMemory: FoxyEdgeMemory? = null

    /** Edge hostnames of every city in the same country as the given edge (set by FoxyManager). */
    @Volatile
    var sameCountryEdgeHosts: (String) -> List<String> = { emptyList() }
    private data class EdgeHealth(val addresses: List<InetAddress>, val checkedAtMs: Long)
    private val edgeHealth = ConcurrentHashMap<String, EdgeHealth>()
    /** Edges (sni:port) with no reachable address on this network: they need the bridge. */
    private val blockedEdges = ConcurrentHashMap<String, Long>()

    private fun edgeKey(sniHost: String, port: Int) = "${networkTag()}|${sniHost.lowercase()}:$port"

    fun isEdgeBlocked(sniHost: String, port: Int): Boolean =
        blockedEdges[edgeKey(sniHost, port)]?.let { System.currentTimeMillis() - it < BLOCKED_EDGE_TTL_MS } == true

    /**
     * Like [resolveHost] for a Fastly city edge, but when the edge's published address is
     * filtered on this network, puts clean addresses that terminate on the same city first.
     * [sniHost] is the edge name (the city), [host] what would be dialled (usually the same).
     */
    fun resolveEdge(host: String, sniHost: String, port: Int): List<InetAddress> {
        // Country-level names (us.m1...) have no city label of their own but can still fall back
        // to a city of the same country below.
        if (!FoxyEdgeScanner.isEdgeHost(sniHost) || isNumericAddress(host.trim())) return resolveHost(host)
        // Checked edges are IPv4 only; an IPv6-only setup still needs the AAAA answer.
        if (settingsStore.current.ipMode == FoxyIpMode.IPV6_ONLY) return resolveHost(host)
        val key = edgeKey(sniHost, port)
        val now = System.currentTimeMillis()
        // An address already checked on this network answers without a DNS lookup: on a cold start
        // where DoH is filtered, resolving first cost the whole DoH race (2.5-4 s) before every
        // first connect, although the address to dial was already known.
        edgeHealth[key]?.takeIf { now - it.checkedAtMs < EDGE_HEALTH_TTL_MS }?.let { cached ->
            return cached.addresses
        }
        // Already known to be filtered on this network: the bridge carries it. Re-probing here
        // cost a 3.5 s probe plus a /24 scan on every ping, connect and relay session (Irancell).
        if (blockedEdges[key]?.let { now - it < BLOCKED_EDGE_TTL_MS } == true) return resolveHost(host)
        // Known from an earlier check on this network, in this run or a previous one: answer at
        // once and check again (DNS included) in the background. Re-probing a filtered edge in the
        // foreground cost about 4 s on every cold start and every few minutes after.
        edgeMemory?.recall(key, now)?.let { remembered ->
            val addresses = remembered.mapNotNull { runCatching { InetAddress.getByName(it) }.getOrNull() }
            if (addresses.isEmpty()) blockedEdges[key] = now else edgeHealth[key] = EdgeHealth(addresses, now)
            revalidateInBackground(host, sniHost, port, key)
            return if (addresses.isEmpty()) resolveHost(host) else addresses
        }
        return checkEdge(host, sniHost, port, key, resolveHost(host))
    }

    private val revalidating = ConcurrentHashMap.newKeySet<String>()

    private fun revalidateInBackground(host: String, sniHost: String, port: Int, key: String) {
        if (!revalidating.add(key)) return
        Thread({
            try {
                runCatching { checkEdge(host, sniHost, port, key, resolveHost(host)) }
            } finally {
                revalidating.remove(key)
            }
        }, "carbon-edge-recheck").apply { isDaemon = true }.start()
    }

    /** Probes the edge's published address, then clean alternates; records the result. */
    private fun checkEdge(host: String, sniHost: String, port: Int, key: String, resolved: List<InetAddress>): List<InetAddress> {
        val now = System.currentTimeMillis()
        val published = resolved.filterIsInstance<Inet4Address>().firstOrNull() ?: return resolved
        // One lost handshake (a radio wakeup, a network switch) used to mark the edge blocked and
        // push all traffic through the much slower bridge for 10 minutes; ask twice first.
        if (edgeScanner.probe(published, port, sniHost) != null || edgeScanner.probe(published, port, sniHost) != null) {
            edgeHealth[key] = EdgeHealth(listOf(published), now)
            blockedEdges.remove(key)
            edgeMemory?.remember(key, listOf(published.hostAddress.orEmpty()))
            return resolved
        }
        var alternates = runCatching { edgeScanner.alternatesFor(sniHost, port, published) }
            .getOrDefault(emptyList())
            .take(MAX_EDGE_ALTERNATES)
        var servedVia = sniHost
        if (alternates.isEmpty()) {
            // No clean address terminates in this city. Another city of the same country keeps the
            // exit in the country the user picked (e.g. United States via Chicago instead of Newark).
            val ownLabel = FoxyEdgeScanner.cityLabel(sniHost)
            val siblings = runCatching { sameCountryEdgeHosts(sniHost) }.getOrDefault(emptyList())
                .mapNotNull { FoxyEdgeScanner.cityLabel(it)?.let { label -> label to it } }
                .filter { it.first != ownLabel }
                .distinctBy { it.first }
            for ((label, siblingHost) in siblings) {
                val found = runCatching { edgeScanner.cleanAddressesServing(label, port, published, sniHost) }
                    .getOrDefault(emptyList())
                if (found.isNotEmpty()) {
                    alternates = found.take(MAX_EDGE_ALTERNATES)
                    servedVia = siblingHost
                    break
                }
            }
        }
        if (alternates.isEmpty()) {
            FoxyEdgeScanner.countryLabel(sniHost)?.let { country ->
                val found = runCatching { edgeScanner.cleanAddressesInCountry(country, port, published, sniHost) }
                    .getOrDefault(emptyList())
                if (found.isNotEmpty()) {
                    alternates = found.take(MAX_EDGE_ALTERNATES)
                    servedVia = "another ${country.uppercase()} PoP"
                }
            }
        }
        if (alternates.isEmpty()) {
            blockedEdges[key] = System.currentTimeMillis()
            edgeMemory?.remember(key, emptyList())
            return resolved
        }
        blockedEdges.remove(key)
        com.carbonvpn.core.vpn.VpnLogBus.info(
            "CARBON",
            "Edge ${published.hostAddress} for $sniHost is filtered; using ${alternates.first().hostAddress}" +
                if (servedVia != sniHost) " ($servedVia, same country)" else ""
        )
        edgeHealth[key] = EdgeHealth(alternates, System.currentTimeMillis())
        edgeMemory?.remember(key, alternates.mapNotNull { it.hostAddress })
        return (alternates + resolved).distinctBy { it.hostAddress }
    }

    /**
     * Whether the edge's own published address answers on this network, so a direct sing-box
     * outbound to it can work. False when only a replacement address or the bridge reaches it.
     */
    fun isPublishedEdgeReachable(host: String, sniHost: String, port: Int): Boolean {
        if (!FoxyEdgeScanner.isEdgeHost(sniHost) || isNumericAddress(host.trim())) return true
        runCatching { resolveEdge(host, sniHost, port) }
        if (isEdgeBlocked(sniHost, port)) return false
        val published = runCatching { resolveHost(host) }.getOrNull()
            ?.filterIsInstance<Inet4Address>()?.firstOrNull() ?: return true
        val health = edgeHealth[edgeKey(sniHost, port)] ?: return true
        return health.addresses.any { it.hostAddress == published.hostAddress }
    }

    /** null when unknown (no bound service or network); callers then keep every address. */
    private fun underlyingNetworkHasIpv6(): Boolean? = runCatching {
        val svc = serviceRef.get() ?: return@runCatching null
        val network = networkProviderRef.get()?.invoke() ?: return@runCatching null
        val cm = svc.getSystemService(ConnectivityManager::class.java) ?: return@runCatching null
        val link = cm.getLinkProperties(network) ?: return@runCatching null
        link.linkAddresses.any { la ->
            val addr = la.address
            addr is Inet6Address && !addr.isLinkLocalAddress && !addr.isLoopbackAddress &&
                (addr.address[0].toInt() and 0xFE) != 0xFC // skip ULA fc00::/7
        }
    }.getOrNull()

    fun clearCookies() {
        cookieJar.clear()
    }

    fun saveChallengeCookies(origin: HttpUrl, cookies: List<Cookie>) {
        cookieJar.saveFromResponse(origin, cookies)
    }

    private fun isNumericAddress(host: String): Boolean {
        val h = host.trim('[', ']')
        if (h.isEmpty()) return false
        return h.all { it.isDigit() || it == '.' } || h.contains(':')
    }

    private fun parseNumericIp(ip: String): InetAddress? =
        if (isNumericAddress(ip)) runCatching { InetAddress.getByName(ip) }.getOrNull() else null

    class InMemoryCookieJar : CookieJar {
        private val cookies = mutableListOf<Cookie>()

        @Synchronized
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val now = System.currentTimeMillis()
            for (cookie in cookies) {
                this.cookies.removeAll {
                    it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path
                }
                if (cookie.expiresAt > now) {
                    this.cookies.add(cookie)
                }
            }
        }

        @Synchronized
        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            cookies.removeAll { it.expiresAt <= now }
            return cookies
                .filter { it.matches(url) }
                .sortedByDescending { it.domain.length }
                .distinctBy { it.name }
        }

        @Synchronized
        fun snapshotAll(): List<Cookie> = cookies.toList()

        @Synchronized
        fun clear() {
            cookies.clear()
        }

        @Synchronized
        fun syncToWebView(targetCookies: List<Cookie> = cookies.toList()) {
            val manager = runCatching { CookieManager.getInstance() }.getOrNull() ?: return
            for (cookie in targetCookies) {
                val host = cookie.domain.trimStart('.')
                if (host.isEmpty()) continue
                val urlStr = "https://$host"
                val cookieString = buildString {
                    append(cookie.name).append('=').append(cookie.value)
                    append("; Domain=").append(cookie.domain)
                    append("; Path=").append(cookie.path)
                    if (cookie.secure) append("; Secure")
                    if (cookie.httpOnly) append("; HttpOnly")
                }
                runCatching { manager.setCookie(urlStr, cookieString) }
            }
            runCatching { manager.flush() }
        }
    }

    companion object {
        private const val DNS_CACHE_TTL_MS = 300_000L
        private const val EDGE_HEALTH_TTL_MS = 10 * 60_000L
        // Short, so a session that fell back to the bridge retries the direct (faster) path soon.
        private const val BLOCKED_EDGE_TTL_MS = 3 * 60_000L
        private const val DOH_RACE_BUDGET_MS = 2_500L
        private const val DOH_COOLDOWN_MS = 2 * 60_000L
        private const val MAX_EDGE_ALTERNATES = 3
    }
}

suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            if (cont.isActive) {
                cont.resume(response)
            } else {
                response.close()
            }
        }
    })
}

fun Response.readBoundedBodyString(maxBytes: Long = 2L * 1024L * 1024L): String {
    val body = this.body ?: return ""
    return body.source().use { source ->
        source.request(maxBytes + 1)
        val buffer = source.buffer
        val count = minOf(buffer.size, maxBytes)
        buffer.readString(count, Charsets.UTF_8)
    }
}

/**
 * Edge check results per network, kept across app restarts: the reachable addresses for an edge,
 * or none when only the bridge reaches it. Used as a first answer while a fresh check runs.
 */
class FoxyEdgeMemory(context: android.content.Context) {
    private val prefs = context.getSharedPreferences("foxy_edge_memory", android.content.Context.MODE_PRIVATE)

    fun recall(key: String, now: Long = System.currentTimeMillis()): List<String>? {
        val raw = prefs.getString(key, null) ?: return null
        val at = raw.substringBefore('|').toLongOrNull() ?: return null
        if (now - at > TTL_MS) return null
        return raw.substringAfter('|', "").split(',').filter { it.isNotBlank() }
    }

    fun remember(key: String, addresses: List<String>) {
        prefs.edit().putString(key, "${System.currentTimeMillis()}|${addresses.joinToString(",")}").apply()
    }

    private companion object {
        const val TTL_MS = 24 * 60 * 60_000L
    }
}
