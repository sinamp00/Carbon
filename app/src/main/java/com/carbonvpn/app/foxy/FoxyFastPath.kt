package com.carbonvpn.app.foxy

import android.content.Context
import com.carbonvpn.app.core.CarbonEngineController
import com.carbonvpn.app.core.UnderlyingNetwork
import com.carbonvpn.core.config.builder.FoxyTunnelConfig
import com.carbonvpn.core.engine.AetherEngineDriver
import com.carbonvpn.core.vpn.VpnLogBus
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * A second road to Mozilla's servers, for networks that let them through but slow them down.
 *
 * On Irancell's 5G (2026-12-23) the line did 50 MB/s and Mozilla's servers 1.5, however many
 * connections shared it. A Cloudflare tunnel opened straight from the line gave 18; one whose
 * handshake goes through Mozilla, so that Cloudflare takes it for a caller abroad, gave 36 to 54.
 * So once the ordinary relay is up, this opens such a tunnel beside it, times both with a few
 * megabytes, and sends new connections the faster way. Nothing already open is touched, the exit
 * stays Mozilla's, and UDP keeps to the ordinary road.
 */
internal class FoxyFastPath(
    private val context: Context,
    private val chosen: () -> String,
    private val network: () -> String,
    /** The running relay, or null when there is none to help. */
    private val main: () -> FoxyConnectRelay?,
    /** An HTTP/2 relay that dials its server through the given SOCKS port. */
    private val relayThrough: (config: FoxyTunnelConfig, socksPort: Int) -> FoxyConnectRelay,
    /** The same over HTTP/1.1, for uploads. */
    private val uploadRelayThrough: (config: FoxyTunnelConfig, socksPort: Int) -> FoxyConnectRelay,
) {
    enum class Mode { AUTO, ALWAYS, OFF }

    /**
     * Mozilla's servers take 64 KB of an HTTP/2 upload at a time and then wait for their own
     * answer to come back, which holds one upload near 0.3 MB/s however fast the line is. A
     * connection of its own over HTTP/1.1 has no such limit, but costs a handshake: so only
     * places that are sent a lot get one, and the relay for it starts with the first of them.
     */
    private inner class Road(val driver: AetherEngineDriver, val relay: FoxyConnectRelay, private val socksPort: Int) {
        private var uploads: FoxyConnectRelay? = null
        private var noUploadsUntil = 0L
        private var stopped = false
        private var renewed = ""

        fun open(authority: String, early: ByteArray): FoxyRelayStream {
            if (FoxyRoadChoice.uploads(authority)) uploadRelay()?.let { up ->
                try {
                    return up.openStream(authority, early)
                } catch (rejected: FoxyRelayRejectedException) {
                    throw rejected
                } catch (e: java.io.IOException) {
                    VpnLogBus.info("CARBON", "Upload connection failed, using the shared one: ${e.message}")
                }
            }
            return relay.openStream(authority, early)
        }

        @Synchronized private fun uploadRelay(): FoxyConnectRelay? {
            uploads?.let { return it }
            if (stopped || System.currentTimeMillis() < noUploadsUntil) return null
            val config = relay.currentConfig ?: return null
            return runCatching { uploadRelayThrough(config, socksPort).also { it.start(config); it.updateJwt(renewed) } }
                .onFailure { noUploadsUntil = System.currentTimeMillis() + 60_000L }.getOrNull()
                ?.also { uploads = it; VpnLogBus.info("CARBON", "Fast road: uploads have connections of their own") }
        }

        /** Started again from the relay's present config when next needed. */
        @Synchronized fun dropUploads() { uploads?.let { runCatching { it.stop() } }; uploads = null }

        @Synchronized fun updateJwt(jwt: String) { renewed = jwt; relay.updateJwt(jwt); uploads?.updateJwt(jwt) }

        fun stop() { synchronized(this) { stopped = true }; runCatching { relay.stop() }; dropUploads() }
    }

    private val prefs = context.getSharedPreferences("carbon_fast_path", Context.MODE_PRIVATE)
    private val generation = AtomicInteger(0)
    @Volatile private var road: Road? = null
    @Volatile private var looking = false
    @Volatile private var lastLost = 0L
    @Volatile private var lostWait = 8_000L

    private val _speeds = MutableStateFlow<Pair<Double, Double>?>(null)
    /** The ordinary and the fast road's megabytes a second, while the fast one is in use. */
    val speeds: StateFlow<Pair<Double, Double>?> = _speeds.asStateFlow()

    private val mode: Mode get() = runCatching { Mode.valueOf(chosen()) }.getOrDefault(Mode.AUTO)

    /** The setting changed: it applies to the running connection at once. */
    fun modeChanged() { if (mode == Mode.OFF) stop() else if (road == null) begin() }

    /** Looks for a faster road in the background. Called once the relay carries traffic. */
    fun begin() {
        val turn = generation.incrementAndGet()
        close()
        if (mode == Mode.OFF) return
        // 4G and 5G are one network to the phone, and only one of them may be slowed down: a big
        // download on the ordinary road is the moment to look again.
        FoxyRoadChoice.onHeavy = { if (generation.get() == turn && road == null && !looking) Thread({ consider(PLAIN_WHEN_BUSY_MS) }, "carbon-fast-path").apply { isDaemon = true }.start() }
        Thread({
            // The first pages after connecting come first.
            Thread.sleep(3_000)
            if (generation.get() == turn) consider()
        }, "carbon-fast-path").apply { isDaemon = true }.start()
    }

    fun stop() { generation.incrementAndGet(); FoxyRoadChoice.onHeavy = null; close() }

    fun updateJwt(jwt: String) { road?.updateJwt(jwt) }

    /** The ordinary relay moved to another server: this one follows, or steps aside. */
    fun retarget(config: FoxyTunnelConfig) {
        val r = road ?: return
        if (runCatching { r.relay.retarget(config); r.dropUploads() }.isFailure) close()
    }

    private fun close() {
        val r = road ?: return
        road = null
        _speeds.value = null
        main()?.detour = null
        r.stop()
        Thread({ runCatching { runBlocking { r.driver.stop() } } }, "carbon-fast-path-stop").start()
    }

    private fun consider(plainFor: Long = PLAIN_FOR_MS) {
        synchronized(this) { if (looking || road != null) return; looking = true }
        val turn = generation.get()
        fun wanted() = generation.get() == turn && main()?.isRunning == true
        try {
            val relay = main() ?: return
            val config = relay.currentConfig ?: return
            if (FoxyTlsSupport.hasUpstreamProxy(config) || config.customEdgeAddress.isNotBlank()) return
            val key = network()
            val always = mode == Mode.ALWAYS
            val now = System.currentTimeMillis()
            // A network where the ordinary road was as good is left alone for a while: looking costs data.
            if (!always && now - prefs.getLong("plain_$key", 0L) in 0 until plainFor) return
            val known = always || now - prefs.getLong("fast_$key", 0L) in 0 until FAST_FOR_MS
            val plain = if (known) 0.0 else measure(relay.localPort)
            if (!known && plain >= GOOD_ENOUGH) { prefs.edit().putLong("plain_$key", now).apply(); return }
            if (!wanted()) return
            val built = build(config, key, ::wanted) ?: return
            val fast = if (known) 0.0 else measure(built.relay.localPort)
            val take = known || (fast >= plain * WORTH_IT && fast - plain >= 1.0)
            VpnLogBus.info("CARBON", if (known) "Fast road to Mozilla in use" else
                "Mozilla straight ${"%.1f".format(plain)} MB/s, inside Cloudflare ${"%.1f".format(fast)} MB/s: ${if (take) "taking the second" else "staying"}")
            if (!always) prefs.edit().putLong(if (take) "fast_$key" else "plain_$key", if (known) prefs.getLong("fast_$key", now) else now).apply()
            if (!take || !wanted()) { discard(built); return }
            FoxyRoadChoice.everything = always
            synchronized(this) { road = built }
            relay.onDetourLost = { _ -> lost() }
            relay.detour = built::open
            _speeds.value = plain to fast
        } catch (e: Exception) {
            VpnLogBus.info("CARBON", "No fast road to Mozilla: ${e.message}")
        } finally {
            looking = false
        }
    }

    /** The tunnel fell. The line itself is often fine, so look again soon, and less and less often if it keeps falling. */
    private fun lost() {
        val turn = generation.get()
        close()
        val now = System.currentTimeMillis()
        lostWait = if (now - lastLost > 10 * 60_000L) 8_000L else minOf(lostWait * 3, 10 * 60_000L)
        lastLost = now
        Thread({ Thread.sleep(lostWait); if (generation.get() == turn) consider() }, "carbon-fast-path").apply { isDaemon = true }.start()
    }

    private fun discard(r: Road) {
        r.stop()
        runCatching { runBlocking { r.driver.stop() } }
    }

    /** Cloudflare's tunnel with a Mozilla relay on top; the way that worked here before goes first. */
    private fun build(config: FoxyTunnelConfig, key: String, wanted: () -> Boolean): Road? {
        val v6 = UnderlyingNetwork.hasIpv6(context)
        // "via": the handshake goes through the ordinary relay, which needs its UDP.
        val ways = listOf("via-v6", "via-v4", "h3-v6", "h3", "h2").filter { v6 || !it.endsWith("v6") }
            .sortedBy { if (it == prefs.getString("road_$key", null)) 0 else 1 }
        val helper = main()?.localPort ?: return null
        for (way in ways) {
            if (!wanted()) return null
            val port = ServerSocket(0).use { it.localPort }
            val dir = File(context.noBackupFilesDir, "mozilla-fast").apply { mkdirs() }
            // The engine's own registration with Cloudflare serves here too.
            File(context.noBackupFilesDir, "carbon-engine").listFiles { f -> f.name.startsWith("aether") && f.name.endsWith(".toml") && "lastconn" !in f.name }
                ?.forEach { src -> File(dir, src.name).let { if (!it.exists()) runCatching { src.copyTo(it) } } }
            val driver = AetherEngineDriver(
                binary = File(context.applicationInfo.nativeLibraryDir, "libaether.so"), workDir = dir,
                onLog = {}, onUnexpectedExit = { if (road != null) lost() }, trackGlobalProcesses = false,
            )
            val json = JSONObject().put("protocol", if (way == "h2") "masque-h2" else "masque-h3").put("localSocksPort", port).put("prefer_v6", v6)
            if (way.startsWith("via")) json.put(CarbonEngineController.HANDSHAKE_VIA, "socks5://127.0.0.1:$helper").put("handshake_v6", way == "via-v6")
            if (way == "h3-v6") json.put("peer", FAST_PEER).put("force_custom_peer", true)
            if (CarbonEngineController.oobLine(context)) json.put(CarbonEngineController.OOB_LINE, true)
            val up = runCatching {
                runBlocking { driver.start(json.toString(), null) }
                val until = System.currentTimeMillis() + if (way.startsWith("via") || way == "h3-v6") 6_000 else 14_000
                var open = false
                while (!open && wanted() && driver.isRunning && System.currentTimeMillis() < until) {
                    open = carries(port)
                    if (!open) Thread.sleep(300)
                }
                open
            }.getOrDefault(false)
            val relay = if (up) runCatching { relayThrough(config, port).also { it.start(config) } }.getOrNull() else null
            if (relay != null) {
                prefs.edit().putString("road_$key", way).apply()
                VpnLogBus.info("CARBON", "Fast road built ($way)")
                return Road(driver, relay, port)
            }
            runCatching { runBlocking { driver.stop() } }
        }
        return null
    }

    private fun client(port: Int, seconds: Long) = OkHttpClient.Builder()
        .proxy(Proxy(Proxy.Type.SOCKS, InetSocketAddress(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), port)))
        .connectTimeout(seconds, TimeUnit.SECONDS).readTimeout(seconds, TimeUnit.SECONDS).build()

    private fun carries(port: Int): Boolean = runCatching {
        client(port, 2).newCall(Request.Builder().url("http://cp.cloudflare.com/generate_204").build()).execute().use { it.code == 204 || it.header("cf-ray") != null }
    }.getOrDefault(false)

    /** The first site turns callers away when it has seen too many, which says nothing about the road. */
    private fun measure(port: Int): Double {
        for (url in SPEED_FILES) measure(port, url).let { if (it > 0.0) return it }
        return 0.0
    }

    /** Megabytes a second through a local SOCKS port: three downloads, two megabytes each at most, two seconds at most. */
    private fun measure(port: Int, url: String): Double {
        val client = client(port, 5)
        val total = AtomicLong(0)
        val first = AtomicLong(0)
        val last = AtomicLong(0)
        val threads = List(3) {
            Thread {
                runCatching {
                    client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                        if (!response.isSuccessful) return@use
                        val input = response.body?.byteStream() ?: return@use
                        val buffer = ByteArray(32 * 1024)
                        var mine = 0
                        while (mine < 2_000_000) {
                            val n = input.read(buffer)
                            val now = System.nanoTime()
                            first.compareAndSet(0, now)
                            if (n < 0 || now - first.get() > 2_000_000_000L) break
                            mine += n
                            total.addAndGet(n.toLong())
                            last.set(now)
                        }
                    }
                }
            }.apply { isDaemon = true; start() }
        }
        threads.forEach { it.join(9_000) }
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
        val seconds = (last.get() - first.get()) / 1e9
        return if (seconds <= 0.02) 0.0 else total.get() / 1e6 / seconds
    }

    private companion object {
        val SPEED_FILES = listOf("https://speed.cloudflare.com/__down?bytes=2000000", "https://ash-speed.hetzner.com/100MB.bin")
        /** Cloudflare's gateway on a UDP port Irancell's mobile data leaves alone. */
        const val FAST_PEER = "[2606:4700:103::1]:8443"
        /** Faster than this, the ordinary road is not worth replacing. */
        const val GOOD_ENOUGH = 5.0
        const val WORTH_IT = 1.6
        const val PLAIN_FOR_MS = 2 * 3_600_000L
        const val PLAIN_WHEN_BUSY_MS = 20 * 60_000L
        const val FAST_FOR_MS = 12 * 3_600_000L
    }
}
