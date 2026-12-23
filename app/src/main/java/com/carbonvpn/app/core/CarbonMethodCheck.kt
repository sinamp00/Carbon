package com.carbonvpn.app.core

import android.content.Context
import com.carbonvpn.core.engine.AetherEngineDriver
import com.carbonvpn.app.domain.config.CarbonEngineProfile
import com.carbonvpn.app.ui.carbon.CarbonMethodUi
import java.io.DataInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Tests one option of DNS, Serverless or SNI Spoof for real: its engine is started on a port of
 * its own, asked for the actual sites (or DNS names), and stopped. The app is outside its own VPN,
 * so this measures the phone's network also while connected.
 */
object CarbonMethodCheck {
    private const val START_MS = 8_000L
    private const val SITE_MS = 6_000

    suspend fun run(context: Context, settings: CarbonEngineProfile, sites: List<String>): CarbonMethodUi.Result =
        withContext(Dispatchers.IO) {
            val failed = CarbonMethodUi.Result()
            val port = runCatching { ServerSocket(0).use { it.localPort } }.getOrNull() ?: return@withContext failed
            // Two options of one engine may run at once and would share its config file's name.
            val dir = File(context.noBackupFilesDir, "carbon-check/$port").apply { mkdirs() }
            val engine = AetherEngineDriver(
                binary = File(context.applicationInfo.nativeLibraryDir, "libaether.so"),
                workDir = dir,
                trackGlobalProcesses = false,
                onLog = { line -> android.util.Log.d("CarbonCheck", "${settings.protocol} ${settings.peer} | $line") },
            )
            try {
                val dns = settings.protocol == "dns"
                engine.start(JSONObject().put("protocol", settings.protocol).put("localSocksPort", port).apply {
                    if (settings.peer.isNotBlank()) put("peer", settings.peer)
                    // The option alone: its stand-in would hide that it does not answer here.
                    if (dns) put("secondary_dns", "none")
                    put(CarbonEngineController.OOB_LINE, CarbonEngineController.oobLine(context))
                }.toString(), null)
                val deadline = System.currentTimeMillis() + START_MS
                while (!listening(port)) {
                    if (System.currentTimeMillis() > deadline || !engine.isRunning) return@withContext failed
                    delay(150)
                }
                if (dns) checkDns(port) else coroutineScope {
                    CarbonMethodUi.Result(sites = sites.map { site -> async { site to siteMs(port, site) } }.awaitAll().toMap())
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("CarbonCheck", "${settings.protocol} ${settings.peer} failed: $e")
                failed
            } finally {
                withContext(NonCancellable) {
                    runCatching { engine.stop() }
                    runCatching { dir.deleteRecursively() }
                }
            }
        }.also { android.util.Log.i("CarbonCheck", "${settings.protocol} ${settings.peer} -> $it") }

    private fun listening(port: Int): Boolean =
        runCatching { Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 500) } }.isSuccess

    private fun socks(port: Int) = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port))

    /** Time to the first answer of https://[site], or -1. The certificate is checked, so a filter's page never counts. */
    private fun siteMs(port: Int, site: String): Long = runCatching {
        val started = System.nanoTime()
        val c = URL("https://$site").openConnection(socks(port)) as HttpURLConnection
        c.connectTimeout = SITE_MS; c.readTimeout = SITE_MS; c.instanceFollowRedirects = false
        try {
            if (c.responseCode in 100..499) (System.nanoTime() - started) / 1_000_000 else -1L
        } finally { c.disconnect() }
    }.getOrDefault(-1L)

    private suspend fun checkDns(port: Int): CarbonMethodUi.Result = coroutineScope {
        // The first lookup also opens the connection to an encrypted resolver.
        lookup(port, "example.com") ?: return@coroutineScope CarbonMethodUi.Result()
        val times = ArrayList<Long>()
        for (name in listOf("www.wikipedia.org", "www.bing.com", "github.com")) {
            val started = System.nanoTime()
            if (!lookup(port, name).isNullOrEmpty()) times += (System.nanoTime() - started) / 1_000_000
        }
        if (times.isEmpty()) return@coroutineScope CarbonMethodUi.Result()
        val filtered = async { lookup(port, "www.youtube.com") ?: lookup(port, "www.youtube.com") }
        val ad = async { lookup(port, "ad.doubleclick.net") }
        val answer = filtered.await()
        val real = answer != null && answer.isNotEmpty() && answer.none(::sinkhole)
        CarbonMethodUi.Result(
            dnsMs = times.sorted()[times.size / 2],
            honest = real,
            silent = answer == null,
            // An operator's own page for the ad server is its filter, not an ad blocker.
            blocksAds = ad.await()?.let { a -> a.isEmpty() || a.all { it == "0.0.0.0" } } == true,
        )
    }

    private fun sinkhole(ip: String) = ip.startsWith("10.10.34.") || ip == "0.0.0.0" || ip.startsWith("127.")

    /** The IPv4 addresses the engine's own resolver gives for [name]; null when it gives no answer. */
    private fun lookup(port: Int, name: String): List<String>? = runCatching {
        Socket(socks(port)).use { s ->
            s.connect(InetSocketAddress.createUnresolved("8.8.8.8", 53), SITE_MS)
            s.soTimeout = SITE_MS
            val question = java.io.ByteArrayOutputStream().apply {
                name.split('.').forEach { write(it.length); write(it.toByteArray()) }
                write(byteArrayOf(0, 0, 1, 0, 1))
            }.toByteArray()
            val query = byteArrayOf(0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0) + question
            s.getOutputStream().apply { write(byteArrayOf((query.size shr 8).toByte(), query.size.toByte()) + query); flush() }
            val input = DataInputStream(s.getInputStream())
            val r = ByteArray(input.readUnsignedShort()).also { input.readFully(it) }
            // SERVFAIL and REFUSED are no answer; "no such name" is one.
            if (r[3].toInt() and 0x0F !in setOf(0, 3)) return@use null
            fun u16(i: Int) = (r[i].toInt() and 0xFF shl 8) or (r[i + 1].toInt() and 0xFF)
            fun skipName(from: Int): Int {
                var i = from
                while (true) {
                    val l = r[i].toInt() and 0xFF
                    if (l == 0) return i + 1
                    if (l >= 0xC0) return i + 2
                    i += l + 1
                }
            }
            var at = 12
            repeat(u16(4)) { at = skipName(at) + 4 }
            val found = ArrayList<String>()
            for (n in 0 until u16(6)) {
                at = skipName(at)
                val type = u16(at)
                val len = u16(at + 8)
                at += 10
                if (type == 1 && len == 4) found += r.copyOfRange(at, at + 4).joinToString(".") { b -> (b.toInt() and 0xFF).toString() }
                at += len
            }
            found
        }
    }.getOrNull()
}
