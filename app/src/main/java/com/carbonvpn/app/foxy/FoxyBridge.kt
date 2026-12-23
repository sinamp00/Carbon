package com.carbonvpn.app.foxy

import android.content.Context
import com.carbonvpn.core.engine.AetherEngineDriver
import com.carbonvpn.core.vpn.VpnLogBus
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket

/**
 * First hop for Foxy cities whose every edge address is filtered on the user's network.
 *
 * The filter only blocks the path from the user's ISP to the edge. Carbon's own bridge cores
 * (Falcon/Lantern, MASQUE) leave the country on a different path and reach every city edge, while
 * a Foxy edge reached through them still terminates (and exits) in its own city. Chaining through
 * Foxy itself does not work: the Mozilla proxy only allows CONNECT to ports 80/443, and the
 * edges listen on 2499.
 *
 * The bridge runs as a child process with a loopback SOCKS port. Child processes share the app's
 * uid, which the VPN always excludes, so the bridge never loops through the tunnel. It starts on
 * first use, is shared by the relay and by ping, and stops after a few idle minutes.
 */
internal class FoxyBridge(private val context: Context) {

    private data class Running(
        val driver: AetherEngineDriver, val protocol: String, val port: Int, val workDir: File,
        val network: String = "", val handshakeMs: Long = Long.MAX_VALUE,
    )

    private val lock = Any()
    @Volatile private var running: Running? = null
    @Volatile private var lastUsedMs = 0L
    @Volatile private var leases = 0
    @Volatile private var failedUntilMs = 0L
    /** Bumped for every race and stop, so a late core never revives a bridge that was replaced. */
    @Volatile private var generation = 0

    init {
        Thread({
            while (true) {
                try { Thread.sleep(IDLE_CHECK_MS) } catch (_: InterruptedException) { return@Thread }
                synchronized(lock) {
                    if (leases == 0 && running != null && System.currentTimeMillis() - lastUsedMs > IDLE_STOP_MS) {
                        stopLocked("idle")
                    }
                }
            }
        }, "carbon-foxy-bridge-idle").apply { isDaemon = true }.start()
    }

    /** A socket that dials through the bridge, or null when no bridge can reach [edge]. */
    fun socketFactory(edge: InetSocketAddress, sniHost: String, network: String = ""): (() -> Socket)? {
        val port = ensureRunning(edge, sniHost, network) ?: return null
        lastUsedMs = System.currentTimeMillis()
        // Reads the live core at dial time, so connections made after an upgrade to a faster
        // core use it even through a factory handed out earlier.
        return { Socket(Proxy(Proxy.Type.SOCKS, InetSocketAddress(LOOPBACK, running?.port ?: port))) }
    }

    /** Keeps the bridge alive while a relay depends on it. */
    fun acquire() = synchronized(lock) { leases++; lastUsedMs = System.currentTimeMillis() }

    fun release() = synchronized(lock) {
        leases = (leases - 1).coerceAtLeast(0)
        lastUsedMs = System.currentTimeMillis()
    }

