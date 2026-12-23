package com.carbonvpn.app.foxy

/**
 * What the last reachability check of a Carbon Global city found on the current network.
 * [pingMs] null means the check ran and no edge of the city answered a TLS handshake.
 */
data class FoxyCityProbe(
    val pingMs: Int?,
    val viaBridge: Boolean,
    val checkedAtMs: Long
)

/** The chip shown next to a city. */
enum class FoxyCityStatus { UNKNOWN, OPEN, VIA_BRIDGE, FILTERED }

/**
 * Pure decisions behind "Fastest here", city status chips and failover, kept free of Android
 * so they can be unit tested. A city key is `"<country>:<city>"`, both lower-case.
 */
object FoxyLocationPlanner {
    /** A probe older than this no longer describes the network well enough to pick by it. */
    const val PROBE_STALE_MS = 10 * 60_000L

    /** A server that failed this recently goes to the end of the failover order. */
    const val FAILED_HOST_PENALTY_MS = 15 * 60_000L

    fun cityKey(countryCode: String, cityCode: String): String =
        "${normalizeCountry(countryCode)}:${cityCode.trim().lowercase()}"

    fun normalizeCountry(raw: String): String = when (val lower = raw.trim().lowercase()) {
        "uk" -> "gb"
        else -> lower
    }

    fun statusOf(probe: FoxyCityProbe?): FoxyCityStatus = when {
        probe == null -> FoxyCityStatus.UNKNOWN
        probe.pingMs == null -> FoxyCityStatus.FILTERED
        probe.viaBridge -> FoxyCityStatus.VIA_BRIDGE
        else -> FoxyCityStatus.OPEN
    }

    fun isFresh(probe: FoxyCityProbe?, nowMs: Long): Boolean =
        probe != null && nowMs - probe.checkedAtMs in 0..PROBE_STALE_MS

    /** True when the fastest city cannot be chosen from what is known: re-probe first. */
    fun needsFreshProbes(keys: Collection<String>, probes: Map<String, FoxyCityProbe>, nowMs: Long): Boolean {
        if (keys.isEmpty()) return false
        val fresh = keys.mapNotNull { probes[it] }.filter { isFresh(it, nowMs) }
        // Every city answered recently, or at least half did and one of them is reachable.
        if (fresh.size == keys.size) return false
        return fresh.size * 2 < keys.size || fresh.none { it.pingMs != null }
    }

    /**
     * Cities in the order "Fastest here" tries them: reachable ones by measured latency (a direct
     * edge beats a bridged one of equal ping, since the bridge adds a hop under load), then cities
     * not checked recently in their original order, and filtered ones last as a final resort.
     */
    fun fastestOrder(keys: List<String>, probes: Map<String, FoxyCityProbe>, nowMs: Long): List<String> {
        val reachable = mutableListOf<Pair<String, Int>>()
        val unknown = mutableListOf<String>()
        val filtered = mutableListOf<String>()
        for (key in keys.distinct()) {
            val probe = probes[key]
            when {
                !isFresh(probe, nowMs) -> unknown += key
                probe!!.pingMs == null -> filtered += key
                else -> reachable += key to effectiveLatency(probe)
            }
        }
        return reachable.sortedBy { it.second }.map { it.first } + unknown + filtered
    }

    private fun effectiveLatency(probe: FoxyCityProbe): Int {
        val ping = probe.pingMs ?: return Int.MAX_VALUE
        return if (probe.viaBridge) ping + ping / 4 + 20 else ping
    }

    /**
     * Servers of one city in the order a connection tries them: the one that last worked on this
     * network first, then by the provider's weight, and servers that failed within
     * [FAILED_HOST_PENALTY_MS] at the end (oldest failure first) instead of never.
     */
    fun <T> failoverOrder(
        hosts: List<T>,
        keyOf: (T) -> String,
        weightOf: (T) -> Int,
        lastGoodKey: String?,
        failedAtMs: Map<String, Long>,
        nowMs: Long
    ): List<T> {
        val recentFailure: (T) -> Long? = { host ->
            failedAtMs[keyOf(host)]?.takeIf { nowMs - it in 0 until FAILED_HOST_PENALTY_MS }
        }
        val (penalised, healthy) = hosts.distinctBy(keyOf).partition { recentFailure(it) != null }
        val orderedHealthy = healthy.sortedWith(
            compareByDescending<T> { lastGoodKey != null && keyOf(it) == lastGoodKey }
                .thenByDescending(weightOf)
        )
        return orderedHealthy + penalised.sortedBy { recentFailure(it) ?: 0L }
    }

