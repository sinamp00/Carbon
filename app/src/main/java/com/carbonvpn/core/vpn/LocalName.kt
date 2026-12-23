package com.carbonvpn.core.vpn

import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface

/**
 * Answers "carbon.local" with the phone's address on each tethered link (multicast DNS, which
 * iPhone, Mac, Windows and newer Android ask by themselves). Android picks new hotspot addresses
 * now and then; a device set up by this name keeps working.
 */
class LocalName(private val name: String) {
    private class Link(val address: Inet4Address, val socket: MulticastSocket)
    private val links = HashMap<String, Link>()

    @Synchronized
    fun update(interfaces: Map<String, Inet4Address>) {
        (links.keys.toList()).filter { interfaces[it] != links[it]?.address }.forEach { links.remove(it)?.socket?.close() }
        for ((iface, address) in interfaces) if (iface !in links) runCatching {
            val nif = NetworkInterface.getByName(iface) ?: return@runCatching
            val socket = MulticastSocket(null)
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(PORT))
            socket.networkInterface = nif
            socket.timeToLive = 255
            socket.joinGroup(InetSocketAddress(GROUP, PORT), nif)
            links[iface] = Link(address, socket)
            Thread({ serve(socket, address, nif) }, "carbon-share-name").apply { isDaemon = true }.start()
        }
    }

    fun stop() = update(emptyMap())

    private fun serve(socket: MulticastSocket, address: Inet4Address, nif: NetworkInterface) {
        val subnet = nif.interfaceAddresses.firstOrNull { it.address == address }?.networkPrefixLength?.toInt() ?: 24
        val question = name.split('.').fold(ByteArray(0)) { out, l -> out + l.length.toByte() + l.toByteArray() } + 0
        val buffer = ByteArray(1500)
        while (!socket.isClosed) runCatching {
            val packet = DatagramPacket(buffer, buffer.size)
            socket.receive(packet)
            val from = packet.address as? Inet4Address ?: return@runCatching
            // Port 5353 hears every link; answer only this one's devices.
            if (from == address || !sameNet(from, address, subnet)) return@runCatching
            if (packet.length < 12 + question.size + 4 || buffer[2].toInt() and 0x80 != 0) return@runCatching
            if (!asks(buffer, packet.length, question)) return@runCatching
            val unicast = packet.port != PORT // a plain resolver that expects its own id and question back
            val answer = question + byteArrayOf(0, 1, if (unicast) 0 else 0x80.toByte(), 1, 0, 0, 0, 60, 0, 4) + address.address
            val reply = (if (unicast) byteArrayOf(buffer[0], buffer[1]) else byteArrayOf(0, 0)) +
                byteArrayOf(0x84.toByte(), 0, 0, if (unicast) 1 else 0, 0, 1, 0, 0, 0, 0) +
                (if (unicast) question + byteArrayOf(0, 1, 0, 1) else ByteArray(0)) + answer
            val to = if (unicast) packet.socketAddress else InetSocketAddress(GROUP, PORT)
            socket.send(DatagramPacket(reply, reply.size, to))
        }
    }

    /** Whether one of the questions is for this name's address (type A or any). */
    private fun asks(b: ByteArray, length: Int, question: ByteArray): Boolean {
        var at = 12
        repeat((b[4].toInt() and 0xFF shl 8) or (b[5].toInt() and 0xFF)) {
            val start = at
            while (at < length && b[at].toInt() != 0) {
                if (b[at].toInt() and 0xC0 == 0xC0) { at++; break }
                at += (b[at].toInt() and 0xFF) + 1
            }
            at++
            if (at + 4 > length) return false
            val type = b[at + 1].toInt() and 0xFF
            if ((type == 1 || type == 255) && at - start == question.size &&
                question.indices.all { i -> b[start + i].toInt().toChar().lowercaseChar() == question[i].toInt().toChar() }) return true
            at += 4
        }
        return false
    }

    private fun sameNet(a: InetAddress, b: InetAddress, prefix: Int): Boolean {
        fun bits(x: InetAddress) = x.address.fold(0L) { v, byte -> (v shl 8) or (byte.toLong() and 0xFF) }
        val shift = 32 - prefix
        return bits(a) shr shift == bits(b) shr shift
    }

    private companion object {
        const val PORT = 5353
        val GROUP: InetAddress = InetAddress.getByName("224.0.0.251")
    }
}
