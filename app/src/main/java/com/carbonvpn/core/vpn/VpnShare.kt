package com.carbonvpn.core.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.carbonvpn.app.core.VpnManager
import com.carbonvpn.app.domain.config.LocalProxyAuth
import com.carbonvpn.app.domain.model.ConnectionState
import com.carbonvpn.app.ui.carbon.CarbonShare
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Shares the running VPN with devices on the hotspot, USB or Bluetooth link. It lives as long as
 * the app and follows the switch, the connection and the links, so nothing outlives the VPN.
 *
 * Every device can use [ShareServer]. Where the phone grants root, [TetherRouter] also routes the
 * links through the VPN and devices need no setting at all.
 */
object VpnShare {
    const val PORT = 8899
    private const val TICK_MS = 4_000L
    private const val PREFS = "carbon_prefs"
    /** Set while routing rules are in place, so the next start can remove them after a kill. */
    private const val ROUTED = "hotspot_routed_active"
    /** Set while the hotspot's hardware path is switched off for sharing. */
    private const val HARDWARE = "hotspot_hardware_off"
    /** The hotspot runs that started with the modem's shortcut and keep it until they end. */
    private const val HARDWARE_RUNS = "hotspot_hardware_runs"
    private const val TETHER_CHANGED = "android.net.conn.TETHER_STATE_CHANGED"
    private val LINK_NAME = Regex("^(ap_br_.*|ap\\d.*|swlan\\d|softap\\d|rndis\\d|usb\\d|ncm\\d|bt-pan|bnep\\d|wlan[1-9])$")

    /** The tunnel's own address and DNS, for routing; the VPN service sets them. */
    @Volatile var tunnelAddress: String? = null
    @Volatile var tunnelDns: String = "8.8.8.8"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private lateinit var context: Context
    @Volatile private var enabled = false
    @Volatile private var tethered: Set<String> = emptySet()
    @Volatile private var addresses: Set<InetAddress> = emptySet()
    private var server: ShareServer? = null
    private var hardwareStopped = false
    private lateinit var router: ShareRouter
    private var setup: ShareSetup? = null
    private var rootTried = false
    private var againAt = 0L
    private var triedAt = 0L
    private val name = LocalName(ShareSite.LOCAL_NAME)

