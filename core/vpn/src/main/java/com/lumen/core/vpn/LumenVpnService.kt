package com.lumen.core.vpn

import android.app.Notification
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.TrafficStats as AndroidTrafficStats
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.service.quicksettings.TileService
import android.util.Log
import androidx.core.app.ServiceCompat
import com.lumen.core.engine.AetherEngineDriver
import com.lumen.core.engine.EngineManager
import com.lumen.core.engine.EngineState
import com.lumen.core.engine.EngineType
import com.lumen.core.engine.IEngineDriver
import com.lumen.core.engine.ProcessEngine
import com.lumen.core.engine.TrafficStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.amnezia.awg.hevtunnel.TProxyService
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.concurrent.thread

class LumenVpnService : VpnService() {
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Volatile private var vpnInterface: ParcelFileDescriptor? = null
    // bringUpRuntime/stopRuntime are reachable from five independent coroutines;
    // without this they race on tunnelStarted and on vpnInterface.
    private val runtimeMutex = Mutex()
    // Async teardown must not cancel a start that arrived in the meantime.
    @Volatile private var lastStartId = 0
    @Volatile private var stateJob: Job? = null
    @Volatile private var trafficStatsJob: Job? = null
    @Volatile private var startJob: Job? = null
    private val sessionUploaded = AtomicLong(0L)
    private val sessionDownloaded = AtomicLong(0L)

    private data class StartParams(
        val engineType: EngineType,
        val configJson: String,
        val configPath: String,
        val mtu: Int,
        val localSocksPort: Int,
        val proxyOnly: Boolean,
        val dnsMode: String,
        val splitConfig: SplitTunnelingConfig,
        val reconnectOnNetworkChange: Boolean,
        val obfsType: String = "",
        val obfsHost: String = "",
        val obfsPort: Int = 0
    )

    private var xraySidecar: ProcessEngine? = null
    private var protectedSession = false
    private var foxyRelayVerified = false
    @Volatile private var profilePolicyJob: kotlinx.coroutines.Job? = null
    @Volatile private var foxyRenewalJob: kotlinx.coroutines.Job? = null
    @Volatile private var foxyReloadJob: kotlinx.coroutines.Job? = null
    @Volatile private var warmupJob: kotlinx.coroutines.Job? = null
    @Volatile private var stopJob: kotlinx.coroutines.Job? = null
    @Volatile private var isForeground = false
    @Volatile private var latestFoxySourceConfig: String = ""
    /** Foxy config prepared (relay/bridge up) before the TUN exists: source JSON -> runtime JSON. */
    @Volatile private var preparedFoxyConfig: Pair<String, String>? = null
    private val profileSession = java.util.concurrent.atomic.AtomicLong(0)
    @Volatile private var runningProfilePolicy: org.json.JSONObject? = null

    @Volatile private var activeParams: StartParams? = null
    @Volatile private var obfsRelay: ObfsRelay? = null
    @Volatile private var networkCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile private var restartJob: Job? = null
    @Volatile private var offlineDisconnectJob: Job? = null
    @Volatile private var lastUnderlyingNetwork: Network? = null
    @Volatile private var pendingUnderlyingNetwork: Network? = null
    @Volatile private var networkRestartPending = false
    // Set while the runtime is deliberately torn down for a reconnect, so the engine exit
    // callback does not treat the planned shutdown as a crash and kill the service.
    @Volatile private var restartingForNetwork = false
    // Credentials of the running core's socks inbound, so the data-path probe can
    // authenticate exactly like the tunnel does.
    @Volatile private var activeSocksCredentials: Pair<String, String>? = null

    val engineManager: EngineManager by lazy {
        val nativeDir = File(applicationInfo.nativeLibraryDir)
        EngineManager(
            singboxEngine = ProcessEngine(
                EngineType.SINGBOX,
                File(nativeDir, "libsingbox.so"),
                File(cacheDir, "singbox-extended"),
                ::logEngine,
                { code -> onCoreExit("sing-box extended", code) }
            ),
            aetherEngine = AetherEngineDriver(
                File(nativeDir, "libaether.so"),
                File(filesDir, "aether-run"),
                ::logEngine,
                { code -> onCoreExit("aether native", code) }
            )
        )
    }

    /**
     * A tile or widget start brings this service up without the app ever being
     * created, so the persistent log has to be attached from here as well.
     */
    /** DNS servers handed to Android for the current tunnel; tethered devices' DNS goes there too. */
    @Volatile
    private var activeVpnDnsServers: List<String> = emptyList()

    private val hotspotSharing by lazy {
        HotspotSharing(this, serviceScope, DEFAULT_IPV4_ADDRESS) {
            activeVpnDnsServers.firstOrNull { it.contains('.') } ?: INTERNAL_DNS_ADDRESS
        }
    }

