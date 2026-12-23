package com.carbonvpn.app.foxy

import android.content.Context
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class FoxyGuardianEndpoints(
    val token: String = "https://vpn.mozilla.org/api/v1/fpn/token",
    val status: String = "https://vpn.mozilla.org/api/v1/fpn/status",
    val activate: String = "https://vpn.mozilla.org/api/v1/fpn/activate"
)

data class FoxyControlPlaneEndpoints(
    val oauthToken: String = "https://oauth.accounts.firefox.com/v1/token",
    val oauthFallback: String = "https://api.accounts.firefox.com/v1/oauth/token",
    val authorization: String = "https://api.accounts.firefox.com/v1/oauth/authorization",
    val recoveryStatus: String = "https://api.accounts.firefox.com/v1/recovery_email/status",
    val sessionDestroy: String = "https://api.accounts.firefox.com/v1/session/destroy",
    val login: String = "https://accounts.firefox.com/?context=fx_desktop_v3&service=sync&action=email"
)

data class FoxyRemoteEndpoints(
    val guardian: FoxyGuardianEndpoints = FoxyGuardianEndpoints(),
    val controlPlane: FoxyControlPlaneEndpoints = FoxyControlPlaneEndpoints(),
    val serverList: String = "https://firefox.settings.services.mozilla.com/v1/buckets/main/collections/vpn-serverlist/records",
    val productDetails: String = "https://product-details.mozilla.org/1.0/firefox_versions.json",
    val exitCheck: String = FOXY_DEFAULT_EXIT_CHECK_URL,
    val latencyProbe: String = FOXY_DEFAULT_LATENCY_PROBE_URL
)

data class FoxyConfigSnapshot(
    val version: Int = 9,
    val endpoints: FoxyRemoteEndpoints = FoxyRemoteEndpoints(),
    val relayerRoutes: Set<String> = setOf("guardian", "fxa", "config", "server_list"),
    val relayers: Map<String, String> = mapOf(
        "cloudflare" to "relayer.foxyvpn.workers.dev",
        "vercel" to "relayer.foxyvpn.vercel.app"
    ),
    val failoverCodes: Set<Int> = setOf(406, 451),
    val controlPlaneUserAgentTemplate: String = "MozillaVPN/2.24.0 (sys:android {android_version})",
    val browserUserAgentTemplate: String = "Mozilla/5.0 (Android {android_version}; Mobile; rv:159.0) Gecko/159.0 Firefox/159.0",
    val controlPlaneHeaders: Map<String, String> = mapOf(
        "User-Agent" to "MozillaVPN/2.24.0 (sys:android {android_version})",
        "Accept" to "application/json",
        "Accept-Encoding" to "identity"
    ),
    val guardianHeaders: Map<String, String> = mapOf(
        "User-Agent" to "MozillaVPN/2.24.0 (sys:android {android_version})",
        "Accept" to "application/json",
        "Accept-Encoding" to "identity",
        "Cache-Control" to "max-age=0"
    ),
    val solverHeaders: Map<String, String> = mapOf(
        "User-Agent" to "MozillaVPN/2.24.0 (sys:android {android_version})",
        "Accept" to "application/json",
        "Accept-Encoding" to "identity"
    )
) {
    fun resolvePlaceholders(raw: String): String {
        val androidVer = Build.VERSION.RELEASE?.trim()?.takeIf { it.isNotEmpty() } ?: "14"
        val sdkVer = Build.VERSION.SDK_INT.toString()
        return raw
            .replace("\${android_version}", androidVer, ignoreCase = true)
            .replace("{android_version}", androidVer, ignoreCase = true)
            .replace("\${os_version}", androidVer, ignoreCase = true)
            .replace("{os_version}", androidVer, ignoreCase = true)
            .replace("\${android_sdk}", sdkVer, ignoreCase = true)
            .replace("{android_sdk}", sdkVer, ignoreCase = true)
    }

    fun resolvedControlPlaneHeaders(): Map<String, String> =
        controlPlaneHeaders.mapValues { (_, v) -> resolvePlaceholders(v) }

    fun resolvedGuardianHeaders(): Map<String, String> =
        guardianHeaders.mapValues { (_, v) -> resolvePlaceholders(v) }

    fun resolvedSolverHeaders(): Map<String, String> =
        solverHeaders.mapValues { (_, v) -> resolvePlaceholders(v) }

    fun formattedControlPlaneUa(): String = resolvePlaceholders(controlPlaneUserAgentTemplate)

    fun formattedSolverUa(): String =
        solverHeaders["User-Agent"]?.takeIf { it.isNotBlank() }?.let(::resolvePlaceholders)
            ?: formattedBrowserUa()

    fun formattedBrowserUa(firefoxMajor: Int? = null): String {
        val base = resolvePlaceholders(browserUserAgentTemplate)
        return if (firefoxMajor != null && firefoxMajor in 100..999) {
            base
                .replace(Regex("""rv:\d+\.0"""), "rv:$firefoxMajor.0")
                .replace(Regex("""Gecko/\d+\.0"""), "Gecko/$firefoxMajor.0")
                .replace(Regex("""Firefox/\d+\.0"""), "Firefox/$firefoxMajor.0")
        } else {
            base
        }
    }
}

