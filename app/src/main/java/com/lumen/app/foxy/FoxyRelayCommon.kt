package com.lumen.app.foxy

import android.os.Build
import com.lumen.core.config.builder.FoxyTunnelConfig
import com.lumen.core.vpn.VpnLogBus
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/** Raised when a tunnel edge rejects a CONNECT stream (e.g., 401/407 JWT expiry or HTTP 5xx). */
internal class FoxyRelayRejectedException(
    val statusCode: Int,
    protocol: String
) : IOException("$protocol CONNECT rejected with status=$statusCode")

/** Bidirectional multiplexed stream handle consumed by [FoxySocksLoopbackRelay]. */
internal interface FoxyRelayStream {
    fun read(buf: ByteArray): Int
    fun write(buf: ByteArray, len: Int)
    fun sendEof()
    fun reset()
    fun close()
}

/** Contract shared by HTTP/2 and HTTP/3 CONNECT loopback relays managed by [FoxyManager]. */
internal interface FoxyConnectRelay {
    val isRunning: Boolean
    val localPort: Int
    fun start(config: FoxyTunnelConfig): Int
    fun updateJwt(newJwt: String)
    fun stop()
}

/**
 * Reusable SOCKS5 loopback front-end (`127.0.0.1:ephemeral`) shared by HTTP/2 and HTTP/3
 * CONNECT relays so accept/SOCKS5/bidirectional-pump/thread-pool lifecycle lives in one place.
 */
