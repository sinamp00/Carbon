package com.lumen.app.foxy

import com.lumen.core.config.builder.FoxyTunnelConfig
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.security.KeyStore
import java.util.concurrent.Callable
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLServerSocketFactory
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class FoxyHttp2RelayTest {

    private lateinit var serverSslFactory: SSLServerSocketFactory
    private lateinit var clientSslFactory: SSLSocketFactory
    private var keystoreFile: File? = null
    private val cleanupSockets = CopyOnWriteArrayList<SSLServerSocket>()

    @Before
    fun setUpTls() {
        val ksFile = Files.createTempFile("foxy-h2-test", ".p12").toFile().apply { delete() }
        keystoreFile = ksFile
        val isWindows = System.getProperty("os.name").orEmpty().lowercase().contains("win")
        val keytool = File(
            System.getProperty("java.home"),
            "bin" + File.separator + if (isWindows) "keytool.exe" else "keytool"
        ).absolutePath
        val proc = ProcessBuilder(
            keytool,
            "-genkeypair",
            "-alias", "h2test",
            "-keyalg", "EC",
            "-groupname", "secp256r1",
            "-dname", "CN=proxy.example.test",
            "-ext", "san=dns:proxy.example.test,ip:127.0.0.1",
            "-storetype", "PKCS12",
            "-keystore", ksFile.absolutePath,
            "-storepass", "changeit",
            "-keypass", "changeit",
            "-validity", "2"
        ).redirectErrorStream(true).start()
        val output = proc.inputStream.bufferedReader().readText()
        assertEquals("keytool failed: $output", 0, proc.waitFor())

        val ks = KeyStore.getInstance("PKCS12").apply {
            ksFile.inputStream().use { load(it, "changeit".toCharArray()) }
        }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(ks, "changeit".toCharArray())
        }
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(ks)
        }
        val serverCtx = SSLContext.getInstance("TLSv1.3").apply { init(kmf.keyManagers, null, null) }
        val clientCtx = SSLContext.getInstance("TLSv1.3").apply { init(null, tmf.trustManagers, null) }
        serverSslFactory = serverCtx.serverSocketFactory
        clientSslFactory = clientCtx.socketFactory
    }

    @After
    fun tearDown() {
        cleanupSockets.forEach { runCatching { it.close() } }
        cleanupSockets.clear()
        keystoreFile?.delete()
    }

    @Test
    fun protectorReceivesBoundSocketAndTunnelEchoesData() {
        val observedBoundStates = CopyOnWriteArrayList<Boolean>()
        val server = startMockH2Server { _, _, headersText, sendGoAway ->
            assertTrue("CONNECT header missing bearer token", headersText.contains("Bearer jwt-initial"))
            200
        }
        val relay = FoxyHttp2Relay(
            hostResolver = { listOf(InetAddress.getLoopbackAddress()) },
            sslSocketFactoryProvider = { clientSslFactory }
        ) { sock ->
            observedBoundStates.add(sock.isBound && !sock.isClosed)
            true
        }
        try {
            val port = relay.start(baseConfig(server.port, "jwt-initial"))
            assertTrue(relay.isRunning)
            assertTrue(observedBoundStates.isNotEmpty())
            assertTrue("All sockets passed to protector must be bound", observedBoundStates.all { it })

            val echoed = sendViaSocks5(port, "hello-h2-relay")
            assertEquals("hello-h2-relay", echoed)
        } finally {
            relay.stop()
            server.close()
        }
    }

    @Test
    fun protectorRejectionAbortsRelayStartCleanly() {
        val observedBoundStates = CopyOnWriteArrayList<Boolean>()
        val relay = FoxyHttp2Relay(
            hostResolver = { listOf(InetAddress.getLoopbackAddress()) },
            sslSocketFactoryProvider = { clientSslFactory }
        ) { sock ->
            observedBoundStates.add(sock.isBound)
            false
        }
        try {
            relay.start(baseConfig(443, "jwt-initial"))
            fail("Expected IOException when protector returns false")
        } catch (_: IOException) {
            assertFalse(relay.isRunning)
            assertEquals(listOf(true), observedBoundStates)
        } finally {
            relay.stop()
        }
    }

    @Test
    fun auth407TriggersOnAuthRejectedAndRetriesWithFreshJwt() {
        val refreshCalls = CopyOnWriteArrayList<String>()
        val seenHeaders = CopyOnWriteArrayList<String>()
        val server = startMockH2Server { _, _, headersText, _ ->
            seenHeaders.add(headersText)
            if (headersText.contains("Bearer fresh-jwt-2")) 200 else 407
        }
        val relay = FoxyHttp2Relay(
            hostResolver = { listOf(InetAddress.getLoopbackAddress()) },
            onAuthRejected = { rejected ->
                refreshCalls.add(rejected)
                "fresh-jwt-2"
            },
            sslSocketFactoryProvider = { clientSslFactory }
        ) { sock ->
            sock.isBound
        }
        try {
            val port = relay.start(baseConfig(server.port, "expired-jwt-1"))
            val echoed = sendViaSocks5(port, "after-refresh")
            assertEquals("after-refresh", echoed)
            assertEquals(listOf("expired-jwt-1"), refreshCalls)
            assertEquals(2, seenHeaders.size)
            assertTrue(seenHeaders[0].contains("Bearer expired-jwt-1"))
            assertTrue(seenHeaders[1].contains("Bearer fresh-jwt-2"))
        } finally {
            relay.stop()
            server.close()
        }
    }

    @Test
    fun goawayKeepsInFlightStreamAliveAndOpensFreshSessionForNextStream() {
        val goawaySentLatch = CountDownLatch(1)
        val server = startMockH2Server { sessionIndex, streamId, _, sendGoAway ->
            if (sessionIndex == 1 && streamId == 1) {
                sendGoAway(1)
                goawaySentLatch.countDown()
            }
            200
        }
        val relay = FoxyHttp2Relay(
            hostResolver = { listOf(InetAddress.getLoopbackAddress()) },
            sslSocketFactoryProvider = { clientSslFactory },
            maxPoolSessions = 1
        ) { sock ->
            sock.isBound
        }
        try {
            val port = relay.start(baseConfig(server.port, "jwt-goaway"))

            // Open SOCKS5 stream 1 while session 1 receives GOAWAY right after 200 headers.
            val firstSock = openSocks5Tunnel(port)
            assertTrue("Server did not emit GOAWAY", goawaySentLatch.await(5, TimeUnit.SECONDS))
            // Give readLoop a moment to process the GOAWAY frame.
            Thread.sleep(150)

            // In-flight stream 1 must remain intact and complete echo cleanly.
            firstSock.getOutputStream().write("inflight-stream-1".toByteArray())
            firstSock.getOutputStream().flush()
            firstSock.shutdownOutput()
            val firstEcho = firstSock.getInputStream().readBytes().toString(Charsets.UTF_8)
            assertEquals("inflight-stream-1", firstEcho)
            firstSock.close()

            // Next stream must open a fresh TLS/HTTP2 session (session #2).
            val secondEcho = sendViaSocks5(port, "fresh-session-2")
            assertEquals("fresh-session-2", secondEcho)
            assertEquals(2, server.sessionCount.get())
        } finally {
            relay.stop()
            server.close()
        }
    }

    @Test
    fun resetBeforeHeadersRetriesOnFreshSessionAndRecovers() {
        val server = startMockH2Server { sessionIndex, _, _, _ ->
            if (sessionIndex == 1) 0 else 200
        }
        val relay = FoxyHttp2Relay(
            hostResolver = { listOf(InetAddress.getLoopbackAddress()) },
            sslSocketFactoryProvider = { clientSslFactory },
            maxPoolSessions = 1
        ) { sock ->
            sock.isBound
        }
        try {
            val port = relay.start(baseConfig(server.port, "jwt-reset-recovery"))
            val echoed = sendViaSocks5(port, "recovered-after-reset")
            assertEquals("recovered-after-reset", echoed)
            assertEquals(2, server.sessionCount.get())
        } finally {
            relay.stop()
            server.close()
        }
    }

    @Test
    fun concurrentDialsSendStrictlyAscendingStreamIds() {
        val outOfOrderDetected = AtomicBoolean(false)
        val server = startMockH2Server { _, _, _, _ -> 200 }
        server.onStreamOrderViolation = { outOfOrderDetected.set(true) }
        val relay = FoxyHttp2Relay(
            hostResolver = { listOf(InetAddress.getLoopbackAddress()) },
            sslSocketFactoryProvider = { clientSslFactory },
            maxPoolSessions = 1
        ) { sock ->
            sock.isBound
        }
        val pool = Executors.newFixedThreadPool(16)
        try {
            val port = relay.start(baseConfig(server.port, "jwt-concurrent"))
            val startGate = CountDownLatch(1)
            val futures = (1..16).map { idx ->
                pool.submit(Callable {
                    startGate.await(5, TimeUnit.SECONDS)
                    sendViaSocks5(port, "parallel-$idx")
                })
            }
            startGate.countDown()
            futures.forEachIndexed { idx, future ->
                assertEquals("parallel-${idx + 1}", future.get(10, TimeUnit.SECONDS))
            }
            assertFalse("Detected out-of-order HTTP/2 stream IDs", outOfOrderDetected.get())
            assertEquals(1, server.sessionCount.get())
        } finally {
            pool.shutdownNow()
            relay.stop()
            server.close()
        }
    }

    @Test
    fun keepaliveTimeoutCyclesDeadSessionAndRecoversNextStream() {
        val server = startMockH2Server(ackPings = { sessionIndex -> sessionIndex != 1 }) { _, _, _, _ -> 200 }
        val relay = FoxyHttp2Relay(
            hostResolver = { listOf(InetAddress.getLoopbackAddress()) },
            sslSocketFactoryProvider = { clientSslFactory },
            maxPoolSessions = 1
        ) { sock ->
            sock.isBound
        }.apply {
            keepaliveIdleMs = 120L
            keepalivePingTimeoutMs = 150L
            keepalivePollMs = 40L
        }
        try {
            val port = relay.start(baseConfig(server.port, "jwt-keepalive"))
            assertEquals("before-drop", sendViaSocks5(port, "before-drop"))
            assertEquals(1, server.sessionCount.get())

            // Wait longer than keepaliveIdleMs + keepalivePingTimeoutMs without PING ACK from session 1.
            Thread.sleep(600)

            assertEquals("after-keepalive-cycle", sendViaSocks5(port, "after-keepalive-cycle"))
            assertEquals(2, server.sessionCount.get())
        } finally {
            relay.stop()
            server.close()
        }
    }

    @Test
    fun stalledTlsHandshakeTimesOutInsteadOfHangingForever() {
        val silentTcpServer = ServerSocket(0, 4, InetAddress.getLoopbackAddress())
        val acceptPool = Executors.newSingleThreadExecutor()
        val acceptedSockets = CopyOnWriteArrayList<Socket>()
        acceptPool.submit {
            while (!silentTcpServer.isClosed) {
                val sock = runCatching { silentTcpServer.accept() }.getOrNull() ?: break
                acceptedSockets.add(sock)
            }
        }
        val relay = FoxyHttp2Relay(
            hostResolver = { listOf(InetAddress.getLoopbackAddress()) },
            sslSocketFactoryProvider = { clientSslFactory },
            maxPoolSessions = 1
        ) { sock ->
            sock.isBound
        }.apply {
            connectTimeoutMs = 500
            handshakeTimeoutMs = 300
        }
        try {
            val startedAt = System.currentTimeMillis()
            try {
                relay.start(baseConfig(silentTcpServer.localPort, "jwt-hang"))
                fail("Expected IOException on silent TLS handshake stall")
            } catch (_: IOException) {
                val elapsed = System.currentTimeMillis() - startedAt
                assertTrue("Handshake stall took too long (${elapsed}ms)", elapsed < 3_000L)
                assertFalse(relay.isRunning)
            }
        } finally {
            relay.stop()
            acceptedSockets.forEach { runCatching { it.close() } }
            runCatching { silentTcpServer.close() }
            acceptPool.shutdownNow()
        }
    }

    @Test
    fun pooledRelayPrewarmsAndBalancesConcurrentStreamsAcrossSessions() {
        val server = startMockH2Server { _, _, _, _ -> 200 }
        val relay = FoxyHttp2Relay(
            hostResolver = { listOf(InetAddress.getLoopbackAddress()) },
            sslSocketFactoryProvider = { clientSslFactory },
            maxPoolSessions = 4,
            targetStreamsPerSession = 2,
            prewarmSessions = 2
        ) { sock ->
            sock.isBound
        }
        val pool = Executors.newFixedThreadPool(8)
        try {
            val port = relay.start(baseConfig(server.port, "jwt-pool"))
            // Open 6 long-lived streams concurrently so load triggers multiple pooled H2 connections.
            val sockets = (1..6).map { openSocks5Tunnel(port) }
            val startGate = CountDownLatch(1)
            val futures = sockets.mapIndexed { idx, sock ->
                pool.submit(Callable {
                    startGate.await(5, TimeUnit.SECONDS)
                    sock.getOutputStream().write("pooled-$idx".toByteArray(Charsets.UTF_8))
                    sock.getOutputStream().flush()
                    sock.shutdownOutput()
                    val reply = sock.getInputStream().readBytes().toString(Charsets.UTF_8)
                    sock.close()
                    reply
                })
            }
            startGate.countDown()
            futures.forEachIndexed { idx, future ->
                assertEquals("pooled-$idx", future.get(10, TimeUnit.SECONDS))
            }
            assertTrue(
                "Expected pooled relay to open >= 2 HTTP/2 sessions, got ${server.sessionCount.get()}",
                server.sessionCount.get() >= 2
            )
        } finally {
            pool.shutdownNow()
            relay.stop()
            server.close()
        }
    }

    private fun baseConfig(port: Int, jwt: String) = FoxyTunnelConfig(
        edgeHost = "proxy.example.test",
        serverName = "proxy.example.test",
        serverPort = port,
        proxyPassToken = jwt,
        httpVersion = "HTTP_2"
    )

    private fun openSocks5Tunnel(port: Int): Socket {
        val sock = Socket()
        sock.connect(InetSocketAddress("127.0.0.1", port), 4_000)
        sock.soTimeout = 5_000
        val out = sock.getOutputStream()
        val input = DataInputStream(sock.getInputStream())

        // Greeting: VER=5, NMETHODS=1, NO AUTH=0
        out.write(byteArrayOf(0x05, 0x01, 0x00))
        out.flush()
        val methodReply = ByteArray(2)
        input.readFully(methodReply)
        assertEquals(0x05, methodReply[0].toInt())
        assertEquals(0x00, methodReply[1].toInt())

        // CONNECT example.com:443
        val hostBytes = "example.com".toByteArray(Charsets.US_ASCII)
        val req = ByteArrayOutputStream().apply {
            write(0x05)
            write(0x01)
            write(0x00)
            write(0x03)
            write(hostBytes.size)
            write(hostBytes)
            write(0x01)
            write(0xBB)
        }.toByteArray()
        out.write(req)
        out.flush()

        val respHead = ByteArray(10)
        input.readFully(respHead)
        assertEquals(0x00, respHead[1].toInt())
        return sock
    }

    private fun sendViaSocks5(port: Int, message: String): String {
        openSocks5Tunnel(port).use { sock ->
            sock.getOutputStream().write(message.toByteArray(Charsets.UTF_8))
            sock.getOutputStream().flush()
            sock.shutdownOutput()
            return sock.getInputStream().readBytes().toString(Charsets.UTF_8)
        }
    }

    private class MockH2ServerHandle(
        private val serverSocket: SSLServerSocket,
        val sessionCount: AtomicInteger
    ) {
        @Volatile
        var onStreamOrderViolation: (() -> Unit)? = null
        val port: Int get() = serverSocket.localPort
        fun close() = runCatching { serverSocket.close() }
    }

    private fun startMockH2Server(
        ackPings: (sessionIndex: Int) -> Boolean = { true },
        onConnect: (sessionIndex: Int, streamId: Int, headersText: String, sendGoAway: (lastStreamId: Int) -> Unit) -> Int
    ): MockH2ServerHandle {
        val server = serverSslFactory.createServerSocket(0, 16, InetAddress.getLoopbackAddress()) as SSLServerSocket
        server.sslParameters = server.sslParameters.apply {
            applicationProtocols = arrayOf("h2")
        }
        cleanupSockets.add(server)
        val sessions = AtomicInteger(0)
        val executor = Executors.newCachedThreadPool()
        val handle = MockH2ServerHandle(server, sessions)

        executor.submit {
            while (!server.isClosed) {
                val client = try {
                    server.accept() as SSLSocket
                } catch (_: IOException) {
                    break
                }
                val idx = sessions.incrementAndGet()
                executor.submit {
                    serveH2Connection(client, idx, ackPings, handle, onConnect)
                }
            }
        }
        return handle
    }

    private fun serveH2Connection(
        socket: SSLSocket,
        sessionIndex: Int,
        ackPings: (Int) -> Boolean,
        handle: MockH2ServerHandle,
        onConnect: (Int, Int, String, (Int) -> Unit) -> Int
    ) {
        socket.use { ssl ->
            ssl.soTimeout = 10_000
            ssl.startHandshake()
            val input = DataInputStream(BufferedInputStream(ssl.inputStream))
            val output = ssl.outputStream
            val writeLock = Any()
            var lastOpenedStreamId = 0

            fun writeFrame(type: Int, flags: Int, streamId: Int, payload: ByteArray) {
                synchronized(writeLock) {
                    val hdr = byteArrayOf(
                        ((payload.size ushr 16) and 0xFF).toByte(),
                        ((payload.size ushr 8) and 0xFF).toByte(),
                        (payload.size and 0xFF).toByte(),
                        type.toByte(),
                        flags.toByte(),
                        ((streamId ushr 24) and 0x7F).toByte(),
                        ((streamId ushr 16) and 0xFF).toByte(),
                        ((streamId ushr 8) and 0xFF).toByte(),
                        (streamId and 0xFF).toByte()
                    )
                    output.write(hdr)
                    if (payload.isNotEmpty()) output.write(payload)
                    output.flush()
                }
            }

            fun sendGoAway(lastStreamId: Int) {
                val payload = byteArrayOf(
                    ((lastStreamId ushr 24) and 0x7F).toByte(),
                    ((lastStreamId ushr 16) and 0xFF).toByte(),
                    ((lastStreamId ushr 8) and 0xFF).toByte(),
                    (lastStreamId and 0xFF).toByte(),
                    0, 0, 0, 0
                )
                writeFrame(0x7, 0x0, 0, payload)
            }

            val preface = ByteArray(24)
            try {
                input.readFully(preface)
            } catch (_: EOFException) {
                return
            }
            // Empty server SETTINGS frame
            writeFrame(0x4, 0x0, 0, ByteArray(0))

            while (!ssl.isClosed) {
                val frameHdr = ByteArray(9)
                try {
                    input.readFully(frameHdr)
                } catch (_: IOException) {
                    break
                }
                val length = ((frameHdr[0].toInt() and 0xFF) shl 16) or
                    ((frameHdr[1].toInt() and 0xFF) shl 8) or
                    (frameHdr[2].toInt() and 0xFF)
                val type = frameHdr[3].toInt() and 0xFF
                val flags = frameHdr[4].toInt() and 0xFF
                val streamId = ((frameHdr[5].toInt() and 0x7F) shl 24) or
                    ((frameHdr[6].toInt() and 0xFF) shl 16) or
                    ((frameHdr[7].toInt() and 0xFF) shl 8) or
                    (frameHdr[8].toInt() and 0xFF)
                val payload = ByteArray(length)
                if (length > 0) input.readFully(payload)

                when (type) {
                    0x4 -> if ((flags and 0x1) == 0) writeFrame(0x4, 0x1, 0, ByteArray(0))
                    0x6 -> if ((flags and 0x1) == 0 && ackPings(sessionIndex)) writeFrame(0x6, 0x1, 0, payload)
                    0x1 -> {
                        if (streamId <= lastOpenedStreamId) {
                            handle.onStreamOrderViolation?.invoke()
                            sendGoAway(lastOpenedStreamId)
                            return
                        }
                        lastOpenedStreamId = streamId
                        val headerText = String(payload, Charsets.US_ASCII)
                        var sentGoAway = false
                        val goAwayTrigger: (Int) -> Unit = { lastId ->
                            if (!sentGoAway) {
                                sentGoAway = true
                                sendGoAway(lastId)
                            }
                        }
                        val status = onConnect(sessionIndex, streamId, headerText, goAwayTrigger)
                        if (status == 0) {
                            // Simulate connection teardown before any response headers arrive.
                            sendGoAway(0)
                            return
                        } else if (status == 200) {
                            // Indexed :status: 200 (0x88) + END_HEADERS (0x4)
                            writeFrame(0x1, 0x4, streamId, byteArrayOf(0x88.toByte()))
                        } else {
                            val statusStr = status.toString().toByteArray(Charsets.US_ASCII)
                            val block = ByteArrayOutputStream().apply {
                                write(0x00)
                                write(0x07)
                                write(":status".toByteArray(Charsets.US_ASCII))
                                write(statusStr.size)
                                write(statusStr)
                            }.toByteArray()
                            writeFrame(0x1, 0x5, streamId, block)
                        }
                    }
                    0x0 -> {
                        if (payload.isNotEmpty() || (flags and 0x1) != 0) {
                            writeFrame(0x0, flags and 0x1, streamId, payload)
                        }
                    }
                }
            }
        }
    }
}
