package com.carbonvpn.app.core

import android.content.Context
import com.carbonvpn.app.data.config.ConfigRepository
import com.carbonvpn.app.data.net.NetworkInfoRepository
import com.carbonvpn.app.domain.config.CarbonBuiltIns
import com.carbonvpn.app.domain.config.VpnProfile
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Automatic: a quick round of real pings, all at once, over the servers that change your IP
 * (the engines that answered last time, and every Carbon Global city when signed in), and the
 * lowest wins. Ten seconds at most; when nothing answers, the last known best is used.
 */
object CarbonAutoPick {
    private const val BUDGET_MS = 10_000L
    private const val MAX_ENGINES = 4

    suspend fun pick(context: Context, repository: ConfigRepository): VpnProfile? {
        val all = repository.profiles.value
        val candidates = all.filter { it.isCarbon && !CarbonBuiltIns.isAuto(it) && !CarbonBuiltIns.keepsIp(it) &&
            it.carbonSettings()?.protocol !in setOf(CarbonBuiltIns.MOZILLA_MASQUE, CarbonBuiltIns.PSIPHON) } // two hops: a choice, never automatic
        val signedIn = runCatching { com.carbonvpn.app.foxy.FoxyManager.getInstance(context).hasPersistedSession() }.getOrDefault(false)
        val foxy = if (signedIn) candidates.filter { it.carbonSettings()?.protocol == "foxy" && it.carbonSettings()?.peer?.isNotBlank() == true } else emptyList()
        // Engines are whole processes: only the few that answered last time (Turbo first otherwise).
        // Lantern's countries fetch lists first, which takes longer than this has; plain Lantern does not.
        val engines = candidates.filter { p -> p.carbonSettings()?.protocol.orEmpty().let { it != "foxy" && !it.startsWith("lantern-") } }
            .sortedWith(compareBy({ if ((it.lastPingMs ?: 0) > 0) 0 else 1 }, { it.lastPingMs ?: Int.MAX_VALUE }))
            .take(MAX_ENGINES)
        val url = NetworkInfoRepository.DELAY_TEST_URL
        val results = coroutineScope {
            (engines + foxy).map { p ->
                async { p to (withTimeoutOrNull(BUDGET_MS) { CarbonEngineController.probe(context, p, url) } ?: -1L) }
            }.awaitAll()
        }
        results.forEach { (p, ms) -> repository.setPing(p.id, if (ms > 0) ms.toInt() else -1, persist = false) }
        runCatching { repository.flushProfiles() }
        // With Mozilla signed in, Belgium and the Netherlands come first when either answers.
        val preferred = results.filter { (p, ms) ->
            ms > 0 && p.carbonSettings()?.protocol == "foxy" &&
                p.carbonSettings()?.peer?.substringBefore('/') in com.carbonvpn.app.foxy.FoxyManager.PREFERRED_AUTO
        }.minByOrNull { it.second }
        val best = preferred ?: results.filter { it.second > 0 }.minByOrNull { it.second }
        LogBus.append("I/carbon Automatic tried ${results.size} servers; " +
            (best?.let { "best ${it.first.name} ${it.second} ms" } ?: "none answered, using the last known best"))
        return best?.first ?: CarbonBuiltIns.pickAuto(repository.profiles.value)
    }
}
