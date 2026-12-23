package com.carbonvpn.app.core

import android.content.Context
import com.carbonvpn.core.engine.AetherEngineDriver
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.runBlocking
import org.json.JSONObject

/**
 * Runs one of Carbon's own engines (Aether, Lantern, Serverless, DNS) as a child process
 * with a loopback SOCKS port. The VPN excludes the app itself, so the child never loops through
 * the tunnel. [onReady] gets the port once the engine listens; the service then carries the tunnel
 * over it the same way it does for Psiphon.
 */
class CarbonEngineController(
    private val context: Context,
    private val configJson: String,
    private val onReady: (Int) -> Unit,
    private val onStopped: (String?) -> Unit,
    /** The config's "handshake_via" helper did not work out; the engine goes on without it. */
    private val onHelperUnused: () -> Unit = {},
) {
    @Volatile private var driver: AetherEngineDriver? = null
    @Volatile private var stopping = false

    fun start(): Boolean {
        val config = runCatching { JSONObject(configJson) }.getOrNull() ?: return false
        val port = config.optInt("localSocksPort")
        if (port <= 0) return false
        val protocol = config.optString("protocol")
        val tcpSibling = UDP_TO_TCP[protocol]
        Thread({
            if (config.has(HANDSHAKE_VIA)) {
                // Usually five seconds. One lost packet is enough to miss it, so a second gateway gets
                // its turn before this network is left without an exit abroad.
                // Only Irancell's mobile data keeps the moved connection. Hamrah-e Aval and home lines,
                // Irancell's TD-LTE too, cut it after a few packets: they never saw it begin.
                val movable = UnderlyingNetwork.mobileOperator(context) == UnderlyingNetwork.IRANCELL && System.currentTimeMillis() - udpPrefs.getLong(STALL_MARK + networkKey(), 0L) >= UDP_BLOCK_MS
                for (attempt in 0 until if (movable) 2 else 0) {
                    val attemptConfig = config.put("handoff_attempt", attempt).toString()
                    val handed = launch(attemptConfig) ?: return@Thread
                    if (awaitCarrying(handed, port, HANDOFF_WAIT_MS)) {
                        rememberHandoff(context, works = true)
                        ready(port, attemptConfig)
                        return@Thread
                    }
                    if (stopping) return@Thread
                    LogBus.append("W/carbon the handshake abroad did not reach this line in ${HANDOFF_WAIT_MS / 1000} s")
                    driver = null
                    runCatching { runBlocking { handed.stop() } }
                }
                // The whole tunnel through the helper: a little slower, with the same exit abroad.
                val inside = JSONObject(config.toString()).put("protocol", com.carbonvpn.app.domain.config.CarbonBuiltIns.MOZILLA_MASQUE)
                    .put("upstream", config.optString(HANDSHAKE_VIA)).apply { remove(HANDSHAKE_VIA); remove("handoff_attempt") }.toString()
                val nested = launch(inside) ?: return@Thread
                if (awaitCarrying(nested, port, NESTED_WAIT_MS)) {
                    if (movable) udpPrefs.edit().putLong(STALL_MARK + networkKey(), System.currentTimeMillis()).apply()
                    rememberHandoff(context, works = true)
                    ready(port, inside)
                    return@Thread
                }
                if (stopping) return@Thread
                LogBus.append("W/carbon the tunnel inside Mozilla did not start either; connecting directly")
                driver = null
                runCatching { runBlocking { nested.stop() } }
                rememberHandoff(context, works = false)
                config.remove("handoff_attempt")
                config.remove(HANDSHAKE_VIA)
                onHelperUnused()
            }
            if (protocol in OVER_QUIC && startedByName(config, protocol, port)) return@Thread
            // Hamrah-e Aval lets a tunnel over TCP shake hands on IPv4 and chokes it a few packets
            // later, whatever name or port it uses, and now and then resets it on IPv6 too. The same
            // tunnel over QUIC is left alone, so there it goes first.
            val overQuic = OVER_QUIC[protocol]
            if (overQuic != null && tcpChokedHere(context)) {
                val quic = JSONObject(config.toString()).put("protocol", overQuic).toString()
                val engine = launch(quic) ?: return@Thread
                if (awaitCarrying(engine, port, UDP_WAIT_MS)) {
                    ready(port, quic)
                    return@Thread
                }
                if (stopping) return@Thread
                LogBus.append("W/carbon $overQuic did not start either; going on with $protocol")
                rememberTcp(choked = false)
                driver = null
                runCatching { runBlocking { engine.stop() } }
            }
            if (protocol in IP_TUNNELS && UnderlyingNetwork.hasIpv6(context)) {
                val v6Config = JSONObject(config.toString()).put(PREFER_V6, true).toString()
                val onV6 = launch(v6Config) ?: return@Thread
                if (awaitCarrying(onV6, port, if (protocol == "wireguard") V6_WAIT_WG_MS else V6_WAIT_MS)) {
                    ready(port, v6Config)
                    return@Thread
                }
                if (stopping) return@Thread
                LogBus.append("W/carbon $protocol found no IPv6 gateway in time; scanning IPv4 too")
                driver = null
                runCatching { runBlocking { onV6.stop() } }
            }
            val direct = config.toString()
            // UDP-only engines (MASQUE QUIC, WireGuard) never come up where UDP is filtered, as on
            // Irancell. Give UDP a short window, then carry the same WARP exit over TCP, and go
            // straight to TCP on this network for a while.
            // Plain WireGuard never got through Hamrah-e Aval's IPv4; waiting for it only costs time.
            val deadEnd = protocol == "wireguard" && !UnderlyingNetwork.hasIpv6(context) &&
                UnderlyingNetwork.mobileOperator(context) == UnderlyingNetwork.HAMRAH
            val udpBlocked = tcpSibling != null && (deadEnd || udpBlockedHere())
            if (udpBlocked && startedByName(config, tcpSibling!!, port)) return@Thread
            var current = if (udpBlocked) withProtocol(config, tcpSibling!!) else direct
            if (udpBlocked) LogBus.append("I/carbon $protocol does not get through this network; using $tcpSibling")
            var engine = launch(current) ?: return@Thread
            if (tcpSibling != null && !udpBlocked) {
                if (awaitCarrying(engine, port, UDP_WAIT_MS)) {
                    rememberUdp(blocked = false)
                    ready(port, current)
                    return@Thread
                }
                if (stopping) return@Thread
                LogBus.append("W/carbon $protocol found no UDP path in ${UDP_WAIT_MS / 1000} s; switching to $tcpSibling")
                if (lineIsUp()) rememberUdp(blocked = true)
                driver = null
                runCatching { runBlocking { engine.stop() } }
                if (startedByName(config, tcpSibling, port)) return@Thread
                current = withProtocol(config, tcpSibling)
                engine = launch(current) ?: return@Thread
            }
            // A network not known yet gets one look at the QUIC way too. Irancell's scan is left to
            // finish: it is slow there and does find a gateway.
            val lookFirst = overQuic != null && !tcpChokedHere(context) && UnderlyingNetwork.mobileOperator(context) != UnderlyingNetwork.IRANCELL
            if (lookFirst) {
                if (awaitCarrying(engine, port, TCP_LOOK_MS)) { ready(port, current); return@Thread }
                if (stopping) return@Thread
                LogBus.append("W/carbon $protocol carried nothing in ${TCP_LOOK_MS / 1000} s; trying $overQuic")
                driver = null
                runCatching { runBlocking { engine.stop() } }
                val quic = withProtocol(config, overQuic!!)
                engine = launch(quic) ?: return@Thread
                if (awaitCarrying(engine, port, UDP_WAIT_MS)) {
                    rememberTcp(choked = true)
                    ready(port, quic)
                    return@Thread
                }
                if (stopping) return@Thread
                driver = null
                runCatching { runBlocking { engine.stop() } }
                engine = launch(current) ?: return@Thread
            }
            if (awaitCarrying(engine, port, START_TIMEOUT_MS)) {
                ready(port, current)
            } else if (!stopping) {
                onStopped(engine.lastFatalLine.ifBlank { null } ?: "Carbon engine did not carry traffic in time")
            }
        }, "carbon-engine-start").apply { isDaemon = true }.start()
        return true
    }

    /**
     * Starts [protocol] with a name the filter lets through. True when this start is settled: the
     * tunnel is up, or the user has stopped it.
     */
    private fun startedByName(config: JSONObject, protocol: String, port: Int): Boolean {
        if (!nameWorthTrying(context, protocol)) return false
        val named = JSONObject(config.toString()).put("protocol", protocol).put(BY_NAME, true).toString()
        // Twice: a home line that loses packets misses one start in a few, and the ways after this one
        // take minutes to fail there.
        repeat(2) {
            val engine = launch(named) ?: return true
            if (awaitCarrying(engine, port, NAME_WAIT_MS) && (keepsFlowing(port) || keepsFlowing(port))) {
                udpPrefs.edit().remove(NAME_MARK + protocol + networkKey()).apply()
                ready(port, named)
                return true
            }
            if (stopping) return true
            driver = null
            runCatching { runBlocking { engine.stop() } }
        }
        LogBus.append("W/carbon $protocol did not get through under an allowed name")
        if (lineIsUp()) udpPrefs.edit().putLong(NAME_MARK + protocol + networkKey(), System.currentTimeMillis()).apply()
        return false
    }

    /** False while the network itself is dead: what fails then says nothing about its filter. */
    private fun lineIsUp(): Boolean = runCatching {
        val network = UnderlyingNetwork.current(context) ?: return false
        val conn = network.openConnection(java.net.URL(LINE_URL)) as java.net.HttpURLConnection
        conn.connectTimeout = 3_000
        conn.readTimeout = 3_000
        conn.instanceFollowRedirects = false
        try { conn.responseCode > 0 } finally { conn.disconnect() }
    }.getOrDefault(false)

    /** The engine carries: the tunnel may use it, and this thread stays to look after it. */
    private fun ready(port: Int, config: String) {
        if (stopping) return
        watched = true
        onReady(port)
        keepCarrying(port, config, ask = JSONObject(config).optString("protocol").startsWith("lantern"))
    }

    /** Set while [keepCarrying] looks after the engine: its exits are answered with a new start. */
    @Volatile private var watched = false
    @Volatile private var exited = false
    private val wake = java.util.concurrent.Semaphore(0)

    /**
     * Starts an engine that died again on the same port, so the tunnel above it and every app stay
     * as they are. With [ask], also one that is alive but carries nothing: Lantern's free servers
     * come and go and it can sit on a dead one, so it is asked for one small page now and then, and
     * three failures in a row on a working network count as dead.
     */
    private fun keepCarrying(port: Int, config: String, ask: Boolean) {
        var failed = 0
        var restarts = 0
        while (!stopping) {
            // Asleep until there is something to do: this thread lives as long as the connection.
            if (!exited) wake.tryAcquire(if (!ask) IDLE_MS else if (failed == 0) WATCH_MS else WATCH_RETRY_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
            if (stopping) return
            if (!exited) {
                if (!ask || carries(port)) { failed = 0; restarts = 0; continue }
                if (UnderlyingNetwork.current(context) == null) { failed = 0; continue }
                if (++failed < 3) continue
            }
            if (++restarts > 3) {
                watched = false
                onStopped("The server stopped answering")
                return
            }
            LogBus.append("W/carbon the engine stopped carrying traffic; starting it again")
            val old = driver
            driver = null
            runCatching { runBlocking { old?.stop() } }
            if (stopping) return
            exited = false
            failed = 0
            val engine = launch(config) ?: return
            if (!awaitCarrying(engine, port, RESTART_WAIT_MS) && !stopping) exited = true
        }
    }

    private fun launch(configJson: String): AetherEngineDriver? {
        val engine = AetherEngineDriver(
            binary = File(context.applicationInfo.nativeLibraryDir, "libaether.so"),
            workDir = File(context.noBackupFilesDir, "carbon-engine").apply { mkdirs() },
            onLog = { line ->
                LogBus.append("I/carbon $line")
                android.util.Log.i("CarbonEngine", line)
            },
            onUnexpectedExit = { code ->
                android.util.Log.w("CarbonEngine", "engine exited with $code")
                if (!stopping && driver != null) { if (watched) { exited = true; wake.release() } else onStopped("Carbon engine stopped ($code)") }
            },
        )
        driver = engine
        val started = runCatching { runBlocking { engine.start(forThisLine(configJson), null) } }
        if (started.isFailure) {
            if (!stopping) onStopped(started.exceptionOrNull()?.message)
            return null
        }
        return engine
    }

    /** What [configJson]'s engine has to know about the line it runs on. */
    private fun forThisLine(configJson: String): String {
        if (!oobLine(context)) return configJson
        val config = runCatching { JSONObject(configJson) }.getOrNull() ?: return configJson
        config.put(OOB_LINE, true)
        // Pieces of a hello never arrive on Hamrah-e Aval, so nothing opens with these.
        val chosen = config.optString("protocol")
        if (chosen in setOf("serverless-lead", "serverless-fragb", "serverless-split")) {
            LogBus.append("I/carbon $chosen opens nothing on this network; using serverless-oob")
            config.put("protocol", "serverless-oob")
        }
        return config.toString()
    }

    /** Waits until a request goes through the engine; Aether opens its port before it has a tunnel. */
    private fun awaitCarrying(engine: AetherEngineDriver, port: Int, waitMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + waitMs
        while (!stopping && System.currentTimeMillis() < deadline) {
            if (!engine.isRunning) return false
            if (carries(port)) return true
            Thread.sleep(400)
        }
        return false
    }

    private fun withProtocol(config: JSONObject, protocol: String): String =
        JSONObject(config.toString()).put("protocol", if (tcpChokedHere(context)) OVER_QUIC[protocol] ?: protocol else protocol).toString()

    private val udpPrefs get() = prefs(context)

    /** The network UDP was last found blocked on, kept for [UDP_BLOCK_MS]. */
    private fun networkKey(): String = networkKey(context)

    private fun udpBlockedHere(): Boolean =
        System.currentTimeMillis() - udpPrefs.getLong(UDP_MARK + networkKey(), 0L) < UDP_BLOCK_MS

    private fun rememberUdp(blocked: Boolean) {
        val key = UDP_MARK + networkKey()
        udpPrefs.edit().apply { if (blocked) putLong(key, System.currentTimeMillis()) else remove(key) }.apply()
    }

    private fun rememberTcp(choked: Boolean) = udpPrefs.edit().putLong(TCP_MARK + networkKey(), if (choked) System.currentTimeMillis() else -System.currentTimeMillis()).apply()

    /** True once an HTTP request through the engine's SOCKS port gets an answer. */
    private fun carries(port: Int): Boolean = runCatching {
        val proxy = java.net.Proxy(java.net.Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port))
        val conn = java.net.URL(PROBE_URL).openConnection(proxy) as java.net.HttpURLConnection
        conn.connectTimeout = 4_000
        conn.readTimeout = 4_000
        conn.instanceFollowRedirects = false
        try { answered(conn) } finally { conn.disconnect() }
    }.getOrDefault(false)

    /**
     * True when more than a filter's first few packets gets through: some let a flow start and then
     * cut it. A cut flow brings nothing more at all, so a slow one that still moves is fine.
     */
    private fun keepsFlowing(port: Int): Boolean {
        var got = 0
        runCatching {
            val proxy = java.net.Proxy(java.net.Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port))
            val conn = java.net.URL("http://speed.cloudflare.com/__down?bytes=$FLOW_BYTES").openConnection(proxy) as java.net.HttpURLConnection
            conn.connectTimeout = 5_000
            conn.readTimeout = 5_000
            try {
                // Cloudflare turns some of its own exits away here; three small answers do as well.
                if (conn.responseCode != 200) return answered(conn) && carries(port) && carries(port)
                conn.inputStream.use { input ->
                    val buffer = ByteArray(16_384)
                    val until = System.currentTimeMillis() + 6_000L
                    while (!stopping && System.currentTimeMillis() < until) { val n = input.read(buffer); if (n < 0) break; got += n }
                }
            } finally { conn.disconnect() }
        }
        return got >= FLOW_ENOUGH && carries(port)
    }

    val isRunning: Boolean get() = driver?.isRunning == true

    fun stop() {
        stopping = true
        wake.release()
        val engine = driver ?: return
        driver = null
        runCatching { runBlocking { engine.stop() } }
    }

    companion object {
        /**
         * Starts [profile]'s engine on a free port in its own folder, waits until it carries
         * traffic, and returns the time of a request to [url] through it, or -1. The engine is
         * stopped afterwards.
         */
        suspend fun probe(context: Context, profile: com.carbonvpn.app.domain.config.VpnProfile, url: String): Long =
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val dialled = if (profile.needsDialCore) runCatching {
                    // A port of its own: several servers are tested at once.
                    StartPlanner(context).dialCoreConfig(profile, java.net.ServerSocket(0).use { it.localPort })
                }.getOrNull() ?: return@withContext -1L else null
                val scheme = if (dialled != null) "xray-config" else profile.carbonSettings()?.protocol
                    // Psiphon shows Turbo's ping, its first hop.
                    ?.let { if (it == com.carbonvpn.app.domain.config.CarbonBuiltIns.PSIPHON) "masque-h2" else it } ?: return@withContext -1L
                // Mozilla MASQUE shows its first hop's ping: a full start is two tunnels.
                if (scheme == "foxy" || scheme == com.carbonvpn.app.domain.config.CarbonBuiltIns.MOZILLA_MASQUE) {
                    val peer = profile.carbonSettings()?.peer.orEmpty()
                    return@withContext runCatching {
                        com.carbonvpn.app.foxy.FoxyManager.getInstance(context)
                            .pingFor(peer.substringBefore('/'), peer.substringAfter('/', "")).toLong()
                    }.getOrDefault(-1L)
                }
                val port = dialled?.let { JSONObject(it).getInt("localSocksPort") }
                    ?: runCatching { java.net.ServerSocket(0).use { it.localPort } }.getOrNull() ?: return@withContext -1L
                val mainDir = File(context.noBackupFilesDir, "carbon-engine").apply { mkdirs() }
                val pingDir = File(context.noBackupFilesDir, "carbon-ping/${if (dialled != null) "$scheme-$port" else profile.carbonSettings()?.protocol ?: scheme}").apply { mkdirs() }
                // A fresh folder scans every Cloudflare gateway (well over the ping's time); start
                // from the identity and the gateway the main engine already knows work.
                shareState(from = mainDir, to = pingDir)
                val engine = AetherEngineDriver(
                    binary = File(context.applicationInfo.nativeLibraryDir, "libaether.so"),
                    workDir = pingDir,
                    trackGlobalProcesses = false,
                    onLog = { line -> android.util.Log.d("CarbonPing", "$scheme | $line") },
                )
                val config = dialled ?: JSONObject().put("protocol", scheme).put("localSocksPort", port).apply {
                    profile.carbonSettings()?.peer?.takeIf { it.isNotBlank() }?.let { put("peer", it) }
                    val quic = OVER_QUIC[scheme]?.takeIf { tcpChokedHere(context) }
                    if (scheme in OVER_QUIC && nameWorthTrying(context, scheme)) put(BY_NAME, true)
                    else if (quic != null) put("protocol", quic)
                    else if (scheme in IP_TUNNELS && UnderlyingNetwork.hasIpv6(context)) put(PREFER_V6, true)
                    profile.carbonSettings()?.secondaryDns?.takeIf { it.isNotBlank() }?.let { put("secondary_dns", it) }
                }.toString()
                try {
                    engine.start(if (oobLine(context)) JSONObject(config).put(OOB_LINE, true).toString() else config, null)
                    // The nested tunnel builds two MASQUE sessions, one after the other.
                    val began = System.currentTimeMillis()
                    val deadline = System.currentTimeMillis() + if (scheme == "mim-h2") 35_000L else if (scheme.startsWith("lantern-")) PROBE_LANTERN_MS else PROBE_START_MS
                    var ready = false
                    while (System.currentTimeMillis() < deadline && engine.isRunning) {
                        if (requestMs(port, PROBE_URL) >= 0) { ready = true; break }
                        kotlinx.coroutines.delay(400)
                    }
                    android.util.Log.i("CarbonPing", "$scheme ready=$ready running=${engine.isRunning} after ${System.currentTimeMillis() - began} ms")
                    if (!ready) return@withContext -1L
                    // The gateway this ping found works now: hand it to the main engine too.
                    shareState(from = pingDir, to = mainDir, onlyGateway = true)
                    // The first request warmed the path; the best of two more is the delay.
                    WarmDelay.measure(port, url).takeIf { it > 0 }
                        ?: listOf(requestMs(port, url), requestMs(port, url)).filter { it >= 0 }.minOrNull() ?: -1L
                } catch (e: Exception) {
                    android.util.Log.w("CarbonPing", "$scheme failed: $e")
                    -1L
                } finally {
                    // Also when the caller's time ran out: never leave a ping engine running.
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { runCatching { engine.stop() } }
                    if (dialled != null) runCatching { pingDir.deleteRecursively() }
                }
            }

        /** Copies Aether's identity and last-good-gateway files from [from] when they are newer. */
        private fun shareState(from: File, to: File, onlyGateway: Boolean = false) {
            from.listFiles { f -> f.isFile && f.name.startsWith("aether") && f.name.endsWith(".toml") }
                ?.filter { !onlyGateway || it.name.contains("lastconn") }
                ?.forEach { src ->
                    val dst = File(to, src.name)
                    if (!dst.exists() || src.lastModified() > dst.lastModified()) {
                        runCatching { src.copyTo(dst, overwrite = true); dst.setLastModified(src.lastModified()) }
                    }
                }
        }

        /**
         * Cloudflare refuses some of its own WARP exits with 403 on the probe page, which left a
         * working tunnel "connecting" for minutes. Its CF-RAY header proves the request got there;
         * a filter's own 403 page has none.
         */
        private fun answered(conn: java.net.HttpURLConnection): Boolean =
            conn.responseCode in 200..399 || conn.getHeaderField("CF-RAY") != null

        private fun requestMs(port: Int, url: String): Long = runCatching {
            val proxy = java.net.Proxy(java.net.Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port))
            val started = System.nanoTime()
            val conn = java.net.URL(url).openConnection(proxy) as java.net.HttpURLConnection
            conn.connectTimeout = 4_000
            conn.readTimeout = 4_000
            conn.instanceFollowRedirects = false
            try {
                if (!answered(conn)) -1L else (System.nanoTime() - started) / 1_000_000L
            } finally { conn.disconnect() }
        }.getOrDefault(-1L)

        private const val PROBE_START_MS = 20_000L
        /** A country's first test also fetches Lantern's lists. */
        private const val PROBE_LANTERN_MS = 55_000L
        private const val WATCH_MS = 60_000L
        private const val WATCH_RETRY_MS = 6_000L
        private const val IDLE_MS = 3600_000L
        private const val RESTART_WAIT_MS = 60_000L

        // Lantern pins a country only after fetching its list; Aether may scan for a gateway.
        const val START_TIMEOUT_MS = 150_000L
        /** Aether's whole-IP tunnels: every port and UDP go through them. */
        val IP_TUNNELS = setOf(
            "masque-h2", "masque-py", "masque-h3", "mim-h2", "gool-h2", "wireguard",
        )
        /**
         * The UDP an engine carries. DNS, Serverless and SNI Spoof send it out directly (calls and
         * games), but the last two leave QUIC closed: it shows the site's name to the filter.
         */
        fun udpPortsOf(protocol: String): String = when {
            protocol in IP_TUNNELS || protocol == "dns" -> "1-65535"
            protocol.startsWith("serverless") || protocol.startsWith("sni-decoy") -> "1-442,444-65535"
            else -> ""
        }
        private const val PREFER_V6 = "prefer_v6"
        const val OOB_LINE = "oob_line"

        /** Hamrah-e Aval drops a hello cut into pieces and does not see past an out-of-band byte. */
        fun oobLine(context: Context): Boolean = UnderlyingNetwork.mobileOperator(context) == UnderlyingNetwork.HAMRAH
        private const val STALL_MARK = "handoff_stalls_"
        private const val NESTED_WAIT_MS = 15_000L
        private const val FLOW_BYTES = 100_000
        private const val FLOW_ENOUGH = 40_000
        private const val TCP_MARK = "tcp_choked_"
        private const val BY_NAME = "allowed_name"
        private const val LINE_URL = "https://www.google.com/generate_204"
        private const val NAME_MARK = "name_failed2_"
        /** Usually one to eight seconds, the last for the nested tunnels. */
        private const val NAME_WAIT_MS = 14_000L

        /** Home and other lines; both big mobile operators close or choke that way whatever the name is. */
        private fun nameWorthTrying(context: Context, protocol: String): Boolean =
            UnderlyingNetwork.mobileOperator(context) !in setOf(UnderlyingNetwork.IRANCELL, UnderlyingNetwork.HAMRAH) &&
                System.currentTimeMillis() - prefs(context).getLong(NAME_MARK + protocol + networkKey(context), 0L) >= HANDOFF_PAUSE_MS

        private const val TCP_LOOK_MS = 25_000L
        private val OVER_QUIC = mapOf("masque-h2" to "masque-h3", "masque-py" to "masque-h3", "mim-h2" to "mim-h3", "gool-h2" to "gool-h3")

        /** Known for an hour from what was seen here; Hamrah-e Aval is taken to until seen otherwise. */
        private fun tcpChokedHere(context: Context): Boolean {
            val seen = prefs(context).getLong(TCP_MARK + networkKey(context), 0L)
            if (seen != 0L && System.currentTimeMillis() - kotlin.math.abs(seen) < UDP_BLOCK_MS) return seen > 0
            return UnderlyingNetwork.mobileOperator(context) == UnderlyingNetwork.HAMRAH
        }
        private const val V6_WAIT_MS = 25_000L
        private const val V6_WAIT_WG_MS = 40_000L
        const val HANDSHAKE_VIA = "handshake_via"
        private const val HANDOFF_WAIT_MS = 11_000L
        /** Shorter than a blocked UDP path: the exit abroad is worth asking for again soon. */
        private const val HANDOFF_PAUSE_MS = 10 * 60_000L
        private const val HANDOFF_MARK = "handoff_failed_"

        private fun prefs(context: Context) = context.getSharedPreferences("carbon_udp", Context.MODE_PRIVATE)

        /** Each Wi-Fi and each operator by itself: what one lets through says nothing about another. */
        private fun networkKey(context: Context): String = runCatching {
            val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
            val network = UnderlyingNetwork.current(context)!!
            com.carbonvpn.app.foxy.FoxyNetworkIdentity.run { keyOf(factsOf(context, cm, network, cm.getNetworkCapabilities(network)!!)) }
        }.getOrDefault("other")

        /** False for a while after a handshake abroad failed to move to this network. */
        fun handoffWorthTrying(context: Context): Boolean =
            System.currentTimeMillis() - prefs(context).getLong(HANDOFF_MARK + networkKey(context), 0L) >= HANDOFF_PAUSE_MS

        fun rememberHandoff(context: Context, works: Boolean) {
            val key = HANDOFF_MARK + networkKey(context)
            prefs(context).edit().apply { if (works) remove(key) else putLong(key, System.currentTimeMillis()) }.apply()
        }

        const val UDP_WAIT_MS = 22_000L
        /** Short: one bad start must not keep a network that does pass UDP on TCP all day. */
        const val UDP_BLOCK_MS = 60L * 60 * 1000
        /** "2": marks from before a 403 on the probe page counted as an answer are not trusted. */
        private const val UDP_MARK = "blocked2_"
        val UDP_TO_TCP = mapOf("masque-h3" to "masque-h2", "wireguard" to "gool-h2")
        const val PROBE_URL = "http://cp.cloudflare.com/generate_204"
    }
}
