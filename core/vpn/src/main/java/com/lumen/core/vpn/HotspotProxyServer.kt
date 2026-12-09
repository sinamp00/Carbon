package com.lumen.core.vpn

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Shares the running VPN with devices on the phone's hotspot (or any local network).
 *
 * Android does not route tethered clients through a VPN without root, so the hotspot itself
 * cannot carry them. Instead this server listens on the local network as an HTTP proxy (the kind
 * phones, laptops and TVs accept in their Wi-Fi settings) and as a SOCKS5 proxy on the same port,
 * and hands every connection to the active core's local SOCKS port, so it leaves through the same
 * tunnel as the phone's own traffic. Only private-network clients are accepted.
 */
object HotspotProxyServer {
    const val DEFAULT_PORT = 8899
    private const val MAX_CLIENTS = 256
    private const val HEAD_LIMIT = 32 * 1024
    private val LOOPBACK: InetAddress = InetAddress.getByAddress("localhost", byteArrayOf(127, 0, 0, 1))

    @Volatile private var server: ServerSocket? = null
    @Volatile private var upstream: () -> ActiveProxySession? = { null }
    private val clients = AtomicInteger(0)
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "carbon-hotspot").apply { isDaemon = true } }

    val isRunning: Boolean get() = server?.isClosed == false

    @Synchronized
    fun start(port: Int = DEFAULT_PORT, session: () -> ActiveProxySession?): Boolean {
        upstream = session
        if (isRunning) return true
        return runCatching {
            val socket = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(port), 128)
            }
            server = socket
            Thread({ acceptLoop(socket) }, "carbon-hotspot-accept").apply { isDaemon = true }.start()
            VpnLogBus.info("HOTSPOT", "Sharing the VPN on port $port: ${localAddresses().joinToString().ifEmpty { "no local network yet" }}")
            true
        }.getOrElse { err ->
            VpnLogBus.warning("HOTSPOT", "Could not open port $port for sharing: ${err.message}")
            false
        }
    }

    @Synchronized
    fun stop() {
        val socket = server ?: return
        server = null
        runCatching { socket.close() }
        VpnLogBus.info("HOTSPOT", "Stopped sharing the VPN")
    }

    /**
     * IPv4 addresses other devices can reach: the hotspot, USB/Bluetooth tethering or Wi-Fi.
     * Mobile-data and VPN interfaces are left out.
     */
    fun localAddresses(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isVirtualTunnel() }
            .flatMap { nif -> nif.inetAddresses.toList().filterIsInstance<Inet4Address>().map { nif.name to it } }
            .filter { (_, address) -> address.isSiteLocalAddress }
            .sortedBy { (name, _) -> if (name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("softap")) 0 else 1 }
            .map { (_, address) -> address.hostAddress.orEmpty() }
            .distinct()
    }.getOrDefault(emptyList())

    private fun NetworkInterface.isVirtualTunnel(): Boolean {
        val n = name.lowercase()
        return n.startsWith("tun") || n.startsWith("rmnet") || n.startsWith("ccmni") || n.startsWith("dummy") ||
            n.startsWith("ipsec") || n.startsWith("v4-") || n.startsWith("clat")
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (!socket.isClosed) {
            val client = runCatching { socket.accept() }.getOrNull() ?: break
            val from = client.inetAddress
            val allowed = from.isSiteLocalAddress || from.isLinkLocalAddress || from.isLoopbackAddress
            if (!allowed || clients.get() >= MAX_CLIENTS) {
                runCatching { client.close() }
                continue
            }
            clients.incrementAndGet()
            pool.execute {
                try {
                    serve(client)
                } catch (_: Throwable) {
                } finally {
                    runCatching { client.close() }
                    clients.decrementAndGet()
                }
            }
        }
    }

    private fun serve(client: Socket) {
        val session = upstream() ?: return
        client.tcpNoDelay = true
        client.soTimeout = 30_000
        val input = BufferedInputStream(client.getInputStream(), 16 * 1024)
        input.mark(1)
        val first = input.read()
        input.reset()
        if (first < 0) return
        if (first == 5) {
            serveSocks5(client, input, session)
            return
        }
        val head = readHead(input) ?: return
        val lines = head.split("\r\n")
        val parts = lines.first().split(' ')
        if (parts.size < 3) return
        val method = parts[0]
        if (method.equals("CONNECT", ignoreCase = true)) {
            val (host, port) = splitHostPort(parts[1], 443) ?: return
            val core = runCatching { openThroughCore(session, host, port) }.getOrElse {
                client.getOutputStream().write("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
                return
            }
            client.getOutputStream().apply {
                write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
                flush()
            }
            relay(client, input, core)
            return
        }
        // Plain HTTP: absolute-form request line -> origin-form, one request per connection.
        val uri = runCatching { URI(parts[1]) }.getOrNull() ?: return
        val host = uri.host ?: return
        val port = if (uri.port > 0) uri.port else 80
        val path = buildString {
            append(uri.rawPath?.ifEmpty { "/" } ?: "/")
            uri.rawQuery?.let { append('?').append(it) }
        }
        val rewritten = buildString {
            append(method).append(' ').append(path).append(' ').append(parts[2]).append("\r\n")
            lines.drop(1).filter { it.isNotEmpty() }
                .filterNot { line ->
                    val name = line.substringBefore(':').trim().lowercase()
                    name == "proxy-connection" || name == "proxy-authorization" || name == "connection" || name == "keep-alive"
                }
                .forEach { append(it).append("\r\n") }
            append("Connection: close\r\n\r\n")
        }
        val core = openThroughCore(session, host, port)
        core.getOutputStream().apply {
            write(rewritten.toByteArray(Charsets.ISO_8859_1))
            flush()
        }
        relay(client, input, core)
    }

    /**
     * A SOCKS5 server of its own (no login, CONNECT only), so devices never need the core's
     * per-session credentials. Each request is opened through the core with [openThroughCore].
     */
    private fun serveSocks5(client: Socket, input: InputStream, session: ActiveProxySession) {
        val inp = DataInputStream(input)
        val out = client.getOutputStream()
        if (inp.readUnsignedByte() != 5) return
        val methods = ByteArray(inp.readUnsignedByte()).also { inp.readFully(it) }
        if (methods.none { it.toInt() == 0 }) {
            out.write(byteArrayOf(5, 0xFF.toByte())); out.flush(); return
        }
        out.write(byteArrayOf(5, 0)); out.flush()
        if (inp.readUnsignedByte() != 5) return
        val command = inp.readUnsignedByte()
        inp.readUnsignedByte()
        val host = when (inp.readUnsignedByte()) {
            1 -> ByteArray(4).also { inp.readFully(it) }.joinToString(".") { (it.toInt() and 0xFF).toString() }
            3 -> String(ByteArray(inp.readUnsignedByte()).also { inp.readFully(it) }, Charsets.US_ASCII)
            4 -> InetAddress.getByAddress(ByteArray(16).also { inp.readFully(it) }).hostAddress.orEmpty()
            else -> { socksReply(out, 8); return }
        }
        val port = inp.readUnsignedShort()
        if (command == 3) {
            serveUdpAssociate(client, inp, out, session)
            return
        }
        if (command != 1) {
            // BIND is not offered.
            socksReply(out, 7)
            return
        }
        val core = runCatching { openThroughCore(session, host, port) }.getOrElse {
            socksReply(out, 5)
            return
        }
        socksReply(out, 0)
        relay(client, input, core)
    }

    /**
     * SOCKS5 UDP ASSOCIATE (games, calls, QUIC, plain DNS from a PC running Carbon Share).
     *
     * The client's datagrams already carry the SOCKS UDP header, and the core's UDP relay speaks
     * the same format, so packets are passed through unchanged: client -> our UDP port -> the
     * core's relay, and back. The association lives as long as the client's TCP control
     * connection, as RFC 1928 says.
     */
    private fun serveUdpAssociate(client: Socket, inp: DataInputStream, out: OutputStream, session: ActiveProxySession) {
        val coreControl = Socket()
        val local = java.net.DatagramSocket(0, client.localAddress)
        try {
            coreControl.connect(InetSocketAddress(LOOPBACK, session.port), 5_000)
            coreControl.soTimeout = 10_000
            val coreRelay = socksHandshake(coreControl, session, command = 3, host = "0.0.0.0", port = 0)
                ?: run { socksReply(out, 5); return }
            val relayAddress = if (coreRelay.address.isAnyLocalAddress) InetSocketAddress(LOOPBACK, coreRelay.port) else coreRelay
            // Reply with the address the client reached us on, and our relay port.
            val bound = client.localAddress.address
            val reply = byteArrayOf(5, 0, 0, if (bound.size == 4) 1 else 4) + bound +
                byteArrayOf((local.localPort shr 8).toByte(), local.localPort.toByte())
            out.write(reply); out.flush()

            val upstream = java.net.DatagramSocket().also { it.connect(relayAddress) }
            val clientAddr = java.util.concurrent.atomic.AtomicReference<java.net.SocketAddress?>(null)
            val closed = java.util.concurrent.atomic.AtomicBoolean(false)
            pool.execute {
                val buf = ByteArray(65_535)
                while (!closed.get()) {
                    val pkt = java.net.DatagramPacket(buf, buf.size)
                    runCatching { upstream.receive(pkt) }.getOrElse { break }
                    val to = clientAddr.get() ?: continue
                    runCatching { local.send(java.net.DatagramPacket(pkt.data, pkt.offset, pkt.length, to)) }
                }
            }
            pool.execute {
                val buf = ByteArray(65_535)
                while (!closed.get()) {
                    val pkt = java.net.DatagramPacket(buf, buf.size)
                    runCatching { local.receive(pkt) }.getOrElse { break }
                    if (pkt.address != client.inetAddress) continue // only the client that asked
                    clientAddr.set(pkt.socketAddress)
                    runCatching { upstream.send(java.net.DatagramPacket(pkt.data, pkt.offset, pkt.length)) }
                }
            }
            // Hold the association until the client (or the core) closes its control connection.
            client.soTimeout = 0
            coreControl.soTimeout = 0
            pool.execute { runCatching { while (coreControl.getInputStream().read() >= 0) Unit }; runCatching { client.close() } }
            runCatching { while (inp.read() >= 0) Unit }
            closed.set(true)
            runCatching { upstream.close() }
        } catch (_: Throwable) {
            socksReply(out, 1)
        } finally {
            runCatching { local.close() }
            runCatching { coreControl.close() }
        }
    }

    private fun socksReply(out: OutputStream, code: Int) {
        runCatching {
            out.write(byteArrayOf(5, code.toByte(), 0, 1, 0, 0, 0, 0, 0, 0))
            out.flush()
        }
    }

    /** Reads the request head up to the blank line; null when it is malformed or too long. */
    private fun readHead(input: InputStream): String? {
        val out = StringBuilder()
        while (out.length < HEAD_LIMIT) {
            val b = input.read()
            if (b < 0) return null
            out.append(b.toChar())
            if (out.endsWith("\r\n\r\n")) return out.substring(0, out.length - 4)
        }
        return null
    }

    private fun splitHostPort(authority: String, defaultPort: Int): Pair<String, Int>? {
        val a = authority.trim()
        if (a.isEmpty()) return null
        if (a.startsWith("[")) {
            val host = a.substringAfter('[').substringBefore(']')
            val port = a.substringAfter("]:", "").toIntOrNull() ?: defaultPort
            return host to port
        }
        val colon = a.lastIndexOf(':')
        return if (colon > 0 && a.indexOf(':') == colon) a.substring(0, colon) to (a.substring(colon + 1).toIntOrNull() ?: defaultPort)
        else a to defaultPort
    }

    /** A SOCKS5 CONNECT through the core's local port, with its login when it has one. */
    private fun openThroughCore(session: ActiveProxySession, host: String, port: Int): Socket {
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(LOOPBACK, session.port), 5_000)
            socket.tcpNoDelay = true
            socket.soTimeout = 20_000
            socksHandshake(socket, session, command = 1, host = host, port = port)
                ?: throw IOException("SOCKS5 connect failed")
            socket.soTimeout = 0
            return socket
        } catch (t: Throwable) {
            runCatching { socket.close() }
            throw t
        }
    }

    /**
     * Greets the core's SOCKS5 port (logging in when it needs it) and sends one request.
     * Returns the address the core bound for it, or null when the core refused.
     */
    private fun socksHandshake(socket: Socket, session: ActiveProxySession, command: Int, host: String, port: Int): InetSocketAddress? {
        run {
            val out = socket.getOutputStream()
            val inp = DataInputStream(socket.getInputStream())
            val auth = session.username != null
            out.write(if (auth) byteArrayOf(5, 2, 0, 2) else byteArrayOf(5, 1, 0))
            out.flush()
            if (inp.readUnsignedByte() != 5) throw IOException("Not a SOCKS5 proxy")
            when (inp.readUnsignedByte()) {
                0 -> Unit
                2 -> {
                    val user = session.username.orEmpty().toByteArray()
                    val pass = session.password.orEmpty().toByteArray()
                    out.write(byteArrayOf(1, user.size.toByte()) + user + byteArrayOf(pass.size.toByte()) + pass)
                    out.flush()
                    inp.readUnsignedByte()
                    if (inp.readUnsignedByte() != 0) throw IOException("SOCKS5 login rejected")
                }
                else -> throw IOException("SOCKS5 method rejected")
            }
            val request = if (command == 3) {
                byteArrayOf(5, 3, 0, 1, 0, 0, 0, 0, 0, 0)
            } else {
                val name = host.toByteArray(Charsets.US_ASCII)
                if (name.size > 255) throw IOException("Host name too long")
                byteArrayOf(5, command.toByte(), 0, 3, name.size.toByte()) + name + byteArrayOf((port shr 8).toByte(), port.toByte())
            }
            out.write(request)
            out.flush()
            if (inp.readUnsignedByte() != 5) throw IOException("Bad SOCKS5 reply")
            val reply = inp.readUnsignedByte()
            inp.readUnsignedByte()
            val boundHost: InetAddress? = when (inp.readUnsignedByte()) {
                1 -> InetAddress.getByAddress(ByteArray(4).also { inp.readFully(it) })
                3 -> runCatching { InetAddress.getByName(String(ByteArray(inp.readUnsignedByte()).also { inp.readFully(it) })) }.getOrNull()
                4 -> InetAddress.getByAddress(ByteArray(16).also { inp.readFully(it) })
                else -> null
            }
            val boundPort = inp.readUnsignedShort()
            if (reply != 0) return null
            return InetSocketAddress(boundHost ?: LOOPBACK, boundPort)
        }
    }

    /** Copies both directions until either side closes. */
    private fun relay(client: Socket, clientInput: InputStream, core: Socket) {
        client.soTimeout = 0
        val upstreamDone = pool.submit {
            copy(clientInput, core.getOutputStream())
            runCatching { core.shutdownOutput() }
        }
        try {
            copy(core.getInputStream(), client.getOutputStream())
        } finally {
            runCatching { client.shutdownOutput() }
            runCatching { upstreamDone.get(2, java.util.concurrent.TimeUnit.SECONDS) }
            runCatching { core.close() }
        }
    }

    private fun copy(from: InputStream, to: OutputStream) {
        val buffer = ByteArray(32 * 1024)
        runCatching {
            while (true) {
                val n = from.read(buffer)
                if (n < 0) break
                to.write(buffer, 0, n)
                to.flush()
            }
        }
    }
}
