package com.lumen.core.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Shares the running VPN with other devices: the phone's Wi-Fi hotspot, USB tethering and
 * Bluetooth tethering.
 *
 * - With root, tethered devices are routed through the VPN interface ([TetherRouter]): they need
 *   no setting at all, exactly like a normal hotspot.
 * - Always, an HTTP + SOCKS5 proxy listens on port [HotspotProxyServer.DEFAULT_PORT] for devices
 *   on the hotspot, the USB link or the same Wi-Fi ([HotspotProxyServer]). This is the way in
 *   without root: the device enters the phone's address and port as its proxy.
 */
class HotspotSharing(
    private val context: Context,
    private val scope: CoroutineScope,
    private val vpnAddress: String,
    private val dnsServer: () -> String,
) {
    enum class Mode { OFF, PROXY, ROUTED }

    data class Status(
        val mode: Mode = Mode.OFF,
        /** Tethered interfaces Android reports right now (hotspot, USB, Bluetooth). */
        val tethered: List<String> = emptyList(),
        /** Addresses other devices can use to reach the proxy. */
        val addresses: List<String> = emptyList(),
        val port: Int = HotspotProxyServer.DEFAULT_PORT,
        /** Why routing without a proxy is not on, when sharing is on but only the proxy runs. */
        val routingNote: String? = null,
    )

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    @Volatile private var tethered: Set<String> = emptySet()
    @Volatile private var started = false
    private var loop: Job? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val next = activeTethered(intent)
            // A newly tethered device is the moment root matters; the user may have granted it
            // in KernelSU or Magisk since the last (denied) check.
            if (next != tethered) TetherRouter.forgetRootCheck()
            tethered = next
            refresh()
        }
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == PREF_KEY) {
            // Root may have been granted since the last attempt.
            TetherRouter.forgetRootCheck()
            refresh()
        }
    }

    fun start() {
        if (started) return
        started = true
        val sticky = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(receiver, IntentFilter(ACTION_TETHER_STATE_CHANGED), Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(receiver, IntentFilter(ACTION_TETHER_STATE_CHANGED))
            }
        }.getOrNull()
        tethered = activeTethered(sticky)
        if (prefs.getBoolean(PREF_ROUTED, false)) {
            Thread({
                TetherRouter.clearLeftovers()
                prefs.edit().putBoolean(PREF_ROUTED, false).apply()
            }, "carbon-hotspot-leftovers").start()
        }
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        // Addresses change when the hotspot or USB link comes up after the VPN; keep them current.
        loop = scope.launch(Dispatchers.IO) {
            while (isActive) {
                apply()
                delay(REFRESH_MS)
            }
        }
    }

    fun stop() {
        if (!started) return
        started = false
        loop?.cancel()
        loop = null
        runCatching { context.unregisterReceiver(receiver) }
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        // The service scope is cancelled right after this in onDestroy, and a leftover DROP rule
        // would cut tethered devices off, so clean up on a thread of its own.
        Thread({ shutDown() }, "carbon-hotspot-stop").apply { isDaemon = false }.start()
    }

    private fun refresh() {
        if (started) scope.launch(Dispatchers.IO) { apply() }
    }

    @Synchronized
    private fun apply() {
        if (!started) return
        if (!prefs.getBoolean(PREF_KEY, false)) {
            shutDown()
            return
        }
        val session = LumenVpnService.activeProxySession.value
        if (session == null) {
            shutDown()
            return
        }
        HotspotProxyServer.start { LumenVpnService.activeProxySession.value }
        var note: String? = null
        var routed = false
        if (tethered.isEmpty()) {
            TetherRouter.clear()
        } else {
            val error = TetherRouter.apply(tethered, vpnAddress, dnsServer())
            routed = error == null
            if (routed != prefs.getBoolean(PREF_ROUTED, false)) prefs.edit().putBoolean(PREF_ROUTED, routed).apply()
            note = when {
                error == null -> null
                error == "no root" -> "root"
                else -> error
            }
        }
        _status.value = Status(
            mode = if (routed) Mode.ROUTED else Mode.PROXY,
            tethered = tethered.sorted(),
            addresses = HotspotProxyServer.localAddresses(),
            routingNote = note,
        )
    }

    @Synchronized
    private fun shutDown() {
        HotspotProxyServer.stop()
        TetherRouter.clear()
        if (prefs.getBoolean(PREF_ROUTED, false)) prefs.edit().putBoolean(PREF_ROUTED, false).apply()
        _status.value = Status()
    }

    private fun activeTethered(intent: Intent?): Set<String> =
        intent?.getStringArrayListExtra(EXTRA_ACTIVE_TETHER)?.filter { it.isNotBlank() }?.toSet().orEmpty()

    companion object {
        const val PREFS = "lumen_prefs"
        const val PREF_KEY = "hotspot_sharing"
        /** Set while tether routing rules are in place, so a killed process can clean up later. */
        private const val PREF_ROUTED = "hotspot_routed_active"
        private const val ACTION_TETHER_STATE_CHANGED = "android.net.conn.TETHER_STATE_CHANGED"
        private const val EXTRA_ACTIVE_TETHER = "tetherArray"
        private const val REFRESH_MS = 10_000L

        private val _status = MutableStateFlow(Status())
        val status: StateFlow<Status> = _status.asStateFlow()
    }
}
