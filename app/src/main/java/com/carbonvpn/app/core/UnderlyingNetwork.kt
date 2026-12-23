package com.carbonvpn.app.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.HandlerThread

object UnderlyingNetwork {
    private val handler by lazy { Handler(HandlerThread("carbon-networks").apply { start() }.looper) }

    private val request: NetworkRequest
        get() = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()

    fun current(context: Context): Network? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val active = cm.activeNetwork
        if (active != null && cm.getNetworkCapabilities(active)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == false) {
            return active
        }
        @Suppress("DEPRECATION")
        return cm.allNetworks
            .mapNotNull { n -> cm.getNetworkCapabilities(n)?.let { n to it } }
            .filter { (_, caps) ->
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            }
            .sortedByDescending { (_, caps) -> caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) }
            .firstOrNull()?.first
    }

    /** Whether the physical network has a routable IPv6 address of its own. */
    fun hasIpv6(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        cm.getLinkProperties(current(context))?.linkAddresses.orEmpty().any { link ->
            val a = link.address
            a is java.net.Inet6Address && !a.isLinkLocalAddress && !a.isLoopbackAddress && (a.address[0].toInt() and 0xFE) != 0xFC
        }
    }.getOrDefault(false)

    /** The operator of the SIM that carries data, like "43235"; the default manager answers for the calls SIM. */
    fun dataOperator(context: Context): String = runCatching {
        val tm = context.getSystemService(android.telephony.TelephonyManager::class.java)
        val sub = android.telephony.SubscriptionManager.getDefaultDataSubscriptionId()
        (if (sub >= 0) tm.createForSubscriptionId(sub) else tm).networkOperator.orEmpty()
    }.getOrDefault("")

    /** The data SIM's operator when mobile data is what carries the traffic, else "". */
    fun mobileOperator(context: Context): String {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return ""
        val mobile = cm.getNetworkCapabilities(current(context))?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        return if (mobile) dataOperator(context) else ""
    }

    const val IRANCELL = "43235"
    const val HAMRAH = "43211"

    fun watch(context: Context, callback: ConnectivityManager.NetworkCallback): Result<Unit> = runCatching {
        val cm = checkNotNull(context.getSystemService(ConnectivityManager::class.java)) { "no connectivity service" }
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> cm.registerBestMatchingNetworkCallback(request, callback, handler)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> cm.requestNetwork(request, callback, handler)
            else -> cm.registerDefaultNetworkCallback(callback)
        }
    }

    fun unwatch(context: Context, callback: ConnectivityManager.NetworkCallback) {
        runCatching { context.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(callback) }
    }
}