    fun init(app: Context, enabledFlow: Flow<Boolean>) {
        context = app
        router = ShareRouter(app) { wake.trySend(Unit) }
        if (Build.VERSION.SDK_INT >= 31) setup = ShareSetup(app, router) { wake.trySend(Unit) }
        CarbonShare.beginSetup = { setup?.begin() }
        CarbonShare.cancelSetup = { setup?.cancel() }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) { onTether(intent) }
        }
        val filter = IntentFilter(TETHER_CHANGED)
        onTether(runCatching {
            if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED) else app.registerReceiver(receiver, filter)
        }.getOrNull())
        CarbonShare.retryRoot = { TetherRouter.forgetRootCheck(); rootTried = false; wake.trySend(Unit) }
        CarbonShare.refresh = {
            // The person is looking at the page: worth another try.
            if (System.currentTimeMillis() - triedAt > 60_000) againAt = 0L
            wake.trySend(Unit)
        }
        CarbonShare.openHotspot = ::openHotspot
        scope.launch {
            combine(enabledFlow, VpnManager.status.map { it.state }) { on, state -> on to state }.distinctUntilChanged().collect { (on, _) ->
                enabled = on
                wake.trySend(Unit)
            }
        }
        scope.launch {
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (prefs.getBoolean(ROUTED, false)) {
                TetherRouter.clearLeftovers()
                prefs.edit().putBoolean(ROUTED, false).apply()
            }
            while (true) {
                runCatching { follow() }.onFailure { VpnLogBus.warning("SHARE", "${it.message}") }
                // Links and device counts move by themselves only while sharing.
                if (enabled) withTimeoutOrNull(TICK_MS) { wake.receive() } else wake.receive()
            }
        }
    }

    private fun onTether(intent: Intent?) {
        tethered = intent?.getStringArrayListExtra("tetherArray")?.filter { it.isNotBlank() }?.toSet().orEmpty()
        wake.trySend(Unit)
    }

    private fun follow() {
        val state = VpnManager.status.value.state
        // Kept through a reconnect: devices wait instead of going around the VPN.
        val running = enabled && (state == ConnectionState.Connected || (state == ConnectionState.Connecting && server != null))
        val links = if (enabled) links() else emptyMap()
        addresses = links.values.toSet()
        var error: String? = null
        if (running && server == null) {
            runCatching { ShareServer(PORT, ::upstream, { addresses }, router.login) { VpnLogBus.info("SHARE", it) }.also { it.start(); server = it } }
                .onSuccess { VpnLogBus.info("SHARE", "Sharing the VPN on port $PORT") }
                .onFailure { error = "port"; VpnLogBus.warning("SHARE", "Port $PORT is taken: ${it.message}") }
        } else if (!running && server != null) {
            server?.stop()
            server = null
            VpnLogBus.info("SHARE", "Stopped sharing the VPN")
        }
        name.update(if (running) links else emptyMap())
        if (!enabled) context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).let { prefs ->
            hardwareStopped = false
            if (prefs.getBoolean(HARDWARE, false)) { TetherRouter.restoreHardware(); prefs.edit().putBoolean(HARDWARE, false).apply() }
        }
        val auto = carry(running)
        // The older way, by firewall rules, where the helper cannot do it.
        val root = if (auto == CarbonShare.Auto.Unsupported || auto == CarbonShare.Auto.Failed) {
            route(running && state == ConnectionState.Connected, links.keys)
        } else {
            CarbonShare.Root.None
        }
        CarbonShare.publish(CarbonShare.State(
            vpnOn = state == ConnectionState.Connected,
            proxyUsable = upstream() != null,
            links = links.map { (iface, address) -> CarbonShare.Link(kindOf(iface), address.hostAddress.orEmpty()) },
            port = PORT,
            root = root,
            auto = auto,
            setup = setup?.step ?: CarbonShare.Setup.Idle,
            wifi = auto == CarbonShare.Auto.SetUp && setup?.onWifi() == true,
            devices = if (auto == CarbonShare.Auto.On && router.clients > 0) router.clients else server?.devices() ?: 0,
            bytes = server?.bytes?.get() ?: 0,
            portTaken = error != null,
        ))
    }

    private fun upstream(): ShareUpstream? =
        VpnManager.activeSocksPort?.takeIf { VpnManager.status.value.state == ConnectionState.Connected }
            ?.let { port -> LocalProxyAuth.current.let { ShareUpstream(port, it?.user, it?.pass) } }

    /** Keeps the helper in step with the switch: everything tethered enters the VPN while [running]. */
    private fun carry(running: Boolean): CarbonShare.Auto {
        if (!router.supported) return CarbonShare.Auto.Unsupported
        if (!enabled) { router.release(); router.disconnect(); return CarbonShare.Auto.Off }
        // OpenConnect and IKEv2 have no local port to hand the connections to.
        if (VpnManager.status.value.state == ConnectionState.Connected && upstream() == null) { router.release(); return CarbonShare.Auto.Unsupported }
        if (!router.connect() && !launch()) return CarbonShare.Auto.SetUp
        if (!running) { router.release(); return CarbonShare.Auto.Waiting }
        val was = router.carrying
        val problem = router.carry(PORT) ?: run {
            if (!was) VpnLogBus.info("SHARE", "Tethered devices now go through the VPN")
            return CarbonShare.Auto.On
        }
        VpnLogBus.warning("SHARE", "The sharing helper failed: $problem")
        return CarbonShare.Auto.Failed
    }

    /** Starts the helper without asking anything: as root, or with the key of an earlier pairing. */
    private fun launch(): Boolean {
        if (!rootTried && TetherRouter.present()) {
            rootTried = true
            TetherRouter.launch(router.command())
            repeat(12) { if (router.connect()) return true; Thread.sleep(300) }
        }
        val s = setup ?: return false
        if (s.step != CarbonShare.Setup.Idle || System.currentTimeMillis() < againAt) return false
        val result = s.again()
        // It may put a question of Android's on the screen: not again soon when that led nowhere.
        againAt = System.currentTimeMillis() + if (result == false) 30 * 60_000L else 20_000L
        triedAt = System.currentTimeMillis()
        return result == true
    }

    private fun route(on: Boolean, links: Set<String>): CarbonShare.Root {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        fun none() {
            TetherRouter.clear()
            if (prefs.getBoolean(ROUTED, false)) prefs.edit().putBoolean(ROUTED, false).apply()
        }
        if (!TetherRouter.present()) return CarbonShare.Root.None
        val address = tunnelAddress
        if (!on || address == null) { none(); return CarbonShare.Root.Waiting }

        // A link keeps its kernel index until it stops, so this names one run of the hotspot.
        val boot = android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, 0)
        val runs = links.associateWith { "$boot/$it#${runCatching { NetworkInterface.getByName(it)?.index }.getOrNull() ?: 0}" }
        // As early as the switch: a hotspot turned on after it never gets the modem's shortcut.
        if (!hardwareStopped) {
            prefs.edit().putBoolean(HARDWARE, true).commit()
            val wasOn = TetherRouter.stopHardware() ?: run {
                prefs.edit().putBoolean(HARDWARE, false).apply()
                return CarbonShare.Root.Denied
            }
            hardwareStopped = true
            if (wasOn) prefs.edit().putStringSet(HARDWARE_RUNS, runs.values.toSet()).apply()
        }
        if (links.isEmpty()) { none(); return CarbonShare.Root.Waiting }
        val inHardware = prefs.getStringSet(HARDWARE_RUNS, null).orEmpty()
        val ready = links.filter { runs[it] !in inHardware }
        if (ready.isEmpty()) { none(); return CarbonShare.Root.Restart }

        // Written first: a kill halfway through must still be cleaned up.
        if (!prefs.getBoolean(ROUTED, false)) prefs.edit().putBoolean(ROUTED, true).commit()
        val problem = TetherRouter.apply(ready.associateWith { runs[it].orEmpty().substringAfter('#').toInt() }, address, tunnelDns)
        if (problem != null) prefs.edit().putBoolean(ROUTED, false).apply()
        return when (problem) {
            null -> if (ready.size < links.size) CarbonShare.Root.Restart else CarbonShare.Root.On
            TetherRouter.NO_ROOT -> CarbonShare.Root.Denied
            else -> CarbonShare.Root.Failed.also { VpnLogBus.warning("SHARE", "Routing failed: $problem") }
        }
    }

    /** The phone's address on each link other devices are tethered to; never its own Wi-Fi or mobile data. */
    private fun links(): Map<String, Inet4Address> = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        val own = cm.allNetworks.filter { cm.getNetworkCapabilities(it)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true }
            .mapNotNull { cm.getLinkProperties(it)?.interfaceName }.toSet()
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && it.name !in own && (it.name in tethered || LINK_NAME.matches(it.name)) }
            .mapNotNull { nif -> nif.inetAddresses.toList().filterIsInstance<Inet4Address>().firstOrNull { it.isSiteLocalAddress }?.let { nif.name to it } }
            .toMap()
    }.getOrDefault(emptyMap())

    private fun kindOf(iface: String): CarbonShare.LinkKind = when {
        iface.startsWith("rndis") || iface.startsWith("usb") || iface.startsWith("ncm") -> CarbonShare.LinkKind.Usb
        iface.startsWith("bt") || iface.startsWith("bnep") -> CarbonShare.LinkKind.Bluetooth
        iface.startsWith("eth") -> CarbonShare.LinkKind.Cable
        else -> CarbonShare.LinkKind.Hotspot
    }

    /** Android's own hotspot page; it has no public address, so a few are tried. */
    private fun openHotspot() {
        listOf(
            Intent(Intent.ACTION_MAIN).setClassName("com.android.settings", "com.android.settings.TetherSettings"),
            Intent("android.settings.TETHER_SETTINGS"),
            Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS),
        ).any { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
    }
}
