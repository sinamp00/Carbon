package com.carbonvpn.app.foxy

import android.os.Build
import com.carbonvpn.core.config.builder.FoxyTunnelConfig
import com.carbonvpn.core.vpn.VpnLogBus
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/** Raised when a tunnel edge rejects a CONNECT stream (e.g., 401/407 JWT expiry or HTTP 5xx). */
internal class FoxyRelayRejectedException(
    val statusCode: Int,
    protocol: String
) : IOException("$protocol CONNECT rejected with status=$statusCode")

/** Bidirectional multiplexed stream handle consumed by [FoxySocksLoopbackRelay]. */
internal interface FoxyRelayStream {
    fun read(buf: ByteArray): Int
    fun write(buf: ByteArray, len: Int)
    fun sendEof()
    fun reset()
    fun close()
}

/** Contract shared by HTTP/2 and HTTP/3 CONNECT loopback relays managed by [FoxyManager]. */
internal interface FoxyConnectRelay {
    val isRunning: Boolean
    val localPort: Int
    /** The edge the relay currently dials. */
    val currentConfig: FoxyTunnelConfig?
    /** Told whenever a session to the edge came up or could not be opened at all. */
    var healthListener: FoxyRelayHealthListener?
    /** True when the edge session proxies UDP too (connect-udp, HTTP/3 only). */
    val carriesUdp: Boolean get() = false
    /** Where new connections go instead, while there is a faster road ([FoxyFastPath]). */
    var detour: ((authority: String, early: ByteArray) -> FoxyRelayStream)?
    var onDetourLost: ((String) -> Unit)?
    /** [early] is what the client said first; it travels with the request, a round trip sooner. */
    fun openStream(authority: String, early: ByteArray): FoxyRelayStream
    fun start(config: FoxyTunnelConfig): Int
    fun updateJwt(newJwt: String)
    /**
     * Moves the running relay to another edge without changing its local port, so the core keeps
     * running: open sessions are retired and the next connection dials [config]. Throws when the
     * new edge cannot be reached; the relay then stays on the old one.
     */
    fun retarget(config: FoxyTunnelConfig)
    fun stop()
}

internal interface FoxyRelayHealthListener {
    fun onSessionOpened(config: FoxyTunnelConfig)
    fun onSessionFailed(config: FoxyTunnelConfig, error: Throwable)
}

private val NOTHING = ByteArray(0)
/** A greeting is there within a millisecond or two; whoever stays silent waits this long once. */
private const val EARLY_WAIT_MS = 80
private const val MAX_EARLY_BYTES = 16_000
/** So long without one connection getting through, and the faster road counts as gone. */
private const val DETOUR_SILENT_MS = 12_000L

/** Live transport snapshot published to Settings > Mozilla while a relay is running. */
data class FoxyLiveStatus(
    val protocol: String,
    val sni: String,
    val edgeIp: String,
    val port: Int,
    val poolSize: Int,
    val maxPool: Int,
    val resumed: Boolean,
    val lastHandshakeMs: Long
)

/**
 * Reusable SOCKS5 loopback front-end (`127.0.0.1:ephemeral`) shared by HTTP/2 and HTTP/3
 * CONNECT relays so accept/SOCKS5/bidirectional-pump/thread-pool lifecycle lives in one place.
 */
private const val MAX_RELAY_THREADS = 1024
private const val USAGE_FLUSH_BYTES = 1L shl 20
private val DIRECT_PUSH_PORTS_TO_443 = setOf(5228, 5229, 5230)
private val FALLBACK_PUSH_PORTS_TO_443 = setOf(5222, 5223, 5228, 5229, 5230)
private val PROXY_PORT_REJECT_CODES = setOf(403, 405, 502)

internal fun isGooglePushHost(host: String): Boolean {
    val h = host.trim().lowercase(Locale.US).trimEnd('.')
    return h == "mtalk.google.com" ||
        h == "mobile-gtalk.l.google.com" ||
        h == "android.clients.google.com" ||
        (h.startsWith("alt") && h.endsWith("-mtalk.google.com"))
}

