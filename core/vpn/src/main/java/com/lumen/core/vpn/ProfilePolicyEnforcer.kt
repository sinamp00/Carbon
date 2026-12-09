package com.lumen.core.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import com.lumen.core.config.crypto.LumenProfilePolicy
import java.io.File
import org.json.JSONObject

/** Applied to app, tile and widget starts, and periodically to a running session. */
object ProfilePolicyEnforcer {
    const val CONFIG_KEY = "_lumen_profile_policy"
    const val PREFS_NAME = "protected_profile_policy"
    private val processStartWall = System.currentTimeMillis()
    private val processStartElapsed = SystemClock.elapsedRealtime()

    fun effectiveNow(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previous = prefs.getLong("last_seen_time", 0L)
        val now = maxOf(System.currentTimeMillis(), previous,
            processStartWall + (SystemClock.elapsedRealtime() - processStartElapsed).coerceAtLeast(0))
        if (now - previous >= 60_000) prefs.edit().putLong("last_seen_time", now).apply()
        return now
    }

    fun check(context: Context, metadata: JSONObject): LumenProfilePolicy {
        val policy = LumenProfilePolicy.fromJson(metadata)
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val caps = findPhysicalNetworkCapabilities(manager)
        val physical = caps != null
        policy.requireUsable(effectiveNow(context),
            wifi = physical && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
            unmetered = physical && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
        return policy
    }

    @Suppress("DEPRECATION")
    private fun findPhysicalNetworkCapabilities(manager: ConnectivityManager?): NetworkCapabilities? {
        if (manager == null) return null
        val activeCaps = manager.activeNetwork?.let(manager::getNetworkCapabilities)
        if (activeCaps != null && activeCaps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) {
            return activeCaps
        }
        val candidates = manager.allNetworks
            .mapNotNull(manager::getNetworkCapabilities)
            .filter { caps ->
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        val validated = candidates.filter { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) }
        val pool = validated.ifEmpty { candidates }
        return pool.firstOrNull { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) }
            ?: pool.firstOrNull { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) }
            ?: pool.firstOrNull()
    }

    fun noteExpired(context: Context, metadata: JSONObject) {
        val hash = metadata.optString("storeHash")
        if (!hash.matches(Regex("[0-9a-f]{64}"))) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putLong("expiry_$hash", 1L).apply()
        File(File(context.noBackupFilesDir, "protected-profiles"), "$hash.lumen").delete()
    }
}
