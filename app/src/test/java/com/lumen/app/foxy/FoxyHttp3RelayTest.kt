package com.lumen.app.foxy

import com.lumen.core.config.builder.FoxyTunnelConfig
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.lang.reflect.Proxy
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import tech.kwik.core.QuicStream

class FoxyHttp3RelayTest {

    @Test
    fun quicVarintRoundTripsAcrossAllByteWidths() {
        val samples = listOf(
            0L,
            63L,
            64L,
            16_383L,
            16_384L,
            1_073_741_823L,
            1_073_741_824L,
            4_611_686_018_427_387_903L
        )
        for (value in samples) {
            val buf = ByteArrayOutputStream()
            FoxyHttp3Relay.H3FrameCodec.writeVarInt(buf, value)
            val decoded = FoxyHttp3Relay.H3FrameCodec.readVarInt(ByteArrayInputStream(buf.toByteArray()))
            assertEquals("Mismatch for varint $value", value, decoded)
        }
        assertNull(FoxyHttp3Relay.H3FrameCodec.readVarInt(ByteArrayInputStream(ByteArray(0))))
    }

    @Test
    fun settingsFrameEncodesZeroDynamicTableAndFieldLimit() {
        val buf = ByteArrayOutputStream()
        FoxyHttp3Relay.H3FrameCodec.writeSettingsFrame(buf)
        val input = ByteArrayInputStream(buf.toByteArray())
        assertEquals(0x04L, FoxyHttp3Relay.H3FrameCodec.readVarInt(input))
        val len = FoxyHttp3Relay.H3FrameCodec.readVarInt(input)!!
        assertTrue(len > 0L)
        val pairs = mutableMapOf<Long, Long>()
        val payload = ByteArray(len.toInt())
        input.read(payload)
        val pIn = ByteArrayInputStream(payload)
        while (pIn.available() > 0) {
            val id = FoxyHttp3Relay.H3FrameCodec.readVarInt(pIn)!!
            val v = FoxyHttp3Relay.H3FrameCodec.readVarInt(pIn)!!
            pairs[id] = v
        }
        assertEquals(0L, pairs[0x01L])
        assertEquals(65_536L, pairs[0x06L])
        assertEquals(0L, pairs[0x07L])
    }

    @Test
    fun encodeConnectHeadersAndExtractStatusSupportStaticLiteralAndHuffman() {
        val reqBlock = FoxyHttp3Relay.H3FrameCodec.encodeConnectHeaders(
            authority = "example.com:443",
            jwt = "jwt.alpha.beta",
            userAgent = "Mozilla/5.0"
        )
        val text = String(reqBlock, Charsets.UTF_8)
        assertTrue(text.contains(":method"))
        assertTrue(text.contains("CONNECT"))
        assertTrue(text.contains(":authority"))
        assertTrue(text.contains("example.com:443"))
        assertTrue(text.contains("proxy-authorization"))
        assertTrue(text.contains("Bearer jwt.alpha.beta"))

        // QPACK static table indexed :status entries (6-bit prefix int: maxPrefix = 63):
        // index 25 -> 200, index 68 -> 403 (0xFF, 5), index 71 -> 500 (0xFF, 8)
        assertEquals(200, FoxyHttp3Relay.H3FrameCodec.extractStatusFromQpack(byteArrayOf(0x00, 0x00, (0x80 or 0x40 or 25).toByte())))
        assertEquals(403, FoxyHttp3Relay.H3FrameCodec.extractStatusFromQpack(byteArrayOf(0x00, 0x00, 0xFF.toByte(), 5)))
        assertEquals(500, FoxyHttp3Relay.H3FrameCodec.extractStatusFromQpack(byteArrayOf(0x00, 0x00, 0xFF.toByte(), 8)))

        // Literal Field Line With Literal Name (`001 | N(0) | H(0) | NameLen(3)` -> `:status` len 7 = 0x27, 0x00)
        val literalStatus407 = byteArrayOf(
            0x00, 0x00,
            0x27, 0x00, ':'.code.toByte(), 's'.code.toByte(), 't'.code.toByte(), 'a'.code.toByte(),
            't'.code.toByte(), 'u'.code.toByte(), 's'.code.toByte(),
            0x03, '4'.code.toByte(), '0'.code.toByte(), '7'.code.toByte()
        )
        assertEquals(407, FoxyHttp3Relay.H3FrameCodec.extractStatusFromQpack(literalStatus407))

        // Literal Field Line With Static Name Reference (:status static idx=24 -> 0x5F, 0x09), ASCII "401"
        val staticRef401 = byteArrayOf(
            0x00, 0x00,
            0x5F, 0x09,
            0x03, '4'.code.toByte(), '0'.code.toByte(), '1'.code.toByte()
        )
        assertEquals(401, FoxyHttp3Relay.H3FrameCodec.extractStatusFromQpack(staticRef401))

        // Literal Field Line With Static Name Reference (:status static idx=24 -> 0x5F, 0x09), Huffman "407"
        val huffman407 = byteArrayOf(
            0x00, 0x00,
            0x5F, 0x09,
            0x83.toByte(), 0x64, 0x0E, 0x7F
        )
        assertEquals(407, FoxyHttp3Relay.H3FrameCodec.extractStatusFromQpack(huffman407))
    }