internal class FoxySocksLoopbackRelay(
    private val logTag: String,
    private val protocolLabel: String,
    private val threadPrefix: String,
    private val openOwn: (authority: String, early: ByteArray) -> FoxyRelayStream,
    /** Null when the relay's protocol carries no UDP: ASSOCIATE is then refused. */
    private val openUdp: FoxyUdpOpener? = null,
    private val onStopped: () -> Unit = {}
) {
    private val running = AtomicBoolean(false)
    private val workerSeq = AtomicInteger(0)
    private val detourFailures = AtomicInteger(0)
    @Volatile private var detourWorkedAt = 0L

    /** Told when the faster road was given up, with the reason. */
    @Volatile var onDetourLost: ((String) -> Unit)? = null

    @Volatile
    var detour: ((String, ByteArray) -> FoxyRelayStream)? = null
        set(value) { detourFailures.set(0); detourWorkedAt = System.currentTimeMillis(); field = value }

    /** By the faster road when there is one, and by the relay's own whenever that one fails. */
    private fun openStream(authority: String, early: ByteArray): FoxyRelayStream {
        val other = detour ?: return openOwn(authority, early)
        if (!FoxyRoadChoice.wantsFast(authority)) return openOwn(authority, early)
        return try {
            other(authority, early).also { detourFailures.set(0); detourWorkedAt = System.currentTimeMillis() }
        } catch (rejected: FoxyRelayRejectedException) {
            throw rejected // the server's answer about this address, the same on either road
        } catch (e: IOException) {
            // An address that answers nobody fails here as well: only a run of failures with
            // nothing getting through in between means the road itself is gone.
            if (detourFailures.incrementAndGet() >= 4 && System.currentTimeMillis() - detourWorkedAt > DETOUR_SILENT_MS && detour != null) {
                detour = null
                VpnLogBus.warning(logTag, "The fast road stopped answering; back to the ordinary one (${e.message})")
                onDetourLost?.invoke(e.message.orEmpty())
            }
            openOwn(authority, early)
        }
    }

    private val executorRef = AtomicReference<ExecutorService?>(null)

    @Volatile
    private var serverSocket: ServerSocket? = null

    val isRunning: Boolean
        get() = running.get()

    val localPort: Int
        get() = serverSocket?.localPort ?: 0

    fun submit(task: Runnable) {
        val pool = executorRef.get()
            ?: throw IOException("$protocolLabel relay executor is not active")
        pool.submit(task)
    }

    fun start(preWarmSession: () -> Unit): Int {
        stop()
        // Two threads per proxied connection (upload + download). 256 capped the relay at ~127 open
        // connections; a phone with a browser and a few messengers passes that, and the rest were
        // refused (RejectedExecutionException) and looked like random stalls.
        val pool = ThreadPoolExecutor(
            8,
            MAX_RELAY_THREADS,
            30L,
            TimeUnit.SECONDS,
            SynchronousQueue(),
            ThreadFactory { r ->
                Thread(r, "$threadPrefix-${workerSeq.incrementAndGet()}").apply { isDaemon = true }
            }
        ).apply {
            allowCoreThreadTimeOut(true)
        }
        executorRef.set(pool)

        val ipv4Loopback = InetAddress.getByAddress("127.0.0.1", byteArrayOf(127, 0, 0, 1))
        val server = ServerSocket(0, 64, ipv4Loopback)
        serverSocket = server
        running.set(true)

        try {
            preWarmSession()
        } catch (t: Throwable) {
            stop()
            throw t
        }

        pool.submit { acceptLoop(server) }
        VpnLogBus.info(
            logTag,
            "Local $protocolLabel SOCKS5 relay listening on ${server.inetAddress.hostAddress}:${server.localPort}"
        )
        return server.localPort
    }

    fun stop() {
        val wasRunning = running.getAndSet(false)
        val closingPort = serverSocket?.localPort
        if (wasRunning && closingPort != null) {
            val caller = Throwable().stackTrace.getOrNull(2)?.let {
                "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}"
            } ?: "unknown"
            VpnLogBus.info(logTag, "Stopping local $protocolLabel SOCKS5 relay on 127.0.0.1:$closingPort ($caller)")
        }
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { onStopped() }
        executorRef.getAndSet(null)?.let { pool ->
            runCatching { pool.shutdownNow() }
        }
    }

    private fun acceptLoop(server: ServerSocket) {
        try {
            while (running.get() && !server.isClosed) {
                val client = try {
                    server.accept()
                } catch (_: IOException) {
                    if (!running.get() || server.isClosed) break
                    continue
                }
                val pool = executorRef.get()
                if (pool == null || pool.isShutdown) {
                    runCatching { client.close() }
                    break
                }
                runCatching {
                    pool.submit { handleSocksClient(client) }
                }.onFailure {
                    runCatching { client.close() }
                }
            }
        } catch (t: Throwable) {
            if (running.get()) {
                VpnLogBus.warning(logTag, "$protocolLabel relay accept loop ended unexpectedly: ${t.message}")
            }
        }
    }

    private fun openConnectWithPushFallback(host: String, port: Int, early: ByteArray): FoxyRelayStream {
        // Mozilla's web-only proxy rejects non-web ports (e.g. 5228); Google FCM serves the
        // identical MCS TLS protocol on port 443.
        if (port in DIRECT_PUSH_PORTS_TO_443 && isGooglePushHost(host)) {
            return openStream("$host:443", early)
        }
        val authority = "$host:$port"
        return try {
            openStream(authority, early)
        } catch (rejected: FoxyRelayRejectedException) {
            if (port in FALLBACK_PUSH_PORTS_TO_443 && rejected.statusCode in PROXY_PORT_REJECT_CODES) {
                VpnLogBus.info(logTag, "$protocolLabel $authority rejected (${rejected.statusCode}); retrying on port 443")
                openStream("$host:443", early)
            } else {
                throw rejected
            }
        }
    }

    /** The request's own address is the client's guess at its source; only the reply's matters. */
    private fun serveUdpAssociation(sock: Socket, input: java.io.InputStream, output: java.io.OutputStream, open: FoxyUdpOpener) {
        val association = FoxyUdpAssociation(open, ::submit)
        try {
            association.start()
            val port = association.localPort
            output.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 127, 0, 0, 1, (port ushr 8).toByte(), port.toByte()))
            output.flush()
            sock.soTimeout = 0
            val sink = ByteArray(512)
            while (input.read(sink) >= 0) Unit // the association ends with this connection
        } finally {
            association.close()
            runCatching { sock.close() }
        }
    }

    private fun handleSocksClient(sock: Socket) {
        try {
            sock.tcpNoDelay = true
            runCatching {
                sock.receiveBufferSize = 524_288
                sock.sendBufferSize = 524_288
            }
            sock.soTimeout = 15_000
            val input = BufferedInputStream(sock.getInputStream(), 65_536)
            val output = sock.getOutputStream()

            val ver = input.read()
            if (ver != 0x05) {
                sock.close()
                return
            }
            val nMethods = input.read()
            if (nMethods <= 0) {
                sock.close()
                return
            }
            val methods = ByteArray(nMethods)
            FoxyTlsSupport.readFully(input, methods)
            output.write(byteArrayOf(0x05, 0x00))
            output.flush()

            val reqHeader = ByteArray(4)
            FoxyTlsSupport.readFully(input, reqHeader)
            val cmd = reqHeader[1].toInt() and 0xFF
            val atyp = reqHeader[3].toInt() and 0xFF
            val udp = openUdp
            if (cmd == 0x03 && udp != null) {
                serveUdpAssociation(sock, input, output, udp)
                return
            }
            if (cmd != 0x01) {
                output.write(byteArrayOf(0x05, 0x07, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                sock.close()
                return
            }

            val targetHost = when (atyp) {
                0x01 -> {
                    val addr = ByteArray(4)
                    FoxyTlsSupport.readFully(input, addr)
                    InetAddress.getByAddress(addr).hostAddress ?: ""
                }
                0x03 -> {
                    val len = input.read()
                    if (len <= 0) throw EOFException()
                    val domain = ByteArray(len)
                    FoxyTlsSupport.readFully(input, domain)
                    String(domain, Charsets.UTF_8)
                }
                0x04 -> {
                    val addr = ByteArray(16)
                    FoxyTlsSupport.readFully(input, addr)
                    val ip = InetAddress.getByAddress(addr).hostAddress ?: ""
                    if (ip.contains(':')) "[$ip]" else ip
                }
                else -> throw IOException("Unsupported SOCKS5 ATYP $atyp")
            }
            val portBytes = ByteArray(2)
            FoxyTlsSupport.readFully(input, portBytes)
            val targetPort = ((portBytes[0].toInt() and 0xFF) shl 8) or (portBytes[1].toInt() and 0xFF)
            val authority = "$targetHost:$targetPort"

            // Mozilla's web-only proxy rejects DoT (port 853) with 502; fail fast locally so
            // Android Private DNS falls back immediately without wasting upstream streams.
            if (targetPort == 853) {
                output.write(byteArrayOf(0x05, 0x05, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                sock.close()
                return
            }

            // On the web's secure port the client speaks first, always. Told "connected" at once, it
            // hands over its greeting, which then travels with the request instead of a round trip later.
            val speaksFirst = targetPort == 443
            var early = NOTHING
            if (speaksFirst) {
                output.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                sock.soTimeout = EARLY_WAIT_MS
                val first = ByteArray(MAX_EARLY_BYTES)
                val n = try { input.read(first) } catch (_: java.net.SocketTimeoutException) { 0 }
                if (n < 0) { sock.close(); return }
                early = first.copyOf(n)
            }
            sock.soTimeout = 0
            val stream = try {
                openConnectWithPushFallback(targetHost, targetPort, early)
            } catch (e: Exception) {
                VpnLogBus.warning(logTag, "$protocolLabel CONNECT $authority failed: ${e.message}")
                if (speaksFirst) {
                    // Already told it was connected: a reset says the rest.
                    runCatching { sock.setSoLinger(true, 0) }
                    sock.close()
                    return
                }
                output.write(byteArrayOf(0x05, 0x05, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                sock.close()
                return
            }

            if (!speaksFirst) {
                output.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
            }

            val pool = executorRef.get() ?: run {
                stream.close()
                sock.close()
                return
            }
            val downloaded = AtomicLong(0L)
            val weight = FoxyRoadChoice.Weight(authority)
            val readerTask = try { pool.submit {
                var pending = 0L
                try {
                    val buf = ByteArray(65_536)
                    while (true) {
                        val read = stream.read(buf)
                        if (read < 0) break
                        output.write(buf, 0, read)
                        output.flush()
                        weight.add(read)
                        pending += read
                        if (pending >= USAGE_FLUSH_BYTES) {
                            FoxySiteUsage.record(authority, 0L, pending)
                            pending = 0L
                        }
                    }
                } catch (_: IOException) {
                } finally {
                    downloaded.addAndGet(pending)
                    weight.ended()
                    runCatching { sock.shutdownOutput() }
                }
            } } catch (_: Exception) {
                // Pool saturated or shutting down: release the upstream CONNECT stream as well,
                // otherwise it stays open on the HTTP/2 session and counts against its stream limit.
                runCatching { stream.reset() }
                runCatching { stream.close() }
                runCatching { sock.close() }
                return
            }

            var uploadAborted = false
            var uploaded = early.size.toLong()
            try {
                val buf = ByteArray(65_536)
                while (true) {
                    val read = input.read(buf)
                    if (read < 0) {
                        stream.sendEof()
                        break
                    }
                    stream.write(buf, read)
                    weight.sent(read)
                    uploaded += read
                    if (uploaded >= USAGE_FLUSH_BYTES) {
                        FoxySiteUsage.record(authority, uploaded, 0L)
                        uploaded = 0L
                    }
                }
            } catch (_: IOException) {
                uploadAborted = true
                runCatching { stream.reset() }
            } finally {
                if (uploadAborted) {
                    runCatching { readerTask.get(2, TimeUnit.SECONDS) }
                } else {
                    // Preserve half-closed TCP downloads until the server finishes or resets.
                    runCatching { readerTask.get() }
                }
                runCatching { stream.close() }
                runCatching { sock.close() }
                FoxySiteUsage.record(authority, uploaded, downloaded.get())
            }
        } catch (_: Exception) {
            runCatching { sock.close() }
        }
    }
}

/** Shared network resolution, Android API-safe ALPN, RFC 6125 SAN checking, and HPACK/QPACK Huffman utilities. */
internal object FoxyTlsSupport {

    fun resolveCandidates(
        cfg: FoxyTunnelConfig,
        hostResolver: (String) -> List<InetAddress>
    ): List<InetAddress> {
        val targetHost = cfg.effectiveServerHost
        val resolved = runCatching { hostResolver(targetHost) }.getOrNull().orEmpty()
        if (resolved.isEmpty()) {
            throw IOException("Unable to resolve Mozilla edge host $targetHost")
        }
        val v4 = resolved.filterIsInstance<Inet4Address>()
        val v6 = resolved.filterIsInstance<Inet6Address>()
        return when (cfg.ipMode.uppercase(Locale.US)) {
            "IPV4_ONLY" -> v4.ifEmpty { resolved }
            "IPV6_ONLY" -> v6.ifEmpty { resolved }
            "PREFER_IPV4" -> v4 + v6
            else -> v4 + v6
        }.ifEmpty { resolved }.distinctBy { it.hostAddress }.take(4)
    }

    fun hasUpstreamProxy(cfg: FoxyTunnelConfig): Boolean =
        cfg.upstreamProxyEnabled && cfg.upstreamProxyHost.isNotBlank() && cfg.upstreamProxyPort in 1..65535

    /** Opens a protected TCP socket to [targetAddress]:[targetPort] through the configured SOCKS5 or HTTP upstream proxy. */
    fun openViaUpstreamProxy(
        cfg: FoxyTunnelConfig,
        targetAddress: InetAddress,
        targetPort: Int,
        connectTimeoutMs: Int,
        protector: (Socket) -> Boolean
    ): Socket {
        val sock = Socket()
        try {
            runCatching { sock.bind(java.net.InetSocketAddress(0)) }
            if (!protector(sock)) {
                throw IOException("Failed to protect upstream proxy socket")
            }
            sock.tcpNoDelay = true
            sock.keepAlive = true
            sock.soTimeout = connectTimeoutMs.coerceAtLeast(3_000)
            sock.connect(java.net.InetSocketAddress(cfg.upstreamProxyHost.trim(), cfg.upstreamProxyPort), connectTimeoutMs)
            val destHost = targetAddress.hostAddress?.substringBefore('%')
                ?: throw IOException("Target edge address has no literal IP")
            val input = sock.getInputStream()
            val output = sock.getOutputStream()
            if (cfg.upstreamProxyType.equals("HTTP", ignoreCase = true)) {
                val req = buildString {
                    val hostPort = if (destHost.contains(':')) "[$destHost]:$targetPort" else "$destHost:$targetPort"
                    append("CONNECT ").append(hostPort).append(" HTTP/1.1\r\n")
                    append("Host: ").append(hostPort).append("\r\n")
                    if (cfg.upstreamProxyUser.isNotBlank() || cfg.upstreamProxyPass.isNotBlank()) {
                        val creds = "${cfg.upstreamProxyUser}:${cfg.upstreamProxyPass}".toByteArray(Charsets.UTF_8)
                        val b64 = android.util.Base64.encodeToString(creds, android.util.Base64.NO_WRAP)
                        append("Proxy-Authorization: Basic ").append(b64).append("\r\n")
                    }
                    append("Proxy-Connection: keep-alive\r\n\r\n")
                }
                output.write(req.toByteArray(Charsets.US_ASCII))
                output.flush()
                val hdr = ByteArrayOutputStream(256)
                var state = 0
                while (hdr.size() < 8_192) {
                    val b = input.read()
                    if (b < 0) throw EOFException("Unexpected EOF from HTTP upstream proxy")
                    hdr.write(b)
                    state = when {
                        state == 0 && b == '\r'.code -> 1
                        state == 1 && b == '\n'.code -> 2
                        state == 2 && b == '\r'.code -> 3
                        state == 3 && b == '\n'.code -> break
                        b == '\r'.code -> 1
                        else -> 0
                    }
                }
                val status = hdr.toString(Charsets.ISO_8859_1.name()).lineSequence().firstOrNull()
                    ?.split(' ')?.getOrNull(1)?.toIntOrNull() ?: 0
                if (status !in 200..299) {
                    throw IOException("HTTP upstream proxy rejected CONNECT ($status)")
                }
            } else {
                val hasAuth = cfg.upstreamProxyUser.isNotBlank() || cfg.upstreamProxyPass.isNotBlank()
                if (hasAuth) {
                    output.write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
                } else {
                    output.write(byteArrayOf(0x05, 0x01, 0x00))
                }
                output.flush()
                val greet = ByteArray(2)
                readFully(input, greet)
                if (greet[0].toInt() != 0x05) throw IOException("Upstream proxy is not SOCKS5")
                when (greet[1].toInt() and 0xFF) {
                    0x00 -> Unit
                    0x02 -> {
                        val u = cfg.upstreamProxyUser.toByteArray(Charsets.UTF_8)
                        val p = cfg.upstreamProxyPass.toByteArray(Charsets.UTF_8)
                        if (u.size > 255 || p.size > 255) throw IOException("SOCKS5 credentials too long")
                        output.write(byteArrayOf(0x01, u.size.toByte()) + u + byteArrayOf(p.size.toByte()) + p)
                        output.flush()
                        val authResp = ByteArray(2)
                        readFully(input, authResp)
                        if (authResp[1].toInt() != 0x00) throw IOException("SOCKS5 authentication failed")
                    }
                    else -> throw IOException("SOCKS5 upstream proxy rejected auth method")
                }
                val addrBytes = targetAddress.address
                val atyp = if (addrBytes.size == 16) 0x04.toByte() else 0x01.toByte()
                val req = ByteArrayOutputStream(22).apply {
                    write(byteArrayOf(0x05, 0x01, 0x00, atyp))
                    write(addrBytes)
                    write((targetPort ushr 8) and 0xFF)
                    write(targetPort and 0xFF)
                }.toByteArray()
                output.write(req)
                output.flush()
                val respHead = ByteArray(4)
                readFully(input, respHead)
                if (respHead[1].toInt() != 0x00) {
                    throw IOException("SOCKS5 upstream proxy CONNECT failed (rep=${respHead[1].toInt() and 0xFF})")
                }
                when (respHead[3].toInt() and 0xFF) {
                    0x01 -> readFully(input, ByteArray(6))
                    0x04 -> readFully(input, ByteArray(18))
                    0x03 -> {
                        val dLen = input.read()
                        if (dLen < 0) throw EOFException("Truncated SOCKS5 domain reply")
                        readFully(input, ByteArray(dLen + 2))
                    }
                }
            }
            return sock
        } catch (t: Throwable) {
            runCatching { sock.close() }
            throw t
        }
    }

    /** Configures TLS ALPN across API 26–28 (Conscrypt reflection) and API 29+ (`SSLParameters`). */
    fun applyAlpnProtocols(ssl: SSLSocket, protocols: Array<String>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val params = ssl.sslParameters
            params.applicationProtocols = protocols
            ssl.sslParameters = params
            return
        }
        val viaParams = runCatching {
            val params = ssl.sslParameters
            val m = javax.net.ssl.SSLParameters::class.java.getMethod(
                "setApplicationProtocols",
                Array<String>::class.java
            )
            m.invoke(params, protocols as Any)
            ssl.sslParameters = params
            true
        }.getOrDefault(false)
        if (viaParams) return
        val wire = encodeAlpnProtocolList(protocols)
        val applied = runCatching {
            val m = ssl.javaClass.getMethod("setApplicationProtocols", Array<String>::class.java)
            m.invoke(ssl, protocols as Any)
            true
        }.getOrDefault(false)
        if (!applied) {
            runCatching {
                val m = ssl.javaClass.getMethod("setAlpnProtocols", ByteArray::class.java)
                m.invoke(ssl, wire)
            }
        }
    }

    /** Reads negotiated ALPN protocol across API 26–28 and API 29+. */
    fun readAlpnProtocol(ssl: SSLSocket): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return runCatching { ssl.applicationProtocol }.getOrNull().orEmpty()
        }
        val byString = runCatching {
            val m = SSLSocket::class.java.getMethod("getApplicationProtocol")
            m.invoke(ssl) as? String
        }.getOrNull()
        if (!byString.isNullOrEmpty()) return byString
        return runCatching {
            val m = ssl.javaClass.getMethod("getAlpnSelectedProtocol")
            val raw = m.invoke(ssl) as? ByteArray ?: return@runCatching ""
            String(raw, Charsets.UTF_8)
        }.getOrDefault("")
    }

    private fun encodeAlpnProtocolList(protocols: Array<String>): ByteArray {
        val out = ByteArrayOutputStream()
        for (proto in protocols) {
            val bytes = proto.toByteArray(Charsets.US_ASCII)
            if (bytes.isEmpty() || bytes.size > 255) continue
            out.write(bytes.size)
            out.write(bytes)
        }
        return out.toByteArray()
    }

    fun readFully(input: InputStream, dest: ByteArray, offset: Int = 0, len: Int = dest.size) {
        var off = offset
        val end = offset + len
        while (off < end) {
            val n = input.read(dest, off, end - off)
            if (n < 0) throw EOFException()
            off += n
        }
    }

    /**
     * System-backed [X509TrustManager] with strict RFC 6125 SubjectAlternativeName hostname verification
     * that avoids `javax.naming` (unavailable on Android runtime).
     */
    fun createHostnameVerifyingTrustManager(expectedHostname: String): X509TrustManager {
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(null as KeyStore?)
        }
        val delegate = tmf.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
            ?: throw IOException("No platform X509TrustManager available")
        val targetHost = expectedHostname.trim().lowercase(Locale.US)
            .removePrefix("[").removeSuffix("]")
        return object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                delegate.checkClientTrusted(chain, authType)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull()
                    ?: throw CertificateException("Empty peer certificate chain")
                // Kwik's agent15 TLS 1.3 engine hardcodes authType="RSA" when calling a custom
                // X509TrustManager, causing JSSE/Conscrypt to require RSA keyEncipherment and reject
                // modern ECDSA TLS 1.3 certificates (e.g. Fastly, Cloudflare).
                val effectiveAuthType = when {
                    !authType.isNullOrBlank() && !authType.equals("RSA", ignoreCase = true) -> authType
                    leaf.publicKey?.algorithm.equals("RSA", ignoreCase = true) -> "ECDHE_RSA"
                    else -> "ECDHE_ECDSA"
                }
                delegate.checkServerTrusted(chain, effectiveAuthType)
                if (!verifyCertificateHostname(targetHost, leaf)) {
                    throw CertificateException("Certificate does not match host '$targetHost'")
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = delegate.acceptedIssuers
        }
    }

    internal fun verifyCertificateHostname(expectedHost: String, cert: X509Certificate): Boolean {
        val host = expectedHost.trim().lowercase(Locale.US).removePrefix("[").removeSuffix("]")
        if (host.isEmpty()) return false
        val isIpLiteral = isLikelyIpLiteral(host)
        val sans = runCatching { cert.subjectAlternativeNames }.getOrNull().orEmpty()
        for (san in sans) {
            if (san.size < 2) continue
            val type = (san[0] as? Number)?.toInt() ?: continue
            val value = san[1]?.toString()?.trim()?.lowercase(Locale.US) ?: continue
            if (isIpLiteral && type == 7) {
                val expectedNorm = runCatching { InetAddress.getByName(host).hostAddress }.getOrNull() ?: host
                val sanNorm = runCatching { InetAddress.getByName(value).hostAddress }.getOrNull() ?: value
                if (expectedNorm.equals(sanNorm, ignoreCase = true)) return true
            } else if (!isIpLiteral && type == 2 && matchDnsPattern(host, value)) {
                return true
            }
        }
        return false
    }

    private fun isLikelyIpLiteral(value: String): Boolean {
        if (value.contains(':')) return true
        val parts = value.split('.')
        return parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }
    }

    internal fun matchDnsPattern(hostname: String, patternRaw: String): Boolean {
        val host = hostname.trimEnd('.').lowercase(Locale.US)
        val pattern = patternRaw.trimEnd('.').lowercase(Locale.US)
        if (host.isEmpty() || pattern.isEmpty()) return false
        if (host == pattern) return true
        if (!pattern.startsWith("*.")) return false
        // RFC 6125: wildcard covers a single leftmost label only, never bare suffix without a dot
        val suffix = pattern.substring(1) // ".example.com"
        if (suffix.length <= 1 || suffix.indexOf('.', 1) < 0) return false
        if (!host.endsWith(suffix) || host.length <= suffix.length) return false
        val prefix = host.substring(0, host.length - suffix.length)
        return prefix.isNotEmpty() && '.' !in prefix
    }

    /** Full RFC 7541 Appendix B Huffman decoder (OkHttp's table) with digit-decoder fallback. */
    fun decodeHuffman(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        return runCatching {
            val src = okio.Buffer().write(bytes)
            val dst = okio.Buffer()
            okhttp3.internal.http2.Huffman.decode(src, bytes.size.toLong(), dst)
            dst.readUtf8()
        }.getOrElse {
            decodeHuffmanDigits(bytes)
        }
    }

    /** Fast RFC 7541 Appendix B decoder for 3-digit HTTP status codes ('0'..'9') shared by HPACK/QPACK. */
    fun decodeHuffmanDigits(bytes: ByteArray): String {
        var bitBuffer = 0L
        var bitCount = 0
        val out = StringBuilder(4)
        for (rawByte in bytes) {
            bitBuffer = (bitBuffer shl 8) or (rawByte.toLong() and 0xFF)
            bitCount += 8
            while (bitCount >= 5) {
                val top5 = ((bitBuffer ushr (bitCount - 5)) and 0x1F).toInt()
                when (top5) {
                    0x00 -> {
                        out.append('0')
                        bitCount -= 5
                    }
                    0x01 -> {
                        out.append('1')
                        bitCount -= 5
                    }
                    0x02 -> {
                        out.append('2')
                        bitCount -= 5
                    }
                    else -> {
                        if (bitCount < 6) break
                        val top6 = ((bitBuffer ushr (bitCount - 6)) and 0x3F).toInt()
                        // RFC 7541 Appendix B: 0x18 is '/', digits '3'..'9' are 0x19..0x1F.
                        if (top6 in 0x19..0x1F) {
                            out.append(('3'.code + (top6 - 0x19)).toChar())
                            bitCount -= 6
                        } else {
                            // Non-digit Huffman code (e.g., EOS padding)
                            return out.toString()
                        }
                    }
                }
            }
        }
        return out.toString()
    }
}