    /**
     * Keeps Iranian destinations outside the tunnel. Iranian operators bill domestic traffic at
     * half price ("nim-baha") only when it really goes to an Iranian address; through the
     * tunnel it leaves the country and is billed in full, and many Iranian sites and banks
     * refuse foreign addresses. Carbon's own cores send everything through the tunnel, so the
     * routes are excluded here, for every engine (Android 13+, where excludeRoute exists).
     */
    private fun excludeIranianRoutes(builder: Builder) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (!getSharedPreferences(VpnStartIntentFactory.PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_IRAN_DIRECT, true)) return
        val prefixes = iranIpv4Prefixes
        var added = 0
        for (prefix in prefixes) {
            if (runCatching { builder.excludeRoute(prefix) }.isSuccess) added++
        }
        VpnLogBus.info("ROUTING", "Iranian sites go outside the tunnel ($added ranges, domestic billing)")
    }

    override fun onCreate() {
        super.onCreate()
        VpnLogBus.init(this)
        hotspotSharing.start()
        // A fresh service instance has no live tunnel, so a stored start time belongs to a
        // session that died without cleanup (process killed, app updated) and would make the
        // session clock count from hours ago.
        getSharedPreferences("lumen_prefs", MODE_PRIVATE).edit().remove("session_started_at").apply()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (intent == null) {
            startForegroundCompat(NotificationHelper.buildNotification(this, isConnected = false))
            stopForegroundCompat()
            stopSelf(startId)
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_START_VPN -> {
                val engineType = runCatching {
                    EngineType.valueOf(intent.getStringExtra(EXTRA_ENGINE_TYPE) ?: EngineType.SINGBOX.name)
                }.getOrDefault(EngineType.SINGBOX)
                val splitMode = runCatching {
                    SplitTunnelingMode.valueOf(
                        intent.getStringExtra(EXTRA_SPLIT_MODE) ?: SplitTunnelingMode.DISABLED.name
                    )
                }.getOrDefault(SplitTunnelingMode.DISABLED)
                startVpn(
                    StartParams(
                        engineType = engineType,
                        // Kept only for a PendingIntent built by an older install:
                        // the config travels as a path now, never as an extra.
                        configJson = intent.getStringExtra(EXTRA_CONFIG_JSON).orEmpty(),
                        configPath = intent.getStringExtra(EXTRA_CONFIG_PATH).orEmpty(),
                        mtu = intent.getIntExtra(EXTRA_MTU, DEFAULT_MTU).coerceIn(1280, 9000),
                        localSocksPort = intent.getIntExtra(EXTRA_LOCAL_SOCKS_PORT, LOCAL_SOCKS_PORT).coerceIn(1024, 65535),
                        proxyOnly = intent.getBooleanExtra(EXTRA_PROXY_ONLY, false),
                        dnsMode = intent.getStringExtra(EXTRA_DNS_MODE) ?: "automatic",
                        splitConfig = SplitTunnelingConfig(
                            splitMode,
                            (intent.getStringArrayListExtra(EXTRA_SPLIT_PACKAGES) ?: arrayListOf()).toSet()
                        ),
                        reconnectOnNetworkChange = intent.getBooleanExtra(
                            EXTRA_RECONNECT_ON_NETWORK_CHANGE,
                            true
                        ),
                        obfsType = intent.getStringExtra(EXTRA_OBFS_TYPE).orEmpty(),
                        obfsHost = intent.getStringExtra(EXTRA_OBFS_HOST).orEmpty(),
                        obfsPort = intent.getIntExtra(EXTRA_OBFS_PORT, 0)
                    ),
                    forceRestart = intent.getBooleanExtra(EXTRA_FORCE_RESTART, false)
                )
            }
            VpnService.SERVICE_INTERFACE -> {
                // System Always-On VPN start: load stored params from prefs so Always-On works cleanly.
                val stored = VpnStartIntentFactory.startParamsFromPrefs(this)
                if (VpnStartIntentFactory.hasUsableConfig(this)) {
                    val engineType = runCatching { EngineType.valueOf(stored.engineType) }
                        .getOrDefault(EngineType.SINGBOX)
                    val splitMode = runCatching { SplitTunnelingMode.valueOf(stored.splitMode) }
                        .getOrDefault(SplitTunnelingMode.DISABLED)
                    startVpn(
                        StartParams(
                            engineType = engineType,
                            configJson = "",
                            configPath = stored.configPath,
                            mtu = stored.mtu.coerceIn(1280, 9000),
                            localSocksPort = stored.localSocksPort.coerceIn(1024, 65535),
                            proxyOnly = stored.proxyOnly,
                            dnsMode = stored.dnsMode,
                            splitConfig = SplitTunnelingConfig(splitMode, stored.splitPackages),
                            reconnectOnNetworkChange = stored.reconnectOnNetworkChange,
                            obfsType = stored.obfsType,
                            obfsHost = stored.obfsHost,
                            obfsPort = stored.obfsPort
                        ),
                        forceRestart = false
                    )
                } else {
                    startForegroundCompat(NotificationHelper.buildNotification(this, isConnected = false))
                    stopForegroundCompat()
                    stopSelf(startId)
                }
            }
            ACTION_STOP_VPN -> {
                // Unconditionally claim foreground slot so overlapping startForegroundService(STOP)
                // never triggers ForegroundServiceDidNotStartInTimeException on Android 12-15.
                startForegroundCompat(NotificationHelper.buildNotification(this, isConnected = false))
                stopVpn()
            }
            else -> {
                startForegroundCompat(NotificationHelper.buildNotification(this, isConnected = false))
                stopForegroundCompat()
                stopSelf(startId)
            }
        }
        // Every start is explicit and carries the complete generated config.
        // Recreating this service without that intent can only create a stop/start loop.
        return START_NOT_STICKY
    }

    private fun startVpn(params: StartParams, forceRestart: Boolean = false) {
        // Every caller uses startForegroundService(), which arms a watchdog that
        // kills the process unless startForeground() runs before anything tears the
        // service down. Claim the slot before any branch that can return.
        NotificationHelper.invalidate()
        startForegroundCompat(
            if (_isRunning.value && !forceRestart) {
                NotificationHelper.buildNotification(this, isConnected = true)
            } else {
                NotificationHelper.buildConnectingNotification(this)
            }
        )
        reportNotificationVisibility()
        if (!forceRestart) {
            if (_isStarting.value) {
                VpnLogBus.warning("VPN", "Ignoring a duplicate start while a connection is already being established")
                return
            }
            if (_isRunning.value) {
                VpnLogBus.warning("VPN", "Ignoring a duplicate start while VPN is already connected")
                return
            }
        }
        val attemptStartId = lastStartId
        VpnLogBus.clearLastError()
        val requestedProfileSession = profileSession.incrementAndGet()
        val priorStartJob = startJob
        val priorStopJob = stopJob
        val priorRestartJob = restartJob
        val priorFoxyReloadJob = foxyReloadJob
        if (forceRestart) {
            priorFoxyReloadJob?.cancel()
            foxyReloadJob = null
            priorStartJob?.cancel()
            clearSessionState()
        }
        offlineDisconnectJob?.cancel()
        offlineDisconnectJob = null
        priorRestartJob?.cancel()
        restartJob = null
        _isStarting.value = true
        notifyWidgets()
        startJob = serviceScope.launch {
            val currentJob = coroutineContext[kotlinx.coroutines.Job]
            try {
                priorStartJob?.join()
                priorRestartJob?.join()
                priorFoxyReloadJob?.join()
                priorStopJob?.join()
                // An imported AUTO pool is hundreds of kilobytes, so the config is
                // never carried by the intent; reading it back is IO and belongs here.
                val resolved = if (params.configJson.isNotBlank()) {
                    params
                } else {
                    params.copy(
                        configJson = VpnConfigStore.read(this@LumenVpnService, params.configPath)
                    )
                }
                if (!VpnStartIntentFactory.isUsableConfig(resolved.configJson)) {
                    VpnLogBus.error("VPN", "Cannot start VPN: invalid or empty server configuration")
                    stopForegroundCompat()
                    // Duplicate starts are deliberately ignored while this coroutine
                    // owns the startup. Stop their newer service ids too on failure,
                    // otherwise Android keeps a dead foreground-service instance alive.
                    stopSelf(lastStartId)
                    return@launch
                }
                VpnLogBus.beginSession("sing-box extended")
                VpnLogBus.info(
                    "VPN",
                    "Start requested; MTU=${resolved.mtu}, split mode=${resolved.splitConfig.mode}"
                )
                protectedSession = org.json.JSONObject(resolved.configJson).optBoolean("_lumen_protected")
                profilePolicyJob?.cancel()
                profilePolicyJob = null
                val policy = org.json.JSONObject(resolved.configJson).optJSONObject(ProfilePolicyEnforcer.CONFIG_KEY)
                if (policy != null) ProfilePolicyEnforcer.check(this@LumenVpnService, policy)
                if (profileSession.get() != requestedProfileSession) return@launch
                activeParams = resolved
                bringUpRuntime(resolved)
                // Watch the default network only once the tunnel is actually up.
                if (resolved.reconnectOnNetworkChange || policy?.optBoolean("wifiOnly") == true || policy?.optBoolean("unmeteredOnly") == true) {
                    registerNetworkMonitor()
                } else {
                    VpnLogBus.info("VPN", "Reconnect on network change is disabled in settings")
                }
            } catch (cancelled: CancellationException) {
                VpnLogBus.info("VPN", "Connection attempt cancelled")
                if (profileSession.get() == requestedProfileSession) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        clearSessionState()
                        stopRuntime(closeInterface = true)
                        stopForegroundCompat()
                        stopSelf(lastStartId)
                    }
                }
                throw cancelled
            } catch (t: Throwable) {
                if (protectedSession) VpnLogBus.error("VPN", "Protected profile connection failed")
                else { Log.e(TAG, "Error starting VPN", t); VpnLogBus.error("VPN", "Connection failed", t) }
                if (profileSession.get() == requestedProfileSession) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        clearSessionState()
                        stopRuntime(closeInterface = true)
                        stopForegroundCompat()
                        stopSelf(lastStartId)
                    }
                }
            } finally {
                if (startJob === currentJob) {
                    _isStarting.value = false
                    startJob = null
                    notifyWidgets()
                }
            }
        }
    }

    /**
     * Android 14 rejects a startForeground() whose type is not one the manifest
     * declares, and kills the process for it. There is no VPN foreground service
     * type, so :core:vpn declares specialUse and that is what has to be passed.
     */
    private fun startForegroundCompat(notification: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    NotificationHelper.NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NotificationHelper.NOTIFICATION_ID, notification)
            }
            isForeground = true
        }.onFailure {
            VpnLogBus.error("VPN", "Could not enter the foreground: ${it.message}", it)
        }
    }

    private fun stopForegroundCompat() {
        isForeground = false
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
    }

    /**
     * With POST_NOTIFICATIONS denied on Android 13+ the tunnel comes up but its
     * notification never appears, which looks exactly like a broken connection.
     * Publish that instead of leaving it silent.
     */
    private fun reportNotificationVisibility() {
        val blocked = !NotificationHelper.notificationsEnabled(this)
        if (blocked && !_notificationsBlocked.value) {
            VpnLogBus.warning(
                "VPN",
                "Notifications are turned off for Carbon: the tunnel runs but its status " +
                    "notification stays hidden. Allow notifications in Android settings."
            )
        }
        _notificationsBlocked.value = blocked
    }

    /**
     * Starts the proxy core and, unless proxy-only mode is selected, the TUN/tun2socks bridge.
     * Used both for the initial connection and for re-establishing the runtime on a different
     * network.
     */
    private suspend fun bringUpRuntime(params: StartParams) = runtimeMutex.withLock {
        val policy = org.json.JSONObject(params.configJson).optJSONObject(ProfilePolicyEnforcer.CONFIG_KEY)
        if (policy != null) ProfilePolicyEnforcer.check(this@LumenVpnService, policy)
        bringUpRuntimeLocked(params)
        watchProfilePolicy(policy)
    }

    private suspend fun bringUpRuntimeLocked(params: StartParams) {
        val engineType = params.engineType
        val mtu = params.mtu
        val dnsMode = params.dnsMode
        val splitConfig = params.splitConfig
        // During an automatic underlay reconnect keep the old blocking TUN open
        // while core/hev are rebuilt. With no reader it drops traffic instead of
        // briefly leaking it outside the VPN.
        val blockingInterface = vpnInterface.takeIf { restartingForNetwork }
        stopRuntimeLocked(closeInterface = blockingInterface == null)
        // Capture the real path before Android publishes the replacement VPN.
        val connectivityManager = getSystemService(ConnectivityManager::class.java)
        check(NetworkAvailability.hasPhysicalInternet(connectivityManager)) {
            "No active internet connection. Turn on Wi-Fi or mobile data."
        }
        val underlay = connectivityManager?.let(::currentUnderlyingNetwork)
        val physicalDnsServers = currentNetworkDnsServers(underlay)
        val dnsPatch = ManagedDnsConfigPatcher.refreshSystemDns(
            params.configJson,
            physicalDnsServers
        )
        if (dnsPatch.changed) {
            VpnLogBus.info(
                "DNS",
                "Physical resolver refreshed for the current underlying network"
            )
        }
        val runtimeParams = params.copy(configJson = dnsPatch.json)
        startForegroundCompat(NotificationHelper.buildConnectingNotification(this))
        // obfs2/obfs3 "Use proxy": the local transport must listen before the core
        // dials its loopback detour.
        startObfsRelay(runtimeParams)
        foxyRuntimeBridge?.bindService(this) {
            (getSystemService(CONNECTIVITY_SERVICE) as? ConnectivityManager)?.let(::currentUnderlyingNetwork)
        }
        if (!params.proxyOnly) {
            enforcePrivateDnsPolicy(dnsMode)
        }
        // Foxy's relay (and, on filtered networks, the bridge first hop) can take tens of
        // seconds on a cold start. Doing it after establish() showed the system VPN key
        // while the app still said "connecting"; prepare it first so the TUN only goes up
        // when the core can start right away.
        preparedFoxyConfig = null
        if (runtimeParams.configJson.contains(com.lumen.core.config.builder.FoxyTunnelConfig.META_KEY)) {
            latestFoxySourceConfig = runtimeParams.configJson
            val prepared = foxyRuntimeBridge?.prepareRuntimeConfig(this@LumenVpnService, runtimeParams.configJson)
            if (prepared != null) preparedFoxyConfig = runtimeParams.configJson to prepared
        }

        if (!params.proxyOnly) {
            val builder = Builder()
                .setMtu(mtu)
                .addAddress(DEFAULT_IPV4_ADDRESS, DEFAULT_IPV4_PREFIX)
                .addAddress(DEFAULT_IPV6_ADDRESS, DEFAULT_IPV6_PREFIX)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .setSession(getString(R.string.lumen_service_name))
                .setBlocking(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // Inherit metered/unmetered state from the real network instead of
                // making every Lumen connection metered on Android 10+.
                builder.setMetered(false)
            }
            excludeIranianRoutes(builder)
            // Do not call setUnderlyingNetworks() here. The core process is excluded from
            // the VPN and follows Android's default physical network; it does not bind its
            // sockets with Network.bindSocket(). Android specifies null (the Builder
            // default) for this case. Pinning one Network here prevents a replacement
            // Wi-Fi/mobile network from becoming the usable default until the VPN stops.
            val vpnDnsServers = when {
                engineType == EngineType.CUSTOM || engineType == EngineType.AETHER ->
                    customEngineDnsServers(params.configJson)
                dnsMode.lowercase() in setOf("android", "system") ->
                    physicalDnsServers
                else ->
                    listOf(INTERNAL_DNS_ADDRESS)
            }
            vpnDnsServers.forEach(builder::addDnsServer)
            activeVpnDnsServers = vpnDnsServers
            // The core's outbound sockets must bypass this VPN to avoid a routing loop.
            // ALLOW_LIST caveats: our own package must never be allowed, and an
            // empty allow-list would make Android capture ALL apps.
            val effectiveSplit = SplitTunnelingManager.withoutOwnPackage(splitConfig, packageName)
            SplitTunnelingManager.requireSafeAllowList(effectiveSplit)
            val appliedSplit = SplitTunnelingManager.applySplitTunneling(builder, effectiveSplit)
            SplitTunnelingManager.requireSafeAllowList(effectiveSplit, appliedSplit)
            if (SplitTunnelingManager.requiresSelfDisallow(effectiveSplit.mode, appliedSplit)) {
                builder.addDisallowedApplication(packageName)
            }

            val pfd = checkNotNull(builder.establish()) { "Failed to establish VPN interface" }
            vpnInterface = pfd
            if (blockingInterface != null && blockingInterface !== pfd) {
                runCatching { blockingInterface.close() }
            }
            VpnLogBus.info("VPN", "TUN interface established")
        }

        // Establish our blocking TUN, including the own-package exclusion, before
        // any core opens upstream sockets. Otherwise an existing VPN can carry
        // the first OpenVPN handshake and then disappear when we replace it.
        VpnLogBus.info("CORE", "Starting proxy core")
        val localSocksPort = startCoreOnFreeLocalPort(runtimeParams)
        val socksCredentials = socksCredentialsOf(runtimeParams.configJson)
        activeSocksCredentials = socksCredentials
        val openVpnTag = openVpnStartupTag(runtimeParams.configJson)
        if (openVpnTag != null) awaitOpenVpnReady(openVpnTag)

        if (!params.proxyOnly) {
            val pfd = checkNotNull(vpnInterface) { "VPN interface was closed during core startup" }
            // Keep the TUN blocking while OpenVPN negotiates. Starting HEV first
            // sends every app's retries into an endpoint that cannot accept traffic
            // yet, obscuring the original handshake failure with readiness errors.

            // The shipped libhev-socks5-tunnel only knows misc.log-level / misc.log-file:
            // a top-level `log:` section parses but is dropped, so the level never applied.
            // With Socks5 authorization on, the core rejects an anonymous client, so
            // the tunnel has to present the very credentials that are in the config.
            val hevAuthLines = socksCredentials?.let { (user, password) ->
                val escapedUser = user.replace("'", "''")
                val escapedPassword = password.replace("'", "''")
                "  username: '$escapedUser'\n  password: '$escapedPassword'\n"
            }.orEmpty()
            val hevConfig = File(cacheDir, "hev-tunnel.yaml").apply {
                writeText(
                    """tunnel:
  mtu: $mtu
socks5:
  port: $localSocksPort
  address: 127.0.0.1
  udp: 'udp'
${hevAuthLines}misc:
  log-level: info
  log-file: stderr
  task-stack-size: 20480
  connect-timeout: 5000
  read-write-timeout: 60000
"""
                )
            }
            tunnelStarted.set(false)
            VpnLogBus.info("TUN2SOCKS", "Starting hev-socks5-tunnel on fd=${pfd.fd}")
            try {
                // Current upstream JNI reports pthread creation and exposes worker
                // liveness. The old void ABI made a dead native worker look Connected.
                check(TProxyService.TProxyStartService(hevConfig.absolutePath, pfd.fd)) {
                    "hev-socks5-tunnel could not create its native worker"
                }
                tunnelStarted.set(true)
            } catch (t: Throwable) {
                tunnelStarted.set(false)
                runCatching { TProxyService.TProxyStopService() }
                throw IllegalStateException("hev-socks5-tunnel failed to start", t)
            }
            var elapsedGraceMs = 0L
            delay(40L)
            elapsedGraceMs += 40L
            while (elapsedGraceMs < TUN_STARTUP_GRACE_MS && readHevTrafficCounters() == null) {
                if (!TProxyService.TProxyIsRunning()) break
                delay(25L)
                elapsedGraceMs += 25L
            }
            check(tunnelStarted.get()) { "hev-socks5-tunnel failed to start" }
            check(TProxyService.TProxyIsRunning()) {
                "hev-socks5-tunnel native worker exited during startup"
            }
            checkNotNull(readHevTrafficCounters()) {
                "hev-socks5-tunnel did not expose a valid runtime status"
            }
        }
        val activeDriver = engineManager.getDriver(params.engineType)
        check(activeDriver.isRunning) {
            "Proxy core stopped before the connection became ready: ${activeDriver.lastFatalLine}"
        }
        // OpenVPN and pre-handshook Foxy H2/H3 relays already verified their authenticated
        // upstream tunnel before reaching here; warm sing-box DoH in the background instead
        // of stalling UI readiness on an extra cold HTTP round-trip.
        val validateDataPath = xraySidecar != null || (
            openVpnTag == null && !foxyRelayVerified &&
                getSharedPreferences(VpnStartIntentFactory.PREFS_NAME, MODE_PRIVATE)
                    .getBoolean(PREF_VALIDATE_PROXY_DATA_PATH, true)
            )
        if (validateDataPath) {
            val attempts = if (params.engineType == EngineType.AETHER || params.engineType == EngineType.CUSTOM) {
                AETHER_PROXY_PROBE_ATTEMPTS
            } else {
                PROXY_PROBE_ATTEMPTS
            }
            verifyProxyDataPathWithRetries(localSocksPort, activeDriver, attempts)
            check(activeDriver.isRunning) {
                "Proxy core stopped after the connectivity check: ${activeDriver.lastFatalLine}"
            }
        }
        // Commit the underlay only after the replacement runtime is actually healthy.
        // Recording it before startup made a failed attempt look complete, so later
        // callbacks for the same Wi-Fi/mobile network were ignored.
        if (underlay != null) lastUnderlyingNetwork = underlay
        _activeProxySession.value = ActiveProxySession(localSocksPort, socksCredentials?.first,
            socksCredentials?.second, System.nanoTime())
        _isRunning.value = true
        ensureSessionStarted()
        startTrafficStats()
        startFoxyTokenRenewalLoop(runtimeParams)
        warmupJob?.cancel()
        if (!validateDataPath) {
            // Keep warm-up strictly limited to non-validated OpenVPN sessions.
            warmupJob = serviceScope.launch(Dispatchers.IO) {
                runCatching {
                    verifyProxyDataPathWithRetries(localSocksPort, activeDriver)
                }
            }
        } else {
            warmupJob = null
        }
        // The session start time and the connected title only exist now, so the
        // cached builder from the connecting stage has to go.
        NotificationHelper.invalidate()
        startForegroundCompat(NotificationHelper.buildNotification(this, isConnected = true))
        reportNotificationVisibility()
        notifyWidgets()
        observeEngineState()
        VpnLogBus.info(
            "VPN",
            if (params.proxyOnly) {
                "Connected (${engineType.name}) in proxy-only mode; local proxy is ready"
            } else {
                "Connected (${engineType.name}); traffic is handled by sing-box + tun2socks"
            }
        )
        Log.i(TAG, "VPN started with ${engineType.name}")
    }

    private fun currentNetworkDnsServers(preferredNetwork: Network? = null): List<String> {
        val manager = getSystemService(ConnectivityManager::class.java)
        val network = preferredNetwork
            ?: pendingUnderlyingNetwork?.takeIf { isUsableUnderlyingNetwork(manager, it) }
            ?: manager.activeNetwork?.takeIf { isUsableUnderlyingNetwork(manager, it) }
            ?: lastUnderlyingNetwork?.takeIf { isUsableUnderlyingNetwork(manager, it) }
        val addresses = network
            ?.let(manager::getLinkProperties)
            ?.dnsServers
            // Preserve `%wlan0`/`%rmnet...` on link-local IPv6 resolvers. Removing
            // the zone makes the same address unreachable on another interface.
            ?.mapNotNull { it.hostAddress }
            ?.distinct()
            .orEmpty()
        return addresses.ifEmpty { DEFAULT_DNS_SERVERS }
    }

    private fun enforcePrivateDnsPolicy(dnsMode: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
            dnsMode.lowercase() !in setOf("automatic", "secure")) return
        val manager = getSystemService(ConnectivityManager::class.java) ?: return
        val activeCaps = manager.activeNetwork?.let(manager::getNetworkCapabilities)
        val underlay = if (activeCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) == true) {
            manager.activeNetwork
        } else {
            currentUnderlyingNetwork(manager) ?: manager.activeNetwork
        }
        val strictHost = underlay
            ?.let(manager::getLinkProperties)
            ?.privateDnsServerName
            ?.trim()
            .orEmpty()
        check(strictHost.isEmpty()) {
            "Strict Private DNS ($strictHost) conflicts with managed VPN DNS. Select DNS Android or disable Private DNS."
        }
    }

    /**
     * Starts the core on a local SOCKS port that is genuinely free and returns it.
     *
     * The configured port stays the preferred one; it is only given up while the
     * previous session's core still holds it. Losing that race used to be fatal:
     * the core exits immediately with "bind: address already in use" and the app
     * then spent its whole readiness timeout waiting for a port nobody opened,
     * which is the slow, generic failure seen on reconnects and server switches.
     */
    private suspend fun startCoreOnFreeLocalPort(params: StartParams): Int {
        latestFoxySourceConfig = params.configJson
        val earlyPrepared = preparedFoxyConfig?.takeIf { it.first == params.configJson }?.second
        preparedFoxyConfig = null
        val preparedConfigJson = if (params.configJson.contains(com.lumen.core.config.builder.FoxyTunnelConfig.META_KEY)) {
            earlyPrepared ?: foxyRuntimeBridge?.prepareRuntimeConfig(this@LumenVpnService, params.configJson) ?: params.configJson
        } else {
            foxyRuntimeBridge?.stopRelay()
            params.configJson
        }
        val runtime = org.json.JSONObject(preparedConfigJson)
        protectedSession = runtime.optBoolean("_lumen_protected")
        foxyRelayVerified = runtime.optBoolean("_lumen_foxy_relay_ready")
        runtime.remove("_lumen_protected")
        runtime.remove("_lumen_foxy_relay_ready")
        runtime.remove(com.lumen.core.config.builder.FoxyTunnelConfig.META_KEY)
        runtime.remove(ProfilePolicyEnforcer.CONFIG_KEY)
        val claimedPorts = mutableSetOf<Int>()
        runtime.optJSONObject("_lumen_xray")?.let { sidecar ->
            // A persisted tile/widget config may hold ports used by another app now.
            val inbounds = sidecar.getJSONArray("inbounds")
            val replacements = mutableMapOf<Int, Int>()
            for (i in 0 until inbounds.length()) {
                val inbound = inbounds.getJSONObject(i)
                val original = inbound.getInt("port")
                val resolved = LocalSocksPort.resolve(original, claimedPorts)
                claimedPorts += resolved
                replacements[original] = resolved
                inbound.put("port", resolved)
            }
            val outbounds = runtime.optJSONArray("outbounds")
            if (outbounds != null) for (i in 0 until outbounds.length()) {
                val outbound = outbounds.getJSONObject(i)
                if (outbound.optString("type") == "socks" && outbound.optString("server") == "127.0.0.1") {
                    replacements[outbound.optInt("server_port")]?.let { outbound.put("server_port", it) }
                }
            }
            xraySidecar?.stop()
            val engine = ProcessEngine(EngineType.XRAY,
                File(applicationInfo.nativeLibraryDir, "libxray.so"), File(cacheDir, "xray-sidecar"),
                ::logEngine, { code -> onCoreExit("Xray", code) })
            xraySidecar = engine
            engine.start(sidecar.toString())
            VpnLogBus.info("CORE", "Xray sidecar started")
        }
        runtime.remove("_lumen_xray")
        val mainConfig = runtime.toString()

        var lastError: Throwable? = null
        repeat(CORE_START_ATTEMPTS) { attempt ->
            val attemptClaimed = claimedPorts.toMutableSet()
            val port = LocalSocksPort.resolve(params.localSocksPort, attemptClaimed)
            attemptClaimed += port
            if (port != params.localSocksPort) {
                VpnLogBus.warning(
                    "CORE",
                    "Local SOCKS port ${params.localSocksPort} is taken; using $port for this session"
                )
            }
            // The optional local HTTP inbound races for its port exactly like the
            // SOCKS one, and losing it kills the core just as dead:
            // `start inbound/http[http-in]: listen tcp 127.0.0.1:10809: bind:
            // address already in use`. Its port never reaches us as a parameter,
            // so take it from the config we are about to start.
            var configJson = LocalSocksPort.applyToConfig(mainConfig, port)
            LocalSocksPort.portOf(configJson, LocalSocksPort.HTTP_INBOUND_TAG)?.let { wanted ->
                val httpPort = LocalSocksPort.resolve(wanted, attemptClaimed)
                attemptClaimed += httpPort
                if (httpPort != wanted) {
                    VpnLogBus.warning(
                        "CORE",
                        "Local HTTP port $wanted is taken; using $httpPort for this session"
                    )
                    configJson = LocalSocksPort.applyToConfig(
                        configJson,
                        httpPort,
                        LocalSocksPort.HTTP_INBOUND_TAG
                    )
                }
            }
            // UDP-only Carbon protocols (MASQUE QUIC, WireGuard) never come up where UDP is
            // filtered, as on Irancell: the core keeps scanning and the user waited 45 s for an
            // error. Give UDP a short window, then carry the same WARP exit over TCP instead,
            // and go straight to TCP on this network for a while.
            // Carbon's own protocols run on the Aether driver, which reports itself as CUSTOM.
            val udpProtocol = if (params.engineType == EngineType.AETHER || params.engineType == EngineType.CUSTOM)
                aetherProtocolOf(configJson) else null
            val tcpSibling = udpProtocol?.let { UDP_TO_TCP_PROTOCOL[it] }
            val network = if (tcpSibling != null) physicalNetworkKey() else ""
            if (tcpSibling != null && isUdpBlocked(network)) {
                VpnLogBus.info("CORE", "UDP is blocked on this network; using $tcpSibling instead of $udpProtocol")
                configJson = withAetherProtocol(configJson, tcpSibling)
            }
            val result = runCatching {
                engineManager.startEngine(params.engineType, configJson, null)
                val state = engineManager.state.value
                check(state is EngineState.Running) {
                    (state as? EngineState.Error)?.message ?: "Engine failed to start"
                }
                if (tcpSibling != null && aetherProtocolOf(configJson) == udpProtocol) {
                    // The core opens its local port while it is still scanning, so an open port
                    // proves nothing: only a request that comes back through it does.
                    val udpUp = runCatching {
                        val deadline = System.currentTimeMillis() + UDP_PROTOCOL_WAIT_MS
                        waitForLocalSocks(port, params.engineType, configJson, maxWaitMs = UDP_PROTOCOL_WAIT_MS)
                        awaitDataPath(port, deadline)
                    }.isSuccess
                    if (udpUp) {
                        rememberUdpPath(network, blocked = false)
                    } else {
                        VpnLogBus.warning("CORE", "$udpProtocol found no UDP path in ${UDP_PROTOCOL_WAIT_MS / 1000} s; " +
                            "switching to $tcpSibling (TCP) with the same exit")
                        rememberUdpPath(network, blocked = true)
                        runCatching { engineManager.stopEngine() }
                        configJson = withAetherProtocol(configJson, tcpSibling)
                        engineManager.startEngine(params.engineType, configJson, null)
                        val restarted = engineManager.state.value
                        check(restarted is EngineState.Running) {
                            (restarted as? EngineState.Error)?.message ?: "Engine failed to start"
                        }
                        waitForLocalSocks(port, params.engineType, configJson)
                    }
                } else {
                    waitForLocalSocks(port, params.engineType, configJson)
                }
            }
            if (result.isSuccess) return port
            lastError = result.exceptionOrNull()
            if (!ProcessEngine.isAddressInUse(lastError?.message) ||
                attempt == CORE_START_ATTEMPTS - 1
            ) {
                throw lastError ?: IllegalStateException("Proxy core failed to start")
            }
            VpnLogBus.warning("CORE", "A local inbound port was still in use; retrying")
            runCatching { engineManager.stopEngine() }
            delay(CORE_START_RETRY_DELAY_MS)
        }
        throw lastError ?: IllegalStateException("Proxy core failed to start")
    }

    /** Returns once a probe request comes back through the local proxy, or throws at [deadline]. */
    private suspend fun awaitDataPath(localSocksPort: Int, deadline: Long) {
        val targets = proxyProbeTargets()
        var lastError: Throwable? = null
        while (System.currentTimeMillis() < deadline) {
            for (target in targets) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val result = runCatching { verifyProxyDataPath(localSocksPort, target) }
                if (result.isSuccess) return
                lastError = result.exceptionOrNull()
                if (lastError is CancellationException) throw lastError
                if (System.currentTimeMillis() >= deadline) break
            }
            delay(800)
        }
        throw lastError ?: IllegalStateException("No data path before the deadline")
    }

    private fun aetherProtocolOf(configJson: String): String? =
        runCatching { org.json.JSONObject(configJson).optString("protocol").lowercase().trim() }
            .getOrNull()?.takeIf { it.isNotEmpty() }

    private fun withAetherProtocol(configJson: String, protocol: String): String =
        runCatching { org.json.JSONObject(configJson).put("protocol", protocol).toString() }.getOrDefault(configJson)

    /** The operator (cell:MCC-MNC) or Wi-Fi under the VPN; UDP filtering differs per ISP. */
    private fun physicalNetworkKey(): String = runCatching {
        val cm = getSystemService(android.net.ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        val caps = cm.allNetworks.mapNotNull { cm.getNetworkCapabilities(it) }
            .filter { !it.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) }
        when {
            caps.any { it.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) } -> "wifi"
            else -> "cell:" + (getSystemService(android.telephony.TelephonyManager::class.java)?.networkOperator.orEmpty())
        }
    }.getOrDefault("unknown")

    private val udpPathPrefs by lazy { getSharedPreferences("lumen_udp_paths", MODE_PRIVATE) }

    private fun isUdpBlocked(network: String): Boolean {
        val at = udpPathPrefs.getLong(network, 0L)
        return at > 0L && System.currentTimeMillis() - at < UDP_BLOCKED_TTL_MS
    }

    private fun rememberUdpPath(network: String, blocked: Boolean) {
        val editor = udpPathPrefs.edit()
        if (blocked) editor.putLong(network, System.currentTimeMillis()) else editor.remove(network)
        editor.apply()
    }

    private suspend fun waitForLocalSocks(
        localSocksPort: Int,
        engineType: EngineType = EngineType.SINGBOX,
        configJson: String = "",
        maxWaitMs: Long? = null,
    ) {
        val driver = engineManager.getDriver(engineType)
        val isCustom = engineType == EngineType.CUSTOM || engineType == EngineType.AETHER

        val maxAttempts = maxWaitMs?.let { (it / 500L).toInt().coerceAtLeast(1) }
            ?: if (isCustom) 90 else SOCKS_READY_ATTEMPTS
        for (attempt in 0 until maxAttempts) {
            val ready = runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("127.0.0.1", localSocksPort), 350)
                    true
                }
            }.getOrDefault(false)
            if (ready) {
                VpnLogBus.info("CORE", "Local SOCKS5 ready on 127.0.0.1:$localSocksPort")
                return
            }

            if (!driver.isRunning) error(coreExitReason(engineType))
            if (isCustom && attempt % 4 == 0) VpnLogBus.info("CORE", "Connecting encrypted tunnel (${(attempt + 1) * 500}ms)…")
            val pollDelayMs = when {
                isCustom -> 500L
                attempt < 16 -> 25L
                else -> 150L
            }
            delay(pollDelayMs)
        }
        error("Proxy core did not establish tunnel on 127.0.0.1:$localSocksPort within timeout")
    }

    /**
     * The credentials the core's socks inbound expects, or null when Socks5
     * authorization is off. Reading them back from the config keeps the tunnel and
     * the probe in step with whatever the builder actually emitted.
     */
    private fun socksCredentialsOf(configJson: String): Pair<String, String>? {
        return try {
            val inbounds = org.json.JSONObject(configJson).optJSONArray("inbounds")
                ?: return null
            for (index in 0 until inbounds.length()) {
                val inbound = inbounds.optJSONObject(index) ?: continue
                if (inbound.optString("type") != "socks") continue
                val user = inbound.optJSONArray("users")?.optJSONObject(0) ?: continue
                val username = user.optString("username")
                if (username.isNotEmpty()) return username to user.optString("password")
            }
            null
        } catch (t: Throwable) {
            null
        }
    }

    /** The core's own last word; a bare exit code tells the user nothing. */
    private fun coreExitReason(engineType: EngineType = EngineType.SINGBOX): String {
        val fatal = engineManager.getDriver(engineType).lastFatalLine
        return if (fatal.isBlank()) {
            "core exited during startup"
        } else {
            "core exited during startup: $fatal"
        }
    }

    /**
     * A running process and an open local SOCKS port do not prove that traffic reaches the server.
     * Complete a real SOCKS5 CONNECT through the selected core before reporting Connected.
     */
    private suspend fun verifyProxyDataPath(localSocksPort: Int, target: ProxyProbeTarget) {
        VpnLogBus.info(
            "VPN",
            "Verifying proxy data path via SOCKS5 → ${target.authority}"
        )
        val socket = Socket()
        val cancelHandle = kotlinx.coroutines.currentCoroutineContext()[Job]?.invokeOnCompletion {
            runCatching { socket.close() }
        }
        try {
            socket.use { sock ->
                sock.soTimeout = PROXY_PROBE_TIMEOUT_MS
                sock.connect(InetSocketAddress("127.0.0.1", localSocksPort), PROXY_PROBE_TIMEOUT_MS)
                val output = sock.getOutputStream()
                val input = sock.getInputStream()

                // Offer both methods: the inbound only accepts username/password once
                // Socks5 authorization is on, and only "no auth" while it is off.
                val credentials = activeSocksCredentials
                if (credentials == null) {
                    output.write(byteArrayOf(0x05, 0x01, 0x00))
                } else {
                    output.write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
                }
                output.flush()
                val greeting = input.readExactly(2)
                check(greeting[0].toInt() == 0x05) { "SOCKS5 authentication was rejected" }
                when (greeting[1].toInt() and 0xff) {
                    0x00 -> Unit
                    0x02 -> {
                        val (username, password) = checkNotNull(credentials) {
                            "Local proxy asked for credentials that are not configured"
                        }
                        val userBytes = username.toByteArray(Charsets.UTF_8)
                        val passwordBytes = password.toByteArray(Charsets.UTF_8)
                        check(userBytes.size in 1..255 && passwordBytes.size in 0..255) {
                            "Socks5 credentials do not fit the SOCKS5 handshake"
                        }
                        output.write(byteArrayOf(0x01, userBytes.size.toByte()))
                        output.write(userBytes)
                        output.write(byteArrayOf(passwordBytes.size.toByte()))
                        output.write(passwordBytes)
                        output.flush()
                        val authReply = input.readExactly(2)
                        check(authReply[1].toInt() == 0x00) {
                            "Local proxy rejected the Socks5 login"
                        }
                    }
                    else -> error("SOCKS5 authentication was rejected")
                }

                val hostBytes = target.host.toByteArray(Charsets.US_ASCII)
                check(hostBytes.size in 1..255) { "Invalid proxy probe host" }
                output.write(byteArrayOf(0x05, 0x01, 0x00, 0x03, hostBytes.size.toByte()))
                output.write(hostBytes)
                output.write(byteArrayOf((target.port ushr 8).toByte(), target.port.toByte()))
                output.flush()
                val reply = input.readExactly(4)
                check(reply[0].toInt() == 0x05 && reply[1].toInt() == 0x00) {
                    "Proxy CONNECT failed (SOCKS reply ${reply[1].toInt() and 0xff})"
                }
                val addressLength = when (reply[3].toInt() and 0xff) {
                    0x01 -> 4
                    0x04 -> 16
                    0x03 -> input.readExactly(1)[0].toInt() and 0xff
                    else -> error("Proxy returned an invalid SOCKS address type")
                }
                input.readExactly(addressLength + 2)

                // A successful SOCKS CONNECT only proves that the remote TCP socket
                // opened. Complete HTTP(S) and read a status so AUTO cannot be shown
                // as connected while its selected member drops all application data.
                if (target.tls) {
                    val tls = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                        .createSocket(sock, target.host, target.port, false) as SSLSocket
                    tls.use { ssl ->
                        ssl.soTimeout = PROXY_PROBE_TIMEOUT_MS
                        ssl.sslParameters = ssl.sslParameters.apply {
                            endpointIdentificationAlgorithm = "HTTPS"
                        }
                        ssl.startHandshake()
                        verifyHttpResponse(target, ssl.inputStream, ssl.outputStream)
                    }
                } else {
                    verifyHttpResponse(target, input, output)
                }
            }
        } finally {
            cancelHandle?.dispose()
        }
        VpnLogBus.info("VPN", "Proxy HTTP data path verified via ${target.authority}")
    }

    private fun readAsciiLineBounded(input: InputStream, maxBytes: Int = 4096): String {
        val sb = StringBuilder(64)
        var count = 0
        while (count < maxBytes) {
            val b = input.read()
            if (b < 0 || b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
            count++
        }
        return sb.toString()
    }

    private fun verifyHttpResponse(
        target: ProxyProbeTarget,
        input: InputStream,
        output: OutputStream
    ) {
        output.write(
            (
                "GET ${target.requestTarget} HTTP/1.1\r\n" +
                    "Host: ${target.authority}\r\n" +
                    "User-Agent: Carbon-Android\r\n" +
                    "Connection: close\r\n\r\n"
                ).toByteArray(Charsets.US_ASCII)
        )
        output.flush()
        val statusLine = readAsciiLineBounded(input)
        val status = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: 0
        // Authentication/region errors still prove that bytes crossed the selected
        // proxy. Only a missing/invalid HTTP response means the path is dead.
        check(status in 200..499) {
            "Proxy HTTP probe failed (${statusLine.ifBlank { "no HTTP response" }})"
        }
    }

    private fun proxyProbeTargets(): List<ProxyProbeTarget> {
        val configured = getSharedPreferences(VpnStartIntentFactory.PREFS_NAME, MODE_PRIVATE)
            .getString(PREF_PING_URL, null)
            .orEmpty()
        return (listOf(configured) + DEFAULT_PROXY_PROBE_URLS)
            .mapNotNull(ProxyProbeTarget::parse)
            .distinct()
    }

    private fun InputStream.readExactly(count: Int): ByteArray {
        val bytes = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = read(bytes, offset, count - offset)
            check(read >= 0) { "Unexpected end of SOCKS5 response" }
            offset += read
        }
        return bytes
    }

    /** Wait for native authentication and data-channel readiness, independent of probe sites. */
    private suspend fun awaitOpenVpnReady(tag: String) {
        awaitOpenVpnDataChannel(engineManager.singboxEngine, tag)
        VpnLogBus.info("VPN", "OpenVPN authenticated data channel is ready")
    }

    private suspend fun verifyProxyDataPathWithRetries(
        localSocksPort: Int,
        driver: IEngineDriver = engineManager.singboxEngine,
        attempts: Int = PROXY_PROBE_ATTEMPTS
    ) {
        var lastError: Throwable? = null
        val targets = proxyProbeTargets()
        check(targets.isNotEmpty()) { "No valid HTTP proxy probe URL is configured" }
        val connectivityManager = getSystemService(ConnectivityManager::class.java)
        repeat(attempts) { attempt ->
            check(NetworkAvailability.hasPhysicalInternet(connectivityManager)) {
                "Physical internet connection unavailable during connectivity check"
            }
            for (target in targets) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                check(driver.isRunning) { "Proxy core stopped during the connectivity check" }
                val result = runCatching { verifyProxyDataPath(localSocksPort, target) }
                if (result.isSuccess) return
                val err = result.exceptionOrNull()
                if (err is CancellationException) throw err
                lastError = err
                // The selected standalone endpoint is terminal: no amount of
                // HTTP retries can repair rejected credentials/certificates.
                // Do not apply this to an unused member of an AUTO pool.
                val endpointFailure = driver.endpointFailure
                if (endpointFailure.contains("endpoint/openvpn-client[proxy]:")) {
                    throw IllegalStateException(endpointFailure, lastError)
                }
                VpnLogBus.warning(
                    "VPN",
                    "Proxy probe via ${target.authority} failed: ${if (protectedSession) "Protected profile unavailable" else lastError?.message}"
                )
            }
            VpnLogBus.warning(
                "VPN",
                "Proxy data-path attempt ${attempt + 1}/$attempts failed"
            )
            if (attempt + 1 < attempts) delay(PROXY_PROBE_RETRY_DELAY_MS)
        }
        throw lastError ?: IllegalStateException("Proxy data path could not be verified")
    }

    /**
     * The proxy core binds its outbound sockets to the network it started on. After a
     * Wi-Fi <-> mobile switch those sockets are dead and UDP based transports (AWG,
     * WireGuard) stop passing traffic without reporting any error, so the runtime is
     * rebuilt on the new network instead.
     */
    private fun registerNetworkMonitor() {
        if (networkCallback != null) return
        val manager = getSystemService(ConnectivityManager::class.java) ?: return
        lastUnderlyingNetwork = lastUnderlyingNetwork ?: manager.activeNetwork?.takeIf {
            isUsableUnderlyingNetwork(manager, it)
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                offlineDisconnectJob?.cancel()
                checkProfileAfterNetworkChange()
                onDefaultNetworkMayHaveChanged(network)
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                checkProfileAfterNetworkChange()
                if (UnderlyingNetworkPolicy.isReady(
                        hasInternet = capabilities.hasCapability(
                            NetworkCapabilities.NET_CAPABILITY_INTERNET
                        ),
                        isValidated = capabilities.hasCapability(
                            NetworkCapabilities.NET_CAPABILITY_VALIDATED
                        ),
                        isVpn = !capabilities.hasCapability(
                            NetworkCapabilities.NET_CAPABILITY_NOT_VPN
                        )
                    )
                ) {
                    offlineDisconnectJob?.cancel()
                    onDefaultNetworkMayHaveChanged(network)
                }
            }

            override fun onLost(network: Network) {
                checkProfileAfterNetworkChange()
                if (network == pendingUnderlyingNetwork) pendingUnderlyingNetwork = null
                if (network == lastUnderlyingNetwork) {
                    lastUnderlyingNetwork = null
                    VpnLogBus.info("VPN", "Default network lost; waiting for a new one")
                    scheduleOfflineCheckIfDisconnected()
                    onDefaultNetworkMayHaveChanged()
                } else {
                    scheduleOfflineCheckIfDisconnected()
                }
            }
        }
        // Observe validated physical networks independently of the VPN network.
        // currentUnderlyingNetwork() still prefers Android's active default, so a
        // concurrently available cellular fallback cannot steal an active Wi-Fi path.
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        runCatching { manager.registerNetworkCallback(request, callback) }
            .onSuccess { networkCallback = callback }
            .onFailure { VpnLogBus.warning("VPN", "Network monitor unavailable: ${it.message}") }
    }

    private fun unregisterNetworkMonitor() {
        val manager = getSystemService(ConnectivityManager::class.java)
        networkCallback?.let { callback -> runCatching { manager?.unregisterNetworkCallback(callback) } }
        networkCallback = null
        offlineDisconnectJob?.cancel()
        offlineDisconnectJob = null
        lastUnderlyingNetwork = null
        pendingUnderlyingNetwork = null
        networkRestartPending = false
    }

    private fun scheduleOfflineCheckIfDisconnected() {
        offlineDisconnectJob?.cancel()
        offlineDisconnectJob = serviceScope.launch {
            delay(NETWORK_SETTLE_DELAY_MS + NETWORK_RESOLVE_RETRY_DELAY_MS * NETWORK_RESOLVE_ATTEMPTS)
            val manager = getSystemService(ConnectivityManager::class.java) ?: return@launch
            if (!NetworkAvailability.hasPhysicalInternet(manager) && (_isRunning.value || _isStarting.value)) {
                disconnectDueToOffline()
            }
        }
    }

    private suspend fun disconnectDueToOffline() {
        VpnLogBus.warning("VPN", "Wi-Fi and mobile data are off; disconnecting VPN")
        activeParams = null
        unregisterNetworkMonitor()
        clearSessionState()
        stopRuntime(closeInterface = true)
        kotlinx.coroutines.withContext(Dispatchers.Main.immediate) {
            stopForegroundCompat()
            stopSelf(lastStartId)
        }
    }

    /**
     * Returns the physical network used by the app process, never the VPN network
     * created by this service.
     */
    private fun isUsableUnderlyingNetwork(
        manager: ConnectivityManager,
        network: Network
    ): Boolean {
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return UnderlyingNetworkPolicy.isReady(
            hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            isValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            isVpn = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        )
    }

    @Suppress("DEPRECATION")
    private fun currentUnderlyingNetwork(
        manager: ConnectivityManager
    ): Network? {
        val active = manager.activeNetwork?.takeIf { isUsableUnderlyingNetwork(manager, it) }
        val previous = lastUnderlyingNetwork?.takeIf { isUsableUnderlyingNetwork(manager, it) }
        val pending = pendingUnderlyingNetwork?.takeIf { candidate ->
            isUsableUnderlyingNetwork(manager, candidate) && (
                previous == null ||
                    networkTransportRank(manager, candidate) > networkTransportRank(manager, previous)
                )
        }
        return UnderlyingNetworkPolicy.select(
            active = active,
            pending = pending,
            previous = previous
        ) {
            isUsableUnderlyingNetwork(manager, it)
        } ?: manager.allNetworks
            .filter { isUsableUnderlyingNetwork(manager, it) }
            .maxByOrNull { networkTransportRank(manager, it) }
    }

    private fun networkTransportRank(manager: ConnectivityManager, network: Network): Int {
        val caps = manager.getNetworkCapabilities(network) ?: return 0
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 4
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 3
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> 2
            else -> 1
        }
    }

    private fun onDefaultNetworkMayHaveChanged(candidate: Network? = null) {
        if (activeParams?.reconnectOnNetworkChange != true) return
        if (candidate != null) {
            if (!restartingForNetwork && candidate == lastUnderlyingNetwork) {
                pendingUnderlyingNetwork = null
                return
            }
            val manager: ConnectivityManager? = getSystemService(ConnectivityManager::class.java)
            val previous = lastUnderlyingNetwork
            if (manager != null && previous != null) {
                val activeIsVpn = manager.activeNetwork?.let {
                    manager.getNetworkCapabilities(it)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) != true
                } == true
                if (activeIsVpn &&
                    isUsableUnderlyingNetwork(manager, previous) &&
                    networkTransportRank(manager, candidate) <= networkTransportRank(manager, previous)
                ) {
                    // Ignore standby cellular/secondary callbacks while the current primary underlay stays ready.
                    return
                }
            }
            pendingUnderlyingNetwork = candidate
        }
        if (restartingForNetwork) {
            networkRestartPending = true
            return
        }
        // Capabilities can change several times during one handover. Keep the first
        // settle timer and only replace its candidate; cancelling/restarting the delay
        // on every callback could postpone the reconnect indefinitely.
        if (restartJob?.isActive == true) return
        restartJob = serviceScope.launch {
            try {
                // Multiple onAvailable/onCapabilitiesChanged callbacks describe one
                // transition. Debounce them before deciding whether the route changed.
                delay(NETWORK_SETTLE_DELAY_MS)
                val manager = getSystemService(ConnectivityManager::class.java) ?: return@launch
                // Some devices publish onLost before the replacement default network is
                // queryable. Wait briefly instead of dropping the only reconnect request.
                var network: Network? = null
                for (attempt in 0 until NETWORK_RESOLVE_ATTEMPTS) {
                    network = currentUnderlyingNetwork(manager)
                    if (network != null) break
                    delay(NETWORK_RESOLVE_RETRY_DELAY_MS * (attempt + 1))
                }
                val target = network ?: run {
                    if (!NetworkAvailability.hasPhysicalInternet(manager)) {
                        disconnectDueToOffline()
                    } else {
                        VpnLogBus.warning("VPN", "No usable underlying network after handover")
                    }
                    return@launch
                }
                if (target == lastUnderlyingNetwork) {
                    // A passive NetworkRequest also reports validated standby
                    // transports. If Android still considers the previous network
                    // active, this candidate was not a handover and must not cause a
                    // self-rescheduling reconnect loop.
                    pendingUnderlyingNetwork = null
                    return@launch
                }
                val params = activeParams ?: return@launch
                VpnLogBus.info("VPN", "Underlying network changed; re-establishing the tunnel once")
                restartingForNetwork = true
                _isStarting.value = true
                _isRunning.value = false
                notifyWidgets()
                var lastError: Throwable? = null
                repeat(NETWORK_RESTART_ATTEMPTS) { attempt ->
                    coroutineContext.ensureActive()
                    // bringUpRuntime reads this before Android publishes the new VPN.
                    pendingUnderlyingNetwork = target
                    val result = runCatching { bringUpRuntime(params) }
                    if (result.isSuccess) {
                        if (pendingUnderlyingNetwork == target) pendingUnderlyingNetwork = null
                        VpnLogBus.info("VPN", "Tunnel restored on the new network")
                        return@launch
                    }
                    val err = result.exceptionOrNull()
                    if (err is CancellationException) throw err
                    lastError = err
                    VpnLogBus.warning(
                        "VPN",
                        "Reconnect ${attempt + 1}/$NETWORK_RESTART_ATTEMPTS failed: ${if (protectedSession) "Protected profile unavailable" else lastError?.message}"
                    )
                    delay(NETWORK_RESTART_RETRY_DELAY_MS * (attempt + 1))
                }
                VpnLogBus.error(
                    "VPN",
                    "Could not restore the tunnel after the network changed: ${if (protectedSession) "Protected profile unavailable" else lastError?.message}"
                )
                activeParams = null
                unregisterNetworkMonitor()
                clearSessionState()
                stopRuntime(closeInterface = true)
                stopForegroundCompat()
                stopSelf(lastStartId)
            } finally {
                restartingForNetwork = false
                if (startJob?.isActive != true) {
                    _isStarting.value = false
                }
                val shouldRecheck = networkRestartPending ||
                    (pendingUnderlyingNetwork != null &&
                        pendingUnderlyingNetwork != lastUnderlyingNetwork)
                networkRestartPending = false
                if (restartJob === coroutineContext[Job]) {
                    restartJob = null
                }
                // A newer candidate may arrive while the settle job is active but before
                // runtime teardown begins. It updates pendingUnderlyingNetwork without
                // setting networkRestartPending, so compare both pieces of state.
                if (shouldRecheck && activeParams != null && startJob?.isActive != true) {
                    onDefaultNetworkMayHaveChanged(pendingUnderlyingNetwork)
                }
            }
        }
    }

    private fun scheduleUnexpectedTeardown() {
        val stopId = lastStartId
        val priorStop = stopJob
        stopJob = serviceScope.launch {
            priorStop?.join()
            if (lastStartId != stopId || _isStarting.value) return@launch
            stopRuntime(closeInterface = true)
            if (lastStartId == stopId && !_isRunning.value && !_isStarting.value) {
                stopForegroundCompat()
                NotificationHelper.cancel(this@LumenVpnService)
                stopSelf(stopId)
            }
        }
    }

    private fun onCoreExit(name: String, code: Int) {
        // ProcessEngine clears its active process before every planned stop, so
        // this callback is unexpected even during a reconnect. While setup is
        // still synchronous, let bringUpRuntime surface/ retry the same failure.
        if (_isStarting.value && !_isRunning.value) {
            VpnLogBus.error("CORE", "$name stopped during connection setup (exit code $code)")
            return
        }
        if (!_isRunning.value && vpnInterface == null) {
            return
        }
        VpnLogBus.error("CORE", "$name stopped unexpectedly (exit code $code)")
        _isRunning.value = false
        activeParams = null
        unregisterNetworkMonitor()
        clearSessionState()
        scheduleUnexpectedTeardown()
    }

    private fun onTunnelFailure(message: String) {
        if (!_isRunning.value && vpnInterface == null) return
        VpnLogBus.error("TUN2SOCKS", message)
        _isRunning.value = false
        activeParams = null
        unregisterNetworkMonitor()
        clearSessionState()
        scheduleUnexpectedTeardown()
    }

    private fun observeEngineState() {
        stateJob?.cancel()
        stateJob = serviceScope.launch {
            engineManager.state.collect { state ->
                when (state) {
                    // The notification is driven by the traffic tick, not by this
                    // flow: a StateFlow only emits on change, so with the speed
                    // readout off nothing ever re-rendered and a toggled setting
                    // never reached the shade. Cancelling it here was worse still —
                    // cancel() is a no-op on a foreground service notification, so
                    // "show notification = off" just froze it instead.
                    is EngineState.Running -> Unit
                    is EngineState.Error -> {
                        if (protectedSession) VpnLogBus.error("CORE", "Protected profile core error")
                        else { Log.e(TAG, "Engine error: ${state.message}"); VpnLogBus.error("CORE", state.message) }
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun ensureSessionStarted() {
        val prefs = getSharedPreferences("lumen_prefs", MODE_PRIVATE)
        if (prefs.getLong("session_started_at", 0L) <= 0L) {
            prefs.edit().putLong("session_started_at", System.currentTimeMillis()).apply()
            sessionUploaded.set(0L)
            sessionDownloaded.set(0L)
        }
    }

    private fun clearSessionState() {
        getSharedPreferences("lumen_prefs", MODE_PRIVATE)
            .edit()
            .remove("session_started_at")
            .apply()
        sessionUploaded.set(0L)
        sessionDownloaded.set(0L)
        _trafficStats.value = TrafficStats()
    }

    private fun readHevTrafficCounters(): TrafficCounters? =
        runCatching { countersFromHev(TProxyService.TProxyGetStats()) }
            .onFailure {
                VpnLogBus.warning("TUN2SOCKS", "Could not read native tunnel state: ${it.message}")
            }
            .getOrNull()

    private fun readUidTrafficCounters(uid: Int): TrafficCounters {
        val rx = AndroidTrafficStats.getUidRxBytes(uid).coerceAtLeast(0L)
        val tx = AndroidTrafficStats.getUidTxBytes(uid).coerceAtLeast(0L)
        return TrafficCounters(
            source = TrafficCounterSource.APP_UID,
            uploaded = tx,
            downloaded = rx
        )
    }

    /**
     * Read the actual TUN counters exported by bundled hev. Proxy-only mode has no
     * TUN, so it falls back to Android UID counters for the local proxy process.
     * UID counters include subscription/telemetry traffic and therefore are not the
     * primary speed source for a regular VPN session.
     */
    private fun startTrafficStats() {
        trafficStatsJob?.cancel()
        trafficStatsJob = serviceScope.launch {
            val power = getSystemService(android.os.PowerManager::class.java)
            val statsPreferences = getSharedPreferences(VpnStartIntentFactory.PREFS_NAME, MODE_PRIVATE)
            val uid = Process.myUid()
            val proxyOnly = activeParams?.proxyOnly == true
            var previous = if (proxyOnly) {
                readUidTrafficCounters(uid)
            } else {
                readHevTrafficCounters() ?: readUidTrafficCounters(uid)
            }
            var previousTime = SystemClock.elapsedRealtimeNanos()
            var nativeReadFailures = 0
            while (true) {
                delay(trafficPollingIntervalMs(
                    uiVisible = uiVisible,
                    interactive = power?.isInteractive != false,
                    showNotificationSpeed = statsPreferences.getBoolean(NotificationHelper.PREF_SPEED_STATS, true) &&
                        statsPreferences.getBoolean(NotificationHelper.PREF_SHOW_NOTIFICATION, true) &&
                        statsPreferences.getBoolean(NotificationHelper.PREF_SHOW_SPEED, true)
                ))
                val nativeRunning = if (proxyOnly) {
                    true
                } else {
                    runCatching { TProxyService.TProxyIsRunning() }
                        .onFailure {
                            VpnLogBus.warning(
                                "TUN2SOCKS",
                                "Could not read native worker state: ${it.message}"
                            )
                        }
                        .getOrDefault(false)
                }
                if (tunnelStarted.get() && !nativeRunning) {
                    onTunnelFailure("hev-socks5-tunnel native worker exited")
                    return@launch
                }
                val now = SystemClock.elapsedRealtimeNanos()
                val nativeCounters = if (proxyOnly) null else readHevTrafficCounters()
                if (nativeCounters == null && tunnelStarted.get()) {
                    nativeReadFailures++
                    if (nativeReadFailures >= MAX_NATIVE_STATS_FAILURES) {
                        onTunnelFailure("hev-socks5-tunnel stopped responding")
                        return@launch
                    }
                    // Transient read miss: keep `previous` intact so the next healthy tick
                    // accounts for all bytes instead of dropping two intervals across source swaps.
                    continue
                } else {
                    nativeReadFailures = 0
                }
                if (!_isRunning.value) break
                val current = nativeCounters ?: readUidTrafficCounters(uid)
                val rate = trafficRate(previous, current, now - previousTime)
                previous = current
                previousTime = now
                // Totals are runtime state, not a display option. Keep counting
                // while the speed cards/notification are disabled.
                val totalUp = sessionUploaded.addAndGet(rate.uploadedDelta)
                val totalDown = sessionDownloaded.addAndGet(rate.downloadedDelta)

                val enabled = getSharedPreferences(VpnStartIntentFactory.PREFS_NAME, MODE_PRIVATE)
                    .getBoolean(NotificationHelper.PREF_SPEED_STATS, true)
                val stats = if (enabled) {
                    TrafficStats(
                        uploadSpeed = rate.uploadBytesPerSecond,
                        downloadSpeed = rate.downloadBytesPerSecond,
                        totalUploaded = totalUp,
                        totalDownloaded = totalDown
                    )
                } else {
                    TrafficStats(
                        totalUploaded = totalUp,
                        totalDownloaded = totalDown
                    )
                }
                if (!_isRunning.value) break
                _trafficStats.value = stats
                engineManager.updateTrafficStats(stats)
                // The only steady clock the notification has. updateNotification
                // re-posts solely when the rendered result changed, so this both
                // keeps the speeds current and lets a setting toggled in the app
                // take effect within a second without any churn in between.
                if (_isRunning.value) {
                    NotificationHelper.updateNotification(this@LumenVpnService, stats, true)
                }
            }
        }
    }

    private fun stopVpn() {
        profileSession.incrementAndGet()
        // stopSelf() only stops when the id is the most recent one, so the teardown
        // must name the start it is ending. Reading lastStartId once the coroutine
        // runs would name the reconnect that arrived in the meantime and kill it.
        val stoppingStartId = lastStartId
        // A user initiated stop must not be undone by a pending network reconnect.
        unregisterNetworkMonitor()
        warmupJob?.cancel()
        warmupJob = null
        foxyReloadJob?.cancel()
        foxyReloadJob = null
        startJob?.cancel()
        startJob = null
        restartJob?.cancel()
        restartJob = null
        offlineDisconnectJob?.cancel()
        offlineDisconnectJob = null
        restartingForNetwork = false
        _isStarting.value = false
        activeParams = null
        clearSessionState()
        val priorStop = stopJob
        stopJob = serviceScope.launch {
            priorStop?.join()
            stopRuntime(closeInterface = true)
            if (lastStartId == stoppingStartId && !_isRunning.value && !_isStarting.value) {
                stopForegroundCompat()
                // stopForeground alone leaves the notification behind on some ROMs when
                // the service is not destroyed straight away.
                NotificationHelper.cancel(this@LumenVpnService)
                stopSelf(stoppingStartId)
            }
        }
    }

    /**
     * Starts the loopback obfs2/obfs3 transport when the selected OpenVPN profile
     * routes through an obfsproxy bridge. Plain http/socks proxies need no relay:
     * the core dials them directly through its detour outbound.
     */
    private fun startObfsRelay(params: StartParams) {
        stopObfsRelay()
        val normalizedObfs = params.obfsType.trim().lowercase()
        if (normalizedObfs.isBlank() || params.obfsHost.isBlank() || params.obfsPort !in 1..65535) return
        require(normalizedObfs in setOf("obfs2", "obfs2-legacy", "obfs3")) {
            "Unsupported OpenVPN obfuscation transport: ${params.obfsType}"
        }
        val relay = ObfsRelay(
            localPort = OBFS_LOCAL_PORT,
            type = normalizedObfs,
            bridgeHost = params.obfsHost,
            bridgePort = params.obfsPort,
            protect = { socket -> protect(socket) }
        )
        try {
            relay.start()
            obfsRelay = relay
            VpnLogBus.info("OBFS", "${params.obfsType} relay is ready on 127.0.0.1:$OBFS_LOCAL_PORT")
        } catch (t: Throwable) {
            runCatching { relay.stop() }
            throw IllegalStateException("Failed to start the ${params.obfsType} relay", t)
        }
    }

    private fun stopObfsRelay() {
        obfsRelay?.let { runCatching { it.stop() } }
        obfsRelay = null
    }

    private fun startFoxyTokenRenewalLoop(params: StartParams) {
        foxyRenewalJob?.cancel()
        val initialConfig = params.configJson
        if (!initialConfig.contains(com.lumen.core.config.builder.FoxyTunnelConfig.META_KEY)) {
            foxyRenewalJob = null
            return
        }
        latestFoxySourceConfig = initialConfig
        foxyRenewalJob = serviceScope.launch {
            while (_isRunning.value && isActive) {
                kotlinx.coroutines.delay(20_000L)
                if (!_isRunning.value) break
                val bridge = foxyRuntimeBridge ?: break
                val sourceJson = latestFoxySourceConfig.ifBlank { activeParams?.configJson.orEmpty() }
                if (!sourceJson.contains(com.lumen.core.config.builder.FoxyTunnelConfig.META_KEY)) break
                val renewal = runCatching { bridge.renewConfigIfNeeded(sourceJson) }.getOrNull() ?: continue
                latestFoxySourceConfig = renewal.updatedSourceConfigJson
                activeParams = activeParams?.copy(configJson = renewal.updatedSourceConfigJson)
                if (renewal.hotSwappedInRelay) {
                    VpnLogBus.info("FOXY", "Refreshed Guardian ProxyPass JWT in active HTTP relay")
                } else {
                    VpnLogBus.info("FOXY", "Renewed Guardian ProxyPass JWT; reloading core")
                    val restartParams = activeParams ?: continue
                    val sessionId = profileSession.get()
                    foxyReloadJob?.cancel()
                    foxyReloadJob = serviceScope.launch {
                        runCatching {
                            runtimeMutex.withLock {
                                if (!_isRunning.value || _isStarting.value || profileSession.get() != sessionId) {
                                    return@withLock
                                }
                                restartingForNetwork = true
                                try {
                                    bringUpRuntimeLocked(restartParams)
                                } finally {
                                    restartingForNetwork = false
                                }
                            }
                        }.onFailure { err ->
                            if (err is CancellationException) throw err
                            VpnLogBus.warning("FOXY", "Core reload after JWT renewal failed: ${err.message}")
                            // The reload already tore the old core down, so the tunnel is dead even
                            // if the flag still says running; showing "connected" here left users
                            // with no traffic. Tear down cleanly instead.
                            _isRunning.value = false
                            if (profileSession.get() == sessionId) {
                                // bringUpRuntimeLocked closed the core while keeping vpnInterface open;
                                // tear down TUN & service completely so device traffic is never blackholed.
                                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                                    activeParams = null
                                    unregisterNetworkMonitor()
                                    clearSessionState()
                                    stopRuntime(closeInterface = true)
                                    stopForegroundCompat()
                                    NotificationHelper.cancel(this@LumenVpnService)
                                    stopSelf(lastStartId)
                                }
                            }
                        }
                    }
                    break
                }
            }
        }
    }

    private suspend fun stopRuntime(closeInterface: Boolean) = runtimeMutex.withLock {
        stopRuntimeLocked(closeInterface)
    }

    private suspend fun stopRuntimeLocked(closeInterface: Boolean) {
        profilePolicyJob?.cancel()
        profilePolicyJob = null
        runningProfilePolicy = null
        warmupJob?.cancel()
        warmupJob = null
        foxyRenewalJob?.cancel()
        foxyRenewalJob = null
        foxyRuntimeBridge?.stopRelay()
        if (closeInterface) {
            foxyRuntimeBridge?.bindService(null) { null }
        }
        _activeProxySession.value = null
        stopObfsRelay()
        trafficStatsJob?.cancel()
        trafficStatsJob = null
        stateJob?.cancel()
        stateJob = null
        if (tunnelStarted.compareAndSet(true, false)) {
            VpnLogBus.info("TUN2SOCKS", "Stopping native tunnel")
            runCatching {
                check(TProxyService.TProxyStopService()) {
                    "native worker could not be joined"
                }
            }
                .onFailure { VpnLogBus.warning("TUN2SOCKS", "Stop failed: ${it.message}") }
        }
        runCatching { engineManager.stopEngine() }
            .onFailure { Log.w(TAG, "Failed to stop engine", it) }
        runCatching { xraySidecar?.stop() }
        xraySidecar = null
        if (closeInterface) {
            runCatching { vpnInterface?.close() }
            vpnInterface = null
        }
        _isRunning.value = false
        notifyWidgets()
    }

    /**
     * Home screen widgets only refresh when they are told to. The broadcast has
     * to be explicit (setPackage), otherwise Android 8+ drops it before it ever
     * reaches the manifest-declared receiver.
     */
    private fun notifyWidgets() {
        runCatching {
            sendBroadcast(
                Intent(WIDGET_UPDATE_ACTION).setPackage(packageName)
            )
        }
        runCatching {
            TileService.requestListeningState(
                this,
                ComponentName(this, LumenTileService::class.java)
            )
        }
    }

    override fun onRevoke() {
        VpnLogBus.warning("VPN", "VPN permission revoked by system or superseded by another VPN")
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        hotspotSharing.stop()
        profileSession.incrementAndGet()
        foxyReloadJob?.cancel()
        foxyReloadJob = null
        warmupJob?.cancel()
        warmupJob = null
        foxyRenewalJob?.cancel()
        foxyRenewalJob = null
        stopJob?.cancel()
        stopJob = null
        foxyRuntimeBridge?.stopRelay()
        foxyRuntimeBridge?.bindService(null) { null }
        stopObfsRelay()
        unregisterNetworkMonitor()
        restartJob?.cancel()
        restartJob = null
        startJob?.cancel()
        startJob = null
        restartingForNetwork = false
        _isStarting.value = false
        activeParams = null
        _activeProxySession.value = null
        clearSessionState()
        trafficStatsJob?.cancel()
        trafficStatsJob = null
        stateJob?.cancel()
        // Close TUN before stopping native worker asynchronously so we never block Main
        // on pthread_join() while Android is tearing down the service.
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        val stopNativeTunnel = tunnelStarted.compareAndSet(true, false)
        val manager = engineManager
        val sidecar = xraySidecar
        xraySidecar = null
        thread(name = "lumen-engine-shutdown") {
            if (stopNativeTunnel) {
                runCatching { TProxyService.TProxyStopService() }
            }
            runBlocking {
                runCatching { manager.stopEngine() }
                runCatching { sidecar?.stop() }
            }
        }
        _isRunning.value = false
        _notificationsBlocked.value = false
        NotificationHelper.cancel(this)
        notifyWidgets()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun logEngine(line: String) {
        if (protectedSession) return
        Log.i(TAG, line)
        when {
            line.contains("fatal", ignoreCase = true) || line.contains("panic", ignoreCase = true) ->
                VpnLogBus.error("CORE", line)
            line.contains("warn", ignoreCase = true) || line.contains("error", ignoreCase = true) ->
                VpnLogBus.warning("CORE", line)
            else -> VpnLogBus.info("CORE", line)
        }
    }

    private fun watchProfilePolicy(metadata: org.json.JSONObject?) {
        profilePolicyJob?.cancel()
        runningProfilePolicy = metadata
        if (metadata == null) return
        val policy = com.lumen.core.config.crypto.LumenProfilePolicy.fromJson(metadata)
        // Network restrictions already have callbacks; they do not need a polling timer.
        if (policy.expiresAtMs <= 0) return
        val sessionId = profileSession.get()
        profilePolicyJob = serviceScope.launch {
            while (activeParams != null && profileSession.get() == sessionId) {
                val remaining = policy.expiresAtMs - ProfilePolicyEnforcer.effectiveNow(this@LumenVpnService)
                delay(remaining.coerceIn(1L, 60_000L))
                if (activeParams == null) return@launch
                if (!enforceRunningProfile(metadata, sessionId)) return@launch
            }
        }
    }

    private fun checkProfileAfterNetworkChange() {
        val params = activeParams ?: return
        val sessionId = profileSession.get()
        val metadata = runningProfilePolicy ?: return
        serviceScope.launch {
            if (activeParams === params) enforceRunningProfile(metadata, sessionId)
        }
    }

    private suspend fun enforceRunningProfile(metadata: org.json.JSONObject, sessionId: Long): Boolean = runtimeMutex.withLock {
        if (activeParams == null || profileSession.get() != sessionId) return@withLock false
        try { ProfilePolicyEnforcer.check(this@LumenVpnService, metadata); return@withLock true }
        catch (_: IllegalArgumentException) {
            val policy = com.lumen.core.config.crypto.LumenProfilePolicy.fromJson(metadata)
            if (policy.expiresAtMs > 0 && ProfilePolicyEnforcer.effectiveNow(this@LumenVpnService) >= policy.expiresAtMs) {
                ProfilePolicyEnforcer.noteExpired(this@LumenVpnService, metadata)
                VpnConfigStore.clear(this@LumenVpnService)
            }
            VpnLogBus.warning("VPN", "Lumen profile restrictions no longer allow this connection")
            activeParams = null
            val watcher = profilePolicyJob
            if (watcher !== kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]) watcher?.cancel()
            profilePolicyJob = null
            restartJob?.cancel()
            unregisterNetworkMonitor()
            clearSessionState()
            stopRuntimeLocked(closeInterface = true)
            kotlinx.coroutines.withContext(Dispatchers.Main.immediate) {
                if (profileSession.get() == sessionId) {
                    stopForegroundCompat()
                    stopSelf(lastStartId)
                }
            }
            false
        }
    }

    companion object {
        @Volatile
        var uiVisible: Boolean = false
            private set

        fun setUiVisible(visible: Boolean) { uiVisible = visible }

        private const val TAG = "LumenVpnService"
        // Native libhev-socks5-tunnel.so tracks a single process-global worker, so
        // share its liveness flag across service recreations in the same process.
        private val tunnelStarted = AtomicBoolean(false)
        private const val LOCAL_SOCKS_PORT = 10808
        private const val PREF_VALIDATE_PROXY_DATA_PATH = "validate_proxy_data_path"
        private const val PREF_PING_URL = "ping_url"
        private const val PROXY_PROBE_TIMEOUT_MS = 4_000
        // AWG/WireGuard/Aether need handshake time before the first probe can succeed.
        private const val PROXY_PROBE_ATTEMPTS = 3
        private const val AETHER_PROXY_PROBE_ATTEMPTS = 5
        private const val PROXY_PROBE_RETRY_DELAY_MS = 1_200L
        private val DEFAULT_PROXY_PROBE_URLS = listOf(
            "https://cp.cloudflare.com/generate_204",
            "https://www.gstatic.com/generate_204"
        )
        // Losing the local port to a core that is still shutting down is retried,
        // never reported as a dead connection.
        private const val CORE_START_ATTEMPTS = 3
        /** UDP-only Carbon protocols and their TCP twins with the same WARP exit. */
        private val UDP_TO_TCP_PROTOCOL = mapOf(
            "drnet-masque-h3" to "drnet-masque-h2", "masque-h3" to "drnet-masque-h2",
            "drnet-wireguard" to "drnet-gool-h2", "wireguard" to "drnet-gool-h2", "wg" to "drnet-gool-h2",
        )
        private const val UDP_PROTOCOL_WAIT_MS = 22_000L
        private const val UDP_BLOCKED_TTL_MS = 6 * 60 * 60_000L
        private const val CORE_START_RETRY_DELAY_MS = 600L
        // Remote SRS rule-sets are initialized before the local inbound opens.
        private const val SOCKS_READY_ATTEMPTS = 200
        private const val TUN_STARTUP_GRACE_MS = 500L
        private const val MAX_NATIVE_STATS_FAILURES = 3
        // Reconnect behaviour after the default network changed.
        private const val NETWORK_SETTLE_DELAY_MS = 900L
        private const val NETWORK_RESOLVE_ATTEMPTS = 4
        private const val NETWORK_RESOLVE_RETRY_DELAY_MS = 350L
        private const val NETWORK_RESTART_ATTEMPTS = 3
        private const val NETWORK_RESTART_RETRY_DELAY_MS = 1_500L
        // Kept as a literal (and not a reference to the app module) because
        // :core:vpn must not depend on :app.
        const val WIDGET_UPDATE_ACTION = "com.lumen.app.widget.ACTION_UPDATE_STATE"
        const val ACTION_START_VPN = "com.lumen.core.vpn.START_VPN"
        const val ACTION_STOP_VPN = "com.lumen.core.vpn.STOP_VPN"
        const val EXTRA_ENGINE_TYPE = "extra_engine_type"
        const val EXTRA_CONFIG_JSON = "extra_config_json"
        const val EXTRA_CONFIG_PATH = "extra_config_path"
        const val EXTRA_SPLIT_MODE = "extra_split_mode"
        const val EXTRA_SPLIT_PACKAGES = "extra_split_packages"
        const val EXTRA_MTU = "extra_mtu"
        const val EXTRA_LOCAL_SOCKS_PORT = "extra_local_socks_port"
        const val EXTRA_PROXY_ONLY = "extra_proxy_only"
        const val EXTRA_DNS_MODE = "extra_dns_mode"
        const val EXTRA_RECONNECT_ON_NETWORK_CHANGE = "extra_reconnect_on_network_change"
        const val EXTRA_OBFS_TYPE = "extra_obfs_type"
        const val EXTRA_OBFS_HOST = "extra_obfs_host"
        const val EXTRA_OBFS_PORT = "extra_obfs_port"
        const val EXTRA_FORCE_RESTART = "extra_force_restart"
        // Must match SingboxConfigBuilder.OBFS_LOCAL_PORT.
        const val OBFS_LOCAL_PORT = 10871
        const val DEFAULT_IPV4_ADDRESS = "172.19.0.1"

        /** Pref (lumen_prefs): send Iranian IP ranges outside the tunnel. On by default. */
        const val PREF_IRAN_DIRECT = "iran_direct_routes"

        /** Iranian IPv4 ranges, /24 or wider (resource generated from geoip:ir). */
        private val iranIpv4Prefixes: List<android.net.IpPrefix> by lazy {
            runCatching {
                LumenVpnService::class.java.classLoader!!
                    .getResourceAsStream("com/lumen/core/vpn/iran_ipv4.txt")!!
                    .bufferedReader().useLines { lines ->
                        lines.map(String::trim)
                            .filter { it.isNotEmpty() && !it.startsWith("#") }
                            .mapNotNull { line ->
                                val ip = line.substringBefore('/')
                                val len = line.substringAfter('/').toIntOrNull() ?: return@mapNotNull null
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    runCatching { android.net.IpPrefix(java.net.InetAddress.getByName(ip), len) }.getOrNull()
                                } else null
                            }
                            .toList()
                    }
            }.getOrDefault(emptyList())
        }
        const val DEFAULT_IPV4_PREFIX = 30
        const val DEFAULT_IPV6_ADDRESS = "fdfe:dcba:9876::1"
        const val DEFAULT_IPV6_PREFIX = 126
        const val DEFAULT_MTU = 1500
        const val INTERNAL_DNS_ADDRESS = "172.19.0.2"
        val DEFAULT_DNS_SERVERS = listOf("1.1.1.1", "8.8.8.8")
        private val _isRunning = MutableStateFlow(false)
        private val _activeProxySession = MutableStateFlow<ActiveProxySession?>(null)
        val activeProxySession: StateFlow<ActiveProxySession?> = _activeProxySession.asStateFlow()
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()
        private val _isStarting = MutableStateFlow(false)
        val isStarting: StateFlow<Boolean> = _isStarting.asStateFlow()
        private val _trafficStats = MutableStateFlow(TrafficStats())
        val trafficStats: StateFlow<TrafficStats> = _trafficStats.asStateFlow()
        private val _notificationsBlocked = MutableStateFlow(false)

        /**
         * True while the tunnel runs but Android will not show its notification,
         * which on 13+ is the ordinary outcome of denying POST_NOTIFICATIONS. The
         * service keeps working, so nothing else makes the state visible.
         */
        val notificationsBlocked: StateFlow<Boolean> = _notificationsBlocked.asStateFlow()
        @Volatile
        var foxyRuntimeBridge: FoxyRuntimeBridge? = null

        private val CUSTOM_ENGINE_FALLBACK_DNS = listOf("1.1.1.1", "8.8.8.8", "1.0.0.1", "8.8.4.4")
        private val IPV4_LITERAL_REGEX =
            Regex("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$")

        private fun jsonStringValue(json: String, key: String): String {
            val match = Regex("\"${Regex.escape(key)}\"\\s*:\\s*\"([^\"]*)\"").find(json)
            return match?.groupValues?.getOrNull(1)?.trim().orEmpty()
        }

        private fun isNumericIpLiteral(raw: String): Boolean {
            if (raw.isBlank()) return false
            if (IPV4_LITERAL_REGEX.matches(raw)) return true
            if (!raw.contains(':')) return false
            return raw.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' || it == ':' } &&
                runCatching { java.net.InetAddress.getByName(raw) }.isSuccess
        }

        internal fun customEngineDnsServers(configJson: String): List<String> {
            val proto = jsonStringValue(configJson, "protocol").lowercase()
            if (proto == "drnet-dns" || proto == "dns") {
                val primary = extractIpFromDnsField(jsonStringValue(configJson, "peer"))
                val secondary = extractIpFromDnsField(jsonStringValue(configJson, "secondary_dns"))
                val configured = listOf(primary, secondary)
                    .filter { isNumericIpLiteral(it) }
                    .distinct()
                if (configured.isNotEmpty()) return configured
            }
            return CUSTOM_ENGINE_FALLBACK_DNS
        }

        private fun extractIpFromDnsField(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.contains("://")) return ""
            return when {
                trimmed.startsWith("[") -> trimmed.substringAfter("[").substringBefore("]")
                trimmed.count { it == ':' } == 1 -> trimmed.substringBefore(':')
                else -> trimmed
            }
        }
    }
}
