package com.carbonvpn.app.foxy

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.security.SecureRandom
import java.time.LocalDate
import java.util.Base64
import java.util.zip.GZIPInputStream
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Carbon Global's relay through the user's own Google Apps Script (foxhole's relay, MIT, which
 * speaks MasterHttpRelayVPN's Code.gs protocol).
 *
 * Where Mozilla's account and VPN servers are blocked by name, the script fetches them from
 * Google's servers instead. Only Mozilla's own control calls (sign-in, the VPN pass, usage, the
 * server list) go this way; the VPN's traffic itself still goes straight to Mozilla's edges.
 * script.google.com is reached "fronted": the TLS name a censor sees is www.google.com and the
 * Host header names the script, which Google's front ends route by.
 *
 * The script sees the short-lived VPN pass while relaying, so it must be one the user deployed
 * from their own Google account. Nothing here ships with a deployment or a key.
 */
class FoxyAppsScriptRelay(
    context: Context,
    /** A plain socket that stays outside Carbon's tunnel while it runs. */
    private val socketFactory: () -> Socket = { Socket() }
) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(read())
    val state: StateFlow<FoxyScriptRelayState> = _state.asStateFlow()

    /** Deployments whose quota ran out, with the time they may be tried again. */
    private val spentUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()

    val usable: Boolean
        get() = _state.value.let { it.enabled && it.authKey.isNotBlank() && it.deployments.isNotEmpty() }

    private fun read(): FoxyScriptRelayState {
        var key = prefs.getString(KEY_AUTH, null).orEmpty()
        if (key.isBlank()) {
            key = newAuthKey()
            prefs.edit().putString(KEY_AUTH, key).apply()
        }
        val today = LocalDate.now().toString()
        val usedDay = prefs.getString(KEY_USED_DAY, null)
        return FoxyScriptRelayState(
            enabled = prefs.getBoolean(KEY_ON, false),
            authKey = key,
            deployments = prefs.getString(KEY_DEPLOYMENTS, "").orEmpty()
                .split('\n').map { it.trim() }.filter { it.isNotEmpty() },
            usedToday = if (usedDay == today) prefs.getInt(KEY_USED, 0) else 0,
            lastProblem = prefs.getString(KEY_PROBLEM, null)?.let { runCatching { FoxyScriptRelayProblem.valueOf(it) }.getOrNull() },
            lastOkAtMs = prefs.getLong(KEY_OK_AT, 0L)
        )
    }

    private fun publish() { _state.value = read() }

    fun setEnabled(on: Boolean) {
        prefs.edit().putBoolean(KEY_ON, on).apply(); publish()
    }

    /** Adds a deployment from its ID or its whole /exec link; false when it is neither. */
    fun addDeployment(raw: String): Boolean {
        val id = deploymentIdOf(raw) ?: return false
        val list = _state.value.deployments
        if (id in list) return true
        prefs.edit()
            .putString(KEY_DEPLOYMENTS, (list + id).joinToString("\n"))
            .putBoolean(KEY_ON, true)
            .apply()
        publish()
        return true
    }

    fun removeDeployment(id: String) {
        val list = _state.value.deployments - id
        prefs.edit().putString(KEY_DEPLOYMENTS, list.joinToString("\n")).apply()
        spentUntil.remove(id)
        publish()
    }

    /** A new auth key; every deployment then needs the script pasted again with it. */
    fun regenerateKey() {
        prefs.edit().putString(KEY_AUTH, newAuthKey()).apply(); publish()
    }

    /** The script to paste into Apps Script, with this phone's auth key already in it. */
    fun scriptCode(): String {
        val template = runCatching {
            appContext.assets.open("relay/Code.gs").bufferedReader().use { it.readText() }
        }.getOrDefault("")
        return template.replace("YOUR_AUTH_KEY", _state.value.authKey)
    }

    /**
     * Fetches [url] through the relay, the user's deployments in turn (one whose day is used up is
     * skipped for an hour). Throws when none of them could answer.
     */
    fun fetch(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
        contentType: String? = null
    ): FoxyScriptReply {
        val st = _state.value
        if (st.authKey.isBlank() || st.deployments.isEmpty()) throw IOException("relay: not set up")
        val payload = JSONObject()
            .put("k", st.authKey)
            .put("u", url)
            .put("m", method.uppercase())
            .put("h", JSONObject(headers.filterKeys { it.lowercase() !in SKIP_REQUEST_HEADERS }))
            .put("r", false)
        if (body != null && body.isNotEmpty()) {
            payload.put("b", Base64.getEncoder().encodeToString(body))
            payload.put("ct", contentType ?: "application/json")
        }
        val now = System.currentTimeMillis()
        val order = st.deployments.filter { (spentUntil[it] ?: 0L) <= now }.ifEmpty { st.deployments }
        var last: IOException? = null
        for (id in order) {
            try {
                val text = post(id, payload.toString())
                val reply = parseEnvelope(text)
                count(ok = true)
                return reply
            } catch (e: IOException) {
                last = e
                val problem = problemOf(e.message.orEmpty())
                if (problem != null) note(problem)
                when (quotaSpent(e.message.orEmpty())) {
                    "day" -> spentUntil[id] = now + 60 * 60_000L
                    "now" -> spentUntil[id] = now + 60_000L
                    else -> if (problem == FoxyScriptRelayProblem.UNAUTHORIZED) throw e
                }
            }
        }
        throw last ?: IOException("relay: no deployment answered")
    }

    /** One round trip through the relay to Mozilla's VPN site; the reply's HTTP status, or the failure. */
    fun test(): Result<Int> = runCatching {
        fetch("GET", "https://vpn.mozilla.org/", mapOf("accept" to "text/html")).status
    }

    private fun count(ok: Boolean) {
        val today = LocalDate.now().toString()
        val used = if (prefs.getString(KEY_USED_DAY, null) == today) prefs.getInt(KEY_USED, 0) else 0
        prefs.edit().putString(KEY_USED_DAY, today).putInt(KEY_USED, used + 1).apply {
            if (ok) putLong(KEY_OK_AT, System.currentTimeMillis()).remove(KEY_PROBLEM)
        }.apply()
        publish()
    }

    private fun note(problem: FoxyScriptRelayProblem) {
        prefs.edit().putString(KEY_PROBLEM, problem.name).apply(); publish()
    }

    // ── Transport ───────────────────────────────────────────────────────────────────────────

    /** POSTs [json] to the deployment: fronted through www.google.com first, then straight. */
    private fun post(deploymentId: String, json: String): String {
        val path = "/macros/s/$deploymentId/exec"
        val fronted = runCatching { exchange(FRONT_AT, FRONT_SNI, SCRIPT_HOST, "POST", path, json.toByteArray()) }
        val first = fronted.getOrElse { direct ->
            runCatching { exchange(SCRIPT_HOST, SCRIPT_HOST, SCRIPT_HOST, "POST", path, json.toByteArray()) }
                .getOrElse { throw (it as? IOException) ?: IOException(direct.message, direct) }
        }
        var response = first
        var hops = 0
        // ContentService answers with a redirect to script.googleusercontent.com; HtmlService does not.
        while (response.status in 300..399 && hops++ < 3) {
            val location = response.headers["location"] ?: break
            val uri = URI(location)
            val host = uri.host ?: SCRIPT_HOST
            val target = (uri.rawPath ?: "/") + (uri.rawQuery?.let { "?$it" } ?: "")
            response = runCatching { exchange(FRONT_AT, FRONT_SNI, host, "GET", target, null) }
                .getOrElse { exchange(host, host, host, "GET", target, null) }
        }
        when (response.status) {
            200 -> return response.body.toString(Charsets.UTF_8)
            else -> throw IOException("relay: Apps Script returned HTTP ${response.status}")
        }
    }

    private class RawResponse(val status: Int, val headers: Map<String, String>, val body: ByteArray)

    /** One HTTP/1.1 request over TLS to [dialHost], with [sni] as its TLS name and [host] as Host. */
    private fun exchange(dialHost: String, sni: String, host: String, method: String, path: String, body: ByteArray?): RawResponse {
        val address = InetAddress.getAllByName(dialHost).firstOrNull() ?: throw IOException("no address for $dialHost")
        val plain = socketFactory()
        plain.soTimeout = READ_TIMEOUT_MS
        plain.connect(InetSocketAddress(address, 443), CONNECT_TIMEOUT_MS)
        val tls = (SSLSocketFactory.getDefault() as SSLSocketFactory)
            .createSocket(plain, sni, 443, true) as SSLSocket
        try {
            tls.sslParameters = tls.sslParameters.apply { serverNames = listOf(SNIHostName(sni)) }
            tls.startHandshake()
            if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(sni, tls.session)) {
                throw IOException("relay: Google's certificate did not match $sni")
            }
            val head = buildString {
                append("$method $path HTTP/1.1\r\n")
                append("Host: $host\r\n")
                append("User-Agent: Mozilla/5.0\r\n")
                append("Accept: */*\r\n")
                append("Accept-Encoding: gzip\r\n")
                append("Connection: close\r\n")
                if (body != null) {
                    append("Content-Type: application/json\r\n")
                    append("Content-Length: ${body.size}\r\n")
                }
                append("\r\n")
            }
            val out = tls.outputStream
            out.write(head.toByteArray(Charsets.ISO_8859_1))
            if (body != null) out.write(body)
            out.flush()
            return readResponse(BufferedInputStream(tls.inputStream))
        } finally {
            runCatching { tls.close() }
        }
    }

    private fun readResponse(input: InputStream): RawResponse {
        val statusLine = readLine(input) ?: throw IOException("relay: empty answer")
        val status = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: throw IOException("relay: bad answer")
        val headers = linkedMapOf<String, String>()
        while (true) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val i = line.indexOf(':')
            if (i > 0) headers[line.substring(0, i).trim().lowercase()] = line.substring(i + 1).trim()
        }
        var body = when {
            headers["transfer-encoding"]?.contains("chunked", true) == true -> readChunked(input)
            headers["content-length"] != null -> readFully(input, headers["content-length"]!!.toInt())
            else -> input.readBytes()
        }
        if (headers["content-encoding"]?.contains("gzip", true) == true) {
            body = GZIPInputStream(body.inputStream()).use { it.readBytes() }
        }
        return RawResponse(status, headers, body)
    }

    private fun readLine(input: InputStream): String? {
        val buf = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (buf.size() == 0) null else buf.toString("ISO-8859-1")
            if (b == '\n'.code) return buf.toString("ISO-8859-1").trimEnd('\r')
            buf.write(b)
            if (buf.size() > 16_384) throw IOException("relay: header line too long")
        }
    }

    private fun readFully(input: InputStream, n: Int): ByteArray {
        if (n > MAX_BODY) throw IOException("relay: answer too large")
        val out = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = input.read(out, off, n - off)
            if (r < 0) break
            off += r
        }
        return if (off == n) out else out.copyOf(off)
    }

    private fun readChunked(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        while (true) {
            val sizeLine = readLine(input) ?: break
            val size = sizeLine.substringBefore(';').trim().toIntOrNull(16) ?: break
            if (size == 0) { readLine(input); break }
            if (out.size() + size > MAX_BODY) throw IOException("relay: answer too large")
            out.write(readFully(input, size))
            readLine(input)
        }
        return out.toByteArray()
    }

    companion object {
        private const val PREFS = "foxy_script_relay"
        private const val KEY_ON = "on"
        private const val KEY_AUTH = "auth_key"
        private const val KEY_DEPLOYMENTS = "deployments"
        private const val KEY_USED = "used"
        private const val KEY_USED_DAY = "used_day"
        private const val KEY_PROBLEM = "problem"
        private const val KEY_OK_AT = "ok_at"

        /** What a censor sees: Google's own name, at an address every Google site is served from. */
        const val FRONT_SNI = "www.google.com"
        /** Looked up instead of www.google.com, which Iran's DNS answers with SafeSearch's address. */
        const val FRONT_AT = "www.gstatic.com"
        const val SCRIPT_HOST = "script.google.com"
        /** Google's fetches a day for a personal account's scripts. */
        const val DAILY_QUOTA = 20_000

        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 45_000
        private const val MAX_BODY = 16 * 1024 * 1024

        private val SKIP_REQUEST_HEADERS = setOf(
            "host", "connection", "content-length", "transfer-encoding", "accept-encoding",
            "proxy-connection", "proxy-authorization", "x-forwarded-for", "x-real-ip", "forwarded", "via"
        )

        private val DEPLOYMENT_ID = Regex("^[A-Za-z0-9_-]{20,}$")

        /** The deployment ID out of an ID or a whole /macros/s/<id>/exec link. Pure. */
        fun deploymentIdOf(raw: String): String? {
            val t = raw.trim()
            Regex("/macros/s/([A-Za-z0-9_-]+)").find(t)?.let { return it.groupValues[1] }
            return t.takeIf { DEPLOYMENT_ID.matches(it) }
        }

        fun newAuthKey(): String {
            val bytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }

        /** "day" when Google's daily quota is used up, "now" when it is busy for a moment. Pure. */
        fun quotaSpent(msg: String): String? = when {
            Regex("invoked too many times for one day|bandwidth quota exceeded|quota.*(day|daily)", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> "day"
            Regex("invoked too many times|quota", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> "now"
            else -> null
        }

        /** The user-facing reason for a relay failure, or null when it is only this request. Pure. */
        fun problemOf(msg: String): FoxyScriptRelayProblem? = when {
            Regex("unauthorized", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> FoxyScriptRelayProblem.UNAUTHORIZED
            Regex("invoked too many times|quota", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> FoxyScriptRelayProblem.QUOTA
            msg.contains("HTTP 404") -> FoxyScriptRelayProblem.NOT_FOUND
            Regex("HTTP (302|401|403)").containsMatchIn(msg) -> FoxyScriptRelayProblem.NOT_PUBLIC
            Regex("function not found|doPost", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> FoxyScriptRelayProblem.NOT_OUR_SCRIPT
            Regex("Exception:.*HTML").containsMatchIn(msg) -> FoxyScriptRelayProblem.OLD_SCRIPT
            else -> null
        }

        private fun tryJson(s: String?): JSONObject? =
            if (s == null) null else runCatching { JSONObject(s) }.getOrNull()

        /**
         * Apps Script serves HtmlService output in a page that calls goog.script.init("<escaped JSON>", "", …),
         * whose userHtml field is the relay's envelope. The inner text, or null. Pure.
         */
        fun unwrapAppsScript(text: String): String? {
            val marker = "goog.script.init(\""
            val i = text.indexOf(marker)
            if (i < 0) return null
            val start = i + marker.length
            val end = text.indexOf("\", \"\", undefined", start)
            if (end < 0) return null
            val inner = text.substring(start, end)
                .replace(Regex("\\\\x([0-9a-fA-F]{2})")) { it.groupValues[1].toInt(16).toChar().toString() }
                .replace("\\\\", "\\")
                .replace("\\/", "/")
            return tryJson(inner)?.optString("userHtml")?.takeIf { it.isNotEmpty() }
        }

        /** The script's answer: the target's status, headers and body, or why it refused. Pure. */
        fun parseEnvelope(text: String): FoxyScriptReply {
            val obj = tryJson(text) ?: tryJson(unwrapAppsScript(text))
                ?: tryJson(Regex("\\{[\\s\\S]*\\}").find(text)?.value)
            if (obj == null) {
                val thrown = Regex("font-family:monospace[^>]*>([^<]+)").find(text)?.groupValues?.get(1)
                if (thrown != null) {
                    val clean = thrown.replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<")
                        .replace("&gt;", ">").replace("&amp;", "&")
                    throw IOException("relay: ${clean.take(200)}")
                }
                throw IOException("relay: response wasn't the expected JSON (${text.take(120).replace(Regex("\\s+"), " ")}…)")
            }
            if (obj.has("e")) throw IOException("relay: ${obj.optString("e")}")
            var body = Base64.getDecoder().decode(obj.optString("b", ""))
            if (obj.optInt("gz", 0) == 1) body = GZIPInputStream(body.inputStream()).use { it.readBytes() }
            val headers = mutableListOf<Pair<String, String>>()
            obj.optJSONObject("h")?.let { h ->
                h.keys().forEach { k ->
                    if (k.lowercase() in HOP_HEADERS) return@forEach
                    val v = h.get(k)
                    if (v is org.json.JSONArray) for (j in 0 until v.length()) headers += k to v.optString(j)
                    else headers += k to v.toString()
                }
            }
            return FoxyScriptReply(obj.optInt("s", 200), headers, body)
        }

        private val HOP_HEADERS = setOf("content-length", "content-encoding", "transfer-encoding", "connection", "keep-alive")
    }
}

data class FoxyScriptRelayState(
    val enabled: Boolean = false,
    val authKey: String = "",
    val deployments: List<String> = emptyList(),
    val usedToday: Int = 0,
    val lastProblem: FoxyScriptRelayProblem? = null,
    val lastOkAtMs: Long = 0L
)

enum class FoxyScriptRelayProblem { UNAUTHORIZED, QUOTA, NOT_FOUND, NOT_PUBLIC, NOT_OUR_SCRIPT, OLD_SCRIPT }

class FoxyScriptReply(val status: Int, val headers: List<Pair<String, String>>, val body: ByteArray)
