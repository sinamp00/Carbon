package com.carbonvpn.app.foxy

import com.carbonvpn.core.vpn.VpnLogBus
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap

/** One RFC 9298 connect-udp tunnel to a single host and port. */
internal interface FoxyUdpTunnel {
    fun send(buf: ByteArray, offset: Int, len: Int)
    fun close()
}

/** Opens a tunnel to host:port; `onPacket` gets every datagram that comes back, `onClosed` its end. */
internal typealias FoxyUdpOpener = (
    host: String,
    port: Int,
    onPacket: (buf: ByteArray, offset: Int, len: Int) -> Unit,
    onClosed: () -> Unit,
) -> FoxyUdpTunnel

/**
 * SOCKS5 UDP ASSOCIATE (RFC 1928 §7) over connect-udp: one loopback socket per association, one
 * tunnel per destination. Lives as long as the association's TCP connection.
 */
internal class FoxyUdpAssociation(
    private val open: FoxyUdpOpener,
    private val submit: (Runnable) -> Unit,
) {
    private class Destination(val host: String, val port: Int, val socksHeader: ByteArray)

    private inner class Flow(val key: String, val dest: Destination) {
        @Volatile var lastUsedMs = System.currentTimeMillis()
        /** Set when the edge refused it: packets are dropped until then, not re-dialled each time. */
        @Volatile var refusedUntilMs = 0L
        private var tunnel: FoxyUdpTunnel? = null
        private var closed = false
        private val waiting = ArrayDeque<ByteArray>()

        fun send(buf: ByteArray, offset: Int, len: Int) {
            lastUsedMs = System.currentTimeMillis()
            val live = synchronized(this) {
                if (closed) return
                tunnel ?: run {
                    // Still opening (one round trip): hold the first packets, a QUIC Initial is several.
                    if (waiting.size < MAX_WAITING) waiting.addLast(buf.copyOfRange(offset, offset + len))
                    null
                }
            } ?: return
            live.send(buf, offset, len)
        }

        fun dial() {
            val opened = try {
                open(dest.host, dest.port, { b, o, l -> deliver(b, o, l) }, { drop() })
            } catch (e: Exception) {
                VpnLogBus.info("CARBON", "UDP ${dest.host}:${dest.port} not carried: ${e.message}")
                synchronized(this) { waiting.clear() }
                refusedUntilMs = System.currentTimeMillis() + REFUSED_MS
                return
            }
            // Drain in order before anyone sends straight through.
            while (true) {
                val next = synchronized(this) {
                    if (closed) null else waiting.removeFirstOrNull() ?: run { tunnel = opened; null }
                } ?: break
                opened.send(next, 0, next.size)
            }
            if (synchronized(this) { closed }) opened.close()
        }

        private fun deliver(buf: ByteArray, offset: Int, len: Int) {
            lastUsedMs = System.currentTimeMillis()
            val client = clientAddress ?: return
            val out = ByteArray(dest.socksHeader.size + len)
            dest.socksHeader.copyInto(out)
            buf.copyInto(out, dest.socksHeader.size, offset, offset + len)
            runCatching { socket.send(DatagramPacket(out, out.size, client)) }
        }

        private fun drop() {
            flows.remove(key, this)
            close()
        }

        fun close() {
            val open = synchronized(this) {
                if (closed) return
                closed = true
                waiting.clear()
                tunnel
            }
            runCatching { open?.close() }
        }
    }

    private val socket = DatagramSocket(null).apply {
        runCatching { receiveBufferSize = SOCKET_BUFFER; sendBufferSize = SOCKET_BUFFER }
        bind(InetSocketAddress(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), 0))
        soTimeout = SWEEP_MS
    }
    private val flows = ConcurrentHashMap<String, Flow>()
    @Volatile private var clientAddress: SocketAddress? = null

    val localPort: Int get() = socket.localPort

    fun start() = submit(Runnable { pump() })

    fun close() {
        runCatching { socket.close() }
        flows.values.toList().forEach { it.close() }
        flows.clear()
    }

    private fun pump() {
        val buf = ByteArray(65_535)
        var sweptAtMs = System.currentTimeMillis()
        try {
            while (!socket.isClosed) {
                val packet = DatagramPacket(buf, buf.size)
                val got = try {
                    socket.receive(packet)
                    true
                } catch (_: SocketTimeoutException) {
                    false
                }
                val now = System.currentTimeMillis()
                if (now - sweptAtMs >= SWEEP_MS) {
                    sweptAtMs = now
                    flows.values.forEach { flow ->
                        if (now - flow.lastUsedMs > IDLE_MS && flows.remove(flow.key, flow)) flow.close()
                    }
                }
                if (!got) continue
                // Loopback is open to every app: only the core that made the association may use it.
                val client = clientAddress ?: packet.socketAddress.also { clientAddress = it }
                if (packet.socketAddress != client) continue
                runCatching { forward(buf, packet.length, now) }
            }
        } catch (_: IOException) {
        } finally {
            close()
        }
    }

    private fun forward(buf: ByteArray, length: Int, now: Long) {
        val dest = parse(buf, length) ?: return
        if (dest.port !in ALLOWED_PORTS) return
        val key = "${dest.host}|${dest.port}"
        val known = flows[key]
        if (known != null && known.refusedUntilMs != 0L) {
            if (now < known.refusedUntilMs) return
            flows.remove(key, known)
        }
        val flow = flows[key] ?: run {
            if (flows.size >= MAX_FLOWS) return
            Flow(key, dest).also {
                flows[key] = it
                it.send(buf, dest.socksHeader.size, length - dest.socksHeader.size)
                try {
                    submit(Runnable { it.dial() })
                } catch (_: Exception) {
                    flows.remove(key, it)
                }
            }
            return
        }
        flow.send(buf, dest.socksHeader.size, length - dest.socksHeader.size)
    }

    /** RSV(2) FRAG(1) ATYP ADDR PORT; fragments are dropped, as the RFC allows. */
    private fun parse(buf: ByteArray, length: Int): Destination? {
        if (length < 10 || buf[2].toInt() != 0) return null
        val addrStart: Int
        val addrLen: Int
        when (buf[3].toInt()) {
            0x01 -> { addrStart = 4; addrLen = 4 }
            0x04 -> { addrStart = 4; addrLen = 16 }
            0x03 -> { addrStart = 5; addrLen = buf[4].toInt() and 0xFF }
            else -> return null
        }
        val end = addrStart + addrLen + 2
        if (addrLen == 0 || length < end) return null
        val addr = buf.copyOfRange(addrStart, addrStart + addrLen)
        val host = if (buf[3].toInt() == 0x03) String(addr, Charsets.UTF_8)
        else InetAddress.getByAddress(addr).hostAddress ?: return null
        val port = ((buf[end - 2].toInt() and 0xFF) shl 8) or (buf[end - 1].toInt() and 0xFF)
        return Destination(host, port, buf.copyOf(end))
    }

    companion object {
        /** The only UDP ports Mozilla's proxy takes; anything else is answered with 502. */
        val ALLOWED_PORTS = setOf(80, 443, 3478, 8080, 8443)
        private const val MAX_WAITING = 32
        private const val MAX_FLOWS = 256
        private const val IDLE_MS = 60_000L
        private const val SWEEP_MS = 15_000
        private const val REFUSED_MS = 30_000L
        private const val SOCKET_BUFFER = 1024 * 1024
    }
}

