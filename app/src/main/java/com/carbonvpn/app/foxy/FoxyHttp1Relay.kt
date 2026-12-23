package com.carbonvpn.app.foxy

import com.carbonvpn.core.config.builder.FoxyTunnelConfig
import com.carbonvpn.core.vpn.VpnLogBus
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * In-process SOCKS5 -> HTTP/1.1 CONNECT loopback relay over protected TLS ALPN "http/1.1" sockets.
 * Used when the user explicitly selects HTTP/1.1 in Carbon Global settings so that choice is
 * honored while keeping push-port fallback, Worker/bridge support, and JWT hot-swap.
 */
internal class FoxyHttp1Relay(
    private val hostResolver: (String) -> List<InetAddress> = { host -> InetAddress.getAllByName(host).toList() },
    private val onAuthRejected: ((String) -> String?)? = null,
    private val sslSocketFactoryProvider: () -> SSLSocketFactory = { SSLSocketFactory.getDefault() as SSLSocketFactory },
    private val bridgeFor: ((FoxyTunnelConfig, InetAddress) -> (() -> Socket)?)? = null,
    private val onLiveStatus: ((FoxyLiveStatus?) -> Unit)? = null,
    private val protector: (Socket) -> Boolean
) : FoxyConnectRelay {

    private val jwtRef = AtomicReference("")
    private val configRef = AtomicReference<FoxyTunnelConfig?>(null)
    private val authRefreshLock = Any()

    @Volatile
    private var preferredAddress: InetAddress? = null

    /**
     * One TLS connection opened ahead of time. HTTP/1.1 cannot multiplex, so every CONNECT used
     * to pay TCP + TLS before its own request (3 round trips instead of 1); a warm spare cuts the
     * next one to a single round trip.
     */
    private class Spare(val socket: SSLSocket, val config: FoxyTunnelConfig, val openedAtMs: Long)
    private val spare = AtomicReference<Spare?>(null)
    private val spareInFlight = AtomicBoolean(false)

    private val loopback = FoxySocksLoopbackRelay(
        logTag = "CARBON",
        protocolLabel = "H1",
        threadPrefix = "foxy-h1",
        openOwn = ::openStream,
        onStopped = {
            preferredAddress = null
            onLiveStatus?.invoke(null)
        }
    )

    override val localPort: Int
        get() = loopback.localPort

    override val isRunning: Boolean
        get() = loopback.isRunning

    override val currentConfig: FoxyTunnelConfig?
        get() = configRef.get()

    @Volatile
    override var healthListener: FoxyRelayHealthListener? = null

    override fun start(config: FoxyTunnelConfig): Int {
        configRef.set(config)
        jwtRef.set(config.proxyPassToken)
        preferredAddress = null
        // Probe one TLS ALPN "http/1.1" socket before reporting readiness.
        return loopback.start {
            val probe = openTlsSocket(config, reportHealth = false)
            runCatching { probe.close() }
        }
    }

    override fun updateJwt(newJwt: String) {
        if (newJwt.isNotBlank()) jwtRef.set(newJwt)
    }

    override fun retarget(config: FoxyTunnelConfig) {
        if (!isRunning) throw IOException("HTTP/1.1 relay stopped")
        val savedPreferred = preferredAddress
        preferredAddress = null
        val probe = try {
            openTlsSocket(config, reportHealth = false)
        } catch (t: Throwable) {
            preferredAddress = savedPreferred
            throw t
        }
        runCatching { probe.close() }
        configRef.set(config)
        dropSpare()
        VpnLogBus.info("CARBON", "H1 relay moved to ${config.serverName}")
    }

    override fun stop() {
        loopback.stop()
        dropSpare()
    }

    private fun dropSpare() {
        spare.getAndSet(null)?.let { runCatching { it.socket.close() } }
    }

    /** The warm connection, when it is still fresh and was opened for [cfg]. */
    private fun takeSpare(cfg: FoxyTunnelConfig): SSLSocket? {
        val s = spare.getAndSet(null) ?: return null
        val fresh = s.config === cfg && !s.socket.isClosed &&
            System.currentTimeMillis() - s.openedAtMs < SPARE_MAX_AGE_MS
        if (!fresh) {
            runCatching { s.socket.close() }
            return null
        }
        return s.socket
    }

    @Volatile
    private var lastConnectAtMs = 0L

    private fun refillSpare() {
        // Only when CONNECTs come close together: a spare older than SPARE_MAX_AGE_MS is thrown away,
        // so on sparse traffic every refill was a second, unused TLS handshake.
        val now = System.currentTimeMillis()
        val previous = lastConnectAtMs
        lastConnectAtMs = now
        if (now - previous > SPARE_MAX_AGE_MS) return
        if (!isRunning || spare.get() != null || !spareInFlight.compareAndSet(false, true)) return
        runCatching {
            loopback.submit {
                try {
                    val cfg = configRef.get() ?: return@submit
                    val socket = runCatching { openTlsSocket(cfg, reportHealth = false) }.getOrNull() ?: return@submit
                    if (!isRunning || !spare.compareAndSet(null, Spare(socket, cfg, System.currentTimeMillis()))) {
                        runCatching { socket.close() }
                    }
                } finally {
                    spareInFlight.set(false)
                }
            }
        }.onFailure { spareInFlight.set(false) }
    }

    private fun openTlsSocket(cfg: FoxyTunnelConfig, reportHealth: Boolean = true): SSLSocket {
        val candidates = FoxyTlsSupport.resolveCandidates(cfg, hostResolver)
        val pref = preferredAddress
        val ordered = if (pref != null && candidates.any { it.hostAddress == pref.hostAddress }) {
            listOf(pref) + candidates.filter { it.hostAddress != pref.hostAddress }
        } else {
            candidates
        }
        var lastError: Exception? = null
        for ((index, address) in ordered.withIndex()) {
            if (!isRunning) throw lastError ?: IOException("HTTP/1.1 relay stopped")
            val hasFallback = index < ordered.lastIndex
            val useUpstream = FoxyTlsSupport.hasUpstreamProxy(cfg)
            val bridged = if (useUpstream) null else runCatching { bridgeFor?.invoke(cfg, address) }.getOrNull()
            val connectTimeout = if (bridged != null || useUpstream) CONNECT_TIMEOUT_MS * 2
            else if (hasFallback) minOf(CONNECT_TIMEOUT_MS, 2_500) else CONNECT_TIMEOUT_MS
            // A failed upstream proxy or bridge dial counts against this address only: try the next one.
            val raw = try {
                if (useUpstream) {
                    FoxyTlsSupport.openViaUpstreamProxy(cfg, address, cfg.serverPort, connectTimeout, protector)
                } else {
                    bridged?.invoke() ?: Socket()
                }
            } catch (e: Exception) {
                lastError = e
                continue
            }
            var ssl: SSLSocket? = null
            try {
                if (bridged == null && !useUpstream) {
                    runCatching { raw.bind(InetSocketAddress(0)) }
                    if (!protector(raw)) {
                        runCatching { raw.close() }
                        throw IOException("Failed to protect HTTP/1.1 relay socket")
                    }
                }
                raw.tcpNoDelay = true
                raw.keepAlive = true
                runCatching {
                    raw.receiveBufferSize = SOCKET_BUFFER_BYTES
                    raw.sendBufferSize = SOCKET_BUFFER_BYTES
                }
                if (!useUpstream) {
                    raw.connect(InetSocketAddress(address, cfg.serverPort), connectTimeout)
                }

                ssl = sslSocketFactoryProvider().createSocket(raw, cfg.serverName, cfg.serverPort, true) as SSLSocket
                ssl.tcpNoDelay = true
                ssl.soTimeout = if (bridged != null || useUpstream) HANDSHAKE_TIMEOUT_MS * 2
                else if (hasFallback) minOf(HANDSHAKE_TIMEOUT_MS, 4_000) else HANDSHAKE_TIMEOUT_MS
                val params = ssl.sslParameters
                params.endpointIdentificationAlgorithm = "HTTPS"
                if (cfg.serverName.contains('.')) {
                    params.serverNames = listOf(SNIHostName(cfg.serverName))
                }
                ssl.sslParameters = params
                FoxyTlsSupport.applyAlpnProtocols(ssl, arrayOf("http/1.1"))
                ssl.startHandshake()

                val negotiated = FoxyTlsSupport.readAlpnProtocol(ssl)
                if (negotiated.isNotEmpty() && negotiated != "http/1.1") {
                    runCatching { ssl.close() }
                    throw IOException("Edge negotiated unexpected ALPN '$negotiated' for HTTP/1.1")
                }

                preferredAddress = address
                ssl.soTimeout = READ_TIMEOUT_MS
                if (reportHealth) {
                    onLiveStatus?.invoke(
                        FoxyLiveStatus(
                            protocol = if (bridged != null) "H1 (bridge)" else "H1",
                            sni = cfg.serverName,
                            edgeIp = address.hostAddress.orEmpty(),
                            port = cfg.serverPort,
                            poolSize = if (spare.get() != null) 2 else 1,
                            maxPool = 2,
                            resumed = false,
                            lastHandshakeMs = 0L
                        )
                    )
                    runCatching { healthListener?.onSessionOpened(cfg) }
                }
                return ssl
            } catch (t: Throwable) {
                if (preferredAddress?.hostAddress == address.hostAddress) preferredAddress = null
                lastError = t as? Exception ?: IOException("HTTP/1.1 setup failed: ${t.message}", t)
                runCatching { ssl?.close() }
                runCatching { raw.close() }
            }
        }
        val failure = lastError ?: IOException("Unable to open HTTP/1.1 tunnel to ${cfg.effectiveServerHost}:${cfg.serverPort}")
        if (isRunning && reportHealth) runCatching { healthListener?.onSessionFailed(cfg, failure) }
        throw failure
    }

    override var detour: ((String, ByteArray) -> FoxyRelayStream)?
        get() = loopback.detour
        set(value) { loopback.detour = value }

    override var onDetourLost: ((String) -> Unit)?
        get() = loopback.onDetourLost
        set(value) { loopback.onDetourLost = value }

    override fun openStream(authority: String, early: ByteArray): FoxyRelayStream =
        openConnectWithRetry(authority).also { if (early.isNotEmpty()) it.write(early, early.size) }

    private fun openConnectWithRetry(authority: String): FoxyRelayStream {
        var lastError: Exception? = null
        var jwtRefreshedOnce = false
        for (attempt in 0 until 3) {
            if (!isRunning) throw lastError ?: IOException("HTTP/1.1 relay stopped")
            val cfg = configRef.get() ?: error("the relay is not configured")
            val usedJwt = jwtRef.get()
            var ssl: SSLSocket? = null
            try {
                // A stale spare that the edge already closed fails here and costs one retry.
                ssl = (if (attempt == 0) takeSpare(cfg) else null) ?: openTlsSocket(cfg)
                ssl.soTimeout = RESPONSE_HEADERS_TIMEOUT_MS
                val ua = FoxyRemoteConfig.snapshot.formattedControlPlaneUa()
                val req = buildString {
                    append("CONNECT ").append(authority).append(" HTTP/1.1\r\n")
                    append("Host: ").append(authority).append("\r\n")
                    if (usedJwt.isNotBlank()) {
                        append("Proxy-Authorization: Bearer ").append(usedJwt).append("\r\n")
                    }
                    if (ua.isNotBlank()) {
                        append("User-Agent: ").append(ua).append("\r\n")
                    }
                    append("Proxy-Connection: keep-alive\r\n\r\n")
                }
                val out = ssl.outputStream
                out.write(req.toByteArray(Charsets.US_ASCII))
                out.flush()

                val input = BufferedInputStream(ssl.inputStream, IO_BUFFER_BYTES)
                val status = readHttpStatus(input)
                if (status !in 200..299) {
                    runCatching { ssl.close() }
                    if ((status == 401 || status == 407) && !jwtRefreshedOnce && attempt < 2) {
                        val refreshed = refreshJwtIfNeeded(usedJwt)
                        if (refreshed != null) {
                            jwtRefreshedOnce = true
                            continue
                        }
                    }
                    throw FoxyRelayRejectedException(status, "HTTP/1.1")
                }
                // A CONNECT tunnel has no pings of its own: a 2-minute read timeout cut idle push
                // and chat connections. Idle as long as the tun layer allows (hev rw-timeout 2100 s).
                ssl.soTimeout = STREAM_IDLE_TIMEOUT_MS
                refillSpare()
                return H1ConnectStream(ssl, input, out)
            } catch (rejected: FoxyRelayRejectedException) {
                lastError = rejected
                throw rejected
            } catch (e: Exception) {
                runCatching { ssl?.close() }
                lastError = e
                if (attempt == 2 || !isRunning) throw e
            }
        }
        throw lastError ?: IOException("Failed to open HTTP/1.1 CONNECT stream")
    }

    private fun readHttpStatus(input: BufferedInputStream): Int {
        val header = ByteArrayOutputStream(256)
        var state = 0
        while (header.size() < MAX_HEADER_BYTES) {
            val b = input.read()
            if (b < 0) throw EOFException("Unexpected EOF waiting for HTTP/1.1 CONNECT response")
            header.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> break
                b == '\r'.code -> 1
                else -> 0
            }
        }
        val firstLine = header.toString(Charsets.ISO_8859_1.name()).lineSequence().firstOrNull().orEmpty()
        return firstLine.split(' ').getOrNull(1)?.toIntOrNull()
            ?: throw IOException("Malformed HTTP/1.1 CONNECT status line: $firstLine")
    }

    private fun refreshJwtIfNeeded(rejectedJwt: String): String? {
        val callback = onAuthRejected ?: return null
        synchronized(authRefreshLock) {
            val current = jwtRef.get()
            if (current.isNotBlank() && current != rejectedJwt) return current
            val fresh = runCatching { callback(rejectedJwt) }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: return null
            jwtRef.set(fresh)
            return fresh
        }
    }

    private class H1ConnectStream(
        private val socket: SSLSocket,
        private val input: BufferedInputStream,
        private val output: java.io.OutputStream
    ) : FoxyRelayStream {
        private val closedFlag = AtomicInteger(0)

        override fun read(buf: ByteArray): Int = input.read(buf)

        override fun write(buf: ByteArray, len: Int) {
            if (len <= 0) return
            output.write(buf, 0, len)
            output.flush()
        }

        override fun sendEof() {
            // TLS sockets cannot half-close safely on all Android Conscrypt versions; leave close() to teardown.
            runCatching { output.flush() }
        }

        override fun reset() {
            close()
        }

        override fun close() {
            if (closedFlag.compareAndSet(0, 1)) {
                runCatching { socket.close() }
            }
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 4_500
        private const val HANDSHAKE_TIMEOUT_MS = 6_000
        private const val READ_TIMEOUT_MS = 120_000
        private const val STREAM_IDLE_TIMEOUT_MS = 2_100_000
        /** Edges drop a TLS connection that sends nothing for a while; use a spare only while young. */
        private const val SPARE_MAX_AGE_MS = 8_000L
        private const val RESPONSE_HEADERS_TIMEOUT_MS = 7_000
        private const val MAX_HEADER_BYTES = 16_384
        private const val IO_BUFFER_BYTES = 32_768
        private const val SOCKET_BUFFER_BYTES = 262_144
    }
}