    /**
     * Where to go when the current server stops working: the city's other servers, then the other
     * cities of the same country (fastest first), then the fastest cities anywhere. The current
     * server itself is never part of the answer.
     */
    fun replacementOrder(
        current: FoxyProxyCandidate,
        countries: List<FoxyCountry>,
        probes: Map<String, FoxyCityProbe>,
        failedAtMs: Map<String, Long>,
        nowMs: Long
    ): List<FoxyProxyCandidate> {
        val currentCountry = normalizeCountry(current.countryCode)
        val currentCityKey = cityKey(current.countryCode, current.cityCode)
        val out = LinkedHashMap<String, FoxyProxyCandidate>()
        fun add(candidate: FoxyProxyCandidate) {
            if (candidate.nodeKey == current.nodeKey) return
            out.putIfAbsent(candidate.nodeKey, candidate)
        }
        fun bestHostOf(city: FoxyCity): FoxyProxyCandidate? = failoverOrder(
            city.hosts, { it.nodeKey }, { it.weight }, null, failedAtMs, nowMs
        ).firstOrNull { it.nodeKey != current.nodeKey }

        val cityByKey = LinkedHashMap<String, FoxyCity>()
        for (country in countries) for (city in country.cities) {
            cityByKey.putIfAbsent(cityKey(country.code, city.code), city)
        }
        cityByKey[currentCityKey]?.let { city ->
            failoverOrder(city.hosts, { it.nodeKey }, { it.weight }, null, failedAtMs, nowMs).forEach(::add)
        }
        val sameCountry = cityByKey.keys.filter { it.substringBefore(':') == currentCountry && it != currentCityKey }
        fastestOrder(sameCountry, probes, nowMs)
            .filter { probes[it]?.let { p -> isFresh(p, nowMs) && p.pingMs == null } != true }
            .forEach { key -> cityByKey[key]?.let(::bestHostOf)?.let(::add) }
        val elsewhere = cityByKey.keys.filter { it.substringBefore(':') != currentCountry }
        fastestOrder(elsewhere, probes, nowMs)
            .filter { probes[it]?.let { p -> isFresh(p, nowMs) && p.pingMs == null } != true }
            .forEach { key -> cityByKey[key]?.let(::bestHostOf)?.let(::add) }
        return out.values.toList()
    }
}

/**
 * Decides when a running Carbon Global connection has lost its server: several relay sessions
 * in a row failed to come up (connect or TLS handshake timeouts) and none succeeded in between.
 * One lost handshake (a radio wake-up, a cell handover) never raises it, and after raising it
 * stays quiet for [cooldownMs] so the user is not nagged.
 */
class FoxyRelayHealthMonitor(
    private val threshold: Int = 3,
    private val windowMs: Long = 90_000L,
    private val cooldownMs: Long = 5 * 60_000L,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val failures = ArrayDeque<Long>()
    private var lastAlertAtMs = Long.MIN_VALUE / 2

    @Synchronized
    fun onSessionOpened() {
        failures.clear()
    }

    /** Records one failed session; true when the server should now be reported as filtered. */
    @Synchronized
    fun onSessionFailed(): Boolean {
        val now = clock()
        failures.addLast(now)
        while (failures.isNotEmpty() && now - failures.first() > windowMs) failures.removeFirst()
        if (failures.size < threshold) return false
        if (now - lastAlertAtMs < cooldownMs) return false
        lastAlertAtMs = now
        failures.clear()
        return true
    }

    @Synchronized
    fun reset() {
        failures.clear()
        lastAlertAtMs = Long.MIN_VALUE / 2
    }
}