internal class FoxySocksLoopbackRelay(
    private val logTag: String,
    private val protocolLabel: String,
    private val threadPrefix: String,
    private val openStream: (authority: String) -> FoxyRelayStream,
    private val onStopped: () -> Unit = {}
) {
    private val running = AtomicBoolean(false)
    private val workerSeq = AtomicInteger(0)
    private val executorRef = AtomicReference<ExecutorService?>(null)

    @Volatile
    private var serverSocket: ServerSocket? = null

    val isRunning: Boolean
        get() = running.get()

    val localPort: Int
        get() = serverSocket?.localPort ?: 0

    fun submit(task: Runnable) {
        val pool = executorRef.get()
            ?: throw IOException("$protocolLabel relay executor is not active")
        pool.submit(task)
    }

    fun start(preWarmSession: () -> Unit): Int {
        stop()
        val pool = ThreadPoolExecutor(
            8,
            256,
            30L,
            TimeUnit.SECONDS,
            SynchronousQueue(),
            ThreadFactory { r ->
                Thread(r, "$threadPrefix-${workerSeq.incrementAndGet()}").apply { isDaemon = true }
            }
        ).apply {
            allowCoreThreadTimeOut(true)
        }
        executorRef.set(pool)

        val ipv4Loopback = InetAddress.getByAddress("127.0.0.1", byteArrayOf(127, 0, 0, 1))
        val server = ServerSocket(0, 64, ipv4Loopback)
        serverSocket = server
        running.set(true)

        try {
            preWarmSession()
        } catch (t: Throwable) {
            stop()
            throw t
        }

        pool.submit { acceptLoop(server) }
        VpnLogBus.info(
            logTag,
            "Local $protocolLabel SOCKS5 relay listening on ${server.inetAddress.hostAddress}:${server.localPort}"
        )
        return server.localPort
    }

    fun stop() {
        val wasRunning = running.getAndSet(false)
        val closingPort = serverSocket?.localPort
        if (wasRunning && closingPort != null) {
            val caller = Throwable().stackTrace.getOrNull(2)?.let {
                "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}"
            } ?: "unknown"
            VpnLogBus.info(logTag, "Stopping local $protocolLabel SOCKS5 relay on 127.0.0.1:$closingPort ($caller)")
        }
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { onStopped() }
        executorRef.getAndSet(null)?.let { pool ->
            runCatching { pool.shutdownNow() }
        }
    }

    private fun acceptLoop(server: ServerSocket) {
        try {
            while (running.get() && !server.isClosed) {
                val client = try {
                    server.accept()
                } catch (_: IOException) {
                    if (!running.get() || server.isClosed) break
                    continue
                }
                val pool = executorRef.get()
                if (pool == null || pool.isShutdown) {
                    runCatching { client.close() }
                    break
                }
                runCatching {
                    pool.submit { handleSocksClient(client) }
                }.onFailure {
                    runCatching { client.close() }
                }
            }
        } catch (t: Throwable) {
            if (running.get()) {
                VpnLogBus.warning(logTag, "$protocolLabel relay accept loop ended unexpectedly: ${t.message}")
            }
        }
    }

    private fun handleSocksClient(sock: Socket) {
        try {
            sock.tcpNoDelay = true
            runCatching {
                sock.receiveBufferSize = 262_144
                sock.sendBufferSize = 262_144
            }
            sock.soTimeout = 15_000
            val input = BufferedInputStream(sock.getInputStream(), 32_768)
            val output = sock.getOutputStream()

            val ver = input.read()
            if (ver != 0x05) {
                sock.close()
                return
            }
            val nMethods = input.read()
            if (nMethods <= 0) {
                sock.close()
                return
            }
            val methods = ByteArray(nMethods)
            FoxyTlsSupport.readFully(input, methods)
            output.write(byteArrayOf(0x05, 0x00))
            output.flush()

            val reqHeader = ByteArray(4)
            FoxyTlsSupport.readFully(input, reqHeader)
            val cmd = reqHeader[1].toInt() and 0xFF
            val atyp = reqHeader[3].toInt() and 0xFF
            if (cmd != 0x01) {
                output.write(byteArrayOf(0x05, 0x07, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                sock.close()
                return
            }

            val targetHost = when (atyp) {
                0x01 -> {
                    val addr = ByteArray(4)
                    FoxyTlsSupport.readFully(input, addr)
                    InetAddress.getByAddress(addr).hostAddress ?: ""
                }
                0x03 -> {
                    val len = input.read()
                    if (len <= 0) throw EOFException()
                    val domain = ByteArray(len)
                    FoxyTlsSupport.readFully(input, domain)
                    String(domain, Charsets.UTF_8)
                }
                0x04 -> {
                    val addr = ByteArray(16)
                    FoxyTlsSupport.readFully(input, addr)
                    val ip = InetAddress.getByAddress(addr).hostAddress ?: ""
                    if (ip.contains(':')) "[$ip]" else ip
                }
                else -> throw IOException("Unsupported SOCKS5 ATYP $atyp")
            }
            val portBytes = ByteArray(2)
            FoxyTlsSupport.readFully(input, portBytes)
            val targetPort = ((portBytes[0].toInt() and 0xFF) shl 8) or (portBytes[1].toInt() and 0xFF)
            val authority = "$targetHost:$targetPort"

            sock.soTimeout = 0
            val stream = try {
                openStream(authority)
            } catch (e: Exception) {
                VpnLogBus.warning(logTag, "$protocolLabel CONNECT $authority failed: ${e.message}")
                output.write(byteArrayOf(0x05, 0x05, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                output.flush()
                sock.close()
                return
            }

            output.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            output.flush()

            val pool = executorRef.get() ?: run {
                stream.close()
                sock.close()
                return
            }
            val readerTask = pool.submit {
                try {
                    val buf = ByteArray(32_768)
                    while (true) {
                        val read = stream.read(buf)
                        if (read < 0) break
                        output.write(buf, 0, read)
                        output.flush()
                    }
                } catch (_: IOException) {
                } finally {
                    runCatching { sock.shutdownOutput() }
                }
            }

            var uploadAborted = false
            try {
                val buf = ByteArray(32_768)
                while (true) {
                    val read = input.read(buf)
                    if (read < 0) {
                        stream.sendEof()
                        break
                    }
                    stream.write(buf, read)
                }
            } catch (_: IOException) {
                uploadAborted = true
                stream.reset()
            } finally {
                if (uploadAborted) {
                    runCatching { readerTask.get(2, TimeUnit.SECONDS) }
                } else {
                    // Preserve half-closed TCP downloads until the server finishes or resets.
                    runCatching { readerTask.get() }
                }
                stream.close()
                runCatching { sock.close() }
            }
        } catch (_: Exception) {
            runCatching { sock.close() }
        }
    }
}

/** Shared network resolution, Android API-safe ALPN, RFC 6125 SAN checking, and HPACK/QPACK Huffman utilities. */
internal object FoxyTlsSupport {

    fun resolveCandidates(
        cfg: FoxyTunnelConfig,
        hostResolver: (String) -> List<InetAddress>
    ): List<InetAddress> {
        val targetHost = cfg.effectiveServerHost
        val resolved = runCatching { hostResolver(targetHost) }.getOrNull().orEmpty()
        if (resolved.isEmpty()) {
            throw IOException("Unable to resolve Mozilla edge host $targetHost")
        }
        val v4 = resolved.filterIsInstance<Inet4Address>()
        val v6 = resolved.filterIsInstance<Inet6Address>()
        return when (cfg.ipMode.uppercase(Locale.US)) {
            "IPV4_ONLY" -> v4.ifEmpty { resolved }
            "IPV6_ONLY" -> v6.ifEmpty { resolved }
            "PREFER_IPV4" -> v4 + v6
            else -> v4 + v6
        }.ifEmpty { resolved }.distinctBy { it.hostAddress }.take(4)
    }

    /** Configures TLS ALPN across API 26–28 (Conscrypt reflection) and API 29+ (`SSLParameters`). */
    fun applyAlpnProtocols(ssl: SSLSocket, protocols: Array<String>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val params = ssl.sslParameters
            params.applicationProtocols = protocols
            ssl.sslParameters = params
            return
        }
        val viaParams = runCatching {
            val params = ssl.sslParameters
            val m = javax.net.ssl.SSLParameters::class.java.getMethod(
                "setApplicationProtocols",
                Array<String>::class.java
            )
            m.invoke(params, protocols as Any)
            ssl.sslParameters = params
            true
        }.getOrDefault(false)
        if (viaParams) return
        val wire = encodeAlpnProtocolList(protocols)
        val applied = runCatching {
            val m = ssl.javaClass.getMethod("setApplicationProtocols", Array<String>::class.java)
            m.invoke(ssl, protocols as Any)
            true
        }.getOrDefault(false)
        if (!applied) {
            runCatching {
                val m = ssl.javaClass.getMethod("setAlpnProtocols", ByteArray::class.java)
                m.invoke(ssl, wire)
            }
        }
    }

    /** Reads negotiated ALPN protocol across API 26–28 and API 29+. */
    fun readAlpnProtocol(ssl: SSLSocket): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return runCatching { ssl.applicationProtocol }.getOrNull().orEmpty()
        }
        val byString = runCatching {
            val m = SSLSocket::class.java.getMethod("getApplicationProtocol")
            m.invoke(ssl) as? String
        }.getOrNull()
        if (!byString.isNullOrEmpty()) return byString
        return runCatching {
            val m = ssl.javaClass.getMethod("getAlpnSelectedProtocol")
            val raw = m.invoke(ssl) as? ByteArray ?: return@runCatching ""
            String(raw, Charsets.UTF_8)
        }.getOrDefault("")
    }

    private fun encodeAlpnProtocolList(protocols: Array<String>): ByteArray {
        val out = ByteArrayOutputStream()
        for (proto in protocols) {
            val bytes = proto.toByteArray(Charsets.US_ASCII)
            if (bytes.isEmpty() || bytes.size > 255) continue
            out.write(bytes.size)
            out.write(bytes)
        }
        return out.toByteArray()
    }

    fun readFully(input: InputStream, dest: ByteArray, offset: Int = 0, len: Int = dest.size) {
        var off = offset
        val end = offset + len
        while (off < end) {
            val n = input.read(dest, off, end - off)
            if (n < 0) throw EOFException()
            off += n
        }
    }

    /**
     * System-backed [X509TrustManager] with strict RFC 6125 SubjectAlternativeName hostname verification
     * that avoids `javax.naming` (unavailable on Android runtime).
     */
    fun createHostnameVerifyingTrustManager(expectedHostname: String): X509TrustManager {
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(null as KeyStore?)
        }
        val delegate = tmf.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
            ?: throw IOException("No platform X509TrustManager available")
        val targetHost = expectedHostname.trim().lowercase(Locale.US)
            .removePrefix("[").removeSuffix("]")
        return object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                delegate.checkClientTrusted(chain, authType)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                delegate.checkServerTrusted(chain, authType)
                val leaf = chain?.firstOrNull()
                    ?: throw CertificateException("Empty peer certificate chain")
                if (!verifyCertificateHostname(targetHost, leaf)) {
                    throw CertificateException("Certificate does not match host '$targetHost'")
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = delegate.acceptedIssuers
        }
    }

    internal fun verifyCertificateHostname(expectedHost: String, cert: X509Certificate): Boolean {
        val host = expectedHost.trim().lowercase(Locale.US).removePrefix("[").removeSuffix("]")
        if (host.isEmpty()) return false
        val isIpLiteral = isLikelyIpLiteral(host)
        val sans = runCatching { cert.subjectAlternativeNames }.getOrNull().orEmpty()
        for (san in sans) {
            if (san.size < 2) continue
            val type = (san[0] as? Number)?.toInt() ?: continue
            val value = san[1]?.toString()?.trim()?.lowercase(Locale.US) ?: continue
            if (isIpLiteral && type == 7) {
                val expectedNorm = runCatching { InetAddress.getByName(host).hostAddress }.getOrNull() ?: host
                val sanNorm = runCatching { InetAddress.getByName(value).hostAddress }.getOrNull() ?: value
                if (expectedNorm.equals(sanNorm, ignoreCase = true)) return true
            } else if (!isIpLiteral && type == 2 && matchDnsPattern(host, value)) {
                return true
            }
        }
        return false
    }

    private fun isLikelyIpLiteral(value: String): Boolean {
        if (value.contains(':')) return true
        val parts = value.split('.')
        return parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }
    }

    internal fun matchDnsPattern(hostname: String, patternRaw: String): Boolean {
        val host = hostname.trimEnd('.').lowercase(Locale.US)
        val pattern = patternRaw.trimEnd('.').lowercase(Locale.US)
        if (host.isEmpty() || pattern.isEmpty()) return false
        if (host == pattern) return true
        if (!pattern.startsWith("*.")) return false
        // RFC 6125: wildcard covers a single leftmost label only, never bare suffix without a dot
        val suffix = pattern.substring(1) // ".example.com"
        if (suffix.length <= 1 || suffix.indexOf('.', 1) < 0) return false
        if (!host.endsWith(suffix) || host.length <= suffix.length) return false
        val prefix = host.substring(0, host.length - suffix.length)
        return prefix.isNotEmpty() && '.' !in prefix
    }

    /** Fast RFC 7541 Appendix B decoder for 3-digit HTTP status codes ('0'..'9') shared by HPACK/QPACK. */
    fun decodeHuffmanDigits(bytes: ByteArray): String {
        var bitBuffer = 0L
        var bitCount = 0
        val out = StringBuilder(4)
        for (rawByte in bytes) {
            bitBuffer = (bitBuffer shl 8) or (rawByte.toLong() and 0xFF)
            bitCount += 8
            while (bitCount >= 5) {
                val top5 = ((bitBuffer ushr (bitCount - 5)) and 0x1F).toInt()
                when (top5) {
                    0x00 -> {
                        out.append('0')
                        bitCount -= 5
                    }
                    0x01 -> {
                        out.append('1')
                        bitCount -= 5
                    }
                    0x02 -> {
                        out.append('2')
                        bitCount -= 5
                    }
                    else -> {
                        if (bitCount < 6) break
                        val top6 = ((bitBuffer ushr (bitCount - 6)) and 0x3F).toInt()
                        if (top6 in 0x18..0x1E) {
                            out.append(('3'.code + (top6 - 0x18)).toChar())
                            bitCount -= 6
                        } else {
                            // Non-digit Huffman code (e.g., EOS padding)
                            return out.toString()
                        }
                    }
                }
            }
        }
        return out.toString()
    }
}
