package com.carbonvpn.app.core

import android.content.Context
import android.util.Base64
import com.carbonvpn.app.domain.config.PsiphonConfigBuilder
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.zip.InflaterInputStream
import org.json.JSONObject

/**
 * Psiphon's own list of servers, which it needs before its first connection.
 *
 * It normally downloads the list from Amazon, which does not answer on Iran's networks, so it had
 * nobody to connect to and waited for ever. Carbon ships the list, and renews it over whichever
 * server is connected. A new list is used only with Psiphon's signature on it.
 */
object PsiphonServers {
    private const val ASSET = "psiphon/servers.bin"
    private const val MAX_AGE_MS = 3 * 86_400_000L
    private const val MAX_BYTES = 8 * 1024 * 1024

    private fun saved(context: Context) = File(context.filesDir, "psiphon_servers.bin")

    /** The newest list there is, one server a line. Empty when neither copy can be read. */
    fun entries(context: Context): String =
        runCatching { saved(context).takeIf { it.exists() }?.inputStream()?.use(::read) }.getOrNull()
            ?: runCatching { context.assets.open(ASSET).use(::read) }.getOrNull().orEmpty()

    /** Downloads the list again through the running VPN's local port, every few days. */
    fun renew(context: Context, socksPort: Int) {
        val file = saved(context)
        if (System.currentTimeMillis() - file.lastModified() < MAX_AGE_MS) return
        runCatching {
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress.createUnresolved("127.0.0.1", socksPort))
            val connection = URL(PsiphonConfigBuilder.SERVER_LIST_URL).openConnection(proxy) as HttpURLConnection
            connection.connectTimeout = 20_000
            connection.readTimeout = 30_000
            val bytes = try {
                check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
                connection.inputStream.use { it.readUpTo(MAX_BYTES) }
            } finally { connection.disconnect() }
            check(read(bytes.inputStream()).isNotBlank())
            val part = File(file.path + ".part")
            part.writeBytes(bytes)
            check(part.renameTo(file))
            AppLog.i("Psiphon", "server list renewed")
        }.onFailure { AppLog.i("Psiphon", "server list not renewed: ${it.message}") }
    }

    private fun InputStream.readUpTo(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(32 * 1024)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toByteArray()
            out.write(buffer, 0, n)
            check(out.size() <= limit) { "too long" }
        }
    }

    private fun read(input: InputStream): String {
        val json = JSONObject(InflaterInputStream(input).readUpTo(4 * MAX_BYTES).decodeToString())
        val data = json.getString("data")
        val key = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.decode(PsiphonConfigBuilder.SERVER_LIST_SIGNATURE_KEY, Base64.DEFAULT)))
        val genuine = Signature.getInstance("SHA256withRSA").run {
            initVerify(key)
            update(data.toByteArray())
            verify(Base64.decode(json.getString("signature"), Base64.DEFAULT))
        }
        check(genuine) { "not signed by Psiphon" }
        return data
    }
}
