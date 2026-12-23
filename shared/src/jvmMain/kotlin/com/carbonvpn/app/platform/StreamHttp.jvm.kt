package com.carbonvpn.app.platform

import com.carbonvpn.app.domain.config.LocalProxyAuth
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI

/** Plain sockets, so an address on the home network without TLS (Ollama, LM Studio) works on Android too. */
internal actual suspend fun httpStream(
    method: String,
    url: String,
    headers: Map<String, String>,
    body: String?,
    socksPort: Int?,
    connectTimeoutMs: Int,
    readTimeoutMs: Int,
    onLine: (String) -> Unit,
): HttpTextResponse = withContext(Dispatchers.IO) {
    val uri = URI(url)
    val https = uri.scheme.equals("https", ignoreCase = true)
    if (!https && !uri.scheme.equals("http", ignoreCase = true)) throw IOException("unsupported address $url")
    val host = uri.host?.removePrefix("[")?.removeSuffix("]") ?: throw IOException("no host in $url")
    val port = if (uri.port > 0) uri.port else if (https) 443 else 80
    val target = (uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/") + (uri.rawQuery?.let { "?$it" } ?: "")
    val shownHost = (if (host.contains(':')) "[$host]" else host) + if (uri.port > 0) ":$port" else ""
    val payload = body?.encodeToByteArray()

    val raw = Socket()
    // A blocked read ends only when its socket is closed.
    val onCancel = launch(start = CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { runCatching { raw.close() } } }
    try {
        raw.tcpNoDelay = true
        raw.soTimeout = readTimeoutMs
        if (socksPort != null) {
            raw.connect(InetSocketAddress("127.0.0.1", socksPort), connectTimeoutMs)
            socks5Handshake(raw, host, port, LocalProxyAuth.current)
        } else {
            raw.connect(InetSocketAddress(host, port), connectTimeoutMs)
        }
        val socket: Socket = if (https) tlsOver(raw, host, port, readTimeoutMs) else raw
        socket.getOutputStream().apply {
            val head = buildString {
                append("$method $target HTTP/1.1\r\nHost: $shownHost\r\n")
                headers.forEach { (key, value) -> append("$key: $value\r\n") }
                append("Accept-Encoding: identity\r\n")
                if (payload != null) append("Content-Length: ${payload.size}\r\n")
                append("Connection: close\r\n\r\n")
            }
            write(head.encodeToByteArray() + (payload ?: ByteArray(0)))
            flush()
        }

        val input = BufferedInputStream(socket.getInputStream())
        var code: Int
        val answer = LinkedHashMap<String, String>()
        do {
            val status = readHttpLine(input) ?: throw EOFException("the server sent no response")
            code = status.split(' ').getOrNull(1)?.toIntOrNull() ?: throw IOException("bad status line")
            answer.clear()
            while (true) {
                val line = readHttpLine(input) ?: throw EOFException("the response headers were cut short")
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) answer[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
            }
        } while (code in 100..199)

        val streamed = code in 200..299 && answer["content-type"].orEmpty().contains("event-stream", ignoreCase = true)
        if (!streamed) return@withContext HttpTextResponse(code, readHttpBody(input, answer).decodeToString(), answer)

        val lines: InputStream =
            if (answer["transfer-encoding"].orEmpty().contains("chunked", ignoreCase = true)) BufferedInputStream(Chunks(input)) else input
        while (true) onLine(readHttpLine(lines) ?: break)
        HttpTextResponse(code, "", answer)
    } catch (e: IOException) {
        currentCoroutineContext().ensureActive()
        throw e
    } finally {
        onCancel.cancel()
        runCatching { raw.close() }
    }
}

/** The body of a chunked answer, without waiting for a chunk to be complete. */
private class Chunks(private val inp: InputStream) : InputStream() {
    private var left = 0L
    private var started = false
    private var done = false

    private fun next(): Boolean {
        if (done) return false
        if (left > 0) return true
        if (started) readHttpLine(inp)
        started = true
        val size = readHttpLine(inp) ?: throw EOFException("the answer was cut short")
        left = size.substringBefore(';').trim().toLongOrNull(16) ?: throw IOException("bad chunk size")
        if (left == 0L) done = true
        return !done
    }

    override fun read(): Int {
        if (!next()) return -1
        val b = inp.read()
        if (b < 0) throw EOFException("the answer was cut short")
        left--
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (!next()) return -1
        val n = inp.read(b, off, minOf(len.toLong(), left).toInt())
        if (n < 0) throw EOFException("the answer was cut short")
        left -= n
        return n
    }

    override fun available(): Int = minOf(inp.available().toLong(), left).toInt()
}
