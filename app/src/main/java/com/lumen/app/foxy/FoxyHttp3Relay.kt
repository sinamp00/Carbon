package com.lumen.app.foxy

import com.lumen.core.config.builder.FoxyTunnelConfig
import com.lumen.core.vpn.VpnLogBus
import tech.kwik.core.DatagramSocketFactory
import tech.kwik.core.QuicClientConnection
import tech.kwik.core.QuicStream
import tech.kwik.core.log.NullLogger
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketException
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * In-process SOCKS5 -> RFC 9114 HTTP/3 CONNECT loopback relay over a protected Kwik QUIC session.
 * Maintains a single HTTP/3 control stream (SETTINGS) plus bidirectional QUIC CONNECT streams,
 * reusing [FoxySocksLoopbackRelay] and supporting lock-free ProxyPass JWT hot-swap.
 */
internal class FoxyHttp3Relay(
    private val hostResolver: (String) -> List<InetAddress> = { host -> InetAddress.getAllByName(host).toList() },
    private val onAuthRejected: ((String) -> String?)? = null,
    private val sessionConnector: ((FoxyTunnelConfig, InetAddress) -> H3Session)? = null,
    private val udpProtector: (DatagramSocket) -> Boolean
) : FoxyConnectRelay {

    /** Abstracted QUIC/HTTP3 session handle so tests can verify framing without real internet access. */
    internal interface H3Session {
        fun isAcceptingNewStreams(): Boolean
        fun activeStreamCount(): Int
        fun openConnectStream(authority: String, jwt: String): FoxyRelayStream
        fun close()
    }

    private val jwtRef = AtomicReference("")
    private val configRef = AtomicReference<FoxyTunnelConfig?>(null)
    private val authRefreshLock = Any()
    private val sessionLock = Any()

    @Volatile
    private var activeSession: H3Session? = null

    @Volatile
    private var timeoutWatchdog: ScheduledExecutorService? = null

    internal var connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS
    internal var idleTimeoutMs: Int = DEFAULT_IDLE_TIMEOUT_MS
    internal var responseHeadersTimeoutMs: Long = DEFAULT_RESPONSE_HEADERS_TIMEOUT_MS

    private val loopback = FoxySocksLoopbackRelay(
        logTag = "CARBON",
        protocolLabel = "H3",
        threadPrefix = "foxy-h3",
        openStream = ::openConnectWithRetry,
        onStopped = {
            synchronized(sessionLock) {
                runCatching { activeSession?.close() }
                activeSession = null
            }
            timeoutWatchdog?.shutdownNow()
            timeoutWatchdog = null
        }
    )

    override val isRunning: Boolean
        get() = loopback.isRunning

    override val localPort: Int
        get() = loopback.localPort

    override fun start(config: FoxyTunnelConfig): Int {
        configRef.set(config)
        jwtRef.set(config.proxyPassToken)
        timeoutWatchdog?.shutdownNow()
        timeoutWatchdog = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "foxy-h3-watchdog").apply { isDaemon = true }
        }
        return loopback.start(::ensureSession)
    }

    override fun updateJwt(newJwt: String) {
        if (newJwt.isNotBlank()) {
            jwtRef.set(newJwt)
        }
    }

    override fun stop() {
        loopback.stop()
    }

    private fun ensureSession(): H3Session {
        if (!isRunning) {
            throw IOException("HTTP/3 relay stopped")
        }
        synchronized(sessionLock) {
            if (!isRunning) {
                throw IOException("HTTP/3 relay stopped")
            }
            val existing = activeSession
            if (existing != null && existing.isAcceptingNewStreams()) {
                return existing
            }
            val cfg = configRef.get() ?: error("FoxyHttp3Relay not configured")
            val created = openH3Session(cfg)
            if (!isRunning) {
                runCatching { created.close() }
                throw IOException("HTTP/3 relay stopped")
            }
            activeSession = created
            return created
        }
    }

    private fun retireSession(session: H3Session) {
        synchronized(sessionLock) {
            if (activeSession === session) {
                activeSession = null
            }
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
                val conn = QuicClientConnection.newBuilder()
                    .host(sniHost)
                    .port(cfg.serverPort)
                    .proxy(edgeIp)
                    .applicationProtocol("h3")
                    .connectTimeout(Duration.ofMillis(connectTimeoutMs.toLong()))
                    .maxIdleTimeout(Duration.ofMillis(idleTimeoutMs.toLong()))
                    .logger(NullLogger())
                    .customTrustManager(FoxyTlsSupport.createHostnameVerifyingTrustManager(sniHost))
                    // Kwik's DefaultHostnameVerifier pulls javax.naming (absent on Android);
                    // SAN hostname verification runs strictly inside the customTrustManager above.
                    .noServerHostnameVerification()
                    .socketFactory(object : DatagramSocketFactory {
                        override fun createSocket(serverAddress: InetAddress?): DatagramSocket {
                            val dgram = DatagramSocket()
                            if (!udpProtector(dgram)) {
                                runCatching { dgram.close() }
                                throw SocketException("Unable to protect UDP socket for HTTP/3 QUIC")
                            }
                            return dgram
                        }
                    })
                    .build()

                conn.connect()
                conn.keepAlive(KEEPALIVE_INTERVAL_SECONDS)
                val session = KwikH3Session(
                    connection = conn,
                    responseHeadersTimeoutMs = responseHeadersTimeoutMs,
                    scheduler = timeoutWatchdog
                )
                session.start()
                VpnLogBus.info(
                    "CARBON",
                    "Connected H3 session ($sniHost via $edgeIp:${cfg.serverPort})"
                )
                return session
            } catch (t: Throwable) {
                lastError = t as? Exception ?: IOException("HTTP/3 session failed: ${t.message}", t)
                VpnLogBus.info(
                    "CARBON",
                    "H3 candidate ${address.hostAddress}:${cfg.serverPort} failed: ${lastError.message}"
                )
            }
        }
        throw lastError ?: IOException("Unable to open HTTP/3 QUIC connection")
    }

    private fun openConnectWithRetry(authority: String): FoxyRelayStream {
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
                return session.openConnectStream(authority, usedJwt)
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

        fun start() {
            connection.setPeerInitiatedStreamCallback { peerStream ->
                if (peerStream.isUnidirectional) {
                    handleServerUniStream(peerStream)
                }
            }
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
                    if (streamType != H3_STREAM_TYPE_CONTROL) return@runCatching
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

        override fun openConnectStream(authority: String, jwt: String): FoxyRelayStream {
            if (!isAcceptingNewStreams()) throw IOException("HTTP/3 session is closed")
            val quicStream = connection.createStream(true)
            activeStreams.incrementAndGet()
            var transferredOwnership = false
            val watchdog = scheduler?.schedule({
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
                }.toByteArray()
                out.write(hdrFrame)
                out.flush()

                val status = readConnectResponseStatus(quicStream.inputStream)
                watchdog?.cancel(false)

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
                if (t is IOException) throw t
                throw IOException("HTTP/3 CONNECT failed: ${t.message}", t)
            }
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
                val header = ByteArrayOutputStream(10).apply {
                    H3FrameCodec.writeVarInt(this, H3_FRAME_DATA)
                    H3FrameCodec.writeVarInt(this, len.toLong())
                }.toByteArray()
                output.write(header)
                output.write(buf, 0, len)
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

    /** RFC 9000 varint, RFC 9114 HTTP/3 frame, and RFC 9204 QPACK literal/static-table codec. */
    internal object H3FrameCodec {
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
            if (block.size < 2) return 200
            var pos = 0
            val (_, afterRic) = readQpackPrefixInt(block, pos, 8)
            pos = afterRic
            if (pos >= block.size) return 200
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
            return 200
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
                FoxyTlsSupport.decodeHuffmanDigits(slice)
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

        private const val DEFAULT_CONNECT_TIMEOUT_MS = 5_000
        private const val DEFAULT_IDLE_TIMEOUT_MS = 60_000
        private const val DEFAULT_RESPONSE_HEADERS_TIMEOUT_MS = 7_000L
        private const val KEEPALIVE_INTERVAL_SECONDS = 15
    }
}
