package com.carbonvpn.app.foxy

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.InetSocketAddress

class FoxyServerListClient(
    context: Context,
    private val http: FoxyControlPlaneHttp,
    private val bridgeFor: (sniHost: String, address: java.net.InetAddress, port: Int) -> (() -> java.net.Socket)? = { _, _, _ -> null }
) {
    private val cacheFile = File(context.applicationContext.filesDir, "foxyvpn_serverlist_cache.json")

    fun loadCachedCountries(): List<FoxyCountry> =
        runCatching {
            if (!cacheFile.isFile) return emptyList()
            parseServerListJson(cacheFile.readText())
        }.getOrDefault(emptyList())

    suspend fun fetchCountries(): List<FoxyCountry> = withContext(Dispatchers.IO) {
        val url = FoxyRemoteConfig.snapshot.endpoints.serverList
        val req = Request.Builder()
            .url(url)
            .get()
            .apply {
                FoxyRemoteConfig.snapshot.resolvedControlPlaneHeaders().forEach { (k, v) -> header(k, v) }
            }
            .build()

        FoxyFastlyChallengeSolver.executeWithChallengeRetry(
            client = http.client,
            request = req,
            syncCookieJar = http::saveChallengeCookies
        ).use { resp ->
            val body = resp.readBoundedBodyString(maxBytes = 4L * 1024L * 1024L)
            check(resp.isSuccessful) { "Mozilla server list HTTP ${resp.code}" }
            val parsed = parseServerListJson(body)
            if (parsed.isNotEmpty()) {
                runCatching { cacheFile.writeText(body) }
            }
            parsed
        }
    }

    suspend fun probeCandidateLatencyMs(candidate: FoxyProxyCandidate): Int? =
        withContext(Dispatchers.IO) {
            val targetHost = candidate.host.ifBlank { candidate.hostname }
            val resolved = runCatching {
                http.resolveEdge(targetHost, candidate.hostname.ifBlank { targetHost }, candidate.port)
            }.getOrNull().orEmpty()
            // resolveEdge already puts a clean replacement first when the published edge is
            // filtered, so keep its order (IPv4 before IPv6 within it).
            val ordered = resolved.sortedBy { if (it is java.net.Inet4Address) 0 else 1 }
                .distinctBy { it.hostAddress }
                .take(2)
            if (ordered.isEmpty()) return@withContext null

            for (address in ordered) {
                try {
                    val sni = candidate.hostname.ifBlank { targetHost }
                    // Edges the network filters are measured through the bridge, the path a
                    // connection will actually take.
                    val bridged = if (address is java.net.Inet4Address) bridgeFor(sni, address, candidate.port) else null
                    (bridged?.invoke() ?: http.createProtectedRawSocket()).use { rawSocket ->
                        val tcpStart = System.nanoTime()
                        rawSocket.connect(InetSocketAddress(address, candidate.port), if (bridged != null) 5_000 else 1_500)
                        val tcpElapsedMs = ((System.nanoTime() - tcpStart) / 1_000_000L)
                            .coerceIn(1L, Int.MAX_VALUE.toLong())
                            .toInt()
                        // A bare TCP connect is not proof the edge is usable: filtered networks
                        // often complete the TCP handshake and then black-hole the TLS ClientHello,
                        // which showed a healthy ping for servers that could never connect.
                        // Require a real TLS handshake with the edge's SNI before reporting latency.
                        completeTlsHandshake(rawSocket, candidate, if (bridged != null) 6_000 else TLS_PROBE_TIMEOUT_MS)
                        if (bridged == null) return@withContext tcpElapsedMs
                        // The bridge accepts the SOCKS connect locally at once, so its TCP time is
                        // meaningless; a TLS handshake is two round trips end to end, so half of it
                        // is comparable with a direct TCP ping.
                        val roundTripMs = ((System.nanoTime() - tcpStart) / 2_000_000L)
                            .coerceIn(1L, Int.MAX_VALUE.toLong())
                            .toInt()
                        return@withContext roundTripMs
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Try next resolved IP for this edge
                }
            }
            null
        }

    private fun completeTlsHandshake(rawSocket: java.net.Socket, candidate: FoxyProxyCandidate, timeoutMs: Int) {
        val sni = candidate.hostname.ifBlank { candidate.host }
        val factory = javax.net.ssl.SSLSocketFactory.getDefault() as javax.net.ssl.SSLSocketFactory
        // autoClose=false: the outer use{} closes the raw socket.
        val ssl = factory.createSocket(rawSocket, sni, candidate.port, false) as javax.net.ssl.SSLSocket
        try {
            ssl.soTimeout = timeoutMs
            val params = ssl.sslParameters
            if (sni.contains('.') && !sni.all { it.isDigit() || it == '.' } && !sni.contains(':')) {
                params.serverNames = listOf(javax.net.ssl.SNIHostName(sni))
            }
            ssl.sslParameters = params
            ssl.startHandshake()
        } finally {
            runCatching { ssl.close() }
        }
    }

    companion object {
        private const val TLS_PROBE_TIMEOUT_MS = 2_500

        fun parseServerListJson(jsonText: String): List<FoxyCountry> {
            val root = JSONObject(jsonText)
            val dataArray = root.optJSONArray("data") ?: return emptyList()
            val countryMap = linkedMapOf<String, Pair<String, MutableMap<String, Pair<String, MutableList<FoxyProxyCandidate>>>>>()

            for (i in 0 until dataArray.length()) {
                val record = dataArray.optJSONObject(i) ?: continue
                val nestedCountries = record.optJSONArray("countries")
                if (nestedCountries != null) {
                    for (c in 0 until nestedCountries.length()) {
                        nestedCountries.optJSONObject(c)?.let { ingestCountryObject(it, countryMap) }
                    }
                } else {
                    record.optJSONObject("country")?.let { ingestCountryObject(it, countryMap) }
                    if (record.has("cities")) {
                        ingestCountryObject(record, countryMap)
                    }
                }
            }

            return countryMap.entries
                .sortedBy { it.value.first.lowercase() }
                .mapNotNull { (code, pair) ->
                    val (countryName, cityMap) = pair
                    val cities = cityMap.entries
                        .sortedBy { it.value.first.lowercase() }
                        .mapNotNull { (cityCode, cityPair) ->
                            val (cityName, hosts) = cityPair
                            if (hosts.isEmpty()) null else FoxyCity(
                                code = cityCode,
                                name = cityName,
                                hosts = hosts.sortedByDescending { it.weight }
                            )
                        }
                    if (cities.isEmpty()) null else FoxyCountry(
                        code = code,
                        name = countryName,
                        cities = cities
                    )
                }
        }

        private fun ingestCountryObject(
            countryObj: JSONObject,
            out: MutableMap<String, Pair<String, MutableMap<String, Pair<String, MutableList<FoxyProxyCandidate>>>>>
        ) {
            val countryCode = countryObj.optString("code").trim().lowercase()
            val countryName = countryObj.optString("name").trim().ifEmpty { countryCode.uppercase() }
            if (countryCode.isEmpty()) return

            val cities = countryObj.optJSONArray("cities") ?: return
            val cityBucket = out.getOrPut(countryCode) { countryName to linkedMapOf() }.second

            for (j in 0 until cities.length()) {
                val cityObj = cities.optJSONObject(j) ?: continue
                val cityCode = cityObj.optString("code").trim().lowercase()
                val cityName = cityObj.optString("name").trim().ifEmpty { cityCode.uppercase() }
                if (cityCode.isEmpty()) continue

                val servers = cityObj.optJSONArray("servers") ?: continue
                val hostBucket = cityBucket.getOrPut(cityCode) { cityName to mutableListOf() }.second

                for (k in 0 until servers.length()) {
                    val serverObj = servers.optJSONObject(k) ?: continue
                    if (serverObj.optBoolean("quarantined", false)) continue
                    val hostname = serverObj.optString("hostname").trim()
                    val ipv4 = serverObj.optString("ipv4_addr_in").trim()
                    val ipv6 = serverObj.optString("ipv6_addr_in").trim()
                    val connectHost = ipv4.ifEmpty { ipv6.ifEmpty { hostname } }
                    if (connectHost.isEmpty()) continue
                    val sniHost = hostname.ifEmpty { connectHost }
                    val weight = serverObj.optInt("weight", 100)
                    val directPort = serverObj.optInt("port", -1)

                    val port = extractConnectPort(serverObj.optJSONArray("protocols"), directPort) ?: continue
                    val candidate = FoxyProxyCandidate(
                        countryCode = countryCode,
                        countryName = countryName,
                        cityCode = cityCode,
                        cityName = cityName,
                        host = connectHost,
                        hostname = sniHost,
                        port = port,
                        weight = weight
                    )
                    if (hostBucket.none { it.host == candidate.host && it.hostname == candidate.hostname && it.port == candidate.port }) {
                        hostBucket += candidate
                    }
                }
            }
        }

        private fun extractConnectPort(protocols: JSONArray?, directPort: Int): Int? {
            val fallbackPort = if (directPort in 1..65535) {
                directPort
            } else {
                com.carbonvpn.core.config.builder.FoxyTunnelConfig.DEFAULT_PROXY_PORT
            }
            if (protocols == null || protocols.length() == 0) {
                return fallbackPort
            }
            for (i in 0 until protocols.length()) {
                val elem = protocols.opt(i)
                when (elem) {
                    is String -> {
                        if (elem.equals("connect", ignoreCase = true) ||
                            elem.equals("masque", ignoreCase = true)
                        ) {
                            return fallbackPort
                        }
                        if (elem.equals("https", ignoreCase = true)) {
                            return if (directPort in 1..65535) directPort else 443
                        }
                    }
                    is JSONObject -> {
                        val name = elem.optString("name").trim().lowercase()
                        if (name == "connect" || name == "https" || name == "masque") {
                            val singlePort = elem.optInt("port", -1)
                            if (singlePort in 1..65535) return singlePort
                            val portsArr = elem.optJSONArray("ports")
                            val firstPort = portsArr?.optInt(0, -1) ?: -1
                            return if (firstPort in 1..65535) firstPort else fallbackPort
                        }
                    }
                }
            }
            return null
        }
    }
}