    private fun ensureRunning(edge: InetSocketAddress, sniHost: String, network: String): Int? = synchronized(lock) {
        running?.let { current ->
            if (current.network != network) {
                stopLocked("network changed")
                failedUntilMs = 0L
                return@let
            }
            // A live bridge already proved it reaches the edges. Re-probing every edge here, under
            // the lock, made "ping all" test one city after another through the bridge.
            if (current.driver.isRunning) return current.port
            stopLocked("bridge process exited")
        }
        if (System.currentTimeMillis() < failedUntilMs) return null
        // Start every bridge core at once and serve with the first that reaches the edge, so a
        // core that is slow to start (Lantern bootstraps for 20-30 s on some mobile networks) never
        // holds the connection up. The others keep going: one that reaches the edge later with a
        // clearly faster handshake replaces the first (on Irancell Lantern has about half the
        // latency and twice the throughput of MASQUE, but often starts second).
        val race = ++generation
        // The core that won on this network last time gets a short head start, so a cold start
        // picks it directly instead of serving with another core and switching (a brief stall).
        val preferred = preferredCore(network)
        val gate = Any()
        var winner: Running? = null
        var fallback: Running? = null
        var preferredFailed = false
        var closed = false
        val pending = java.util.concurrent.atomic.AtomicInteger(PROTOCOLS.size)
        val decided = java.util.concurrent.CountDownLatch(1)
        for (protocol in PROTOCOLS) {
            Thread({
                val started = start(protocol)
                val measured = started?.let {
                    val handshakeMs = if (synchronized(gate) { closed }) null else reachMs(it.port, edge, sniHost)
                    handshakeMs?.let { ms -> it.copy(handshakeMs = ms, network = network) }
                }
                if (measured == null) {
                    // The usual best core is out on this network today: serve with whoever waits.
                    val waiting = protocol == preferred && synchronized(gate) { preferredFailed = true; fallback != null }
                    started?.let(::stopProcess)
                    if (waiting) decided.countDown()
                } else {
                    val outcome = synchronized(gate) {
                        when {
                            closed || winner != null -> RaceOutcome.LATE
                            preferred == null || protocol == preferred || preferredFailed -> {
                                winner = measured
                                RaceOutcome.WON
                            }
                            fallback == null -> { fallback = measured; RaceOutcome.FALLBACK }
                            else -> RaceOutcome.LATE
                        }
                    }
                    when (outcome) {
                        RaceOutcome.WON -> decided.countDown()
                        RaceOutcome.FALLBACK -> Thread({
                            try { Thread.sleep(PREFERRED_HEAD_START_MS) } catch (_: InterruptedException) {}
                            decided.countDown()
                        }, "carbon-foxy-bridge-wait").apply { isDaemon = true }.start()
                        RaceOutcome.LATE -> offerUpgrade(race, measured)
                    }
                }
                if (pending.decrementAndGet() == 0) decided.countDown()
            }, "carbon-foxy-bridge-$protocol").apply { isDaemon = true }.start()
        }
        decided.await(START_TIMEOUT_MS + REACH_TIMEOUT_MS + 2_000L, java.util.concurrent.TimeUnit.MILLISECONDS)
        var unused: Running? = null
        val chosen = synchronized(gate) {
            val pick = winner ?: fallback
            if (pick == null) closed = true else winner = pick
            if (fallback != null && fallback !== pick) unused = fallback
            pick
        }
        unused?.let(::stopProcess)
        chosen?.let { picked ->
            running = picked
            if (picked.protocol != preferred && (preferred == null || synchronized(gate) { preferredFailed })) {
                rememberCore(network, picked.protocol)
            }
            VpnLogBus.info("CARBON", "Bridge ${picked.protocol} reaches ${edge.address?.hostAddress} " +
                "(handshake ${picked.handshakeMs} ms); chaining Mozilla through it")
            return picked.port
        }
        failedUntilMs = System.currentTimeMillis() + RETRY_AFTER_FAILURE_MS
        VpnLogBus.warning("CARBON", "No bridge could reach ${edge.address?.hostAddress}")
        null
    }

    /**
     * A core that reached the edge after the race was decided. It takes over when its handshake
     * is clearly faster than the serving core's; otherwise it stops. The replaced core keeps
     * running briefly so requests already in flight on it can finish.
     */
    private fun offerUpgrade(race: Int, candidate: Running) {
        val replaced = synchronized(lock) {
            val current = running
            val better = current != null && race == generation && current.network == candidate.network &&
                candidate.handshakeMs * UPGRADE_RATIO < current.handshakeMs
            if (!better) null else {
                running = candidate
                rememberCore(candidate.network, candidate.protocol)
                VpnLogBus.info("CARBON", "Bridge upgraded to ${candidate.protocol} " +
                    "(handshake ${candidate.handshakeMs} ms vs ${current!!.protocol} ${current.handshakeMs} ms)")
                current
            }
        }
        if (replaced == null) {
            stopProcess(candidate)
            return
        }
        Thread({
            try { Thread.sleep(REPLACED_GRACE_MS) } catch (_: InterruptedException) {}
            stopProcess(replaced)
        }, "carbon-foxy-bridge-retire").apply { isDaemon = true }.start()
    }

