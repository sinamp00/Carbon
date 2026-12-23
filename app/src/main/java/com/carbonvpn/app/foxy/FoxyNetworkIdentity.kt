package com.carbonvpn.app.foxy

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import java.security.MessageDigest

/**
 * A key for "the network the phone is on" that stays the same when the phone reconnects to
 * the same Wi-Fi. Edge reachability is per ISP, so the healthy-edge cache is kept per key.
 *
 * Android's network handle changes on every reconnect, which threw the cache away each time.
 * The SSID would be ideal but needs a location permission Carbon does not ask for, so without
 * it the key is a hash of what DHCP hands out on that network: the default gateway, the DNS
 * servers, the search domains and the DHCP server. Two homes with the same router model and
 * ISP can share a key; that only means they share a cache, whose entries are re-checked anyway.
 */
object FoxyNetworkIdentity {
    private const val UNKNOWN_SSID = "<unknown ssid>"

    data class Facts(
        val transport: String,
        val handle: Long,
        val operator: String? = null,
        val ssid: String? = null,
        val gateway: String? = null,
        val dnsServers: List<String> = emptyList(),
        val domains: String? = null,
        val dhcpServer: String? = null
    )

    fun keyOf(facts: Facts): String {
        val transport = facts.transport.ifBlank { "net" }
        if (transport == "cell") {
            val operator = facts.operator?.trim().orEmpty()
            return if (operator.isNotEmpty()) "cell:$operator" else "cell:h${facts.handle}"
        }
        val ssid = facts.ssid?.trim()?.removeSurrounding("\"")
            ?.takeIf { it.isNotEmpty() && !it.equals(UNKNOWN_SSID, ignoreCase = true) && it != "0x" }
        if (ssid != null) return "$transport:s${shortHash(ssid)}"
        val dns = facts.dnsServers.map { it.trim().substringBefore('%') }.filter { it.isNotEmpty() }.sorted()
        val gateway = facts.gateway?.trim()?.substringBefore('%').orEmpty()
        val domains = facts.domains?.trim()?.lowercase().orEmpty()
        val dhcp = facts.dhcpServer?.trim().orEmpty()
        if (gateway.isEmpty() && dns.isEmpty() && domains.isEmpty() && dhcp.isEmpty()) {
            return "$transport:h${facts.handle}"
        }
        return "$transport:g${shortHash("$gateway|${dns.joinToString(",")}|$domains|$dhcp")}"
    }

    fun shortHash(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }

    /** Reads the facts of [network] from Android. Never throws; missing facts stay null. */
    fun factsOf(context: Context, cm: ConnectivityManager, network: Network, caps: NetworkCapabilities): Facts {
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cell"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "eth"
            else -> "net"
        }
        val operator = if (transport == "cell") runCatching {
            val tm = context.getSystemService(android.telephony.TelephonyManager::class.java)
            val sub = android.telephony.SubscriptionManager.getDefaultDataSubscriptionId()
            (if (sub >= 0) tm.createForSubscriptionId(sub) else tm).networkOperator
        }.getOrNull() else null
        val ssid = if (transport == "wifi" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { (caps.transportInfo as? android.net.wifi.WifiInfo)?.ssid }.getOrNull()
        } else null
        val link = runCatching { cm.getLinkProperties(network) }.getOrNull()
        val gateway = link?.routes?.firstOrNull { it.isDefaultRoute && it.gateway != null }
            ?.gateway?.hostAddress
        val dns = link?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
        val dhcp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { link?.dhcpServerAddress?.hostAddress }.getOrNull()
        } else null
        return Facts(
            transport = transport,
            handle = network.networkHandle,
            operator = operator,
            ssid = ssid,
            gateway = gateway,
            dnsServers = dns,
            domains = link?.domains,
            dhcpServer = dhcp
        )
    }
}
