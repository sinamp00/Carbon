package com.lumen.core.vpn

import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Pure connectivity check over physical (non-VPN) transports.
 *
 * Shared between the service and UI/ViewModel layers so both agree on whether
 * Wi-Fi or mobile data is actually enabled before starting a tunnel or ping.
 */
object NetworkAvailability {
    data class TransportSnapshot(
        val hasInternet: Boolean,
        val notVpn: Boolean,
        val isValidated: Boolean = true
    )

    fun hasPhysicalInternet(
        activeCaps: TransportSnapshot?,
        allNetworkCaps: List<TransportSnapshot>
    ): Boolean {
        val snapshots = if (activeCaps != null) {
            listOf(activeCaps) + allNetworkCaps
        } else {
            allNetworkCaps
        }
        return snapshots.any { it.hasInternet && it.notVpn }
    }

    @Suppress("DEPRECATION")
    fun hasPhysicalInternet(manager: ConnectivityManager?): Boolean {
        if (manager == null) return false
        return runCatching {
            val active = manager.activeNetwork?.let(manager::getNetworkCapabilities)?.toSnapshot()
            val all = manager.allNetworks.mapNotNull { network ->
                manager.getNetworkCapabilities(network)?.toSnapshot()
            }
            hasPhysicalInternet(active, all)
        }.getOrDefault(false)
    }

    private fun NetworkCapabilities.toSnapshot(): TransportSnapshot = TransportSnapshot(
        hasInternet = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
        notVpn = hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN),
        isValidated = hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    )
}
