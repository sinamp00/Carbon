package com.carbonvpn.app.foxy

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class FoxyRelayerInterceptor(
    private val settingsStore: FoxySettingsStore,
    /** The user's own Apps Script relay, the last way to reach Mozilla's servers (see [FoxyAppsScriptRelay]). */
    private val scriptRelay: () -> FoxyAppsScriptRelay? = { null }
) : Interceptor {

    private val routePreferRelayerUntilMs = ConcurrentHashMap<String, Long>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val relay = scriptRelay()?.takeIf { it.usable }
        if (relay == null || classifyRoute(original.url) == null) return interceptInner(chain)
        val result = try {
            interceptInner(chain)
        } catch (e: IOException) {
            return viaScript(relay, original) ?: throw e
        }
        // Mozilla refuses some networks' region outright; the script asks from Google's servers.
        if (result.code == 451) {
            viaScript(relay, original)?.let { result.close(); return it }
        }
        return result
    }

    /** [original] fetched by the user's Apps Script relay, or null when it could not answer. */
    private fun viaScript(relay: FoxyAppsScriptRelay, original: Request): Response? {
        val body = original.body?.let { b ->
            val buf = okio.Buffer()
            runCatching { b.writeTo(buf) }.getOrNull() ?: return null
            buf.readByteArray()
        }
        val headers = original.headers.associate { (k, v) -> k to v }
        val reply = runCatching {
            relay.fetch(original.method, original.url.toString(), headers, body, original.body?.contentType()?.toString())
        }.getOrNull() ?: return null
        val type = reply.headers.firstOrNull { it.first.equals("content-type", true) }?.second
        val builder = Response.Builder()
            .request(original)
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(reply.status)
            .message("")
            .body(reply.body.toResponseBody(type?.toMediaTypeOrNull()))
        reply.headers.forEach { (k, v) -> runCatching { builder.addHeader(k, v) } }
        builder.header("X-Carbon-Relay", "apps-script")
        return builder.build()
    }

    private fun interceptInner(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val snap = settingsStore.current
        if (snap.relayerProvider == FoxyRelayerProvider.DIRECT) {
            return chain.proceed(original)
        }

        val remote = FoxyRemoteConfig.snapshot
        val route = classifyRoute(original.url)
        val enabledRoutes = normalizeRelayerRoutes(snap.relayedEndpoints.ifEmpty { remote.relayerRoutes })
        val routeRelayed = route != null && route in enabledRoutes
        val relayerHosts = resolveRelayerCandidates(snap, remote)

        // Avoid recursive relayer wrapping
        if (relayerHosts.any { it.equals(original.url.host, ignoreCase = true) }) {
            return chain.proceed(original)
        }

        if (snap.relayerProvider != FoxyRelayerProvider.AUTOMATIC && routeRelayed && relayerHosts.isNotEmpty()) {
            var lastFailureCode: Int? = null
            for (relayerBase in relayerHosts) {
                val relayedUrl = buildRelayedUrl(relayerBase, original.url) ?: continue
                val relayedReq = rewriteRequest(original, relayedUrl)
                val response = runCatching { chain.proceed(relayedReq) }.getOrNull()
                if (response != null) {
                    if (response.header("X-Relay-Error") != null) {
                        lastFailureCode = response.code
                        response.close()
                        if (!snap.relayerFailoverEnabled) break
                        continue
                    }
                    if (response.isSuccessful || !snap.relayerFailoverEnabled) {
                        return response
                    }
                    if (response.code !in remote.failoverCodes && response.code < 500) {
                        return response
                    }
                    lastFailureCode = response.code
                    response.close()
                } else if (!snap.relayerFailoverEnabled) {
                    break
                }
            }
            if (!snap.relayerFailoverEnabled) {
                throw IOException("Relayer request failed (HTTP ${lastFailureCode ?: 502})")
            }
            // Fall through to direct attempt if failover enabled and all relayers failed
            return chain.proceed(original)
        }

        // AUTOMATIC mode: try relayer directly when recent direct probes failed/blocked for this route,
        // otherwise probe direct with bounded timeouts so blackholed paths fail over quickly.
        val nowMs = System.currentTimeMillis()
        val preferRelayerFirst = route != null &&
            routeRelayed &&
            snap.relayerFailoverEnabled &&
            relayerHosts.isNotEmpty() &&
            (routePreferRelayerUntilMs[route] ?: 0L) > nowMs

        if (preferRelayerFirst) {
            tryRelayerCandidates(chain, original, remote, relayerHosts)?.let { return it }
            routePreferRelayerUntilMs.remove(route)
        }

        var directFailoverCode: Int? = null
        var directError: IOException? = null
        try {
            val directChain = if (snap.relayerFailoverEnabled && relayerHosts.isNotEmpty() && (routeRelayed || route != null)) {
                runCatching {
                    chain.withConnectTimeout(AUTO_DIRECT_PROBE_CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                        .withReadTimeout(AUTO_DIRECT_PROBE_READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                }.getOrDefault(chain)
            } else {
                chain
            }
            val directResponse = directChain.proceed(original)
            val code = directResponse.code
            val shouldFailover = snap.relayerFailoverEnabled &&
                (code in remote.failoverCodes || (routeRelayed && code in setOf(403, 406, 451)))
            if (!shouldFailover) {
                if (route != null) routePreferRelayerUntilMs.remove(route)
                return directResponse
            }
            directFailoverCode = code
            directResponse.close()
        } catch (ioe: IOException) {
            directError = ioe
            if (!snap.relayerFailoverEnabled || (!routeRelayed && route == null)) {
                throw ioe
            }
        }

        tryRelayerCandidates(chain, original, remote, relayerHosts)?.let { relayed ->
            if (route != null) {
                routePreferRelayerUntilMs[route] = System.currentTimeMillis() + RELAYER_AFFINITY_TTL_MS
            }
            return relayed
        }

        if (directError != null) throw directError
        if (directFailoverCode != null) {
            throw IOException("Direct request failed with HTTP $directFailoverCode and all candidate relayers failed")
        }
        return chain.proceed(original)
    }

    private fun tryRelayerCandidates(
        chain: Interceptor.Chain,
        original: Request,
        remote: FoxyConfigSnapshot,
        relayerHosts: List<String>
    ): Response? {
        for (relayerBase in relayerHosts) {
            val relayedUrl = buildRelayedUrl(relayerBase, original.url) ?: continue
            val relayedReq = rewriteRequest(original, relayedUrl)
            try {
                val resp = chain.proceed(relayedReq)
                if (resp.header("X-Relay-Error") != null) {
                    resp.close()
                    continue
                }
                if (resp.isSuccessful || resp.code !in remote.failoverCodes) {
                    return resp
                }
                resp.close()
            } catch (_: IOException) {
                // Try next relayer candidate
            }
        }
        return null
    }

    private fun rewriteRequest(original: Request, relayedUrl: HttpUrl): Request =
        original.newBuilder()
            .url(relayedUrl)
            .header("X-Foxy-Target-Host", original.url.host)
            .build()

    companion object {
        private const val AUTO_DIRECT_PROBE_CONNECT_TIMEOUT_MS = 3_000
        private const val AUTO_DIRECT_PROBE_READ_TIMEOUT_MS = 5_000
        private const val RELAYER_AFFINITY_TTL_MS = 600_000L

        fun classifyRoute(url: HttpUrl): String? {
            val host = url.host.lowercase()
            return when {
                host == "vpn.mozilla.org" || host.endsWith(".vpn.mozilla.org") -> "guardian"
                host == "accounts.firefox.com" || host.endsWith(".accounts.firefox.com") -> "controlPlane"
                host == "firefox.settings.services.mozilla.com" -> "serverList"
                host == "raw.githubusercontent.com" || host == "cdn.jsdelivr.net" -> "config"
                else -> null
            }
        }

        fun normalizeRelayerRoutes(rawRoutes: Set<String>): Set<String> {
            val normalized = linkedSetOf<String>()
            rawRoutes.forEach { raw ->
                when (raw.trim().lowercase()) {
                    "fxa", "controlplane", "control_plane" -> {
                        normalized += "controlPlane"
                        normalized += "fxa"
                    }
                    "server_list", "serverlist" -> {
                        normalized += "serverList"
                        normalized += "server_list"
                    }
                    "guardian" -> normalized += "guardian"
                    "config" -> normalized += "config"
                    else -> if (raw.isNotBlank()) normalized += raw.trim()
                }
            }
            return normalized
        }

        fun resolveRelayerCandidates(
            snap: FoxySettingsSnapshot,
            remote: FoxyConfigSnapshot
        ): List<String> {
            val cloudflare = remote.relayers["cloudflare"]
            val vercel = remote.relayers["vercel"]
            val custom = snap.customRelayerUrl.trim().takeIf { FoxySettingsStore.isValidRelayerUrl(it) }
            val out = linkedSetOf<String>()
            when (snap.relayerProvider) {
                FoxyRelayerProvider.CLOUDFLARE -> {
                    cloudflare?.let(out::add)
                    if (snap.relayerFailoverEnabled) {
                        vercel?.let(out::add)
                        custom?.let(out::add)
                    }
                }
                FoxyRelayerProvider.VERCEL -> {
                    vercel?.let(out::add)
                    if (snap.relayerFailoverEnabled) {
                        cloudflare?.let(out::add)
                        custom?.let(out::add)
                    }
                }
                FoxyRelayerProvider.CUSTOM -> {
                    custom?.let(out::add)
                    if (snap.relayerFailoverEnabled) {
                        cloudflare?.let(out::add)
                        vercel?.let(out::add)
                    }
                }
                FoxyRelayerProvider.AUTOMATIC -> {
                    custom?.let(out::add)
                    cloudflare?.let(out::add)
                    vercel?.let(out::add)
                }
                FoxyRelayerProvider.DIRECT -> Unit
            }
            return out.toList()
        }

        fun buildRelayedUrl(relayerBase: String, targetUrl: HttpUrl): HttpUrl? {
            val trimmed = relayerBase.trim().trimEnd('/')
            if (trimmed.isEmpty()) return null
            val normalized = if (trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true)
            ) trimmed else "https://$trimmed"
            val base = normalized.toHttpUrlOrNull() ?: return null
            if (!base.isHttps) return null
            val encodedTarget = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(targetUrl.toString().toByteArray(Charsets.UTF_8))
            return base.newBuilder()
                .addQueryParameter("url", encodedTarget)
                .build()
        }
    }
}
