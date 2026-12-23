package com.carbonvpn.app.foxy

import android.content.Context
import android.content.SharedPreferences
import com.carbonvpn.core.vpn.VpnLogBus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.net.SocketFactory

/**
 * Carbon Global's bridge through the user's own Cloudflare Worker (foxhole's bridge, MIT).
 *
 * For networks that drop Mozilla's VPN edges but not Cloudflare: each connection to an edge goes
 * to the Worker as a WebSocket, and the Worker opens the edge's TCP connection and passes the
 * bytes both ways. What it carries is the VPN's own TLS, made with the edge's name and checked
 * here as always, so the Worker sees which edge and how many bytes, never what is in them or the
 * VPN pass.
 *
 * Carbon's relays dial it like the Lantern/Falcon bridge: a loopback SOCKS5 port, served here.
 * Its link is https://<worker>/<key>; the key is the Worker's only lock, so the link is a secret.
 */
class FoxyWorkerBridge(
    context: Context,
    private val socketFactory: () -> SocketFactory = { SocketFactory.getDefault() }
) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(read())
    val state: StateFlow<FoxyWorkerBridgeState> = _state.asStateFlow()

    private val lock = Any()
    @Volatile private var server: ServerSocket? = null
    /** Links that failed, with when they may go first again. */
    private val restingUntil = ConcurrentHashMap<String, Long>()
    /** Links whose Cloudflare day is used up (error 1027), till the next midnight UTC. */
    private val spentUntil = ConcurrentHashMap<String, Long>()
    private val opened = AtomicLong(0)

    val usable: Boolean get() = _state.value.let { it.enabled && it.links.isNotEmpty() }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .socketFactory(socketFactory())
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(25, TimeUnit.SECONDS)
            .build()
    }

    private fun read(): FoxyWorkerBridgeState {
        var key = prefs.getString(KEY_KEY, null).orEmpty()
        if (key.isBlank()) {
            key = newKey()
            prefs.edit().putString(KEY_KEY, key).apply()
        }
        val today = java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString()
        return FoxyWorkerBridgeState(
            enabled = prefs.getBoolean(KEY_ON, false),
            always = prefs.getBoolean(KEY_ALWAYS, false),
            key = key,
            links = prefs.getString(KEY_LINKS, "").orEmpty().split('\n').mapNotNull { parseLink(it) },
            usedToday = if (prefs.getString(KEY_USED_DAY, null) == today) prefs.getInt(KEY_USED, 0) else 0,
            lastOkAtMs = prefs.getLong(KEY_OK_AT, 0L),
            lastError = prefs.getString(KEY_ERROR, null)
        )
    }

    private fun publish() { _state.value = read() }

    fun setEnabled(on: Boolean) {
        prefs.edit().putBoolean(KEY_ON, on).apply(); publish()
        if (!on) stop()
    }

    /**
     * Adds a bridge from its link, or from the Worker's bare address (this phone's key is then
     * put after it, as the copied code has it). False when it is neither.
     */
    fun addLink(raw: String): Boolean {
        val t = raw.trim()
        val link = parseLink(t) ?: run {
            val host = Regex("^(?:https?://)?([A-Za-z0-9.-]+\\.[A-Za-z]{2,})/?$").find(t)?.groupValues?.get(1) ?: return false
            parseLink("https://$host/${_state.value.key}")
        } ?: return false
        val list = _state.value.links
        if (link in list) return true
        prefs.edit().putString(KEY_LINKS, (list + link).joinToString("\n")).putBoolean(KEY_ON, true).apply()
        publish()
        return true
    }

    fun removeLink(link: String) {
        prefs.edit().putString(KEY_LINKS, (_state.value.links - link).joinToString("\n")).apply()
        publish()
        if (_state.value.links.isEmpty()) { stop(); setAlways(false) }
    }

    /** Use the Worker even where Mozilla's servers can be reached. */
    fun setAlways(on: Boolean) { prefs.edit().putBoolean(KEY_ALWAYS, on).apply(); publish() }

    val forced: Boolean get() = usable && _state.value.always

    fun regenerateKey() { prefs.edit().putString(KEY_KEY, newKey()).apply(); publish() }

    /** The Worker's code, with this phone's key in it. */
    fun workerCode(): String = runCatching {
        appContext.assets.open("bridge/worker.js").bufferedReader().use { it.readText() }
    }.getOrDefault("").replace("const KEY = \"YOUR_KEY\";", "const KEY = \"${_state.value.key}\";")

    /** Asks the Worker for its version line; the round trip in ms, or why it failed. */
    fun check(link: String): Result<Long> = runCatching {
        val started = System.currentTimeMillis()
        client.newCall(Request.Builder().url(link).header("User-Agent", "Mozilla/5.0").build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            when {
                r.code == 404 -> throw IOException("key")
                r.code == 429 && cloudflareSpent(r.code, text) -> throw IOException("spent")
                !r.isSuccessful || !Regex("bridge \\d+").containsMatchIn(text) -> throw IOException("HTTP ${r.code}")
            }
        }
        System.currentTimeMillis() - started
    }.onSuccess { noteOk() }.onFailure { noteError(it.message ?: "error") }

    // ── The loopback SOCKS5 port the relays dial ────────────────────────────────────────────

    /** A socket factory that reaches [edge] through the Worker, or null when no bridge is set up. */
    fun socketFactoryFor(edge: InetSocketAddress): (() -> Socket)? {
        if (!usable) return null
        if (!carries(edge.hostString, edge.port)) return null
        val port = ensureServer() ?: return null
        return { Socket(Proxy(Proxy.Type.SOCKS, InetSocketAddress(LOOPBACK, port))) }
    }

    /** The loopback SOCKS5 port, for Mozilla's control calls when they cannot connect directly. */
    fun socksPort(): Int? = if (usable) ensureServer() else null

    fun stop() = synchronized(lock) {
        runCatching { server?.close() }
        server = null
    }

    private fun ensureServer(): Int? = synchronized(lock) {
        server?.takeIf { !it.isClosed }?.let { return it.localPort }
        val ss = runCatching { ServerSocket(0, 64, LOOPBACK) }.getOrNull() ?: return null
        server = ss
        Thread({ acceptLoop(ss) }, "carbon-worker-bridge").apply { isDaemon = true }.start()
        ss.localPort
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (!ss.isClosed) {
            val s = runCatching { ss.accept() }.getOrNull() ?: break
            Thread({ serve(s) }, "carbon-worker-conn").apply { isDaemon = true }.start()
        }
    }

    /** One SOCKS5 CONNECT, carried over a WebSocket to the Worker. */
    private fun serve(local: Socket) {
        local.tcpNoDelay = true
        val input = DataInputStream(local.getInputStream())
        val out = local.getOutputStream()
        try {
            if (input.readUnsignedByte() != 5) throw IOException("not socks5")
            val methods = input.readUnsignedByte()
            input.skipBytes(methods)
            out.write(byteArrayOf(5, 0)); out.flush()
            if (input.readUnsignedByte() != 5 || input.readUnsignedByte() != 1) throw IOException("not connect")
            input.readUnsignedByte()
            val host = when (input.readUnsignedByte()) {
                1 -> ByteArray(4).also { input.readFully(it) }.let { InetAddress.getByAddress(it).hostAddress!! }
                3 -> ByteArray(input.readUnsignedByte()).also { input.readFully(it) }.toString(Charsets.US_ASCII)
                4 -> "[" + ByteArray(16).also { input.readFully(it) }.let { InetAddress.getByAddress(it).hostAddress!! } + "]"
                else -> throw IOException("bad address")
            }
            val port = input.readUnsignedShort()
            if (!carries(host.trim('[', ']'), port)) { reply(out, 2); return }
            val ws = open(host, port, local, out)
            if (ws == null) { reply(out, 5); return }
            reply(out, 0)
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (!ws.send(buf.toByteString(0, n))) break
                // Keep the WebSocket's own queue short, so a slow Worker slows the app down instead of filling memory.
                while (ws.queueSize() > 1_048_576L) Thread.sleep(5)
            }
            ws.close(1000, null)
        } catch (_: Exception) {
        } finally {
            runCatching { local.close() }
        }
    }

    private fun reply(out: OutputStream, code: Int) {
        runCatching { out.write(byteArrayOf(5, code.toByte(), 0, 1, 0, 0, 0, 0, 0, 0)); out.flush() }
    }

    /** A WebSocket to the Worker for [host]:[port], trying the user's links in turn; null when none opened. */
    private fun open(host: String, port: Int, local: Socket, out: OutputStream): WebSocket? {
        val now = System.currentTimeMillis()
        val links = _state.value.links
        val order = links.filter { (spentUntil[it] ?: 0L) <= now }
            .sortedBy { if ((restingUntil[it] ?: 0L) > now) 1 else 0 }
            .ifEmpty { links }
        // Spread connections over the user's Workers (each Cloudflare account has its own day).
        val start = (opened.getAndIncrement() % order.size.coerceAtLeast(1)).toInt()
        val rotated = order.drop(start) + order.take(start)
        for (link in rotated) {
            val target = URLEncoder.encode("$host:$port", "UTF-8").replace("+", "%20")
            val url = link.replaceFirst("https://", "wss://") + "/" + target
            val ready = CountDownLatch(1)
            val ok = AtomicBoolean(false)
            val closed = AtomicBoolean(false)
            val taken = AtomicLong(0)
            var lastAck = 0L
            val ws = client.newWebSocket(Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build(),
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) { ok.set(true); ready.countDown() }
                    override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                        try {
                            bytes.write(out); out.flush()
                        } catch (_: IOException) {
                            webSocket.cancel(); return
                        }
                        val total = taken.addAndGet(bytes.size.toLong())
                        // Tell the Worker how much has arrived, so it reads more from the edge (its window is 2 MB).
                        if (total - lastAck >= ACK_EVERY) { lastAck = total; webSocket.send(total.toString()) }
                    }
                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null) }
                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { finish() }
                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        if (!ok.get()) {
                            val body = runCatching { response?.peekBody(2048)?.string() }.getOrNull().orEmpty()
                            if (cloudflareSpent(response?.code, body)) spentUntil[link] = nextUtcMidnight()
                            noteError(response?.code?.let { "HTTP $it" } ?: (t.message ?: "error"))
                        }
                        ready.countDown(); finish()
                    }
                    private fun finish() {
                        if (closed.compareAndSet(false, true) && ok.get()) runCatching { local.shutdownOutput() }
                    }
                })
            if (ready.await(15, TimeUnit.SECONDS) && ok.get()) {
                restingUntil.remove(link)
                count()
                return ws
            }
            ws.cancel()
            restingUntil[link] = now + 60_000L
        }
        VpnLogBus.warning("CARBON", "Worker bridge: no Worker opened $host:$port")
        return null
    }

    private fun count() {
        val today = java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString()
        val used = if (prefs.getString(KEY_USED_DAY, null) == today) prefs.getInt(KEY_USED, 0) else 0
        prefs.edit().putString(KEY_USED_DAY, today).putInt(KEY_USED, used + 1)
            .putLong(KEY_OK_AT, System.currentTimeMillis()).remove(KEY_ERROR).apply()
        // Publishing on every connection would redraw the screen constantly; every tenth is enough.
        if (used % 10 == 0) publish()
    }

    private fun noteOk() { prefs.edit().putLong(KEY_OK_AT, System.currentTimeMillis()).remove(KEY_ERROR).apply(); publish() }
    private fun noteError(msg: String) { prefs.edit().putString(KEY_ERROR, msg.take(120)).apply(); publish() }

    companion object {
        private const val PREFS = "foxy_worker_bridge"
        private const val KEY_ON = "on"
        private const val KEY_ALWAYS = "always"
        private const val KEY_KEY = "key"
        private const val KEY_LINKS = "links"
        private const val KEY_USED = "used"
        private const val KEY_USED_DAY = "used_day"
        private const val KEY_OK_AT = "ok_at"
        private const val KEY_ERROR = "error"
        private const val ACK_EVERY = 256 * 1024L
        private val LOOPBACK: InetAddress = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))

        /** Cloudflare's free plan: requests a day for all of an account's Workers. */
        const val DAILY_QUOTA = 100_000
        const val VPN_PORT = 2499

        /** Mozilla's and GitHub's hosts Carbon's own calls may take through the Worker, on 443. */
        val CONTROL_HOSTS = setOf(
            "vpn.mozilla.org", "api.accounts.firefox.com", "accounts.firefox.com",
            "firefox.settings.services.mozilla.com", "raw.githubusercontent.com"
        )

        /** `raw` as a bridge link is kept, https://name[:port]/key, or null. Pure. */
        fun parseLink(raw: String): String? {
            val t = raw.trim()
            if (t.isEmpty() || t.length > 300) return null
            val u = runCatching { URI(t) }.getOrNull() ?: return null
            if (!u.scheme.equals("https", true) || u.host.isNullOrBlank() || u.userInfo != null) return null
            val key = (u.rawPath ?: "").trim('/')
            if (!Regex("^[A-Za-z0-9_-]{8,128}$").matches(key)) return null
            val port = if (u.port > 0 && u.port != 443) ":${u.port}" else ""
            return "https://${u.host.lowercase()}$port/$key"
        }

        /** The Cloudflare account a workers.dev link is on (<worker>.<account>.workers.dev), or null. Pure. */
        fun accountOf(link: String): String? {
            val host = runCatching { URI(link).host }.getOrNull()?.lowercase() ?: return null
            return Regex("^[^.]+\\.([^.]+)\\.workers\\.dev$").find(host)?.groupValues?.get(1)
        }

        /**
         * Whether Carbon sends [host]:[port] through the Worker: a Mozilla VPN edge on 2499, or one of
         * Mozilla's control hosts on 443. Nothing else, so the loopback port is no open proxy. Pure.
         */
        fun carries(host: String, port: Int): Boolean {
            val h = host.lowercase()
            val edge = Regex("^[a-z0-9-]{1,40}\\.m1\\.fastly-masque\\.net$").matches(h) ||
                Regex("^23\\.235\\.42\\.(\\d{1,3})$").find(h)?.groupValues?.get(1)?.toInt()?.let { it in 0..255 } == true
            return (port == VPN_PORT && edge) || (port == 443 && h in CONTROL_HOSTS)
        }

        /** Cloudflare's "this Worker's day is used up" (error 1027), told from a site's own 429. Pure. */
        fun cloudflareSpent(status: Int?, body: String): Boolean =
            status == 429 && Regex("error code:?\\s*1027|\\b1027\\b[\\s\\S]*cloudflare|cloudflare[\\s\\S]*\\b1027\\b", RegexOption.IGNORE_CASE).containsMatchIn(body)

        fun nextUtcMidnight(): Long {
            val now = java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC)
            return now.toLocalDate().plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        }

        fun newKey(): String = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(ByteArray(24).also { SecureRandom().nextBytes(it) })
    }
}

data class FoxyWorkerBridgeState(
    val enabled: Boolean = false,
    val always: Boolean = false,
    val key: String = "",
    val links: List<String> = emptyList(),
    val usedToday: Int = 0,
    val lastOkAtMs: Long = 0L,
    val lastError: String? = null
)