    @Test
    fun h3ConnectStreamWritesDataFramesAndSkipsNonDataFramesOnRead() {
        val rawWritten = ByteArrayOutputStream()
        // Wire stream from server: unknown GREASE/SETTINGS frame (type=0x21, len=2, payload=AA,BB)
        // followed by DATA frame (type=0x00, len=5, payload="hello")
        val serverWire = ByteArrayOutputStream().apply {
            FoxyHttp3Relay.H3FrameCodec.writeVarInt(this, 0x21L)
            FoxyHttp3Relay.H3FrameCodec.writeVarInt(this, 2L)
            write(byteArrayOf(0xAA.toByte(), 0xBB.toByte()))
            FoxyHttp3Relay.H3FrameCodec.writeVarInt(this, 0x00L)
            FoxyHttp3Relay.H3FrameCodec.writeVarInt(this, 5L)
            write("hello".toByteArray(Charsets.US_ASCII))
        }.toByteArray()

        val closedCallbackInvoked = AtomicBoolean(false)
        val fakeQuicStream = proxyQuicStream(
            input = ByteArrayInputStream(serverWire),
            output = rawWritten
        )
        val stream = FoxyHttp3Relay.H3ConnectStream(fakeQuicStream) {
            closedCallbackInvoked.set(true)
        }
        val readBuf = ByteArray(16)
        val n = stream.read(readBuf)
        assertEquals(5, n)
        assertEquals("hello", String(readBuf, 0, n, Charsets.US_ASCII))
        assertEquals(-1, stream.read(readBuf))

        stream.write("ping".toByteArray(Charsets.US_ASCII), 4)
        val writtenIn = ByteArrayInputStream(rawWritten.toByteArray())
        assertEquals(0x00L, FoxyHttp3Relay.H3FrameCodec.readVarInt(writtenIn))
        assertEquals(4L, FoxyHttp3Relay.H3FrameCodec.readVarInt(writtenIn))
        val outBytes = ByteArray(4)
        writtenIn.read(outBytes)
        assertEquals("ping", String(outBytes, Charsets.US_ASCII))

        stream.close()
        assertTrue(closedCallbackInvoked.get())
    }

