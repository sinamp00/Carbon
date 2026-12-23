package com.carbonvpn.app.foxy

import com.carbonvpn.core.config.builder.FoxyTunnelConfig
import com.carbonvpn.core.vpn.VpnLogBus
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * In-process SOCKS5 -> RFC 9113 HTTP/2 CONNECT loopback relay over a pool of protected TLS ALPN "h2" sockets.
 * Balances streams across concurrent sessions, uses large high-BDP flow-control windows with coalesced
 * buffered I/O, and supports lock-free JWT hot-swap when Mozilla Guardian mints a refreshed ProxyPass token.
 */
internal class FoxyHttp2Relay(
    private val hostResolver: (String) -> List<InetAddress> = { host -> InetAddress.getAllByName(host).toList() },
    private val onAuthRejected: ((String) -> String?)? = null,
    private val sslSocketFactoryProvider: () -> SSLSocketFactory = { SSLSocketFactory.getDefault() as SSLSocketFactory },
    private val maxPoolSessions: Int = DEFAULT_MAX_POOL_SESSIONS,
    private val targetStreamsPerSession: Int = DEFAULT_TARGET_STREAMS_PER_SESSION,
    private val prewarmSessions: Int = DEFAULT_PREWARM_SESSIONS,
    /** Socket factory through the bridge when [address] cannot be reached directly, else null. */
    private val bridgeFor: ((FoxyTunnelConfig, InetAddress) -> (() -> Socket)?)? = null,
    private val onLiveStatus: ((FoxyLiveStatus?) -> Unit)? = null,
    /** What the server may send ahead on one stream, and on the whole session. */
    private val streamWindow: Int = INITIAL_STREAM_WINDOW,
    private val sessionWindow: Int = INITIAL_CONNECTION_WINDOW,
    private val protector: (Socket) -> Boolean
) : FoxyConnectRelay {
    private val jwtRef = AtomicReference("")
    private val configRef = AtomicReference<FoxyTunnelConfig?>(null)
    private val authRefreshLock = Any()

    @Volatile
    internal var connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS

    @Volatile
    internal var handshakeTimeoutMs: Int = DEFAULT_HANDSHAKE_TIMEOUT_MS

    @Volatile
    internal var readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS

    @Volatile
    internal var responseHeadersTimeoutMs: Long = DEFAULT_RESPONSE_HEADERS_TIMEOUT_MS

    @Volatile
    internal var keepaliveIdleMs: Long = DEFAULT_KEEPALIVE_IDLE_MS

    @Volatile
    internal var keepalivePingTimeoutMs: Long = DEFAULT_KEEPALIVE_PING_TIMEOUT_MS

    @Volatile
    internal var keepalivePollMs: Long = DEFAULT_KEEPALIVE_POLL_MS

    @Volatile
    internal var proactivePingIdleMs: Long = DEFAULT_PROACTIVE_PING_IDLE_MS

    private val sessions = CopyOnWriteArrayList<H2Session>()
    private val sessionLock = Any()
    private val openLock = Any()
    private val prewarmInFlight = AtomicBoolean(false)

    @Volatile
    private var preferredAddress: InetAddress? = null

    private val loopback = FoxySocksLoopbackRelay(
        logTag = "CARBON",
        protocolLabel = "H2",
        threadPrefix = "foxy-h2",
        openOwn = ::openConnectWithRetry,
        onStopped = {
            val snapshot = synchronized(sessionLock) {
                sessions.toList().also { sessions.clear() }
            }
            preferredAddress = null
            prewarmInFlight.set(false)
            snapshot.forEach { runCatching { it.close() } }
            onLiveStatus?.invoke(null)
        }
    )

    override val localPort: Int
        get() = loopback.localPort

    override val isRunning: Boolean
        get() = loopback.isRunning

    override fun start(config: FoxyTunnelConfig): Int {
        configRef.set(config)
        jwtRef.set(config.proxyPassToken)
        preferredAddress = null
        // Pre-warm TLS + HTTP/2 SETTINGS handshake before reporting readiness so servers
        // that do not negotiate ALPN "h2" fall back cleanly to HTTP/1.1 direct mode.
        val boundPort = loopback.start(::ensureSession)
        val poolLimit = maxPoolSessions.coerceAtLeast(1)
        if (poolLimit > 1 && prewarmSessions > 1) {
            maybePrewarmAdditionalSession()
        }
        return boundPort
    }

    override fun updateJwt(newJwt: String) {
        if (newJwt.isNotBlank()) {
            jwtRef.set(newJwt)
        }
    }

    override val currentConfig: FoxyTunnelConfig?
        get() = configRef.get()

    @Volatile
    override var healthListener: FoxyRelayHealthListener? = null

    override fun retarget(config: FoxyTunnelConfig) {
        if (!isRunning) throw IOException("HTTP/2 relay stopped")
        val previous = configRef.get()
        val savedPreferred = preferredAddress
        preferredAddress = null
        // Prove the new edge first: a failed switch must leave the working relay untouched.
        val created = try {
            openH2Session(config)
        } catch (t: Throwable) {
            preferredAddress = savedPreferred
            throw t
        }
        val retired = synchronized(sessionLock) {
            if (!isRunning) {
                runCatching { created.close() }
                throw IOException("HTTP/2 relay stopped")
            }
            configRef.set(config)
            val old = sessions.toList()
            sessions.clear()
            sessions.add(created)
            old
        }
        // Existing streams were bound to the old edge; closing the sessions resets them and the
        // apps reconnect through the new one.
        retired.forEach { runCatching { it.close() } }
        VpnLogBus.info("CARBON", "Relay moved from ${previous?.serverName} to ${config.serverName}")
    }

    override fun stop() {
        loopback.stop()
    }

    private fun ensureSession(): H2Session {
        if (!isRunning) {
            throw IOException("HTTP/2 relay stopped")
        }
        val poolLimit = maxPoolSessions.coerceAtLeast(1)
        val scaleThreshold = targetStreamsPerSession.coerceAtLeast(1)

        // Fast lock-free selection across live, accepting pooled sessions.
        val fastCandidates = sessions.filter { it.isAcceptingNewStreams() && it.canAcceptMoreStreams() }
        val fastBest = fastCandidates.minByOrNull { it.activeStreamCount() }
        if (fastBest != null) {
            if (poolLimit > 1 &&
                fastCandidates.size < poolLimit &&
                fastBest.activeStreamCount() >= scaleThreshold
            ) {
                maybePrewarmAdditionalSession()
            }
            return fastBest
        }

        // One handshake at a time, under its own lock (stop()/retarget() take sessionLock, never this
        // one): a burst of CONNECTs with no usable session used to open a session each and close all
        // but the pool's worth. Whoever waited here re-checks and reuses the session just opened.
        synchronized(openLock) {
        sessions.filter { it.isAcceptingNewStreams() && it.canAcceptMoreStreams() }
            .minByOrNull { it.activeStreamCount() }?.let { return it }
        val accepting = sessions.filter { it.isAcceptingNewStreams() }
        if (accepting.size >= poolLimit) return accepting.minBy { it.activeStreamCount() }
        if (!isRunning) throw IOException("HTTP/2 relay stopped")
        val cfg = configRef.get() ?: error("the relay is not configured")
        val created = openH2Session(cfg)
        var keep = false
        val winner = synchronized(sessionLock) {
            if (!isRunning) {
                null
            } else {
                sessions.removeAll { !it.isAcceptingNewStreams() }
                val currentAccepting = sessions.filter { it.isAcceptingNewStreams() }
                if (currentAccepting.size < poolLimit) {
                    sessions.add(created)
                    keep = true
                    created
                } else {
                    currentAccepting.minBy { it.activeStreamCount() }
                }
            }
        }
        if (!keep) {
            runCatching { created.close() }
        }
        return winner ?: throw IOException("HTTP/2 relay stopped")
        }
    }

    private fun maybePrewarmAdditionalSession() {
        if (!isRunning) return
        val poolLimit = maxPoolSessions.coerceAtLeast(1)
        if (sessions.count { it.isAcceptingNewStreams() } >= poolLimit) return
        if (!prewarmInFlight.compareAndSet(false, true)) return
        runCatching {
            loopback.submit {
                try {
                    if (!isRunning) return@submit
                    val cfg = configRef.get() ?: return@submit
                    val needMore = synchronized(sessionLock) {
                        sessions.removeAll { !it.isAcceptingNewStreams() }
                        sessions.count { it.isAcceptingNewStreams() } < poolLimit
                    }
                    if (!needMore) return@submit
                    val created = runCatching { openH2Session(cfg) }.getOrNull() ?: return@submit
                    var keep = false
                    synchronized(sessionLock) {
                        if (isRunning && sessions.count { it.isAcceptingNewStreams() } < poolLimit) {
                            sessions.add(created)
                            keep = true
                        }
                    }
                    if (!keep) {
                        runCatching { created.close() }
                    }
                } finally {
                    prewarmInFlight.set(false)
                }
            }
        }.onFailure {
            prewarmInFlight.set(false)
        }
    }

    private fun retireSession(session: H2Session) {
        synchronized(sessionLock) {
            sessions.remove(session)
        }
        runCatching { session.close() }
    }

    private fun openH2Session(cfg: FoxyTunnelConfig): H2Session {
        val resolveStart = System.currentTimeMillis()
        val candidates = FoxyTlsSupport.resolveCandidates(cfg, hostResolver)
        VpnLogBus.info("CARBON", "H2 edge ${cfg.serverName} resolved in ${System.currentTimeMillis() - resolveStart} ms → " +
            candidates.joinToString { it.hostAddress.orEmpty() })
        val pref = preferredAddress
        val orderedCandidates = if (pref != null && candidates.any { it.hostAddress == pref.hostAddress }) {
            listOf(pref) + candidates.filter { it.hostAddress != pref.hostAddress }
        } else {
            candidates
        }
        var lastError: Exception? = null
        for ((index, address) in orderedCandidates.withIndex()) {
            val hasFallback = index < orderedCandidates.lastIndex
            if (!isRunning) {
                throw lastError ?: IOException("HTTP/2 relay stopped")
            }
            val useUpstream = FoxyTlsSupport.hasUpstreamProxy(cfg)
            val bridgeStart = System.currentTimeMillis()
            val bridged = if (useUpstream) null else runCatching { bridgeFor?.invoke(cfg, address) }.getOrNull()
            val bridgeMs = System.currentTimeMillis() - bridgeStart
            if (bridgeMs > 500) VpnLogBus.info("CARBON", "H2 bridge lookup for ${address.hostAddress} took $bridgeMs ms" +
                if (bridged == null) " (direct)" else "")
            val attemptConnectTimeoutMs = if (bridged != null || useUpstream) {
                connectTimeoutMs * 2
            } else if (hasFallback) {
                minOf(connectTimeoutMs, 2_500)
            } else {
                connectTimeoutMs
            }
            // A failed upstream proxy or bridge dial counts against this address only: try the next one.
            val raw = try {
                if (useUpstream) {
                    FoxyTlsSupport.openViaUpstreamProxy(cfg, address, cfg.serverPort, attemptConnectTimeoutMs, protector)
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
                    // Allocate the kernel socket descriptor before VpnService.protect(), otherwise Android
                    // sees fd == -1 on an unbound Socket() and refuses protection.
                    runCatching { raw.bind(InetSocketAddress(0)) }
                    if (!protector(raw)) {
                        runCatching { raw.close() }
                        throw IOException("Failed to protect HTTP/2 relay socket")
                    }
                }
                raw.tcpNoDelay = true
                raw.keepAlive = true
                runCatching {
                    raw.receiveBufferSize = SOCKET_BUFFER_BYTES
                    raw.sendBufferSize = SOCKET_BUFFER_BYTES
                }
                if (!useUpstream) {
                    raw.connect(InetSocketAddress(address, cfg.serverPort), attemptConnectTimeoutMs)
                }

                val factory = sslSocketFactoryProvider()
                ssl = factory.createSocket(raw, cfg.serverName, cfg.serverPort, true) as SSLSocket
                ssl.tcpNoDelay = true
                // Bound TLS handshake so blackholed carrier paths cannot deadlock sessionLock.
                ssl.soTimeout = if (bridged != null) handshakeTimeoutMs * 2
                    else if (hasFallback) minOf(handshakeTimeoutMs, 4_000) else handshakeTimeoutMs
                val params = ssl.sslParameters
                params.endpointIdentificationAlgorithm = "HTTPS"
                if (cfg.serverName.contains('.')) {
                    params.serverNames = listOf(javax.net.ssl.SNIHostName(cfg.serverName))
                }
                ssl.sslParameters = params
                FoxyTlsSupport.applyAlpnProtocols(ssl, arrayOf("h2"))
                ssl.startHandshake()

                val negotiated = FoxyTlsSupport.readAlpnProtocol(ssl)
                if (negotiated != "h2") {
                    runCatching { ssl.close() }
                    throw IOException("Edge did not negotiate HTTP/2 (ALPN=$negotiated)")
                }

                // Safety read timeout beyond keepalive window so dead sockets never hang readLoop forever.
                ssl.soTimeout = readTimeoutMs
                preferredAddress = address
                VpnLogBus.info("CARBON", "HTTP/2 tunnel ready → ${address.hostAddress}:${cfg.serverPort} (SNI=${cfg.serverName})" +
                    if (bridged != null) " via bridge" else "")
                val session = H2Session(ssl, loopback::submit)
                session.start()
                onLiveStatus?.invoke(
                    FoxyLiveStatus(
                        protocol = if (bridged != null) "H2 (bridge)" else "H2",
                        sni = cfg.serverName,
                        edgeIp = address.hostAddress.orEmpty(),
                        port = cfg.serverPort,
                        poolSize = (sessions.count { it.isAcceptingNewStreams() } + 1).coerceAtMost(maxPoolSessions),
                        maxPool = maxPoolSessions,
                        resumed = false,
                        lastHandshakeMs = 0L
                    )
                )
                runCatching { healthListener?.onSessionOpened(cfg) }
                return session
            } catch (t: Throwable) {
                if (preferredAddress?.hostAddress == address.hostAddress) {
                    preferredAddress = null
                }
                lastError = t as? Exception ?: IOException("HTTP/2 setup failed: ${t.message}", t)
                runCatching { ssl?.close() }
                runCatching { raw.close() }
                VpnLogBus.warning("CARBON", "H2 attempt ${address.hostAddress}:${cfg.serverPort} failed: ${lastError.message}")
            }
        }
        val failure = lastError ?: IOException("Unable to connect HTTP/2 relay to ${cfg.effectiveServerHost}:${cfg.serverPort}")
        if (isRunning) runCatching { healthListener?.onSessionFailed(cfg, failure) }
        throw failure
    }

    override var detour: ((String, ByteArray) -> FoxyRelayStream)?
        get() = loopback.detour
        set(value) { loopback.detour = value }

    override var onDetourLost: ((String) -> Unit)?
        get() = loopback.onDetourLost
        set(value) { loopback.onDetourLost = value }

    override fun openStream(authority: String, early: ByteArray): FoxyRelayStream = openConnectWithRetry(authority, early)

    private fun openConnectWithRetry(authority: String, early: ByteArray): FoxyRelayStream {
        var lastError: Exception? = null
        var jwtRefreshedOnce = false
        for (attempt in 0 until 3) {
            if (!isRunning) {
                throw lastError ?: IOException("HTTP/2 relay stopped")
            }
            val session = try {
                ensureSession()
            } catch (e: Exception) {
                lastError = e
                if (attempt == 2 || !isRunning) throw e
                continue
            }
            val usedJwt = jwtRef.get()
            try {
                return session.openConnectStream(authority, usedJwt, early)
            } catch (rejected: FoxyRelayRejectedException) {
                lastError = rejected
                if ((rejected.statusCode == 401 || rejected.statusCode == 407) && !jwtRefreshedOnce && attempt < 2) {
                    val refreshed = refreshJwtIfNeeded(usedJwt)
                    if (refreshed != null) {
                        jwtRefreshedOnce = true
                        continue
                    }
                }
                if (rejected.statusCode == 0 && attempt < 2 && isRunning) {
                    // Stream reset / GOAWAY / session teardown happened before response headers arrived.
                    if (!session.isAcceptingNewStreams() || session.activeStreamCount() == 0 || attempt >= 1) {
                        retireSession(session)
                    }
                    continue
                }
                throw rejected
            } catch (slow: ConnectHeadersTimeout) {
                // One destination that does not answer (the proxy is still dialling it) says nothing
                // about the session. Retiring it reset every other connection multiplexed on it,
                // and retrying the same host just tripled the wait. Fail only this stream.
                if (session.isAlive() && session.isAcceptingNewStreams()) throw slow
                lastError = slow
                retireSession(session)
                if (attempt == 2 || !isRunning) throw slow
            } catch (e: Exception) {
                lastError = e
                retireSession(session)
                if (attempt == 2 || !isRunning) throw e
            }
        }
        throw lastError ?: IOException("Failed to open HTTP/2 CONNECT stream")
    }

    private fun refreshJwtIfNeeded(rejectedJwt: String): String? {
        val callback = onAuthRejected ?: return null
        synchronized(authRefreshLock) {
            val current = jwtRef.get()
            if (current.isNotBlank() && current != rejectedJwt) {
                return current
            }
            val fresh = runCatching { callback(rejectedJwt) }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: return null
            jwtRef.set(fresh)
            return fresh
        }
    }

    private inner class H2Session(
        private val socket: SSLSocket,
        private val submitTask: (Runnable) -> Unit
    ) {
        private val input = BufferedInputStream(socket.getInputStream(), IO_BUFFER_BYTES)
        private val output = BufferedOutputStream(socket.getOutputStream(), IO_BUFFER_BYTES)
        private val writeLock = Any()
        private val txHeader = ByteArray(9)
        private val rxHeader = ByteArray(9)
        private val closed = AtomicBoolean(false)
        private val draining = AtomicBoolean(false)
        private val nextStreamId = AtomicInteger(1)
        private val streams = ConcurrentHashMap<Int, H2ConnectStream>()
        private val remoteConnWindow = AtomicLong(65_535L)
        private val windowMonitor = Object()
        private val pingMonitor = Object()
        private val pingCounter = AtomicLong(1L)
        private val localConnConsumed = AtomicLong(0L)
        // HPACK decoder state; only the read loop touches it.
        private val hpackDynamicTable = ArrayDeque<Pair<String, String>>()

        @Volatile
        private var lastActivityMs = System.currentTimeMillis()

        private val awaitingPingAckSinceMs = AtomicLong(0L)

        @Volatile
        private var remoteInitialWindow = 65_535

        @Volatile
        private var remoteMaxFrameSize = 16_384

        @Volatile
        private var remoteMaxConcurrentStreams = DEFAULT_REMOTE_MAX_STREAMS

        fun isAlive(): Boolean = !closed.get() && !socket.isClosed && socket.isConnected

        fun isAcceptingNewStreams(): Boolean = isAlive() && !draining.get()

        fun canAcceptMoreStreams(): Boolean =
            isAcceptingNewStreams() && streams.size < remoteMaxConcurrentStreams

        fun activeStreamCount(): Int = streams.size

        fun unregisterStream(streamId: Int) {
            streams.remove(streamId)
        }

        fun start() {
            try {
                synchronized(writeLock) {
                    output.write(CLIENT_PREFACE)
                    // Disable HPACK dynamic table so server status headers always decode cleanly,
                    // plus 16 MiB initial stream window + 32 KiB max frame size.
                    val settings = ByteArray(18)
                    putSetting(settings, 0, SETTING_HEADER_TABLE_SIZE, 0)
                    putSetting(settings, 6, SETTING_INITIAL_WINDOW_SIZE, streamWindow)
                    putSetting(settings, 12, SETTING_MAX_FRAME_SIZE, LOCAL_MAX_FRAME_SIZE)
                    writeFrameLocked(TYPE_SETTINGS, 0, 0, settings)
                    // Expand connection-level receive window to 32 MiB to prevent BDP stalls
                    val delta = ByteArray(4)
                    putInt(delta, 0, sessionWindow - 65_535)
                    writeFrameLocked(TYPE_WINDOW_UPDATE, 0, 0, delta)
                    output.flush()
                }
            } catch (e: IOException) {
                close()
                throw e
            }
            lastActivityMs = System.currentTimeMillis()
            submitTask { readLoop() }
            submitTask { keepaliveLoop() }
        }

        fun openConnectStream(authority: String, jwt: String, early: ByteArray): H2ConnectStream {
            if (closed.get() || draining.get()) throw IOException("HTTP/2 session closed")
            val headerBlock = encodeConnectHeaders(authority, jwt)
            val stream: H2ConnectStream
            val streamId: Int
            var armedPingTimestamp = 0L
            try {
                synchronized(writeLock) {
                    if (closed.get() || draining.get()) {
                        throw IOException("HTTP/2 session closed")
                    }
                    // Allocate streamId and emit HEADERS atomically under writeLock so concurrent
                    // dials strictly ascend (1, 3, 5, ...) per RFC 9113 §5.1.1 and never trigger GOAWAY(PROTOCOL_ERROR).
                    streamId = nextStreamId.getAndAdd(2)
                    stream = H2ConnectStream(this, streamId, streamWindow, remoteInitialWindow.toLong())
                    streams[streamId] = stream

                    val now = System.currentTimeMillis()
                    var pingPayload: ByteArray? = null
                    if (now - lastActivityMs >= proactivePingIdleMs && awaitingPingAckSinceMs.compareAndSet(0L, now)) {
                        armedPingTimestamp = now
                        val seq = pingCounter.getAndIncrement()
                        pingPayload = ByteArray(8).also { buf ->
                            putInt(buf, 0, (seq ushr 32).toInt())
                            putInt(buf, 4, seq.toInt())
                        }
                    }

                    try {
                        writeFrameLocked(TYPE_HEADERS, FLAG_END_HEADERS, streamId, headerBlock)
                        if (pingPayload != null) {
                            writeFrameLocked(TYPE_PING, 0, 0, pingPayload)
                        }
                        output.flush()
                    } catch (e: IOException) {
                        streams.remove(streamId)
                        if (armedPingTimestamp != 0L) {
                            awaitingPingAckSinceMs.compareAndSet(armedPingTimestamp, 0L)
                        }
                        throw e
                    }
                }
            } catch (e: IOException) {
                close()
                throw e
            }

            if (early.isNotEmpty()) stream.write(early, early.size)
            stream.awaitResponseHeaders(responseHeadersTimeoutMs)
            return stream
        }

        private fun readLoop() {
            try {
                while (!closed.get()) {
                    val b0 = input.read()
                    if (b0 < 0) break
                    rxHeader[0] = b0.toByte()
                    FoxyTlsSupport.readFully(input, rxHeader, 1, 8)
                    val length = ((rxHeader[0].toInt() and 0xFF) shl 16) or
                        ((rxHeader[1].toInt() and 0xFF) shl 8) or
                        (rxHeader[2].toInt() and 0xFF)
                    val type = rxHeader[3].toInt() and 0xFF
                    val flags = rxHeader[4].toInt() and 0xFF
                    val streamId = ((rxHeader[5].toInt() and 0x7F) shl 24) or
                        ((rxHeader[6].toInt() and 0xFF) shl 16) or
                        ((rxHeader[7].toInt() and 0xFF) shl 8) or
                        (rxHeader[8].toInt() and 0xFF)
                    val payload = ByteArray(length)
                    if (length > 0) {
                        FoxyTlsSupport.readFully(input, payload, 0, length)
                    }
                    lastActivityMs = System.currentTimeMillis()
                    awaitingPingAckSinceMs.set(0L)

                    when (type) {
                        TYPE_SETTINGS -> {
                            if ((flags and FLAG_ACK) == 0) {
                                applyRemoteSettings(payload)
                                sendSettingsAck()
                            }
                        }
                        TYPE_PING -> {
                            if ((flags and FLAG_ACK) == 0 && payload.size == 8) {
                                synchronized(writeLock) {
                                    if (!closed.get()) {
                                        writeFrameLocked(TYPE_PING, FLAG_ACK, 0, payload)
                                        output.flush()
                                    }
                                }
                            } else if ((flags and FLAG_ACK) != 0) {
                                awaitingPingAckSinceMs.set(0L)
                            }
                        }
                        TYPE_WINDOW_UPDATE -> {
                            if (payload.size == 4) {
                                val inc = ((payload[0].toInt() and 0x7F) shl 24) or
                                    ((payload[1].toInt() and 0xFF) shl 16) or
                                    ((payload[2].toInt() and 0xFF) shl 8) or
                                    (payload[3].toInt() and 0xFF)
                                if (inc > 0) {
                                    if (streamId == 0) {
                                        remoteConnWindow.addAndGet(inc.toLong())
                                        synchronized(windowMonitor) { windowMonitor.notifyAll() }
                                    } else {
                                        streams[streamId]?.creditSendWindow(inc.toLong())
                                    }
                                }
                            }
                        }
                        TYPE_HEADERS -> {
                            val headerPayload = stripHeadersPaddingAndPriority(payload, flags)
                            val status = extractStatusFromHpack(headerPayload, hpackDynamicTable)
                            val stream = streams[streamId]
                            if (stream != null) {
                                stream.onResponseHeaders(status, (flags and FLAG_END_STREAM) != 0)
                            }
                        }
                        TYPE_DATA -> {
                            val dataPayload = stripDataPadding(payload, flags)
                            val endStream = (flags and FLAG_END_STREAM) != 0
                            val stream = streams[streamId]
                            if (stream != null) {
                                if (dataPayload.isNotEmpty()) {
                                    stream.onData(dataPayload)
                                }
                                if (endStream) {
                                    stream.onRemoteEof()
                                }
                            }
                            if (length > 0) {
                                val total = localConnConsumed.addAndGet(length.toLong())
                                if (total >= WINDOW_UPDATE_THRESHOLD) {
                                    val take = localConnConsumed.getAndSet(0L).toInt()
                                    if (take > 0) sendWindowUpdate(0, take)
                                }
                            }
                        }
                        TYPE_RST_STREAM -> {
                            streams.remove(streamId)?.onReset()
                        }
                        TYPE_GOAWAY -> {
                            // Drain gracefully: stop opening new streams on this connection while
                            // allowing already-established CONNECT streams to finish cleanly.
                            draining.set(true)
                            sessions.remove(this@H2Session)
                            val lastStreamId = if (payload.size >= 4) {
                                ((payload[0].toInt() and 0x7F) shl 24) or
                                    ((payload[1].toInt() and 0xFF) shl 16) or
                                    ((payload[2].toInt() and 0xFF) shl 8) or
                                    (payload[3].toInt() and 0xFF)
                            } else 0
                            streams.entries.removeIf { (id, s) ->
                                if (id > lastStreamId) {
                                    s.onReset()
                                    true
                                } else false
                            }
                            if (streams.isEmpty()) {
                                close()
                                break
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Socket terminated cleanly or failed
            } finally {
                close()
            }
        }

        private fun applyRemoteSettings(payload: ByteArray) {
            var idx = 0
            while (idx + 6 <= payload.size) {
                val id = ((payload[idx].toInt() and 0xFF) shl 8) or (payload[idx + 1].toInt() and 0xFF)
                val val32 = ((payload[idx + 2].toLong() and 0xFFL) shl 24) or
                    ((payload[idx + 3].toLong() and 0xFFL) shl 16) or
                    ((payload[idx + 4].toLong() and 0xFFL) shl 8) or
                    (payload[idx + 5].toLong() and 0xFFL)
                if (id == SETTING_MAX_CONCURRENT_STREAMS && val32 > 0L) {
                    remoteMaxConcurrentStreams = val32.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
                } else if (id == SETTING_INITIAL_WINDOW_SIZE && val32 in 0L..0x7FFF_FFFFL) {
                    val newWin = val32.toInt()
                    val diff = newWin - remoteInitialWindow
                    remoteInitialWindow = newWin
                    streams.values.forEach { it.creditSendWindow(diff.toLong()) }
                } else if (id == SETTING_MAX_FRAME_SIZE && val32 in 16_384L..16_777_215L) {
                    remoteMaxFrameSize = val32.toInt()
                }
                idx += 6
            }
        }

        private fun sendSettingsAck() {
            try {
                synchronized(writeLock) {
                    if (!closed.get()) {
                        writeFrameLocked(TYPE_SETTINGS, FLAG_ACK, 0, ByteArray(0))
                        output.flush()
                    }
                }
            } catch (e: IOException) {
                close()
                throw e
            }
        }

        fun sendWindowUpdate(streamId: Int, increment: Int) {
            if (increment <= 0 || closed.get()) return
            val buf = ByteArray(4)
            putInt(buf, 0, increment)
            try {
                synchronized(writeLock) {
                    if (!closed.get()) {
                        writeFrameLocked(TYPE_WINDOW_UPDATE, 0, streamId, buf)
                        output.flush()
                    }
                }
            } catch (_: IOException) {
                close()
            }
        }

        fun sendData(streamId: Int, data: ByteArray, offset: Int, len: Int) {
            var remaining = len
            var cursor = offset
            var pendingFlush = false
            while (remaining > 0) {
                if (closed.get()) throw IOException("HTTP/2 session closed")
                val stream = streams[streamId] ?: throw IOException("Stream closed")
                // Atomically reserve connection & stream flow-control windows under windowMonitor
                // so concurrent streams can never drive remoteConnWindow negative (FLOW_CONTROL_ERROR).
                val allowed = synchronized(windowMonitor) {
                    if (closed.get() || !streams.containsKey(streamId)) {
                        throw IOException("Stream closed while waiting for flow control window")
                    }
                    val connAvail = remoteConnWindow.get()
                    val streamAvail = stream.availableSendWindow()
                    val slice = minOf(remaining.toLong(), connAvail, streamAvail, remoteMaxFrameSize.toLong()).toInt()
                    if (slice > 0) {
                        remoteConnWindow.addAndGet(-slice.toLong())
                        stream.consumeSendWindow(slice.toLong())
                    }
                    slice
                }
                if (allowed <= 0) {
                    if (pendingFlush) {
                        try {
                            synchronized(writeLock) {
                                if (!closed.get()) output.flush()
                            }
                        } catch (e: IOException) {
                            close()
                            throw e
                        }
                        pendingFlush = false
                    }
                    synchronized(windowMonitor) {
                        if (closed.get() || !streams.containsKey(streamId)) {
                            throw IOException("Stream closed while waiting for flow control window")
                        }
                        windowMonitor.wait(50)
                    }
                    continue
                }
                val isLastSlice = (remaining - allowed) == 0
                try {
                    synchronized(writeLock) {
                        if (closed.get()) throw IOException("HTTP/2 session closed")
                        writeFrameLocked(TYPE_DATA, 0, streamId, data, cursor, allowed)
                        if (isLastSlice) {
                            output.flush()
                            pendingFlush = false
                        } else {
                            pendingFlush = true
                        }
                    }
                } catch (e: IOException) {
                    close()
                    throw e
                }
                cursor += allowed
                remaining -= allowed
            }
        }

        fun notifyWindowChanged() {
            synchronized(windowMonitor) { windowMonitor.notifyAll() }
        }

        fun sendEndStream(streamId: Int) {
            try {
                synchronized(writeLock) {
                    if (closed.get()) throw IOException("HTTP/2 session closed")
                    writeFrameLocked(TYPE_DATA, FLAG_END_STREAM, streamId, ByteArray(0))
                    output.flush()
                }
            } catch (e: IOException) {
                close()
                throw e
            }
        }

        fun sendRstStream(streamId: Int) {
            streams.remove(streamId)
            if (closed.get()) return
            val err = ByteArray(4)
            putInt(err, 0, 8) // CANCEL
            try {
                synchronized(writeLock) {
                    if (!closed.get()) {
                        writeFrameLocked(TYPE_RST_STREAM, 0, streamId, err)
                        output.flush()
                    }
                }
            } catch (_: IOException) {
                close()
            }
        }

        private fun writeFrameLocked(
            type: Int,
            flags: Int,
            streamId: Int,
            payload: ByteArray,
            offset: Int = 0,
            len: Int = payload.size
        ) {
            txHeader[0] = ((len ushr 16) and 0xFF).toByte()
            txHeader[1] = ((len ushr 8) and 0xFF).toByte()
            txHeader[2] = (len and 0xFF).toByte()
            txHeader[3] = (type and 0xFF).toByte()
            txHeader[4] = (flags and 0xFF).toByte()
            txHeader[5] = ((streamId ushr 24) and 0x7F).toByte()
            txHeader[6] = ((streamId ushr 16) and 0xFF).toByte()
            txHeader[7] = ((streamId ushr 8) and 0xFF).toByte()
            txHeader[8] = (streamId and 0xFF).toByte()
            output.write(txHeader, 0, 9)
            if (len > 0) output.write(payload, offset, len)
        }

        private fun keepaliveLoop() {
            try {
                while (!closed.get() && !draining.get()) {
                    val waitMs = if (awaitingPingAckSinceMs.get() > 0L) {
                        minOf(keepalivePollMs, 500L)
                    } else {
                        keepalivePollMs
                    }
                    synchronized(pingMonitor) {
                        if (closed.get() || draining.get()) return
                        pingMonitor.wait(waitMs)
                    }
                    if (closed.get() || draining.get()) break
                    val now = System.currentTimeMillis()
                    val pendingSince = awaitingPingAckSinceMs.get()
                    if (pendingSince > 0L && now - pendingSince >= keepalivePingTimeoutMs) {
                        if (lastActivityMs >= pendingSince) {
                            awaitingPingAckSinceMs.set(0L)
                            continue
                        }
                        VpnLogBus.warning("CARBON", "HTTP/2 keepalive timed out; cycling relay session")
                        close()
                        break
                    }
                    if (pendingSince == 0L && now - lastActivityMs >= keepaliveIdleMs) {
                        val pingPayload = ByteArray(8)
                        val seq = pingCounter.getAndIncrement()
                        putInt(pingPayload, 0, (seq ushr 32).toInt())
                        putInt(pingPayload, 4, seq.toInt())
                        if (awaitingPingAckSinceMs.compareAndSet(0L, now)) {
                            var wrotePing = false
                            try {
                                synchronized(writeLock) {
                                    if (!closed.get()) {
                                        writeFrameLocked(TYPE_PING, 0, 0, pingPayload)
                                        output.flush()
                                        wrotePing = true
                                    }
                                }
                            } catch (_: IOException) {
                                awaitingPingAckSinceMs.compareAndSet(now, 0L)
                                close()
                                break
                            }
                            if (!wrotePing) {
                                awaitingPingAckSinceMs.compareAndSet(now, 0L)
                                break
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                if (!draining.get()) close()
            }
        }

        fun close() {
            if (!closed.compareAndSet(false, true)) return
            synchronized(pingMonitor) { pingMonitor.notifyAll() }
            synchronized(windowMonitor) { windowMonitor.notifyAll() }
            streams.values.forEach { it.onReset() }
            streams.clear()
            runCatching { socket.close() }
            sessions.remove(this@H2Session)
        }
    }

    private class ConnectHeadersTimeout : IOException("Timed out waiting for HTTP/2 CONNECT headers")

    private inner class H2ConnectStream(
        private val session: H2Session,
        val streamId: Int,
        private val localWindowSize: Int,
        initialSendWindow: Long
    ) : FoxyRelayStream {
        private val headersLatch = CountDownLatch(1)
        private val sendWindow = AtomicLong(initialSendWindow)

        @Volatile
        private var statusCode: Int = 0

        @Volatile
        private var remoteClosed = false

        @Volatile
        private var reset = false

        private val bufferLock = Object()
        private val readBuffer = ArrayDeque<ByteArray>()
        private var bufferedBytes = 0
        private val maxBufferedBytes = maxOf(localWindowSize + WINDOW_UPDATE_THRESHOLD, 2 * 1024 * 1024)
        private val consumedSinceUpdate = AtomicInteger(0)

        fun awaitResponseHeaders(timeoutMs: Long) {
            if (!headersLatch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                session.sendRstStream(streamId)
                throw ConnectHeadersTimeout()
            }
            if (reset || statusCode !in 200..299) {
                if (reset) {
                    session.unregisterStream(streamId)
                } else {
                    session.sendRstStream(streamId)
                }
                throw FoxyRelayRejectedException(statusCode, "HTTP/2")
            }
        }

        fun onResponseHeaders(status: Int, endStream: Boolean) {
            // A later HEADERS frame on an open tunnel is trailers: it has no :status to take.
            if (headersLatch.count > 0L) statusCode = status
            if (endStream) onRemoteEof()
            headersLatch.countDown()
        }

        fun onData(bytes: ByteArray) {
            var overflowed = false
            synchronized(bufferLock) {
                if (bufferedBytes + bytes.size > maxBufferedBytes) {
                    overflowed = true
                } else {
                    readBuffer.addLast(bytes)
                    bufferedBytes += bytes.size
                    bufferLock.notifyAll()
                }
            }
            if (overflowed) {
                onReset()
                session.sendRstStream(streamId)
            }
        }

        fun onRemoteEof() {
            synchronized(bufferLock) {
                remoteClosed = true
                bufferLock.notifyAll()
            }
        }

        fun onReset() {
            synchronized(bufferLock) {
                reset = true
                remoteClosed = true
                readBuffer.clear()
                bufferedBytes = 0
                bufferLock.notifyAll()
            }
            headersLatch.countDown()
        }

        fun availableSendWindow(): Long = sendWindow.get()
        fun consumeSendWindow(n: Long) {
            sendWindow.addAndGet(-n)
        }

        fun creditSendWindow(delta: Long) {
            sendWindow.addAndGet(delta)
            session.notifyWindowChanged()
        }

        override fun read(buf: ByteArray): Int {
            var copied = 0
            synchronized(bufferLock) {
                while (readBuffer.isEmpty() && !remoteClosed) {
                    bufferLock.wait()
                }
                if (readBuffer.isEmpty()) {
                    if (reset) throw IOException("Stream reset")
                    return -1
                }
                while (readBuffer.isNotEmpty() && copied < buf.size) {
                    val head = readBuffer.first()
                    val space = buf.size - copied
                    if (head.size <= space) {
                        readBuffer.removeFirst()
                        System.arraycopy(head, 0, buf, copied, head.size)
                        copied += head.size
                    } else {
                        if (copied == 0) {
                            System.arraycopy(head, 0, buf, 0, space)
                            readBuffer[0] = head.copyOfRange(space, head.size)
                            copied += space
                        }
                        break
                    }
                }
                bufferedBytes = (bufferedBytes - copied).coerceAtLeast(0)
            }
            val threshold = minOf(localWindowSize / 2, WINDOW_UPDATE_THRESHOLD)
            val consumed = consumedSinceUpdate.addAndGet(copied)
            if (consumed >= threshold) {
                val inc = consumedSinceUpdate.getAndSet(0)
                if (inc > 0) session.sendWindowUpdate(streamId, inc)
            }
            return copied
        }

        override fun write(buf: ByteArray, len: Int) {
            if (reset) throw IOException("Stream reset")
            session.sendData(streamId, buf, 0, len)
        }

        override fun sendEof() {
            session.sendEndStream(streamId)
        }

        override fun reset() {
            if (!reset) {
                reset = true
                session.sendRstStream(streamId)
            }
        }

        override fun close() {
            session.unregisterStream(streamId)
            if (!remoteClosed && !reset) {
                session.sendRstStream(streamId)
            }
            synchronized(bufferLock) {
                remoteClosed = true
                readBuffer.clear()
                bufferedBytes = 0
                bufferLock.notifyAll()
            }
        }
    }

    companion object {
        private const val HPACK_STATIC_SIZE = 61
        // RFC 7541 §4.1/§4.3: dynamic table eviction is by octet size (name + value + 32).
        private const val HPACK_DEFAULT_MAX_TABLE_BYTES = 4096
        private const val HPACK_ENTRY_OVERHEAD_BYTES = 32
        // Static table (RFC 7541 Appendix A) as far as :status: other names don't matter here.
        private val HPACK_STATIC_STATUS: List<Pair<String, String>> = List(14) { i ->
            when (i + 1) {
                8 -> ":status" to "200"
                9 -> ":status" to "204"
                10 -> ":status" to "206"
                11 -> ":status" to "304"
                12 -> ":status" to "400"
                13 -> ":status" to "404"
                14 -> ":status" to "500"
                else -> "" to ""
            }
        }
        private val CLIENT_PREFACE = "PRI * HTTP/2.0\r\n\r\nSM\r\n\r\n".toByteArray(Charsets.US_ASCII)
        private const val TYPE_DATA = 0x0
        private const val TYPE_HEADERS = 0x1
        private const val TYPE_RST_STREAM = 0x3
        private const val TYPE_SETTINGS = 0x4
        private const val TYPE_PING = 0x6
        private const val TYPE_GOAWAY = 0x7
        private const val TYPE_WINDOW_UPDATE = 0x8

        private const val FLAG_ACK = 0x1
        private const val FLAG_END_STREAM = 0x1
        private const val FLAG_END_HEADERS = 0x4
        private const val FLAG_PADDED = 0x8
        private const val FLAG_PRIORITY = 0x20

        private const val SETTING_HEADER_TABLE_SIZE = 0x1
        private const val SETTING_MAX_CONCURRENT_STREAMS = 0x3
        private const val SETTING_INITIAL_WINDOW_SIZE = 0x4
        private const val SETTING_MAX_FRAME_SIZE = 0x5
        private const val INITIAL_STREAM_WINDOW = 16 * 1024 * 1024
        private const val INITIAL_CONNECTION_WINDOW = 32 * 1024 * 1024
        private const val WINDOW_UPDATE_THRESHOLD = 256 * 1024
        private const val LOCAL_MAX_FRAME_SIZE = 32_768
        private const val IO_BUFFER_BYTES = 65_536
        private const val SOCKET_BUFFER_BYTES = 512 * 1024
        private const val DEFAULT_MAX_POOL_SESSIONS = 4
        private const val DEFAULT_TARGET_STREAMS_PER_SESSION = 2
        private const val DEFAULT_PREWARM_SESSIONS = 1
        private const val DEFAULT_REMOTE_MAX_STREAMS = 32

        private const val DEFAULT_CONNECT_TIMEOUT_MS = 4_500
        private const val DEFAULT_HANDSHAKE_TIMEOUT_MS = 6_000
        private const val DEFAULT_READ_TIMEOUT_MS = 120_000
        private const val DEFAULT_RESPONSE_HEADERS_TIMEOUT_MS = 7_000L
        private const val DEFAULT_KEEPALIVE_IDLE_MS = 25_000L
        private const val DEFAULT_KEEPALIVE_PING_TIMEOUT_MS = 15_000L
        private const val DEFAULT_KEEPALIVE_POLL_MS = 5_000L
        private const val DEFAULT_PROACTIVE_PING_IDLE_MS = 5_000L

        private fun putSetting(out: ByteArray, off: Int, id: Int, value: Int) {
            out[off] = ((id ushr 8) and 0xFF).toByte()
            out[off + 1] = (id and 0xFF).toByte()
            putInt(out, off + 2, value)
        }

        private fun putInt(out: ByteArray, off: Int, value: Int) {
            out[off] = ((value ushr 24) and 0xFF).toByte()
            out[off + 1] = ((value ushr 16) and 0xFF).toByte()
            out[off + 2] = ((value ushr 8) and 0xFF).toByte()
            out[off + 3] = (value and 0xFF).toByte()
        }

        private fun stripHeadersPaddingAndPriority(payload: ByteArray, flags: Int): ByteArray {
            var start = 0
            var end = payload.size
            if ((flags and FLAG_PADDED) != 0 && start < end) {
                val padLen = payload[start++].toInt() and 0xFF
                end = (end - padLen).coerceAtLeast(start)
            }
            if ((flags and FLAG_PRIORITY) != 0) {
                start = (start + 5).coerceAtMost(end)
            }
            return payload.copyOfRange(start, end)
        }

        private fun stripDataPadding(payload: ByteArray, flags: Int): ByteArray {
            if ((flags and FLAG_PADDED) == 0 || payload.isEmpty()) return payload
            val padLen = payload[0].toInt() and 0xFF
            val end = (payload.size - padLen).coerceAtLeast(1)
            return payload.copyOfRange(1, end)
        }

        private fun encodeConnectHeaders(authority: String, jwt: String): ByteArray {
            val out = ByteArrayOutputStream()
            writeLiteralWithoutIndexing(out, ":method", "CONNECT")
            writeLiteralWithoutIndexing(out, ":authority", authority)
            if (jwt.isNotBlank()) {
                writeLiteralWithoutIndexing(out, "proxy-authorization", "Bearer $jwt")
            }
            writeLiteralWithoutIndexing(out, "user-agent", FoxyRemoteConfig.snapshot.formattedControlPlaneUa())
            return out.toByteArray()
        }

        private fun writeLiteralWithoutIndexing(out: ByteArrayOutputStream, name: String, value: String) {
            out.write(0x00) // Literal Header Field without Indexing - New Name
            writeHpackString(out, name.toByteArray(Charsets.UTF_8))
            writeHpackString(out, value.toByteArray(Charsets.UTF_8))
        }

        private fun writeHpackString(out: ByteArrayOutputStream, bytes: ByteArray) {
            writeHpackInt(out, 7, 0x00, bytes.size)
            out.write(bytes)
        }

        private fun writeHpackInt(out: ByteArrayOutputStream, prefixBits: Int, prefixMask: Int, value: Int) {
            val maxPrefix = (1 shl prefixBits) - 1
            if (value < maxPrefix) {
                out.write(prefixMask or value)
                return
            }
            out.write(prefixMask or maxPrefix)
            var rem = value - maxPrefix
            while (rem >= 128) {
                out.write((rem and 0x7F) or 0x80)
                rem = rem ushr 7
            }
            out.write(rem)
        }

        /**
         * The response's :status, decoding the whole header block so the HPACK dynamic table stays in
         * step with the server's. Statuses outside the static table (401, 403, 407, 429, 502, 503...)
         * are sent once as a literal "with incremental indexing" and afterwards as an index into the
         * dynamic table (62 and up). Those used to fall through to "200", so a second rejected CONNECT
         * on a session (an expired pass) looked like an open tunnel that then closed at once, and the
         * pass was never refreshed for it. [dynamicTable] holds the session's entries, newest first.
         * Returns 0 when the status refers to an entry this decoder does not have (the caller then
         * retires the session), and 200 only when the block has no :status at all, as before.
         */
        internal fun extractStatusFromHpack(
            block: ByteArray,
            dynamicTable: ArrayDeque<Pair<String, String>> = ArrayDeque()
        ): Int {
            var pos = 0
            var status: Int? = null
            var unresolved = false
            var maxTableBytes = HPACK_DEFAULT_MAX_TABLE_BYTES
            fun tableBytes(): Int = dynamicTable.sumOf { it.first.length + it.second.length + HPACK_ENTRY_OVERHEAD_BYTES }
            fun evictTo(limit: Int) {
                while (dynamicTable.isNotEmpty() && tableBytes() > limit) {
                    dynamicTable.removeLast()
                }
            }
            fun lookup(index: Int): Pair<String, String>? = when {
                index in 1..HPACK_STATIC_STATUS.size -> HPACK_STATIC_STATUS[index - 1]
                index in (HPACK_STATIC_SIZE + 1)..Int.MAX_VALUE ->
                    dynamicTable.getOrNull(index - HPACK_STATIC_SIZE - 1)
                else -> "" to ""
            }
            fun see(name: String, value: String) {
                if (status == null && name == ":status") status = value.trim().toIntOrNull()
            }
            while (pos < block.size) {
                val b = block[pos].toInt() and 0xFF
                when {
                    (b and 0x80) != 0 -> {
                        val (index, nextPos) = readHpackInt(block, pos, 7)
                        pos = nextPos
                        val entry = lookup(index)
                        if (entry == null) unresolved = true else see(entry.first, entry.second)
                    }
                    (b and 0xE0) == 0x20 -> {
                        val (maxSize, nextPos) = readHpackInt(block, pos, 5)
                        pos = nextPos
                        maxTableBytes = maxSize.coerceAtLeast(0)
                        evictTo(maxTableBytes)
                    }
                    else -> {
                        // 0x40: literal with incremental indexing (6-bit name index);
                        // 0x00 / 0x10: without indexing / never indexed (4-bit name index).
                        val indexed = (b and 0xC0) == 0x40
                        val (nameIdx, afterNameIdx) = readHpackInt(block, pos, if (indexed) 6 else 4)
                        pos = afterNameIdx
                        val name = if (nameIdx == 0) {
                            val (str, p) = readHpackString(block, pos)
                            pos = p
                            str
                        } else {
                            lookup(nameIdx)?.first ?: run { unresolved = true; "" }
                        }
                        val (value, afterVal) = readHpackString(block, pos)
                        pos = afterVal
                        see(name, value)
                        if (indexed) {
                            val entrySize = name.length + value.length + HPACK_ENTRY_OVERHEAD_BYTES
                            if (entrySize <= maxTableBytes) {
                                dynamicTable.addFirst(name to value)
                                evictTo(maxTableBytes)
                            } else {
                                dynamicTable.clear()
                            }
                        }
                    }
                }
            }
            return status ?: 0
        }

        private fun readHpackInt(buf: ByteArray, start: Int, prefixBits: Int): Pair<Int, Int> {
            val maxPrefix = (1 shl prefixBits) - 1
            var value = buf[start].toInt() and maxPrefix
            var pos = start + 1
            if (value < maxPrefix) return value to pos
            var shift = 0
            while (pos < buf.size) {
                val b = buf[pos++].toInt() and 0xFF
                value += (b and 0x7F) shl shift
                if ((b and 0x80) == 0) break
                shift += 7
            }
            return value to pos
        }

        private fun readHpackString(buf: ByteArray, start: Int): Pair<String, Int> {
            if (start >= buf.size) return "" to start
            val huffman = (buf[start].toInt() and 0x80) != 0
            val (len, dataStart) = readHpackInt(buf, start, 7)
            val dataEnd = (dataStart + len).coerceAtMost(buf.size)
            val slice = buf.copyOfRange(dataStart, dataEnd)
            val decoded = if (huffman) FoxyTlsSupport.decodeHuffman(slice) else String(slice, Charsets.UTF_8)
            return decoded to dataEnd
        }
    }
}