object FoxyRemoteConfig {
    const val PRIMARY_URL = "https://raw.githubusercontent.com/Vauth/FoxyConfig/main/config.json"
    const val FALLBACK_URL = "https://cdn.jsdelivr.net/gh/Vauth/FoxyConfig@main/config.json"

    private const val CACHE_FILE = "foxy_remote_config.json"
    private const val REFRESH_COOLDOWN_MS = 60_000L

    private val refreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshInFlight = AtomicBoolean(false)
    private val lastRefreshAttemptMs = AtomicLong(0L)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    var snapshot: FoxyConfigSnapshot = FoxyConfigSnapshot()
        private set

    @Volatile
    var cachedFirefoxMajor: Int? = null
        private set

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        runCatching {
            val file = File(ctx.filesDir, CACHE_FILE)
            if (file.isFile) {
                val parsed = parseConfigJson(file.readText())
                snapshot = parsed
            }
        }
    }

    fun parseConfigJson(jsonText: String): FoxyConfigSnapshot {
        val root = JSONObject(jsonText)
        val version = root.optInt("version", 3)
        val ep = root.optJSONObject("endpoints")
        val guardianObj = ep?.optJSONObject("guardian")
        val cpObj = ep?.optJSONObject("controlPlane")

        val guardian = FoxyGuardianEndpoints(
            token = validateHttpsUrl(guardianObj?.optString("token"))
                ?: "https://vpn.mozilla.org/api/v1/fpn/token",
            status = validateHttpsUrl(guardianObj?.optString("status"))
                ?: "https://vpn.mozilla.org/api/v1/fpn/status",
            activate = validateHttpsUrl(guardianObj?.optString("activate"))
                ?: "https://vpn.mozilla.org/api/v1/fpn/activate"
        )
        val controlPlane = FoxyControlPlaneEndpoints(
            oauthToken = validateHttpsUrl(cpObj?.optString("oauthToken"))
                ?: "https://oauth.accounts.firefox.com/v1/token",
            oauthFallback = validateHttpsUrl(cpObj?.optString("oauthFallback"))
                ?: "https://api.accounts.firefox.com/v1/oauth/token",
            authorization = validateHttpsUrl(cpObj?.optString("authorization"))
                ?: "https://api.accounts.firefox.com/v1/oauth/authorization",
            recoveryStatus = validateHttpsUrl(cpObj?.optString("recoveryStatus"))
                ?: "https://api.accounts.firefox.com/v1/recovery_email/status",
            sessionDestroy = validateHttpsUrl(cpObj?.optString("sessionDestroy"))
                ?: "https://api.accounts.firefox.com/v1/session/destroy",
            login = validateHttpsUrl(cpObj?.optString("login"))
                ?: "https://accounts.firefox.com/?context=fx_desktop_v3&service=sync&action=email"
        )
        val endpoints = FoxyRemoteEndpoints(
            guardian = guardian,
            controlPlane = controlPlane,
            serverList = validateHttpsUrl(ep?.optString("serverList"))
                ?: "https://firefox.settings.services.mozilla.com/v1/buckets/main/collections/vpn-serverlist/records",
            productDetails = validateHttpsUrl(ep?.optString("productDetails"))
                ?: "https://product-details.mozilla.org/1.0/firefox_versions.json",
            exitCheck = validateHttpsUrl(ep?.optString("exitCheck")) ?: FOXY_DEFAULT_EXIT_CHECK_URL,
            latencyProbe = validateHttpsUrl(ep?.optString("latencyProbe")) ?: FOXY_DEFAULT_LATENCY_PROBE_URL
        )

        val relayerRoutes = parseStringSet(root.optJSONArray("relayerRoutes"))
            .ifEmpty { setOf("guardian", "fxa", "config", "server_list") }
        val relayersMap = linkedMapOf<String, String>()
        root.optJSONObject("relayers")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val host = sanitizeRelayerHost(obj.optString(key))
                if (host != null) {
                    relayersMap[key.lowercase()] = host
                }
            }
        }
        val effectiveRelayers = relayersMap.ifEmpty {
            mapOf(
                "cloudflare" to "relayer.foxyvpn.workers.dev",
                "vercel" to "relayer.foxyvpn.vercel.app"
            )
        }
        val failoverCodes = parseIntSet(root.optJSONArray("failoverCodes"))
            .ifEmpty { setOf(406, 451) }

        val cpHeaders = parseHeadersMap(root.optJSONObject("controlPlane")?.optJSONObject("headers"))
            .ifEmpty { FoxyConfigSnapshot().controlPlaneHeaders }
        val cpUa = cpHeaders["User-Agent"]?.takeIf { it.isNotBlank() }
            ?: "MozillaVPN/2.24.0 (sys:android {android_version})"

        val guardianHeaders = parseHeadersMap(root.optJSONObject("guardian")?.optJSONObject("headers"))
            .ifEmpty { FoxyConfigSnapshot().guardianHeaders }
        val solverHeaders = parseHeadersMap(root.optJSONObject("solver")?.optJSONObject("headers"))
            .ifEmpty { FoxyConfigSnapshot().solverHeaders }

        val browserHeaders = root.optJSONObject("browser")?.optJSONObject("headers")
        val browserUa = browserHeaders?.optString("User-Agent")?.takeIf { it.isNotBlank() }
            ?: "Mozilla/5.0 (Android {android_version}; Mobile; rv:159.0) Gecko/159.0 Firefox/159.0"

        return FoxyConfigSnapshot(
            version = version,
            endpoints = endpoints,
            relayerRoutes = relayerRoutes,
            relayers = effectiveRelayers,
            failoverCodes = failoverCodes,
            controlPlaneUserAgentTemplate = cpUa,
            browserUserAgentTemplate = browserUa,
            controlPlaneHeaders = cpHeaders,
            guardianHeaders = guardianHeaders,
            solverHeaders = solverHeaders
        )
    }

    fun triggerRefresh(client: OkHttpClient? = null) {
        val now = System.currentTimeMillis()
        if (now - lastRefreshAttemptMs.get() < REFRESH_COOLDOWN_MS) return
        if (!refreshInFlight.compareAndSet(false, true)) return
        lastRefreshAttemptMs.set(now)
        refreshScope.launch {
            try {
                sync(client)
            } finally {
                refreshInFlight.set(false)
            }
        }
    }

    private fun parseHeadersMap(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val out = linkedMapOf<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = obj.optString(key, "").trim()
            if (key.isNotBlank() && value.isNotEmpty() && !key.contains('\r') && !key.contains('\n')) {
                out[key] = value
            }
        }
        return out
    }

    fun sync(client: OkHttpClient? = null): Boolean {
        val http = client ?: OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
        val urls = listOf(PRIMARY_URL, FALLBACK_URL)
        for (url in urls) {
            val raw = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("User-Agent", snapshot.formattedControlPlaneUa())
                    .build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val body = resp.body?.string()?.trim().orEmpty()
                    if (body.length > 512 * 1024) null else body
                }
            }.getOrNull() ?: continue

            val parsed = runCatching { parseConfigJson(raw) }.getOrNull() ?: continue
            snapshot = parsed
            appContext?.let { ctx ->
                runCatching { File(ctx.filesDir, CACHE_FILE).writeText(raw) }
            }
            refreshFirefoxMajor(http)
            return true
        }
        return false
    }

    private fun refreshFirefoxMajor(client: OkHttpClient) {
        val url = snapshot.endpoints.productDetails
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                val nightly = json.optString("FIREFOX_NIGHTLY", "")
                val release = json.optString("LATEST_FIREFOX_VERSION", "")
                val picked = nightly.ifBlank { release }
                val major = picked.substringBefore('.').toIntOrNull()
                if (major != null && major in 100..999) {
                    cachedFirefoxMajor = major
                }
            }
        }
    }

    private fun parseStringSet(array: JSONArray?): Set<String> {
        if (array == null) return emptySet()
        val out = linkedSetOf<String>()
        for (i in 0 until array.length()) {
            val item = array.optString(i).trim()
            if (item.isNotEmpty()) out += item
        }
        return out
    }

    private fun parseIntSet(array: JSONArray?): Set<Int> {
        if (array == null) return emptySet()
        val out = linkedSetOf<Int>()
        for (i in 0 until array.length()) {
            val value = array.optInt(i, -1)
            if (value in 100..599) out += value
        }
        return out
    }

    private fun validateHttpsUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        return trimmed.takeIf { it.startsWith("https://", ignoreCase = true) && it.length <= 2048 }
    }

    private fun sanitizeRelayerHost(raw: String?): String? {
        val trimmed = raw?.trim()?.removePrefix("https://")?.removePrefix("http://")?.trimEnd('/')
            ?: return null
        if (trimmed.isBlank() || trimmed.contains(' ') || trimmed.contains('/')) return null
        return trimmed
    }
}
