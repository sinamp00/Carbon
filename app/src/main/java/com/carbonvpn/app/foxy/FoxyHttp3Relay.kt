package com.carbonvpn.app.foxy

import com.carbonvpn.core.config.builder.FoxyTunnelConfig
import com.carbonvpn.core.vpn.VpnLogBus
import tech.kwik.core.DatagramSocketFactory
import tech.kwik.core.QuicClientConnection
import tech.kwik.core.QuicStream
import tech.kwik.core.log.BaseLogger
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketException
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * In-process SOCKS5 -> RFC 9114 HTTP/3 CONNECT loopback relay over a pool of protected Kwik QUIC sessions.
 * Uses QUIC draft-29 (with v1 fallback), TLS 1.3 X25519 + NewSessionTicket fast resumption (2x faster
 * reconnect), multi-session pooling, and lock-free ProxyPass JWT hot-swap.
 */
internal class FoxyHttp3Relay(
    private val hostResolver: (String) -> List<InetAddress> = { host -> InetAddress.getAllByName(host).toList() },
    private val onAuthRejected: ((String) -> String?)? = null,
    private val sessionConnector: ((FoxyTunnelConfig, InetAddress) -> H3Session)? = null,
    private val maxPoolSessions: Int = DEFAULT_MAX_POOL_SESSIONS,
    private val targetStreamsPerSession: Int = DEFAULT_TARGET_STREAMS_PER_SESSION,
    private val onLiveStatus: ((FoxyLiveStatus?) -> Unit)? = null,
    private val udpProtector: (DatagramSocket) -> Boolean
) : FoxyConnectRelay {

    /** Abstracted QUIC/HTTP3 session handle so tests can verify framing without real internet access. */
    internal interface H3Session {
        fun isAcceptingNewStreams(): Boolean
        fun activeStreamCount(): Int
        fun openConnectStream(authority: String, jwt: String, early: ByteArray): FoxyRelayStream
        fun close()
    }

    private data class CachedTicket(val bytes: ByteArray, val savedAtMs: Long)

    private val jwtRef = AtomicReference("")
    private val configRef = AtomicReference<FoxyTunnelConfig?>(null)
    private val authRefreshLock = Any()
    private val sessionLock = Any()
    private val openLock = Any()
    private val sessions = CopyOnWriteArrayList<H3Session>()
    private val prewarmInFlight = AtomicBoolean(false)

    @Volatile
    private var timeoutWatchdog: ScheduledExecutorService? = null

    internal var connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS

    /** The QUIC version that last completed a handshake; tried first on the next session. */
    @Volatile
    private var preferredQuicVersion: tech.kwik.core.impl.Version? = null

    /** Names the network, for remembering on it whether the handshake needs an [opener]. */
    internal var networkTag: () -> String = { "" }
    internal var idleTimeoutMs: Int = DEFAULT_IDLE_TIMEOUT_MS
    internal var responseHeadersTimeoutMs: Long = DEFAULT_RESPONSE_HEADERS_TIMEOUT_MS

    private val loopback = FoxySocksLoopbackRelay(
        logTag = "CARBON",
        protocolLabel = "H3",
        threadPrefix = "foxy-h3",
        openOwn = ::openConnectWithRetry,
        openUdp = ::openUdpWithRetry,
        onStopped = {
            val snapshot = synchronized(sessionLock) {
                sessions.toList().also { sessions.clear() }
            }
            prewarmInFlight.set(false)
            snapshot.forEach { runCatching { it.close() } }
            onLiveStatus?.invoke(null)
            timeoutWatchdog?.shutdownNow()
            timeoutWatchdog = null
        }
    )

    override val isRunning: Boolean
        get() = loopback.isRunning

    override val localPort: Int
        get() = loopback.localPort

    override val carriesUdp: Boolean
        get() = sessions.any { it is KwikH3Session && it.canCarryUdp }

    override fun start(config: FoxyTunnelConfig): Int {
        configRef.set(config)
        jwtRef.set(config.proxyPassToken)
        // Create timeoutWatchdog inside preWarmSession (AFTER loopback.start's initial stop()/onStopped())
        // so onStopped() does not immediately shut down and null out the watchdog executor.
        return loopback.start {
            timeoutWatchdog?.shutdownNow()
            timeoutWatchdog = Executors.newSingleThreadScheduledExecutor { r ->
                Thread(r, "foxy-h3-watchdog").apply { isDaemon = true }
            }
            ensureSession()
        }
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
        if (!isRunning) throw IOException("HTTP/3 relay stopped")
        val created = openH3Session(config)
        val retired = synchronized(sessionLock) {
            if (!isRunning) {
                runCatching { created.close() }
                throw IOException("HTTP/3 relay stopped")
            }
            configRef.set(config)
            val old = sessions.toList()
            sessions.clear()
            sessions.add(created)
            old
        }
        retired.forEach { runCatching { it.close() } }
        VpnLogBus.info("CARBON", "H3 relay moved to ${config.serverName}")
    }

    override fun stop() {
        loopback.stop()
    }

    private fun ensureSession(): H3Session {
        if (!isRunning) {
            throw IOException("HTTP/3 relay stopped")
        }
        val poolLimit = maxPoolSessions.coerceAtLeast(1)
        val scaleThreshold = targetStreamsPerSession.coerceAtLeast(1)

        val fastBest = sessions
            .filter { it.isAcceptingNewStreams() }
            .minByOrNull { it.activeStreamCount() }
        if (fastBest != null) {
            if (poolLimit > 1 &&
                sessions.count { it.isAcceptingNewStreams() } < poolLimit &&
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
        sessions.filter { it.isAcceptingNewStreams() }
            .minByOrNull { it.activeStreamCount() }?.let { return it }
        val accepting = sessions.filter { it.isAcceptingNewStreams() }
        if (accepting.size >= poolLimit) return accepting.minBy { it.activeStreamCount() }
        if (!isRunning) throw IOException("HTTP/3 relay stopped")
        val cfg = configRef.get() ?: error("the relay is not configured")
        val created = openH3Session(cfg)
        var keep = false
        val winner = synchronized(sessionLock) {
            if (!isRunning) {
                null
            } else {
                sessions.removeAll { !it.isAcceptingNewStreams() }
                if (sessions.size < poolLimit) {
                    sessions.add(created)
                    keep = true
                    created
                } else {
                    sessions.minByOrNull { it.activeStreamCount() }
                }
            }
        }
        if (!keep) {
            runCatching { created.close() }
        }
        return winner ?: throw IOException("HTTP/3 relay stopped")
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
                    val created = runCatching { openH3Session(cfg) }.getOrNull() ?: return@submit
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

    private fun retireSession(session: H3Session) {
        synchronized(sessionLock) {
            sessions.remove(session)
        }
        runCatching { session.close() }
    }

    private fun openH3Session(cfg: FoxyTunnelConfig): H3Session {
        val candidates = FoxyTlsSupport.resolveCandidates(cfg, hostResolver)
        var lastError: Exception? = null
        for (address in candidates) {
            if (!isRunning) {
                throw lastError ?: IOException("HTTP/3 relay stopped")
            }
            try {
                sessionConnector?.let { connector ->
                    return connector(cfg, address)
                }
                val sniHost = cfg.serverName.ifBlank { cfg.effectiveServerHost }
                val edgeIp = address.hostAddress?.substringBefore('%')
                    ?: throw IOException("Resolved edge address has no literal IP")
                // Try QUIC draft-29 (0xff00001d) first: Fastly MASQUE supports it with ALPN "h3"
                // and networks that DPI-drop QUIC v1 (0x00000001) Initial packets pass it directly.
                // Fall back to QUIC v1 automatically if a server/network rejects draft-29.
                // Whichever version last worked goes first, so only the first session pays for the probe.
                val versions = listOf(
                    "draft-29" to tech.kwik.core.impl.Version.IETF_draft_29,
                    "v1" to tech.kwik.core.impl.Version.QUIC_version_1
                ).sortedByDescending { it.second == preferredQuicVersion }
                // Hamrah-e Aval drops a QUIC flow that starts with a handshake, of any version, and
                // passes the same one when it starts like a call. Irancell never needed that.
                val tag = networkTag()
                val callFirst = opensLikeCall[tag] ?: (tag != IRANCELL_TAG)
                val attempts = listOf(versions[0] to callFirst, versions[0] to !callFirst, versions[1] to true)
                var candidateError: Throwable? = null
                for ((version, likeCall) in attempts) {
                    val (verLabel, ver) = version
                    if (!isRunning) break
                    val ticketKey = "$sniHost|$edgeIp:${cfg.serverPort}|$verLabel"
                    val cachedTicket = sessionTickets[ticketKey]?.takeIf {
                        System.currentTimeMillis() - it.savedAtMs < SESSION_TICKET_TTL_MS
                    }
                    // If a resumed ticket handshake fails, retry cleanly once without the ticket.
                    val ticketAttempts = if (cachedTicket != null) listOf(cachedTicket.bytes, null) else listOf(null)
                    var verError: Throwable? = null
                    for (ticketBytes in ticketAttempts) {
                        if (!isRunning) break
                        var conn: QuicClientConnection? = null
                        try {
                            val builder = QuicClientConnection.newBuilder()
                                .host(sniHost)
                                .port(cfg.serverPort)
                                .proxy(edgeIp)
                                .applicationProtocol("h3")
                                .enableDatagramExtension()
                                // The first version gets the full budget and the fallback a short one: on
                                // Iranian networks v1 is dropped, so a slow but working draft-29 handshake
                                // cut at 2.5 s failed the whole start. Total time when UDP is dead is unchanged.
                                .connectTimeout(Duration.ofMillis(
                                    (if (version to likeCall == attempts.first()) connectTimeoutMs
                                        else minOf(connectTimeoutMs, FALLBACK_VERSION_TIMEOUT_MS)).toLong()
                                ))
                                .maxIdleTimeout(Duration.ofMillis(idleTimeoutMs.toLong()))
                                .defaultStreamReceiveBufferSize(STREAM_RECEIVE_BUFFER_BYTES)
                                .initialRtt(INITIAL_RTT_MS)
                                .logger(createKwikLogger())
                                .customTrustManager(FoxyTlsSupport.createHostnameVerifyingTrustManager(sniHost))
                                // Kwik's DefaultHostnameVerifier pulls javax.naming (absent on Android);
                                // SAN hostname verification runs strictly inside the customTrustManager above.
                                .noServerHostnameVerification()
                                .socketFactory(object : DatagramSocketFactory {
                                    override fun createSocket(serverAddress: InetAddress?): DatagramSocket {
                                        val dgram = DatagramSocket()
                                        runCatching {
                                            dgram.receiveBufferSize = UDP_RECEIVE_BUFFER_BYTES
                                            dgram.sendBufferSize = UDP_SEND_BUFFER_BYTES
                                        }
                                        if (!udpProtector(dgram)) {
                                            runCatching { dgram.close() }
                                            throw SocketException("Unable to protect UDP socket for HTTP/3 QUIC")
                                        }
                                        if (likeCall) runCatching {
                                            val hello = opener()
                                            dgram.send(java.net.DatagramPacket(hello, hello.size, address, cfg.serverPort))
                                        }
                                        return dgram
                                    }
                                })
                            if (ticketBytes != null) {
                                builder.sessionTicket(ticketBytes)
                            }
                            val built = builder.build()
                            conn = built

                            if (ver != tech.kwik.core.impl.Version.QUIC_version_1) {
                                applyQuicVersion(built, ver)
                            }

                            val t0 = System.currentTimeMillis()
                            built.connect()
                            val handshakeMs = System.currentTimeMillis() - t0
                            // Kwik's keepAlive(seconds) is the TOTAL duration to keep sending PINGs
                            // (every maxIdleTimeout / 2), not the ping interval itself.
                            built.keepAlive(KEEPALIVE_DURATION_SECONDS)
                            val session = KwikH3Session(
                                connection = built,
                                responseHeadersTimeoutMs = responseHeadersTimeoutMs,
                                scheduler = timeoutWatchdog
                            )
                            session.start()
                            scheduleTicketCapture(built, ticketKey)
                            val resumedLabel = if (ticketBytes != null) ", resumed" else ""
                            VpnLogBus.info(
                                "CARBON",
                                "Connected H3 session ($verLabel$resumedLabel${if (likeCall) ", call opener" else ""}, ${handshakeMs}ms, $sniHost via $edgeIp:${cfg.serverPort})"
                            )
                            preferredQuicVersion = ver
                            opensLikeCall[tag] = likeCall
                            onLiveStatus?.invoke(
                                FoxyLiveStatus(
                                    protocol = "H3 $verLabel",
                                    sni = sniHost,
                                    edgeIp = edgeIp,
                                    port = cfg.serverPort,
                                    poolSize = (sessions.count { it.isAcceptingNewStreams() } + 1).coerceAtMost(maxPoolSessions),
                                    maxPool = maxPoolSessions,
                                    resumed = ticketBytes != null,
                                    lastHandshakeMs = handshakeMs
                                )
                            )
                            runCatching { healthListener?.onSessionOpened(cfg) }
                            return session
                        } catch (t: Throwable) {
                            runCatching { conn?.close() }
                            if (ticketBytes != null) {
                                sessionTickets.remove(ticketKey)
                                VpnLogBus.info("CARBON", "H3 ticket resume failed (${t.javaClass.simpleName}: ${t.message}); retrying full handshake")
                            }
                            verError = t
                        }
                    }
                    candidateError = verError
                    val loc = verError?.stackTrace?.firstOrNull()?.let { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }.orEmpty()
                    VpnLogBus.info(
                        "CARBON",
                        "H3 $verLabel${if (likeCall) " with call opener" else ""} ${address.hostAddress}:${cfg.serverPort} failed: ${verError?.javaClass?.simpleName}: ${verError?.message} ($loc)"
                    )
                }
                throw candidateError ?: IOException("Unable to open HTTP/3 QUIC connection")
            } catch (t: Throwable) {
                lastError = t as? Exception ?: IOException("HTTP/3 session failed: ${t.javaClass.simpleName}: ${t.message}", t)
                val loc = t.stackTrace.firstOrNull()?.let { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }.orEmpty()
                VpnLogBus.info(
                    "CARBON",
                    "H3 candidate ${address.hostAddress}:${cfg.serverPort} failed: ${t.javaClass.simpleName}: ${t.message} ($loc)"
                )
            }
        }
        val failure = lastError ?: IOException("Unable to open HTTP/3 QUIC connection")
        if (isRunning) runCatching { healthListener?.onSessionFailed(cfg, failure) }
        throw failure
    }

    private fun scheduleTicketCapture(conn: QuicClientConnection, ticketKey: String) {
        timeoutWatchdog?.schedule({
            runCatching {
                val ticket = conn.newSessionTickets.lastOrNull()
                if (ticket == null) {
                    VpnLogBus.info("CARBON", "H3 ticket capture: none issued for $ticketKey")
                    return@runCatching
                }
                val bytes = ticket.serialize()
                cacheTicket(ticketKey, bytes)
                VpnLogBus.info("CARBON", "H3 ticket cached (${bytes.size}B) for $ticketKey")
            }.onFailure { err ->
                VpnLogBus.info("CARBON", "H3 ticket capture failed: ${err.javaClass.simpleName}: ${err.message}")
            }
        }, TICKET_CAPTURE_DELAY_MS, TimeUnit.MILLISECONDS)
    }

    private class ConnectHeadersTimeout : IOException("Timed out waiting for HTTP/3 CONNECT headers")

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
                throw lastError ?: IOException("HTTP/3 relay stopped")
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
            } catch (slow: ConnectHeadersTimeout) {
                // One slow destination does not kill the session, but repeated consecutive timeouts
                // without any successful stream suggest a half-dead QUIC path; retire only this one.
                if (session is KwikH3Session && session.recordHeaderTimeoutAndShouldRetire()) {
                    VpnLogBus.warning("CARBON", "H3 session had consecutive header timeouts; retiring it")
                    retireSession(session)
                }
                throw slow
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
                    if (!session.isAcceptingNewStreams() || session.activeStreamCount() == 0 || attempt >= 1) {
                        retireSession(session)
                    }
                    continue
                }
                throw rejected
            } catch (e: Exception) {
                lastError = e
                retireSession(session)
                if (attempt == 2 || !isRunning) throw e
            }
        }
        throw lastError ?: IOException("Failed to open HTTP/3 CONNECT stream")
    }

    private fun openUdpWithRetry(
        host: String,
        port: Int,
        onPacket: (ByteArray, Int, Int) -> Unit,
        onClosed: () -> Unit
    ): FoxyUdpTunnel {
        val cfg = configRef.get() ?: throw IOException("HTTP/3 relay not configured")
        val authority = "${cfg.serverName.ifBlank { cfg.effectiveServerHost }}:${cfg.serverPort}"
        var usedJwt = jwtRef.get()
        for (attempt in 0..1) {
            val session = ensureSession() as? KwikH3Session ?: throw IOException("No UDP on this session")
            try {
                return session.openUdpTunnel(host, port, authority, usedJwt, loopback::submit, onPacket, onClosed)
            } catch (rejected: FoxyRelayRejectedException) {
                if (attempt == 1 || rejected.statusCode !in setOf(401, 407)) throw rejected
                usedJwt = refreshJwtIfNeeded(usedJwt) ?: throw rejected
            }
        }
        throw IOException("UDP tunnel not opened")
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

    /** RFC 9114 HTTP/3 session backed by a Kwik [QuicClientConnection]. */
    internal class KwikH3Session(
        private val connection: QuicClientConnection,
        private val responseHeadersTimeoutMs: Long,
        private val scheduler: ScheduledExecutorService?
    ) : H3Session {
        @Volatile
        private var closed = false

        @Volatile
        private var goAwayReceived = false

        @Volatile
        private var controlStream: QuicStream? = null

        private val activeStreams = AtomicInteger(0)
        private val consecutiveHeaderTimeouts = AtomicInteger(0)

        fun recordHeaderTimeoutAndShouldRetire(): Boolean =
            consecutiveHeaderTimeouts.incrementAndGet() >= MAX_CONSECUTIVE_HEADER_TIMEOUTS

        fun start() {
            connection.setPeerInitiatedStreamCallback { peerStream ->
                if (peerStream.isUnidirectional) {
                    handleServerUniStream(peerStream)
                }
            }
            if (connection.isDatagramExtensionEnabled) connection.setDatagramHandler { onDatagram(it) }
            // RFC 9114 Section 6.2.1: client MUST open one control stream and keep it open.
            val ctrl = connection.createStream(false)
            controlStream = ctrl
            val payload = ByteArrayOutputStream().apply {
                // Control stream type = 0x00
                H3FrameCodec.writeVarInt(this, H3_STREAM_TYPE_CONTROL)
                // SETTINGS frame with zero QPACK dynamic capacity and 64 KiB field limit
                H3FrameCodec.writeSettingsFrame(this)
            }.toByteArray()
            ctrl.outputStream.write(payload)
            ctrl.outputStream.flush()
        }

        private fun handleServerUniStream(stream: QuicStream) {
            Thread({
                runCatching {
                    val input = stream.inputStream
                    val streamType = H3FrameCodec.readVarInt(input) ?: return@runCatching
                    if (streamType != H3_STREAM_TYPE_CONTROL) {
                        // RFC 9114 §6.2 / RFC 9204 §4.2: QPACK encoder (0x02) and decoder (0x03)
                        // uni streams are critical — sending STOP_SENDING triggers H3_CLOSED_CRITICAL_STREAM
                        // and tears down the entire QUIC session. Simply leave them open without aborting.
                        return@runCatching
                    }
                    while (!closed) {
                        val frameType = H3FrameCodec.readVarInt(input) ?: break
                        val frameLen = H3FrameCodec.readVarInt(input) ?: break
                        if (frameType == H3_FRAME_GOAWAY) {
                            goAwayReceived = true
                        }
                        H3FrameCodec.skipFully(input, frameLen)
                    }
                }
            }, "foxy-h3-ctrl").apply { isDaemon = true; start() }
        }

        override fun isAcceptingNewStreams(): Boolean = !closed && !goAwayReceived && connection.isConnected

        override fun activeStreamCount(): Int = activeStreams.get()

        override fun openConnectStream(authority: String, jwt: String, early: ByteArray): FoxyRelayStream {
            if (!isAcceptingNewStreams()) throw IOException("HTTP/3 session is closed")
            val quicStream = connection.createStream(true)
            activeStreams.incrementAndGet()
            var transferredOwnership = false
            val timedOut = java.util.concurrent.atomic.AtomicBoolean(false)
            val watchdog = scheduler?.schedule({
                timedOut.set(true)
                runCatching {
                    quicStream.resetStream(H3_REQUEST_CANCELLED)
                    quicStream.abortReading(H3_REQUEST_CANCELLED)
                }
            }, responseHeadersTimeoutMs, TimeUnit.MILLISECONDS)

            try {
                val headersBlock = H3FrameCodec.encodeConnectHeaders(
                    authority = authority,
                    jwt = jwt,
                    userAgent = FoxyRemoteConfig.snapshot.formattedControlPlaneUa()
                )
                val out = quicStream.outputStream
                val hdrFrame = ByteArrayOutputStream(headersBlock.size + 8).apply {
                    H3FrameCodec.writeVarInt(this, H3_FRAME_HEADERS)
                    H3FrameCodec.writeVarInt(this, headersBlock.size.toLong())
                    write(headersBlock)
                    if (early.isNotEmpty()) {
                        H3FrameCodec.writeVarInt(this, H3_FRAME_DATA)
                        H3FrameCodec.writeVarInt(this, early.size.toLong())
                        write(early)
                    }
                }.toByteArray()
                out.write(hdrFrame)
                out.flush()

                val status = readConnectResponseStatus(quicStream.inputStream)
                watchdog?.cancel(false)
                consecutiveHeaderTimeouts.set(0)

                if (status !in 200..299) {
                    throw FoxyRelayRejectedException(status, "HTTP/3")
                }

                val h3Stream = H3ConnectStream(quicStream) { activeStreams.decrementAndGet() }
                transferredOwnership = true
                return h3Stream
            } catch (t: Throwable) {
                watchdog?.cancel(false)
                if (!transferredOwnership) {
                    activeStreams.decrementAndGet()
                    runCatching {
                        quicStream.resetStream(H3_REQUEST_CANCELLED)
                        quicStream.abortReading(H3_REQUEST_CANCELLED)
                    }
                }
                if (timedOut.get() && !closed) throw ConnectHeadersTimeout()
                if (t is IOException) throw t
                throw IOException("HTTP/3 CONNECT failed: ${t.message}", t)
            }
        }

        val canCarryUdp: Boolean
            get() = isAcceptingNewStreams() && connection.canSendDatagram()

        private val udpTunnels = ConcurrentHashMap<Long, H3UdpTunnel>()

        /** RFC 9298: proxies UDP to one [host]:[port]. Blocks for the edge's answer. */
        fun openUdpTunnel(
            host: String,
            port: Int,
            edgeAuthority: String,
            jwt: String,
            submit: (Runnable) -> Unit,
            onPacket: (ByteArray, Int, Int) -> Unit,
            onClosed: () -> Unit
        ): FoxyUdpTunnel {
            if (!isAcceptingNewStreams()) throw IOException("HTTP/3 session is closed")
            val quicStream = connection.createStream(true)
            val quarterId = quicStream.streamId.toLong() / 4
            activeStreams.incrementAndGet()
            val timedOut = AtomicBoolean(false)
            val watchdog = scheduler?.schedule({
                timedOut.set(true)
                runCatching {
                    quicStream.resetStream(H3_REQUEST_CANCELLED)
                    quicStream.abortReading(H3_REQUEST_CANCELLED)
                }
            }, responseHeadersTimeoutMs, TimeUnit.MILLISECONDS)
            try {
                val target = java.net.URLEncoder.encode(host, "UTF-8")
                val headersBlock = H3FrameCodec.encodeExtendedConnectHeaders(
                    protocol = "connect-udp",
                    authority = edgeAuthority,
                    path = "/.well-known/masque/udp/$target/$port/",
                    jwt = jwt,
                    userAgent = FoxyRemoteConfig.snapshot.formattedControlPlaneUa()
                )
                val out = quicStream.outputStream
                out.write(ByteArrayOutputStream(headersBlock.size + 8).apply {
                    H3FrameCodec.writeVarInt(this, H3_FRAME_HEADERS)
                    H3FrameCodec.writeVarInt(this, headersBlock.size.toLong())
                    write(headersBlock)
                }.toByteArray())
                out.flush()
                val status = readConnectResponseStatus(quicStream.inputStream)
                if (status !in 200..299) throw FoxyRelayRejectedException(status, "HTTP/3 UDP")
            } catch (t: Throwable) {
                activeStreams.decrementAndGet()
                runCatching {
                    quicStream.resetStream(H3_REQUEST_CANCELLED)
                    quicStream.abortReading(H3_REQUEST_CANCELLED)
                }
                if (timedOut.get() && !closed) throw ConnectHeadersTimeout()
                throw t as? IOException ?: IOException("HTTP/3 UDP failed: ${t.message}", t)
            } finally {
                watchdog?.cancel(false)
            }
            val stream = H3ConnectStream(quicStream) { activeStreams.decrementAndGet() }
            val tunnel = H3UdpTunnel(connection, stream, quarterId, "$host:$port", onPacket) {
                udpTunnels.remove(quarterId)
                onClosed()
            }
            udpTunnels[quarterId] = tunnel
            try {
                submit(Runnable { tunnel.readCapsules() })
            } catch (t: Throwable) {
                tunnel.close()
                throw IOException("HTTP/3 relay is shutting down", t)
            }
            return tunnel
        }

        private fun onDatagram(data: ByteArray) {
            val (quarterId, next) = FoxyUdpFraming.varInt(data, 0) ?: return
            udpTunnels[quarterId]?.receive(data, next)
        }

        private fun readConnectResponseStatus(input: InputStream): Int {
            while (!closed) {
                val frameType = H3FrameCodec.readVarInt(input)
                    ?: throw FoxyRelayRejectedException(0, "HTTP/3")
                val frameLen = H3FrameCodec.readVarInt(input)
                    ?: throw FoxyRelayRejectedException(0, "HTTP/3")
                if (frameLen > MAX_HEADER_FRAME_BYTES) {
                    throw IOException("Oversized HTTP/3 frame ($frameLen bytes)")
                }
                if (frameType == H3_FRAME_HEADERS) {
                    val block = ByteArray(frameLen.toInt())
                    FoxyTlsSupport.readFully(input, block)
                    return H3FrameCodec.extractStatusFromQpack(block)
                }
                H3FrameCodec.skipFully(input, frameLen)
            }
            throw FoxyRelayRejectedException(0, "HTTP/3")
        }

        override fun close() {
            if (closed) return
            closed = true
            udpTunnels.values.toList().forEach { it.close() }
            runCatching { controlStream?.outputStream?.close() }
            runCatching { controlStream = null }
            runCatching { connection.close() }
        }
    }

    /** RFC 9114 DATA-framed stream wrapper for an accepted HTTP/3 CONNECT request. */
    internal class H3ConnectStream(
        private val quicStream: QuicStream,
        private val onClosed: () -> Unit = {}
    ) : FoxyRelayStream {
        private val writeLock = Any()
        private val closedFlag = AtomicInteger(0)
        private val input = quicStream.inputStream
        private val output = quicStream.outputStream
        private val writeFrameBuf by lazy(LazyThreadSafetyMode.NONE) { ByteArray(10 + MAX_COALESCED_DATA_FRAME) }
        private var currentDataRemaining = 0L

        override fun read(buf: ByteArray): Int {
            while (currentDataRemaining == 0L) {
                val frameType = try {
                    H3FrameCodec.readVarInt(input)
                } catch (_: IOException) {
                    return -1
                } ?: return -1
                val frameLen = H3FrameCodec.readVarInt(input) ?: return -1
                if (frameType == H3_FRAME_DATA) {
                    if (frameLen <= 0L) continue
                    currentDataRemaining = frameLen
                    break
                }
                H3FrameCodec.skipFully(input, frameLen)
            }
            val toRead = minOf(buf.size.toLong(), currentDataRemaining).toInt()
            val n = input.read(buf, 0, toRead)
            if (n < 0) return -1
            currentDataRemaining -= n.toLong()
            return n
        }

        override fun write(buf: ByteArray, len: Int) {
            if (len <= 0) return
            synchronized(writeLock) {
                var offset = 0
                while (offset < len) {
                    val chunk = minOf(len - offset, MAX_COALESCED_DATA_FRAME)
                    // Encode DATA frame header + payload into one contiguous write to avoid
                    // per-chunk allocations and split QUIC STREAM frames.
                    var hdrLen = H3FrameCodec.writeVarIntTo(writeFrameBuf, 0, H3_FRAME_DATA)
                    hdrLen = H3FrameCodec.writeVarIntTo(writeFrameBuf, hdrLen, chunk.toLong())
                    System.arraycopy(buf, offset, writeFrameBuf, hdrLen, chunk)
                    output.write(writeFrameBuf, 0, hdrLen + chunk)
                    offset += chunk
                }
                output.flush()
            }
        }

        override fun sendEof() {
            synchronized(writeLock) {
                runCatching { output.close() }
            }
        }

        override fun reset() {
            runCatching {
                quicStream.resetStream(H3_REQUEST_CANCELLED)
                quicStream.abortReading(H3_REQUEST_CANCELLED)
            }
        }

        override fun close() {
            if (closedFlag.compareAndSet(0, 1)) {
                runCatching { output.close() }
                runCatching { quicStream.abortReading(H3_REQUEST_CANCELLED) }
                onClosed()
            }
        }
    }

    /**
     * An accepted connect-udp request. Packets travel as QUIC datagrams; one too big for a single
     * datagram goes as a capsule on the request stream.
     */
    internal class H3UdpTunnel(
        private val connection: QuicClientConnection,
        private val stream: H3ConnectStream,
        private val quarterId: Long,
        private val target: String,
        private val onPacket: (ByteArray, Int, Int) -> Unit,
        private val onEnded: () -> Unit
    ) : FoxyUdpTunnel {
        private val ended = AtomicBoolean(false)
        private val lost = AtomicInteger(0)

        private fun end(reason: String) {
            if (!ended.get()) VpnLogBus.info("CARBON", "UDP to $target ended: $reason")
            close()
        }

        override fun send(buf: ByteArray, offset: Int, len: Int) {
            if (ended.get()) return
            try {
                val datagram = FoxyUdpFraming.datagram(quarterId, buf, offset, len)
                if (connection.canSendDatagram() && datagram.size <= connection.maxDatagramDataSize()) {
                    connection.sendDatagram(datagram)
                } else {
                    val capsule = FoxyUdpFraming.capsule(buf, offset, len)
                    stream.write(capsule, capsule.size)
                }
            } catch (e: Exception) {
                // UDP may lose a packet; a new tunnel would change the source port the far end sees
                // and strand a QUIC or MASQUE connection inside. Only a dead session ends this one.
                if (!connection.isConnected) end("session lost: ${e.message}")
                else lost.incrementAndGet().let {
                    if (it == 1 || it % 100 == 0) VpnLogBus.info("CARBON", "UDP to $target: packet of $len B not sent (${e.message}), $it so far")
                }
            }
        }

        fun receive(data: ByteArray, contextOffset: Int) =
            FoxyUdpFraming.deliver(data, contextOffset, onPacket)

        /** Runs until the edge ends the request; that is also how the tunnel learns it is over. */
        fun readCapsules() {
            val input = object : InputStream() {
                private val one = ByteArray(1)
                override fun read(): Int = if (stream.read(one) <= 0) -1 else one[0].toInt() and 0xFF
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (len == 0) return 0
                    val part = if (off == 0 && len == b.size) b else ByteArray(len)
                    val n = stream.read(part)
                    if (n > 0 && part !== b) part.copyInto(b, off, 0, n)
                    return n
                }
            }
            var reason = "closed by the edge"
            try {
                while (!ended.get()) {
                    val type = H3FrameCodec.readVarInt(input) ?: break
                    val length = H3FrameCodec.readVarInt(input) ?: break
                    if (FoxyUdpFraming.isDatagramCapsule(type) && length in 1L..65_536L) {
                        val value = ByteArray(length.toInt())
                        FoxyTlsSupport.readFully(input, value)
                        receive(value, 0)
                    } else {
                        H3FrameCodec.skipFully(input, length)
                    }
                }
            } catch (e: Exception) {
                reason = e.message ?: e.javaClass.simpleName
            } finally {
                end(reason)
            }
        }

        override fun close() {
            if (!ended.compareAndSet(false, true)) return
            runCatching { stream.close() }
            onEnded()
        }
    }

    /** RFC 9000 varint, RFC 9114 HTTP/3 frame, and RFC 9204 QPACK literal/static-table codec. */
    internal object H3FrameCodec {
        fun writeVarIntTo(dest: ByteArray, offset: Int, value: Long): Int {
            require(value in 0L..4_611_686_018_427_387_903L) { "QUIC varint out of range: $value" }
            var pos = offset
            when {
                value < 64L -> {
                    dest[pos++] = value.toByte()
                }
                value < 16_384L -> {
                    val v = value.toInt() or 0x4000
                    dest[pos++] = ((v ushr 8) and 0xFF).toByte()
                    dest[pos++] = (v and 0xFF).toByte()
                }
                value < 1_073_741_824L -> {
                    val v = value or 0x8000_0000L
                    dest[pos++] = ((v ushr 24) and 0xFFL).toByte()
                    dest[pos++] = ((v ushr 16) and 0xFFL).toByte()
                    dest[pos++] = ((v ushr 8) and 0xFFL).toByte()
                    dest[pos++] = (v and 0xFFL).toByte()
                }
                else -> {
                    val v = value or Long.MIN_VALUE or (1L shl 62)
                    for (shift in 56 downTo 0 step 8) {
                        dest[pos++] = ((v ushr shift) and 0xFFL).toByte()
                    }
                }
            }
            return pos
        }

        fun writeVarInt(out: ByteArrayOutputStream, value: Long) {
            require(value in 0L..4_611_686_018_427_387_903L) { "QUIC varint out of range: $value" }
            when {
                value < 64L -> {
                    out.write(value.toInt())
                }
                value < 16_384L -> {
                    val v = value.toInt() or 0x4000
                    out.write((v ushr 8) and 0xFF)
                    out.write(v and 0xFF)
                }
                value < 1_073_741_824L -> {
                    val v = value or 0x8000_0000L
                    out.write(((v ushr 24) and 0xFFL).toInt())
                    out.write(((v ushr 16) and 0xFFL).toInt())
                    out.write(((v ushr 8) and 0xFFL).toInt())
                    out.write((v and 0xFFL).toInt())
                }
                else -> {
                    val v = value or Long.MIN_VALUE or (1L shl 62)
                    for (shift in 56 downTo 0 step 8) {
                        out.write(((v ushr shift) and 0xFFL).toInt())
                    }
                }
            }
        }

        fun readVarInt(input: InputStream): Long? {
            val first = input.read()
            if (first < 0) return null
            val prefix = first ushr 6
            val length = 1 shl prefix
            var value = (first and 0x3F).toLong()
            for (i in 1 until length) {
                val b = input.read()
                if (b < 0) throw EOFException("Truncated QUIC varint")
                value = (value shl 8) or (b.toLong() and 0xFFL)
            }
            return value
        }

        fun skipFully(input: InputStream, count: Long) {
            var remaining = count
            val scratch = ByteArray(1024)
            while (remaining > 0L) {
                val chunk = minOf(remaining, scratch.size.toLong()).toInt()
                val n = input.read(scratch, 0, chunk)
                if (n < 0) throw EOFException("Unexpected EOF while skipping $remaining HTTP/3 bytes")
                remaining -= n.toLong()
            }
        }

        fun writeSettingsFrame(out: ByteArrayOutputStream) {
            val payload = ByteArrayOutputStream(16).apply {
                // SETTINGS_QPACK_MAX_TABLE_CAPACITY (0x01) = 0
                writeVarInt(this, 0x01L)
                writeVarInt(this, 0L)
                // SETTINGS_MAX_FIELD_SECTION_SIZE (0x06) = 65536
                writeVarInt(this, 0x06L)
                writeVarInt(this, 65_536L)
                // SETTINGS_QPACK_BLOCKED_STREAMS (0x07) = 0
                writeVarInt(this, 0x07L)
                writeVarInt(this, 0L)
                // SETTINGS_H3_DATAGRAM (0x33, RFC 9297) = 1
                writeVarInt(this, 0x33L)
                writeVarInt(this, 1L)
            }.toByteArray()
            writeVarInt(out, H3_FRAME_SETTINGS)
            writeVarInt(out, payload.size.toLong())
            out.write(payload)
        }

        fun encodeConnectHeaders(authority: String, jwt: String, userAgent: String): ByteArray {
            val out = ByteArrayOutputStream(128)
            // RFC 9204 Section 4.5.1: Encoded Insert Count = 0, Delta Base = 0
            out.write(0x00)
            out.write(0x00)
            writeQpackLiteralHeader(out, ":method", "CONNECT")
            writeQpackLiteralHeader(out, ":authority", authority)
            if (jwt.isNotBlank()) {
                writeQpackLiteralHeader(out, "proxy-authorization", "Bearer $jwt")
            }
            if (userAgent.isNotBlank()) {
                writeQpackLiteralHeader(out, "user-agent", userAgent)
            }
            return out.toByteArray()
        }

        fun encodeExtendedConnectHeaders(
            protocol: String,
            authority: String,
            path: String,
            jwt: String,
            userAgent: String
        ): ByteArray {
            val out = ByteArrayOutputStream(192)
            out.write(0x00)
            out.write(0x00)
            writeQpackLiteralHeader(out, ":method", "CONNECT")
            writeQpackLiteralHeader(out, ":protocol", protocol)
            writeQpackLiteralHeader(out, ":scheme", "https")
            writeQpackLiteralHeader(out, ":authority", authority)
            writeQpackLiteralHeader(out, ":path", path)
            writeQpackLiteralHeader(out, "capsule-protocol", "?1")
            if (jwt.isNotBlank()) {
                writeQpackLiteralHeader(out, "proxy-authorization", "Bearer $jwt")
            }
            if (userAgent.isNotBlank()) {
                writeQpackLiteralHeader(out, "user-agent", userAgent)
            }
            return out.toByteArray()
        }

        /** RFC 9204 Section 4.5.6: Literal Field Line With Literal Name (`001 | N(0) | H(0) | NameLen(3)`). */
        private fun writeQpackLiteralHeader(out: ByteArrayOutputStream, name: String, value: String) {
            val nameBytes = name.toByteArray(Charsets.UTF_8)
            val valBytes = value.toByteArray(Charsets.UTF_8)
            writeQpackPrefixInt(out, prefixBits = 3, mask = 0x20, value = nameBytes.size)
            out.write(nameBytes)
            writeQpackPrefixInt(out, prefixBits = 7, mask = 0x00, value = valBytes.size)
            out.write(valBytes)
        }

        private fun writeQpackPrefixInt(
            out: ByteArrayOutputStream,
            prefixBits: Int,
            mask: Int,
            value: Int
        ) {
            val maxPrefix = (1 shl prefixBits) - 1
            if (value < maxPrefix) {
                out.write(mask or value)
                return
            }
            out.write(mask or maxPrefix)
            var rem = value - maxPrefix
            while (rem >= 128) {
                out.write((rem and 0x7F) or 0x80)
                rem = rem ushr 7
            }
            out.write(rem)
        }

        fun extractStatusFromQpack(block: ByteArray): Int {
            if (block.size < 2) return 0
            var pos = 0
            val (_, afterRic) = readQpackPrefixInt(block, pos, 8)
            pos = afterRic
            if (pos >= block.size) return 0
            val (_, afterDeltaBase) = readQpackPrefixInt(block, pos, 7)
            pos = afterDeltaBase

            while (pos < block.size) {
                val b = block[pos].toInt() and 0xFF
                when {
                    // Indexed Field Line (1 | T | Index(6))
                    (b and 0x80) != 0 -> {
                        val isStatic = (b and 0x40) != 0
                        val (index, nextPos) = readQpackPrefixInt(block, pos, 6)
                        pos = nextPos
                        if (isStatic) {
                            QPACK_STATIC_STATUS_VALUES[index]?.let { return it }
                        }
                    }
                    // Literal Field Line With Name Reference (01 | N | T | NameIndex(4))
                    (b and 0xC0) == 0x40 -> {
                        val isStatic = (b and 0x10) != 0
                        val (nameIdx, afterIdx) = readQpackPrefixInt(block, pos, 4)
                        pos = afterIdx
                        val (valStr, afterVal) = readQpackString(block, pos, prefixBits = 7, huffmanBit = 0x80)
                        pos = afterVal
                        if (isStatic && nameIdx in QPACK_STATIC_STATUS_INDICES) {
                            valStr.toIntOrNull()?.let { return it }
                        }
                    }
                    // Literal Field Line With Literal Name (001 | N | H | NameLen(3))
                    (b and 0xE0) == 0x20 -> {
                        val (name, afterName) = readQpackString(block, pos, prefixBits = 3, huffmanBit = 0x08)
                        pos = afterName
                        val (valStr, afterVal) = readQpackString(block, pos, prefixBits = 7, huffmanBit = 0x80)
                        pos = afterVal
                        if (name == ":status") {
                            valStr.toIntOrNull()?.let { return it }
                        }
                    }
                    // Indexed Field Line With Post-Base Index (0001 | Index(4))
                    (b and 0xF0) == 0x10 -> {
                        val (_, nextPos) = readQpackPrefixInt(block, pos, 4)
                        pos = nextPos
                    }
                    // Literal Field Line With Post-Base Name Reference (0000 | N | NameIndex(3))
                    else -> {
                        val (_, afterIdx) = readQpackPrefixInt(block, pos, 3)
                        pos = afterIdx
                        val (_, afterVal) = readQpackString(block, pos, prefixBits = 7, huffmanBit = 0x80)
                        pos = afterVal
                    }
                }
            }
            return 0
        }

        private fun readQpackPrefixInt(buf: ByteArray, start: Int, prefixBits: Int): Pair<Int, Int> {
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

        private fun readQpackString(
            buf: ByteArray,
            start: Int,
            prefixBits: Int,
            huffmanBit: Int
        ): Pair<String, Int> {
            if (start >= buf.size) return "" to start
            val huffman = (buf[start].toInt() and huffmanBit) != 0
            val (len, dataStart) = readQpackPrefixInt(buf, start, prefixBits)
            val dataEnd = (dataStart + len).coerceAtMost(buf.size)
            val slice = buf.copyOfRange(dataStart, dataEnd)
            val decoded = if (huffman) {
                FoxyTlsSupport.decodeHuffman(slice)
            } else {
                String(slice, Charsets.UTF_8)
            }
            return decoded to dataEnd
        }

        private val QPACK_STATIC_STATUS_VALUES = mapOf(
            24 to 103,
            25 to 200,
            26 to 304,
            27 to 404,
            28 to 503,
            63 to 100,
            64 to 204,
            65 to 206,
            66 to 302,
            67 to 400,
            68 to 403,
            69 to 421,
            70 to 425,
            71 to 500
        )
        private val QPACK_STATIC_STATUS_INDICES = QPACK_STATIC_STATUS_VALUES.keys
    }

    companion object {
        private const val H3_STREAM_TYPE_CONTROL = 0x00L
        private const val H3_FRAME_DATA = 0x00L
        private const val H3_FRAME_HEADERS = 0x01L
        private const val H3_FRAME_SETTINGS = 0x04L
        private const val H3_FRAME_GOAWAY = 0x07L
        private const val H3_REQUEST_CANCELLED = 0x10CL
        private const val MAX_HEADER_FRAME_BYTES = 1024L * 1024L

        /** Kwik message text (digits dropped, so timestamps and ids collapse) -> last time it was logged. */
        private val kwikLastLogged = ConcurrentHashMap<String, Long>()

        /** Kwik can warn once per packet; log each kind of message at most every [KWIK_LOG_EVERY_MS]. */
        private fun logKwik(message: String) {
            // Kwik warns for every frame that still arrives on a stream we reset (each refused
            // CONNECT): over a hundred lines a second that buried the real log. Not a fault.
            if (message.contains("non-existent stream") || message.contains("unknown transport parameter")) return
            val key = message.filterNot { it.isDigit() }.take(120)
            val now = System.currentTimeMillis()
            val last = kwikLastLogged[key]
            if (last != null && now - last < KWIK_LOG_EVERY_MS) return
            if (kwikLastLogged.size > 256) kwikLastLogged.clear()
            kwikLastLogged[key] = now
            VpnLogBus.warning("CARBON", "QUIC: $message")
        }

        private fun createKwikLogger(): BaseLogger = object : BaseLogger() {
            init {
                logWarning(true)
            }

            override fun log(message: String) = logKwik(message)

            override fun log(message: String, error: Throwable) =
                logKwik("$message (${error.message ?: error.javaClass.simpleName})")

            override fun logWithHexDump(message: String, data: ByteArray, length: Int) = logKwik(message)

            override fun logWithHexDump(message: String, data: java.nio.ByteBuffer, offset: Int, length: Int) = logKwik(message)
        }

        private const val KWIK_LOG_EVERY_MS = 10_000L

        private const val DEFAULT_CONNECT_TIMEOUT_MS = 5_000
        private const val DEFAULT_IDLE_TIMEOUT_MS = 30_000
        private const val DEFAULT_RESPONSE_HEADERS_TIMEOUT_MS = 7_000L
        private const val KEEPALIVE_DURATION_SECONDS = 86_400
        private const val STREAM_RECEIVE_BUFFER_BYTES = 4L * 1024L * 1024L
        private const val UDP_RECEIVE_BUFFER_BYTES = 2 * 1024 * 1024
        private const val UDP_SEND_BUFFER_BYTES = 1 * 1024 * 1024
        private const val INITIAL_RTT_MS = 140
        private const val MAX_COALESCED_DATA_FRAME = 65_536
        private const val FALLBACK_VERSION_TIMEOUT_MS = 2_500
        private const val IRANCELL_TAG = "cell:43235"
        private val opensLikeCall = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

        /** A STUN binding request, the first packet of an ordinary call. The server ignores it. */
        private fun opener(): ByteArray = ByteArray(20).also {
            java.security.SecureRandom().nextBytes(it)
            byteArrayOf(0, 1, 0, 0, 0x21, 0x12, 0xA4.toByte(), 0x42).copyInto(it)
        }
        private const val DEFAULT_MAX_POOL_SESSIONS = 2
        private const val DEFAULT_TARGET_STREAMS_PER_SESSION = 2
        private const val SESSION_TICKET_TTL_MS = 10 * 60_000L
        private const val TICKET_CAPTURE_DELAY_MS = 1_500L
        private const val MAX_CACHED_TICKETS = 32
        private const val MAX_CONSECUTIVE_HEADER_TIMEOUTS = 3

        private val sessionTickets = ConcurrentHashMap<String, CachedTicket>()

        fun clearCachedTickets() {
            sessionTickets.clear()
        }

        private fun cacheTicket(key: String, bytes: ByteArray) {
            if (bytes.isEmpty()) return
            if (sessionTickets.size >= MAX_CACHED_TICKETS && !sessionTickets.containsKey(key)) {
                val oldest = sessionTickets.entries.minByOrNull { it.value.savedAtMs }?.key
                if (oldest != null) sessionTickets.remove(oldest)
            }
            sessionTickets[key] = CachedTicket(bytes, System.currentTimeMillis())
        }

        /** Updates Kwik's internal version fields before `connect()` (e.g. to `IETF_draft_29`). */
        private fun applyQuicVersion(conn: QuicClientConnection, target: tech.kwik.core.impl.Version) {
            var c: Class<*>? = conn.javaClass
            while (c != null) {
                for (f in c.declaredFields) {
                    if (f.type == tech.kwik.core.impl.Version::class.java) {
                        f.isAccessible = true
                        f.set(conn, target)
                    } else if (f.type == tech.kwik.core.impl.VersionHolder::class.java) {
                        f.isAccessible = true
                        (f.get(conn) as? tech.kwik.core.impl.VersionHolder)?.setVersion(target)
                    }
                }
                c = c.superclass
            }
        }
    }
}
