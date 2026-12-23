package com.carbonvpn.app.foxy

import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Finds a reachable address for a Fastly MASQUE edge whose own IP is filtered.
 *
 * Every city edge (`bkk228.m1.fastly-masque.net`, `ehrd229...`) publishes one address in the
 * shared edge /24. Censored networks filter most of those addresses individually: TCP connects,
 * but the TLS ClientHello is black-holed, whatever SNI is sent. Other addresses in the same /24
 * are still clean, and Fastly tells which PoP answered through `x-served-by`
 * (`cache-bkk2280039`, `cache-rtm-ehrd2290020`). The exit location is the PoP that terminates
 * the connection, so any clean address whose `x-served-by` carries the city label is a valid
 * replacement for that city's filtered one.
 *
 * One scan covers every city in the /24, so it runs once per network and prefix and is cached.
 */
internal class FoxyEdgeScanner(
    private val socketFactory: () -> Socket,
    private val sslFactory: () -> SSLSocketFactory = { SSLSocketFactory.getDefault() as SSLSocketFactory }
) {
    private data class Scan(val servedBy: Map<String, String>, val finishedAtMs: Long)

    private val scans = ConcurrentHashMap<String, Scan>()
    private val prefixLocks = ConcurrentHashMap<String, Any>()

    fun clear() {
        scans.clear()
    }

    /**
     * Probes [address] once. Returns the PoP id from `x-served-by` (lower-cased, `cache-`
     * stripped), or null when the TLS handshake or the response did not come back.
     */
    fun probe(address: InetAddress, port: Int, sniHost: String): String? = runCatching {
        socketFactory().use { raw ->
            raw.connect(InetSocketAddress(address, port), CONNECT_TIMEOUT_MS)
            raw.soTimeout = HANDSHAKE_TIMEOUT_MS
            val ssl = sslFactory().createSocket(raw, sniHost, port, false) as SSLSocket
            try {
                val params = ssl.sslParameters
                params.serverNames = listOf(SNIHostName(sniHost))
                ssl.sslParameters = params
                ssl.startHandshake()
                val request = "GET / HTTP/1.1\r\nHost: $sniHost\r\nConnection: close\r\n\r\n"
                ssl.outputStream.apply {
                    write(request.toByteArray(Charsets.US_ASCII))
                    flush()
                }
                readServedBy(ssl)
            } finally {
                runCatching { ssl.close() }
            }
        }
    }.getOrNull()

    /**
     * Clean addresses in [filtered]'s /24 that terminate on the same PoP as [sniHost], best first.
     * Empty when the host is not a Fastly city edge or no clean address serves that city.
     */
    fun alternatesFor(sniHost: String, port: Int, filtered: Inet4Address): List<InetAddress> {
        val label = cityLabel(sniHost) ?: return emptyList()
        return cleanAddressesServing(label, port, filtered, sniHost)
    }

    /**
     * Clean addresses in [filtered]'s /24 whose PoP is [label] (`klot810`, `bkk228`), from the
     * same cached scan. Used for the city itself and for sibling cities of the same country.
     */
    fun cleanAddressesServing(label: String, port: Int, filtered: Inet4Address, sniHost: String): List<InetAddress> =
        cleanAddressesWhere(port, filtered, sniHost) { servedByMatchesCity(it, label) }

    /** Clean addresses whose PoP sits in [countryCode], judged by the ICAO airport code in `x-served-by`. */
    fun cleanAddressesInCountry(countryCode: String, port: Int, filtered: Inet4Address, sniHost: String): List<InetAddress> {
        val icao = COUNTRY_ICAO_PREFIX[countryCode.lowercase()] ?: return emptyList()
        return cleanAddressesWhere(port, filtered, sniHost) { servedBy ->
            servedBy.substringAfter('-', "").startsWith(icao)
        }
    }

    private fun cleanAddressesWhere(
        port: Int,
        filtered: Inet4Address,
        sniHost: String,
        matches: (String) -> Boolean
    ): List<InetAddress> {
        val scan = scanPrefix(prefixOf(filtered), port, sniHost)
        return scan.servedBy
            .filterValues(matches)
            .keys
            .filter { it != filtered.hostAddress }
            .mapNotNull { runCatching { InetAddress.getByName(it) }.getOrNull() }
    }

    private fun scanPrefix(prefix: String, port: Int, sniHost: String): Scan {
        val now = System.currentTimeMillis()
        scans[prefix]?.takeIf { now - it.finishedAtMs < SCAN_TTL_MS }?.let { return it }
        val lock = prefixLocks.getOrPut(prefix) { Any() }
        synchronized(lock) {
            scans[prefix]?.takeIf { System.currentTimeMillis() - it.finishedAtMs < SCAN_TTL_MS }?.let { return it }
            val pool = Executors.newFixedThreadPool(SCAN_PARALLELISM) { r ->
                Thread(r, "carbon-edge-scan").apply { isDaemon = true }
            }
            val found = ConcurrentHashMap<String, String>()
            try {
                for (last in 1..254) {
                    val ip = "$prefix.$last"
                    pool.submit {
                        val address = runCatching { InetAddress.getByName(ip) }.getOrNull() ?: return@submit
                        probe(address, port, sniHost)?.let { found[ip] = it }
                    }
                }
                pool.shutdown()
                pool.awaitTermination(SCAN_DEADLINE_MS, TimeUnit.MILLISECONDS)
            } finally {
                pool.shutdownNow()
            }
            val scan = Scan(HashMap(found), System.currentTimeMillis())
            // An empty scan means this network filters the whole range (or was briefly down).
            // Keep it for a short while too: the city, its sibling cities and the country check
            // all read the same scan, and each of them re-scanning took ~20 s on Irancell.
            scans[prefix] = if (scan.servedBy.isEmpty()) scan.copy(finishedAtMs = scan.finishedAtMs - SCAN_TTL_MS + EMPTY_SCAN_TTL_MS) else scan
            return scan
        }
    }

    private fun readServedBy(ssl: SSLSocket): String? {
        val input = ssl.inputStream
        val buffer = ByteArray(4096)
        val headers = StringBuilder()
        while (headers.length < MAX_HEADER_BYTES) {
            val n = input.read(buffer)
            if (n <= 0) break
            headers.append(String(buffer, 0, n, Charsets.ISO_8859_1))
            if (headers.contains("\r\n\r\n")) break
        }
        if (!headers.startsWith("HTTP/")) throw IOException("No HTTP response from edge")
        return parseServedBy(headers.toString())
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 1_500
        private const val HANDSHAKE_TIMEOUT_MS = 2_000
        // All 254 probes at once: a filtered address only fails at its timeout, so batches of
        // 48 needed six rounds (~21 s) on a fully filtered network; 128 at once take two (~7 s).
        private const val SCAN_PARALLELISM = 128
        private const val EMPTY_SCAN_TTL_MS = 2 * 60_000L
        private const val SCAN_DEADLINE_MS = 20_000L
        private const val SCAN_TTL_MS = 20 * 60_000L
        private const val MAX_HEADER_BYTES = 16_384
        private const val EDGE_DOMAIN = ".fastly-masque.net"

        /**
         * Country-level edge names (`us.m1...`, `ca.m1...`) map to PoPs that Fastly labels with the
         * ICAO airport code (`chi-klot810`, `ewr-kewr174`, `yvr-cyvr16`); the code's first letter is
         * the country for these two.
         */
        private val COUNTRY_ICAO_PREFIX = mapOf("us" to "k", "ca" to "c")

        /** `us.m1.fastly-masque.net` -> `us`; null when the edge is a city (`bkk228`). */
        fun countryLabel(host: String): String? {
            val h = host.trim().lowercase()
            if (!h.endsWith(EDGE_DOMAIN)) return null
            return h.substringBefore('.').takeIf { it.length == 2 && it.all(Char::isLetter) }
        }

        fun isEdgeHost(host: String): Boolean = host.trim().lowercase().endsWith(EDGE_DOMAIN)

        /** `bkk228.m1.fastly-masque.net` -> `bkk228`; null for anything that is not a city edge. */
        fun cityLabel(host: String): String? {
            val h = host.trim().lowercase()
            if (!h.endsWith(EDGE_DOMAIN)) return null
            return h.substringBefore('.').takeIf { it.isNotBlank() && it.any(Char::isDigit) }
        }

        fun parseServedBy(rawHeaders: String): String? = rawHeaders.lineSequence()
            .firstOrNull { it.startsWith("x-served-by:", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
            ?.lowercase()
            ?.removePrefix("cache-")
            ?.takeIf { it.isNotEmpty() }

        /** `rtm-ehrd2290020` serves `ehrd229`; `bkk2280039` serves `bkk228`; `bkk22` does not. */
        fun servedByMatchesCity(servedBy: String, label: String): Boolean {
            val pop = servedBy.substringAfterLast('-')
            // Fastly appends a 4-digit cache-node number to the PoP label.
            return pop.length == label.length + 4 && pop.startsWith(label) &&
                pop.substring(label.length).all(Char::isDigit)
        }

        fun prefixOf(address: Inet4Address): String {
            val b = address.address
            return "${b[0].toInt() and 0xFF}.${b[1].toInt() and 0xFF}.${b[2].toInt() and 0xFF}"
        }
    }
}
