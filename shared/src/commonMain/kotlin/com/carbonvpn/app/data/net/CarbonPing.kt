package com.carbonvpn.app.data.net

import com.carbonvpn.app.domain.config.VpnProfile

/**
 * Measures a Carbon engine's delay. Carbon's engines are native processes the platform starts,
 * so the app plugs the prober in at startup; without one the engines show no ping.
 */
object CarbonPing {
    /** Returns the delay in ms through the engine of [profile] to [url], or -1. */
    @Volatile
    var prober: (suspend (profile: VpnProfile, url: String) -> Long)? = null

    /** Engines are whole processes, so only a couple are probed at a time. */
    const val CONCURRENCY = 3
}