    private enum class RaceOutcome { WON, FALLBACK, LATE }

    private val prefs by lazy { context.getSharedPreferences("foxy_bridge", Context.MODE_PRIVATE) }

    /** The core that served best on [network] before (per operator or Wi-Fi), if any. */
    private fun preferredCore(network: String): String? =
        if (network.isBlank()) null else prefs.getString("best_$network", null)?.takeIf { it in PROTOCOLS }

    private fun rememberCore(network: String, protocol: String) {
        if (network.isNotBlank()) prefs.edit().putString("best_$network", protocol).apply()
    }

    private fun start(protocol: String): Running? {
        val port = runCatching { ServerSocket(0).use { it.localPort } }.getOrNull() ?: return null
        // Not the cache dir: Android trims it, and a Lantern without its bootstrap data starts cold.
        val workDir = File(context.noBackupFilesDir, "foxy-bridge/$protocol").apply { mkdirs() }
        val driver = AetherEngineDriver(
            binary = File(context.applicationInfo.nativeLibraryDir, "libaether.so"),
            workDir = workDir,
            onLog = {},
            onUnexpectedExit = {},
            trackGlobalProcesses = false
        )
        val config = JSONObject().put("protocol", protocol).put("localSocksPort", port).toString()
        val ok = runCatching { runBlocking { driver.start(config, null) } }.isSuccess
        if (!ok) return null
        val deadline = System.currentTimeMillis() + START_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline && driver.isRunning) {
            val listening = runCatching {
                Socket().use { it.connect(InetSocketAddress(LOOPBACK, port), 200) }
                true
            }.getOrDefault(false)
            if (listening) return Running(driver, protocol, port, workDir)
            Thread.sleep(150)
        }
        stopProcess(Running(driver, protocol, port, workDir))
        return null
    }

    /**
     * Time of a TLS handshake and first response from the edge through the bridge, or null when it
     * never came back. The core may need a moment after listening; the best of two answered
     * probes is kept so one slow first dial does not decide between cores.
     */
    private fun reachMs(port: Int, edge: InetSocketAddress, sniHost: String): Long? {
        val scanner = FoxyEdgeScanner(socketFactory = { Socket(Proxy(Proxy.Type.SOCKS, InetSocketAddress(LOOPBACK, port))) })
        val address = edge.address ?: return null
        val deadline = System.currentTimeMillis() + REACH_TIMEOUT_MS
        var best: Long? = null
        var answered = 0
        while (System.currentTimeMillis() < deadline && answered < 2) {
            val begin = System.nanoTime()
            if (scanner.probe(address, edge.port, sniHost) != null) {
                val ms = (System.nanoTime() - begin) / 1_000_000
                best = minOf(best ?: ms, ms)
                answered++
            } else if (answered == 0) {
                Thread.sleep(400)
            } else break
        }
        return best
    }

    private fun stopLocked(reason: String) {
        generation++
        val current = running ?: return
        running = null
        VpnLogBus.info("CARBON", "Stopping bridge ${current.protocol} ($reason)")
        stopProcess(current)
    }

    private fun stopProcess(target: Running) {
        runCatching { runBlocking { target.driver.stop() } }
    }

    companion object {
        private val LOOPBACK: InetAddress = InetAddress.getByAddress("127.0.0.1", byteArrayOf(127, 0, 0, 1))
        /** Bridge cores raced against each other; the first serves, a clearly faster one replaces it. */
        private val PROTOCOLS = listOf("argo", "masque-h2")
        private const val START_TIMEOUT_MS = 15_000L
        private const val REACH_TIMEOUT_MS = 12_000L
        private const val IDLE_CHECK_MS = 30_000L
        private const val IDLE_STOP_MS = 4 * 60_000L
        private const val RETRY_AFTER_FAILURE_MS = 60_000L
        /** A later core takes over only when its edge handshake is at least this much faster. */
        private const val UPGRADE_RATIO = 1.25
        private const val REPLACED_GRACE_MS = 8_000L
        /** How long another core waits for this network's usual best core before serving. */
        private const val PREFERRED_HEAD_START_MS = 4_000L
    }
}