    @Test
    fun h3RelayEchoesSocks5TrafficOverInjectedSessionAndSupportsJwtRefresh() {
        val refreshCalls = CopyOnWriteArrayList<String>()
        val seenJwts = CopyOnWriteArrayList<String>()
        val openCalls = AtomicInteger(0)

        val relay = FoxyHttp3Relay(
            hostResolver = { listOf(InetAddress.getLoopbackAddress()) },
            onAuthRejected = { rejected ->
                refreshCalls.add(rejected)
                "fresh-h3-jwt"
            },
            sessionConnector = { _, _ ->
                object : FoxyHttp3Relay.H3Session {
                    override fun isAcceptingNewStreams(): Boolean = true
                    override fun activeStreamCount(): Int = openCalls.get()
                    override fun openConnectStream(authority: String, jwt: String): FoxyRelayStream {
                        seenJwts.add(jwt)
                        if (jwt != "fresh-h3-jwt") {
                            throw FoxyRelayRejectedException(407, "HTTP/3")
                        }
                        openCalls.incrementAndGet()
                        return LoopbackEchoStream()
                    }
                    override fun close() = Unit
                }
            },
            udpProtector = { true }
        )
        try {
            val port = relay.start(
                FoxyTunnelConfig(
                    edgeHost = "proxy.example.test",
                    serverName = "proxy.example.test",
                    serverPort = 443,
                    proxyPassToken = "stale-h3-jwt",
                    httpVersion = "HTTP_3"
                )
            )
            assertTrue(relay.isRunning)
            val echoed = sendViaSocks5(port, "hello-http3-quic")
            assertEquals("hello-http3-quic", echoed)
            assertEquals(listOf("stale-h3-jwt"), refreshCalls)
            assertEquals(listOf("stale-h3-jwt", "fresh-h3-jwt"), seenJwts)
        } finally {
            relay.stop()
            assertFalse(relay.isRunning)
        }
    }

    @Test
    fun startFailsCleanlyWhenHostCannotResolve() {
        val relay = FoxyHttp3Relay(
            hostResolver = { emptyList() },
            udpProtector = { true }
        )
        try {
            relay.start(
                FoxyTunnelConfig(
                    edgeHost = "missing.example.invalid",
                    serverName = "missing.example.invalid",
                    serverPort = 443,
                    proxyPassToken = "jwt",
                    httpVersion = "HTTP_3"
                )
            )
            fail("Expected IOException when host resolves to empty list")
        } catch (_: IOException) {
            assertFalse(relay.isRunning)
        } finally {
            relay.stop()
        }
    }

    private class LoopbackEchoStream : FoxyRelayStream {
        private val pipeIn = PipedInputStream(4096)
        private val pipeOut = PipedOutputStream(pipeIn)

        override fun read(buf: ByteArray): Int = try {
            pipeIn.read(buf)
        } catch (_: IOException) {
            -1
        }

        override fun write(buf: ByteArray, len: Int) {
            pipeOut.write(buf, 0, len)
            pipeOut.flush()
        }

        override fun sendEof() {
            runCatching { pipeOut.close() }
        }

        override fun reset() {
            runCatching { pipeOut.close() }
            runCatching { pipeIn.close() }
        }

        override fun close() {
            reset()
        }
    }

    private fun proxyQuicStream(input: InputStream, output: OutputStream): QuicStream {
        return Proxy.newProxyInstance(
            QuicStream::class.java.classLoader,
            arrayOf(QuicStream::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "getInputStream" -> input
                "getOutputStream" -> output
                "isUnidirectional" -> false
                "isBidirectional" -> true
                "getStreamId" -> 0L
                "resetStream", "abortReading" -> Unit
                else -> null
            }
        } as QuicStream
    }

    private fun sendViaSocks5(port: Int, message: String): String {
        val sock = Socket()
        sock.connect(InetSocketAddress("127.0.0.1", port), 4_000)
        sock.soTimeout = 5_000
        sock.use { s ->
            val out = s.getOutputStream()
            val input = DataInputStream(s.getInputStream())
            out.write(byteArrayOf(0x05, 0x01, 0x00))
            out.flush()
            val authReply = ByteArray(2)
            input.readFully(authReply)
            assertEquals(0x05, authReply[0].toInt())
            assertEquals(0x00, authReply[1].toInt())

            val host = "example.com".toByteArray(Charsets.US_ASCII)
            val req = ByteArrayOutputStream().apply {
                write(0x05)
                write(0x01)
                write(0x00)
                write(0x03)
                write(host.size)
                write(host)
                write(0x01)
                write(0xBB)
            }.toByteArray()
            out.write(req)
            out.flush()
            val connectReply = ByteArray(10)
            input.readFully(connectReply)
            assertEquals(0x00, connectReply[1].toInt())

            out.write(message.toByteArray(Charsets.UTF_8))
            out.flush()
            s.shutdownOutput()
            return s.getInputStream().readBytes().toString(Charsets.UTF_8)
        }
    }
}