/** RFC 9297 capsules and HTTP Datagram payloads, as connect-udp uses them. */
internal object FoxyUdpFraming {
    private const val CONTEXT_UDP = 0L
    private const val CAPSULE_DATAGRAM = 0L

    /** Quarter stream id, context id 0, UDP payload. */
    fun datagram(quarterStreamId: Long, buf: ByteArray, offset: Int, len: Int): ByteArray {
        val head = ByteArray(9)
        var n = FoxyHttp3Relay.H3FrameCodec.writeVarIntTo(head, 0, quarterStreamId)
        n = FoxyHttp3Relay.H3FrameCodec.writeVarIntTo(head, n, CONTEXT_UDP)
        val out = head.copyOf(n + len)
        buf.copyInto(out, n, offset, offset + len)
        return out
    }

    /** The same payload as a DATAGRAM capsule, for packets too big for one QUIC datagram. */
    fun capsule(buf: ByteArray, offset: Int, len: Int): ByteArray = ByteArrayOutputStream(len + 10).apply {
        FoxyHttp3Relay.H3FrameCodec.writeVarInt(this, CAPSULE_DATAGRAM)
        FoxyHttp3Relay.H3FrameCodec.writeVarInt(this, len + 1L)
        FoxyHttp3Relay.H3FrameCodec.writeVarInt(this, CONTEXT_UDP)
        write(buf, offset, len)
    }.toByteArray()

    /** Value and next offset, or null when [buf] ends first. */
    fun varInt(buf: ByteArray, offset: Int): Pair<Long, Int>? {
        if (offset >= buf.size) return null
        val first = buf[offset].toInt() and 0xFF
        val size = 1 shl (first ushr 6)
        if (offset + size > buf.size) return null
        var value = (first and 0x3F).toLong()
        for (i in 1 until size) value = (value shl 8) or (buf[offset + i].toLong() and 0xFF)
        return value to offset + size
    }

    /** Hands on the UDP payload of a datagram that starts at its context id; others are ignored. */
    fun deliver(buf: ByteArray, contextOffset: Int, onPacket: (ByteArray, Int, Int) -> Unit) {
        val (context, start) = varInt(buf, contextOffset) ?: return
        if (context == CONTEXT_UDP) onPacket(buf, start, buf.size - start)
    }

    fun isDatagramCapsule(type: Long) = type == CAPSULE_DATAGRAM
}
