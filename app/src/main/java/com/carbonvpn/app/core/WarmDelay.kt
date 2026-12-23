package com.carbonvpn.app.core

import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket

/**
 * The delay of one request on a connection that is already open through a local SOCKS5 port:
 * one request warms the path (tunnel stream, remote TCP), then the best of two timed requests on
 * the same keep-alive connection is the answer. This is the round trip a user feels, not the
 * handshakes of a fresh connection, which Xray's own delay test adds on top (two to three times
 * the real figure on a far tunnel).
 */
object WarmDelay {
    private const val TIMEOUT_MS = 5_000

    fun measure(socksPort: Int, url: String, user: String? = null, pass: String? = null): Long = runCatching {
        val host = url.substringAfter("://").substringBefore('/').substringBefore(':')
        val path = "/" + url.substringAfter("://").substringAfter('/', "")
        if (host.isBlank()) return -1L
        Socket().use { s ->
            s.soTimeout = TIMEOUT_MS
            s.tcpNoDelay = true
            s.connect(InetSocketAddress("127.0.0.1", socksPort), TIMEOUT_MS)
            val out = s.getOutputStream()
            val inp = s.getInputStream()
            // SOCKS5 (with the app's own login when its port has one), CONNECT host:80 by name.
            val auth = !user.isNullOrEmpty()
            out.write(if (auth) byteArrayOf(5, 2, 0, 2) else byteArrayOf(5, 1, 0)); out.flush()
            when (inp.readN(2)[1].toInt()) {
                0 -> Unit
                2 -> {
                    val u = user.orEmpty().toByteArray(); val p = pass.orEmpty().toByteArray()
                    out.write(byteArrayOf(1, u.size.toByte()) + u + byteArrayOf(p.size.toByte()) + p); out.flush()
                    if (inp.readN(2)[1].toInt() != 0) return -1L
                }
                else -> return -1L
            }
            val name = host.toByteArray()
            out.write(byteArrayOf(5, 1, 0, 3, name.size.toByte()) + name + byteArrayOf(0, 80)); out.flush()
            val head = inp.readN(4)
            if (head[1].toInt() != 0) return -1L
            when (head[3].toInt()) {
                1 -> inp.readN(4 + 2)
                4 -> inp.readN(16 + 2)
                3 -> inp.readN((inp.read() and 0xff) + 2)
            }
            val request = "GET $path HTTP/1.1\r\nHost: $host\r\nUser-Agent: Carbon\r\nConnection: keep-alive\r\n\r\n".toByteArray()
            fun once(): Long {
                val t0 = System.nanoTime()
                out.write(request); out.flush()
                if (!inp.readResponse()) return -1L
                return (System.nanoTime() - t0) / 1_000_000L
            }
            if (once() < 0) return -1L
            listOf(once(), once()).filter { it > 0 }.minOrNull() ?: -1L
        }
    }.onFailure { android.util.Log.w("WarmDelay", "port $socksPort $url: $it") }
        .getOrDefault(-1L).also { android.util.Log.i("WarmDelay", "port $socksPort auth=${!user.isNullOrEmpty()} $url -> $it ms") }

    private fun InputStream.readN(n: Int): ByteArray {
        val b = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = read(b, off, n - off)
            if (r < 0) throw java.io.EOFException()
            off += r
        }
        return b
    }

    /** Reads one HTTP/1.1 response (headers and a Content-Length body); true on a 2xx/3xx. */
    private fun InputStream.readResponse(): Boolean {
        val sb = StringBuilder()
        while (!sb.endsWith("\r\n\r\n")) {
            val c = read()
            if (c < 0) return false
            sb.append(c.toChar())
            if (sb.length > 16_384) return false
        }
        val status = sb.toString().substringAfter(' ').take(3).toIntOrNull() ?: return false
        val length = Regex("(?im)^content-length:\\s*(\\d+)").find(sb)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        if (length > 0) readN(minOf(length, 65_536))
        return status in 200..399
    }
}
