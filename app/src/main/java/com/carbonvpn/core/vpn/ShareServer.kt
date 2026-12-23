package com.carbonvpn.core.vpn

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketAddress
import java.net.StandardSocketOptions
import java.net.URI
import java.nio.ByteBuffer
import java.nio.channels.DatagramChannel
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** Where shared connections leave: the running core's local SOCKS port and its login. */
data class ShareUpstream(val port: Int, val user: String?, val pass: String?) {
    override fun toString(): String = "ShareUpstream(port=$port, auth=${user != null})"
}

/**
 * The VPN for devices on the phone's hotspot or USB cable, without root.
 *
 * Android never forwards a tethered device's packets into a VpnService, so the device has to hand
 * its connections over. One port speaks everything a device may use: HTTP proxy, SOCKS5 with UDP,
 * and a small website with the setup steps, the automatic proxy file and the Windows switch.
 *
 * A connection is negotiated on a short-lived worker, then both ends move to a few selector
 * threads, so a laptop's hundreds of open connections cost no thread each.
 */
class ShareServer(
    private val port: Int,
    /** Null while the VPN has no way out; devices are refused rather than sent around it. */
    private val upstream: () -> ShareUpstream?,
    /** The phone's own addresses towards tethered devices; no other network is answered. */
    private val ownAddresses: () -> Set<InetAddress>,
    /** What [ShareHelper] signs in with from this phone itself; nothing else on it is answered. */
    private val helperLogin: Pair<String, String>,
    private val log: (String) -> Unit,
) {
    private val loops = List(2) { Loop("carbon-share-$it") }
    private val workers = Executors.newCachedThreadPool { r -> Thread(r, "carbon-share-open").apply { isDaemon = true } }
    private val timer = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "carbon-share-timer").apply { isDaemon = true } }
    private val pending = AtomicInteger()
    private val open = AtomicInteger()
    private var listener: ServerSocketChannel? = null

    private val seen = ConcurrentHashMap<InetAddress, Long>()
    val bytes = AtomicLong()

    /** Devices that used the VPN in the last minute and a half. */
    fun devices(): Int {
        val since = System.currentTimeMillis() - 90_000
        seen.entries.removeAll { it.value < since }
        return seen.size
    }

    fun start() {
        val server = ServerSocketChannel.open()
        try {
            server.setOption(StandardSocketOptions.SO_REUSEADDR, true)
            server.socket().bind(InetSocketAddress(port), 256)
        } catch (e: IOException) {
            runCatching { server.close() }
            stop()
            throw e
        }
        listener = server
        loops.forEach { it.start() }
        Thread({ accept(server) }, "carbon-share-accept").apply { isDaemon = true }.start()
    }

    fun stop() {
        runCatching { listener?.close() }
        listener = null
        loops.forEach { it.close() }
        workers.shutdownNow()
        timer.shutdownNow()
    }

    private fun accept(server: ServerSocketChannel) {
        while (server.isOpen) {
            val client = try { server.accept() } catch (_: IOException) { if (server.isOpen) continue else break }
            val here = (client.socket().localSocketAddress as? InetSocketAddress)?.address
            // Never an open proxy on the mobile network or a public Wi-Fi.
            if (here == null || (here !in ownAddresses() && !here.isLoopbackAddress) || pending.get() >= MAX_PENDING || open.get() >= MAX_OPEN) {
                runCatching { client.close() }
                continue
            }
            pending.incrementAndGet()
            // Closing the channel is the timeout: it ends whatever read or connect is waiting.
            val limit = timer.schedule({ runCatching { client.close() } }, NEGOTIATE_S, TimeUnit.SECONDS)
            workers.execute {
                try {
                    client.setOption(StandardSocketOptions.TCP_NODELAY, true)
                    if (!negotiate(client, here) { limit.cancel(false) }) client.close()
                } catch (_: Exception) {
                    runCatching { client.close() }
                } finally {
                    limit.cancel(false)
                    pending.decrementAndGet()
                }
            }
        }
    }

    /** True once [client] was handed to a loop; false when it is finished with. */
    private fun negotiate(client: SocketChannel, here: InetAddress, handedOver: () -> Unit): Boolean {
        val input = Reader(client)
        if (here.isLoopbackAddress && input.peek() != 5) return false
        return if (input.peek() == 5) socks(client, input, here, handedOver) else http(client, input, here, handedOver)
    }

    private fun used(client: SocketChannel) {
        (client.socket().remoteSocketAddress as? InetSocketAddress)?.address?.takeIf { !it.isLoopbackAddress }?.let { seen[it] = System.currentTimeMillis() }
    }

    // HTTP: the proxy, and the website.

    private fun http(client: SocketChannel, input: Reader, here: InetAddress, handedOver: () -> Unit): Boolean {
        val lines = input.head() ?: return false
        val request = lines.first().split(' ')
        if (request.size != 3) return false
        val (method, target, version) = request
        if (method.equals("CONNECT", true)) {
            val (host, targetPort) = hostPort(target, 443) ?: return false
            val core = try { dial(host, targetPort) } catch (_: Exception) {
                client.sendAll("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                return false
            }
            return tunnel(client, core, input, "HTTP/1.1 200 Connection established\r\n\r\n".toByteArray(), handedOver)
        }
        val headers = lines.drop(1)
        val uri = if (target.startsWith("/")) null else runCatching { URI(target) }.getOrNull() ?: return false
        val host = uri?.host ?: headers.firstOrNull { it.startsWith("host:", true) }?.substring(5)?.trim()?.let { hostPort(it, 80)?.first }.orEmpty()
        // The website: asked for directly, by its own name through the proxy, or at this address.
        if (uri == null || host.equals(ShareSite.CHECK_HOST, true) || host.equals(ShareSite.LOCAL_NAME, true) || host == here.hostAddress) {
            client.sendAll(ShareSite.answer(uri?.rawPath?.ifEmpty { "/" } ?: target, here.hostAddress.orEmpty(), port, viaProxy = uri != null, vpnOn = upstream() != null))
            if (uri != null) used(client)
            return false
        }
        val forwarded = buildString {
            append(method).append(' ').append(uri.rawPath.orEmpty().ifEmpty { "/" })
            uri.rawQuery?.let { append('?').append(it) }
            append(' ').append(version).append("\r\n")
            headers.filterNot { h -> HOP_HEADERS.any { h.startsWith(it, true) } }.forEach { append(it).append("\r\n") }
            // One request a connection: the next may be for another site.
            append("Connection: close\r\n\r\n")
        }
        val core = try { dial(host, if (uri.port > 0) uri.port else 80) } catch (_: Exception) {
            client.sendAll("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
            return false
        }
        core.channel.sendAll(forwarded.toByteArray(Charsets.ISO_8859_1))
        return tunnel(client, core, input, null, handedOver)
    }

    // SOCKS5, no login: the hotspot's own password is the lock.

    private fun socks(client: SocketChannel, input: Reader, here: InetAddress, handedOver: () -> Unit): Boolean {
        input.byte()
        val methods = input.bytes(input.byte())
        if (here.isLoopbackAddress) {
            if (methods.none { it.toInt() == 2 }) { client.sendAll(byteArrayOf(5, -1)); return false }
            client.sendAll(byteArrayOf(5, 2))
            input.byte()
            val user = String(input.bytes(input.byte()))
            val pass = String(input.bytes(input.byte()))
            val known = user == helperLogin.first && pass == helperLogin.second
            client.sendAll(byteArrayOf(1, if (known) 0 else 1))
            if (!known) return false
        } else {
            if (methods.none { it.toInt() == 0 }) { client.sendAll(byteArrayOf(5, -1)); return false }
            client.sendAll(byteArrayOf(5, 0))
        }
        input.byte()
        val command = input.byte()
        input.byte()
        val (host, targetPort) = input.address() ?: run { client.sendAll(socksReply(8)); return false }
        return when (command) {
            1 -> {
                val core = try { dial(host, targetPort) } catch (_: Exception) { client.sendAll(socksReply(5)); return false }
                tunnel(client, core, input, socksReply(0), handedOver)
            }
            3 -> udp(client, here, handedOver)
            else -> { client.sendAll(socksReply(7)); false }
        }
    }

    private fun tunnel(client: SocketChannel, core: Dialled, input: Reader, greeting: ByteArray?, handedOver: () -> Unit): Boolean {
        greeting?.let { client.sendAll(it) }
        used(client)
        // Bytes read past the negotiation belong to the other side already.
        input.rest().takeIf { it.isNotEmpty() }?.let { core.channel.sendAll(it) }
        core.early.takeIf { it.isNotEmpty() }?.let { client.sendAll(it) }
        handedOver()
        next().add(Pipe(client, core.channel))
        return true
    }

    /**
     * SOCKS5 UDP (calls, games, QUIC). The device's packets already carry the header the core's own
     * relay expects, so they pass unchanged. Everything ends with either control connection.
     */
    private fun udp(client: SocketChannel, here: InetAddress, handedOver: () -> Unit): Boolean {
        val up = upstream() ?: run { client.sendAll(socksReply(1)); return false }
        val control = SocketChannel.open()
        var towardsClient: DatagramChannel? = null
        var towardsCore: DatagramChannel? = null
        try {
            val (relay, _) = greet(control, up, 3, "0.0.0.0", 0)
            val local = DatagramChannel.open().also { towardsClient = it }
            local.socket().bind(InetSocketAddress(here, 0))
            val core = DatagramChannel.open().also { towardsCore = it }
            core.connect(if (relay.address.isAnyLocalAddress) InetSocketAddress(LOOPBACK, relay.port) else relay)
            val at = local.socket().localPort
            client.sendAll(byteArrayOf(5, 0, 0, if (here.address.size == 4) 1 else 4) + here.address + byteArrayOf((at shr 8).toByte(), at.toByte()))
            used(client)
            handedOver()
            next().add(UdpRelay(client, control, local, core, (client.socket().remoteSocketAddress as InetSocketAddress).address))
            return true
        } catch (e: Exception) {
            listOf(control, towardsClient, towardsCore).forEach { runCatching { it?.close() } }
            throw e
        }
    }

    // The core's side.

    private class Dialled(val channel: SocketChannel, val early: ByteArray)

    private fun dial(host: String, port: Int): Dialled {
        // The phone's own services are not the device's business.
        val h = host.lowercase().removeSuffix(".")
        if (h == "localhost" || h.startsWith("127.") || h == "::1" || h == "0.0.0.0") throw IOException("loopback")
        val up = upstream() ?: throw IOException("VPN is off")
        val channel = SocketChannel.open()
        try {
            val (_, early) = greet(channel, up, 1, h, port)
            return Dialled(channel, early)
        } catch (e: Exception) {
            runCatching { channel.close() }
            throw e
        }
    }

    private fun greet(channel: SocketChannel, up: ShareUpstream, command: Int, host: String, port: Int): Pair<InetSocketAddress, ByteArray> {
        val limit = timer.schedule({ runCatching { channel.close() } }, DIAL_S, TimeUnit.SECONDS)
        try {
            channel.connect(InetSocketAddress(LOOPBACK, up.port))
            channel.setOption(StandardSocketOptions.TCP_NODELAY, true)
            val input = Reader(channel)
            channel.sendAll(if (up.user != null) byteArrayOf(5, 2, 0, 2) else byteArrayOf(5, 1, 0))
            input.byte()
            when (input.byte()) {
                0 -> Unit
                2 -> {
                    val user = up.user.orEmpty().toByteArray()
                    val pass = up.pass.orEmpty().toByteArray()
                    channel.sendAll(byteArrayOf(1, user.size.toByte()) + user + byteArrayOf(pass.size.toByte()) + pass)
                    input.byte()
                    if (input.byte() != 0) throw IOException("the core refused the login")
                }
                else -> throw IOException("the core wants another login")
            }
            channel.sendAll(byteArrayOf(5, command.toByte(), 0) + socksAddress(host) + byteArrayOf((port shr 8).toByte(), port.toByte()))
            input.byte()
            val result = input.byte()
            input.byte()
            val (boundHost, boundPort) = input.address() ?: throw IOException("bad reply")
            if (result != 0) throw IOException("the core said $result")
            return InetSocketAddress(runCatching { InetAddress.getByName(boundHost) }.getOrDefault(LOOPBACK), boundPort) to input.rest()
        } finally {
            limit.cancel(false)
        }
    }

    /** Address type and address; an IP stays an IP, so the core never looks one up as a name. */
    private fun socksAddress(host: String): ByteArray {
        val v4 = host.split('.').takeIf { it.size == 4 }?.map { it.toIntOrNull() ?: -1 }?.takeIf { p -> p.all { it in 0..255 } }
        if (v4 != null) return byteArrayOf(1) + ByteArray(4) { v4[it].toByte() }
        if (':' in host) return InetAddress.getByName(host).address.let { byteArrayOf(if (it.size == 4) 1 else 4) + it }
        val name = java.net.IDN.toASCII(host).toByteArray(Charsets.US_ASCII)
        if (name.isEmpty() || name.size > 255) throw IOException("bad name")
        return byteArrayOf(3, name.size.toByte()) + name
    }

    // Moving bytes.

    private val turn = AtomicInteger()
    private fun next(): Loop = loops[(turn.getAndIncrement() and 0x7FFFFFFF) % loops.size]

    private interface Job {
        fun register(selector: Selector)
        fun ready(key: SelectionKey)
        fun idleSince(): Long
        fun close()
    }

    private inner class Loop(name: String) : Thread(name) {
        private val selector = Selector.open()
        private val arrivals = ConcurrentLinkedQueue<Job>()
        private val jobs = HashSet<Job>()
        @Volatile private var closed = false

        init { isDaemon = true }

        fun add(job: Job) {
            arrivals.add(job)
            selector.wakeup()
            if (closed) drain()
        }

        fun close() { closed = true; selector.wakeup() }

        private fun drain() { while (true) (arrivals.poll() ?: return).close() }

        override fun run() {
            var swept = System.currentTimeMillis()
            while (!closed) {
                try { selector.select(SWEEP_MS) } catch (_: IOException) { break }
                while (true) {
                    val job = arrivals.poll() ?: break
                    try { job.register(selector); jobs.add(job); open.incrementAndGet() } catch (_: Exception) { job.close() }
                }
                val keys = selector.selectedKeys().iterator()
                while (keys.hasNext()) {
                    val key = keys.next()
                    keys.remove()
                    val job = key.attachment() as Job
                    try { if (key.isValid) job.ready(key) } catch (_: Exception) { end(job) }
                }
                val now = System.currentTimeMillis()
                if (now - swept >= SWEEP_MS) {
                    swept = now
                    jobs.filter { now - it.idleSince() > IDLE_MS }.forEach { end(it) }
                }
            }
            jobs.toList().forEach { end(it) }
            drain()
            runCatching { selector.close() }
        }

        private fun end(job: Job) {
            if (jobs.remove(job)) open.decrementAndGet()
            job.close()
        }
    }

    private inner class Pipe(private val a: SocketChannel, private val b: SocketChannel) : Job {
        private inner class Way(val from: SocketChannel, val to: SocketChannel, size: Int) {
            val buffer: ByteBuffer = ByteBuffer.allocateDirect(size)
            var ended = false
            var shut = false

            fun pump() {
                for (round in 0 until 8) {
                    var moved = 0
                    if (!ended && buffer.hasRemaining()) {
                        val n = from.read(buffer)
                        if (n < 0) ended = true else moved += n
                    }
                    if (buffer.position() > 0) {
                        buffer.flip()
                        val n = to.write(buffer)
                        buffer.compact()
                        moved += n
                        bytes.addAndGet(n.toLong())
                    }
                    if (moved == 0) break
                    last = System.currentTimeMillis()
                }
                if (ended && !shut && buffer.position() == 0) { shut = true; to.socket().shutdownOutput() }
            }
        }

        private val up = Way(a, b, 16 * 1024)
        private val down = Way(b, a, 48 * 1024)
        private lateinit var keyA: SelectionKey
        private lateinit var keyB: SelectionKey
        private var last = System.currentTimeMillis()

        override fun register(selector: Selector) {
            a.configureBlocking(false)
            b.configureBlocking(false)
            keyA = a.register(selector, SelectionKey.OP_READ, this)
            keyB = b.register(selector, SelectionKey.OP_READ, this)
        }

        override fun ready(key: SelectionKey) {
            up.pump()
            down.pump()
            if (up.shut && down.shut) throw IOException("done")
            keyA.interestOps(ops(read = up, write = down))
            keyB.interestOps(ops(read = down, write = up))
        }

        private fun ops(read: Way, write: Way): Int =
            (if (!read.ended && read.buffer.hasRemaining()) SelectionKey.OP_READ else 0) or
                (if (write.buffer.position() > 0) SelectionKey.OP_WRITE else 0)

        // One finished direction is usually a closed app: give the other two minutes, not hours.
        override fun idleSince(): Long = if (up.shut || down.shut) last - IDLE_MS + 120_000 else last
        override fun close() { runCatching { a.close() }; runCatching { b.close() } }
    }

    private inner class UdpRelay(
        private val client: SocketChannel,
        private val control: SocketChannel,
        private val local: DatagramChannel,
        private val core: DatagramChannel,
        private val device: InetAddress,
    ) : Job {
        private val packet = ByteBuffer.allocateDirect(65_535)
        private var app: SocketAddress? = null
        private var last = System.currentTimeMillis()

        override fun register(selector: Selector) {
            listOf(client, control, local, core).forEach { ch ->
                ch.configureBlocking(false)
                ch.register(selector, SelectionKey.OP_READ, this)
            }
        }

        override fun ready(key: SelectionKey) {
            when (key.channel()) {
                local -> while (true) {
                    packet.clear()
                    val from = local.receive(packet) ?: break
                    // Only the device that asked may use it.
                    if ((from as InetSocketAddress).address != device) continue
                    app = from
                    packet.flip()
                    bytes.addAndGet(packet.remaining().toLong())
                    runCatching { core.write(packet) }
                    last = System.currentTimeMillis()
                }
                core -> while (true) {
                    packet.clear()
                    val n = runCatching { core.read(packet) }.getOrDefault(0)
                    if (n <= 0) break
                    packet.flip()
                    bytes.addAndGet(n.toLong())
                    app?.let { to -> runCatching { local.send(packet, to) } }
                    last = System.currentTimeMillis()
                }
                else -> {
                    packet.clear()
                    if ((key.channel() as SocketChannel).read(packet) < 0) throw IOException("done")
                }
            }
        }

        override fun idleSince(): Long = last
        override fun close() { listOf(client, control, local, core).forEach { ch -> runCatching { ch.close() } } }
    }

    /** Blocking reads for the negotiation, keeping what was read too far. */
    private class Reader(private val channel: SocketChannel) {
        private val buffer: ByteBuffer = ByteBuffer.allocate(8 * 1024).apply { flip() }

        private fun fill() {
            if (buffer.hasRemaining()) return
            buffer.clear()
            val n = channel.read(buffer)
            buffer.flip()
            if (n <= 0) throw IOException("closed")
        }

        fun peek(): Int { fill(); return buffer.get(buffer.position()).toInt() and 0xFF }
        fun byte(): Int { fill(); return buffer.get().toInt() and 0xFF }
        fun bytes(n: Int): ByteArray = ByteArray(n) { byte().toByte() }
        fun rest(): ByteArray = ByteArray(buffer.remaining()).also { buffer.get(it) }

        /** The request line and headers, or null when they are not sane. */
        fun head(): List<String>? {
            val out = StringBuilder()
            while (out.length < HEAD_LIMIT) {
                out.append(byte().toChar())
                if (out.endsWith("\r\n\r\n")) return out.substring(0, out.length - 4).split("\r\n")
            }
            return null
        }

        fun address(): Pair<String, Int>? {
            val host = when (byte()) {
                1 -> InetAddress.getByAddress(bytes(4)).hostAddress
                3 -> String(bytes(byte()), Charsets.US_ASCII)
                4 -> InetAddress.getByAddress(bytes(16)).hostAddress
                else -> return null
            }
            return host.orEmpty() to ((byte() shl 8) or byte())
        }
    }

    private companion object {
        const val MAX_PENDING = 400
        const val MAX_OPEN = 1_500
        const val NEGOTIATE_S = 40L
        const val DIAL_S = 25L
        const val SWEEP_MS = 15_000L
        const val IDLE_MS = 35 * 60_000L
        const val HEAD_LIMIT = 64 * 1024
        val HOP_HEADERS = listOf("proxy-connection:", "proxy-authorization:", "connection:", "keep-alive:")
        val LOOPBACK: InetAddress = InetAddress.getByAddress("localhost", byteArrayOf(127, 0, 0, 1))

        fun SocketChannel.sendAll(data: ByteArray) {
            val b = ByteBuffer.wrap(data)
            while (b.hasRemaining()) write(b)
        }

        fun socksReply(code: Int) = byteArrayOf(5, code.toByte(), 0, 1, 0, 0, 0, 0, 0, 0)

        fun hostPort(authority: String, default: Int): Pair<String, Int>? {
            val a = authority.trim()
            if (a.startsWith("[")) return a.substringAfter('[').substringBefore(']') to (a.substringAfter("]:", "").toIntOrNull() ?: default)
            if (a.count { it == ':' } > 1) return a to default
            val host = a.substringBefore(':')
            return if (host.isEmpty()) null else host to (a.substringAfter(':', "").toIntOrNull() ?: default)
        }
    }
}
