package com.carbonvpn.app.foxy

import android.webkit.CookieManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class FoxyFastlyChallengeError(message: String) : Exception(message)

/**
 * Handles Fastly Bot Management / Shield challenge pages (`/_fs-ch-*`) and HTTP 406 rejections
 * encountered on Firefox Accounts & Mozilla Guardian endpoints, aligned with FoxyVPN v2.0.4.
 */
object FoxyFastlyChallengeSolver {

    private val CHALLENGE_PREFIX_REGEX = Regex("""/_fs-ch-[A-Za-z0-9_-]+""")
    private val CHALLENGE_PATH_REGEX = Regex("""(/_fs-ch-[A-Za-z0-9_-]+(?:/[A-Za-z0-9_./-]*)?)""")
    private val INIT_CALL_REGEX = Regex("""\binit\s*\(\s*\[""")
    private val NONCE_REGEX = Regex("""["']?(?:nonce|challenge|seed)["']?\s*[:=]\s*["']([A-Za-z0-9+/=._-]+)["']""")
    private val DIFFICULTY_REGEX = Regex("""["']?difficulty["']?\s*[:=]\s*(\d+)""")
    private val TOKEN_REGEX = Regex("""["']?token["']?\s*[:=]\s*["']([^"']{8,512})["']""")

    private const val POW_ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    private const val HTML_ACCEPT = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
    private const val SOLVE_TIMEOUT_SECONDS = 60L
    private const val MAX_POST_BACK_ROUNDS = 8
    private const val MAX_POW_ITERATIONS = 5_000_000L

    private val solverMutex = Mutex()

    fun isFastlyChallengeResponse(code: Int, body: String): Boolean {
        if (code == 406) return true
        if (code !in setOf(403, 429, 503)) return false
        return body.contains("/_fs-ch-", ignoreCase = true) ||
            body.contains("fs-challenge", ignoreCase = true)
    }

    private fun isChallengePage(text: String): Boolean =
        text.length in 1..2_000_000 &&
            CHALLENGE_PREFIX_REGEX.containsMatchIn(text) &&
            (text.contains("Client Challenge", ignoreCase = true) ||
                text.contains("script.js") ||
                text.contains("fst-post-back"))

    private fun allowedHosts(): Set<String> {
        val hosts = linkedSetOf(
            "vpn.mozilla.org",
            "api.accounts.firefox.com",
            "oauth.accounts.firefox.com",
            "accounts.firefox.com"
        )
        val endpoints = FoxyRemoteConfig.snapshot.endpoints
        listOf(
            endpoints.controlPlane.login,
            endpoints.controlPlane.recoveryStatus,
            endpoints.controlPlane.sessionDestroy,
            endpoints.controlPlane.oauthToken,
            endpoints.controlPlane.oauthFallback,
            endpoints.controlPlane.authorization,
            endpoints.guardian.token,
            endpoints.guardian.status,
            endpoints.guardian.activate,
            endpoints.serverList,
            endpoints.productDetails
        ).forEach { url ->
            runCatching { url.toHttpUrl().host }.getOrNull()?.let { hosts.add(it) }
        }
        return hosts
    }

    suspend fun executeWithChallengeRetry(
        client: OkHttpClient,
        request: Request,
        userAgentOverride: String? = null,
        syncCookieJar: ((HttpUrl, List<Cookie>) -> Unit)? = null
    ): Response {
        var current = client.newCall(request).awaitResponse()
        var attempts = 1
        while (current.code in setOf(403, 406, 429, 503) && attempts < 5) {
            val peekBytes = runCatching { current.peekBody(256L * 1024L).string() }.getOrDefault("")
            if (!isFastlyChallengeResponse(current.code, peekBytes)) {
                return current
            }
            val solved = try {
                val jsSolved = runCatching {
                    solveAndInstall(
                        baseClient = client,
                        challengedOrigin = "${request.url.scheme}://${request.url.host}",
                        userAgent = userAgentOverride ?: FoxyRemoteConfig.snapshot.formattedControlPlaneUa(),
                        syncCookieJar = syncCookieJar
                    )
                    true
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                }.getOrDefault(false)
                jsSolved || attemptSolveLegacyPowChallenge(client, request, peekBytes)
            } catch (cancelled: CancellationException) {
                current.close()
                throw cancelled
            }
            if (!solved) {
                if (current.code == 406) {
                    FoxyRemoteConfig.triggerRefresh(client)
                }
                return current
            }
            current.close()
            current = client.newCall(request).awaitResponse()
            attempts++
        }
        if (current.code == 406) {
            FoxyRemoteConfig.triggerRefresh(client)
        }
        return current
    }

    suspend fun solveAndInstall(
        baseClient: OkHttpClient,
        challengedOrigin: String? = null,
        userAgent: String = FoxyRemoteConfig.snapshot.formattedControlPlaneUa(),
        syncCookieJar: ((HttpUrl, List<Cookie>) -> Unit)? = null
    ) = withTimeout(90_000L) {
        solverMutex.withLock {
            withContext(Dispatchers.IO) {
                val origin = (challengedOrigin ?: "https://api.accounts.firefox.com").toHttpUrl()
                val trustedHosts = allowedHosts()
                require(
                    origin.scheme == "https" &&
                        origin.port == 443 &&
                        origin.username.isEmpty() &&
                        origin.password.isEmpty() &&
                        origin.host in trustedHosts
                ) {
                    "Untrusted challenge origin"
                }
                val base = "https://${origin.host}"
                val solverHeaders = FoxyRemoteConfig.snapshot.resolvedSolverHeaders()
                val solverConfigUA = solverHeaders["User-Agent"]
                val defaultBase = FoxyRemoteConfig.snapshot.endpoints.controlPlane.oauthToken
                    .toHttpUrlOrNull()?.let { "https://${it.host}" } ?: "https://api.accounts.firefox.com"
                val bases = listOf(
                    base,
                    defaultBase,
                    "https://api.accounts.firefox.com",
                    "https://accounts.firefox.com"
                ).distinct()
                val candidateUAs = listOfNotNull(
                    solverConfigUA,
                    FoxyRemoteConfig.snapshot.formattedBrowserUa(FoxyRemoteConfig.cachedFirefoxMajor),
                    userAgent.takeIf { it.isNotBlank() }
                ).distinct()
                var lastError: FoxyFastlyChallengeError? = null
                for (candidateBase in bases) {
                    for (candidateUA in candidateUAs) {
                        try {
                            if (solveChallengeOnHost(baseClient, candidateBase, candidateUA, syncCookieJar)) {
                                return@withContext
                            }
                        } catch (cancellation: CancellationException) {
                            throw cancellation
                        } catch (error: FoxyFastlyChallengeError) {
                            lastError = error
                        } catch (e: Exception) {
                            lastError = FoxyFastlyChallengeError("Error probing $candidateBase: ${e.message}")
                        }
                    }
                }
                throw lastError ?: FoxyFastlyChallengeError("Host did not serve a Fastly challenge page")
            }
        }
    }

    private fun baseOrigin(prefixUrl: String): String {
        val idx = prefixUrl.indexOf("/_fs-ch-")
        return if (idx > 0) prefixUrl.substring(0, idx) else prefixUrl
    }

    private fun newSolverClient(
        baseClient: OkHttpClient,
        solverJar: FoxyControlPlaneHttp.InMemoryCookieJar
    ): OkHttpClient = baseClient.newBuilder()
        .cookieJar(solverJar)
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(SOLVE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(SOLVE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    private suspend fun solveChallengeOnHost(
        baseClient: OkHttpClient,
        base: String,
        userAgent: String,
        syncCookieJar: ((HttpUrl, List<Cookie>) -> Unit)?
    ): Boolean {
        val solverJar = FoxyControlPlaneHttp.InMemoryCookieJar()
        val solver = newSolverClient(baseClient, solverJar)
        val pageUrl = "$base/"
        val page = try {
            fetchText(solver, pageUrl, userAgent = userAgent, allowChallenge = true)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            return false
        }
        if (!isChallengePage(page)) return false
        solveChallengePage(page, base, userAgent, solver, solverJar, syncCookieJar)
        return true
    }

    private suspend fun fetchText(
        client: OkHttpClient,
        url: String,
        accept: String = HTML_ACCEPT,
        userAgent: String,
        allowChallenge: Boolean = false
    ): String {
        val builder = Request.Builder().url(url)
        val solverHeaders = FoxyRemoteConfig.snapshot.resolvedSolverHeaders()
        for ((key, value) in solverHeaders) {
            builder.header(key, value)
        }
        val effectiveUA = solverHeaders["User-Agent"] ?: userAgent
        val request = builder
            .header("User-Agent", effectiveUA)
            .header("Accept", accept)
            .build()
        client.newCall(request).awaitResponse().use { response ->
            val text = response.readBoundedBodyString()
            if (!response.isSuccessful && !(allowChallenge && isChallengePage(text))) {
                throw FoxyFastlyChallengeError("Challenge page returned HTTP ${response.code}")
            }
            return text
        }
    }

    private suspend fun solveChallengePage(
        page: String,
        base: String,
        userAgent: String,
        solver: OkHttpClient,
        solverJar: FoxyControlPlaneHttp.InMemoryCookieJar,
        syncCookieJar: ((HttpUrl, List<Cookie>) -> Unit)?
    ) {
        val pageUrl = "$base/"
        val prefixMatch = CHALLENGE_PREFIX_REGEX.find(page)
            ?: throw FoxyFastlyChallengeError("Challenge asset prefix not found on $base")
        val prefixUrl = base + prefixMatch.value
        val script = fetchText(solver, "$prefixUrl/script.js?reload=true", userAgent = userAgent)
        var (challenges, token) = parseChallengeInit(script, prefixMatch.value)

        repeat(MAX_POST_BACK_ROUNDS) {
            val answers = JSONArray()
            for (i in 0 until challenges.length()) {
                answers.put(
                    answerChallenge(
                        solver = solver,
                        prefixUrl = prefixUrl,
                        token = token,
                        challenge = challenges.getJSONObject(i),
                        userAgent = userAgent
                    )
                )
            }
            val postBody = JSONObject().apply {
                put("token", token)
                put("data", answers)
            }.toString().toRequestBody("application/json".toMediaType())

            val builder = Request.Builder().url("$prefixUrl/fst-post-back")
            val solverHeaders = FoxyRemoteConfig.snapshot.resolvedSolverHeaders()
            for ((key, value) in solverHeaders) {
                builder.header(key, value)
            }
            val effectiveUA = solverHeaders["User-Agent"] ?: userAgent
            val request = builder
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("User-Agent", effectiveUA)
                .header("Origin", baseOrigin(prefixUrl))
                .post(postBody)
                .build()

            solver.newCall(request).awaitResponse().use { response ->
                if (!response.isSuccessful) {
                    throw FoxyFastlyChallengeError("Challenge post-back returned HTTP ${response.code}")
                }
                val body = JSONObject(response.readBoundedBodyString())
                if (body.optString("status") == "success") {
                    val verificationPage = fetchText(solver, pageUrl, userAgent = userAgent, allowChallenge = true)
                    if (isChallengePage(verificationPage)) {
                        throw FoxyFastlyChallengeError("Challenge cookie not accepted on this exit IP")
                    }
                    installChallengeCookies(solverJar, syncCookieJar)
                    return
                }
                val nextChallenges = body.optJSONArray("ch")
                val nextToken = body.optString("tok", "")
                if (nextChallenges == null || nextChallenges.length() == 0 || nextToken.isEmpty()) {
                    throw FoxyFastlyChallengeError("Unexpected challenge post-back response")
                }
                challenges = nextChallenges
                token = nextToken
            }
        }
        throw FoxyFastlyChallengeError("Fastly challenge did not complete within $MAX_POST_BACK_ROUNDS rounds")
    }

    private fun parseChallengeInit(script: String, prefix: String = ""): Pair<JSONArray, String> {
        val matches = INIT_CALL_REGEX.findAll(script).toList().asReversed()
        var legacyResult: Pair<JSONArray, String>? = null
        for (match in matches) {
            val start = match.range.last
            val tokener = JSONTokener(script.substring(start))
            val challenges = runCatching { tokener.nextValue() as? JSONArray }.getOrNull()
            if (challenges == null || challenges.length() == 0 || challenges.length() > 16) continue
            if (tokener.nextClean() != ',') continue
            val token = runCatching { tokener.nextValue() as? String }.getOrNull()
            if (token.isNullOrBlank()) continue
            val delim = tokener.nextClean()
            val valid = (0 until challenges.length()).all {
                challenges.optJSONObject(it)?.optString("ty").orEmpty().isNotBlank()
            }
            if (!valid) continue
            if (delim == ',') {
                val scriptPrefix = runCatching { tokener.nextValue() as? String }.getOrNull()
                val nextDelim = tokener.nextClean()
                if ((nextDelim == ')' || nextDelim == ',') && (prefix.isEmpty() || scriptPrefix == prefix)) {
                    return challenges to token
                }
            } else if (delim == ')' && legacyResult == null) {
                legacyResult = challenges to token
            }
        }
        return legacyResult ?: throw FoxyFastlyChallengeError("Could not read Fastly challenge init")
    }

    private suspend fun answerChallenge(
        solver: OkHttpClient,
        prefixUrl: String,
        token: String,
        challenge: JSONObject,
        userAgent: String
    ): JSONObject {
        val data = challenge.optJSONObject("data") ?: JSONObject()
        return when (val type = challenge.optString("ty")) {
            "pow" -> {
                val base = data.optString("base", "")
                val answer = solvePowTwoChar(base, data.optString("hash", ""))
                    ?: throw FoxyFastlyChallengeError("No proof-of-work solution found")
                JSONObject().apply {
                    put("ty", "pow")
                    put("base", base)
                    put("answer", answer)
                    put("hmac", data.optString("hmac", ""))
                    put("expires", data.optString("expires", ""))
                }
            }
            "pat" -> JSONObject().apply {
                put("ty", "pat")
                put("auth", fetchPat(solver, prefixUrl, token, userAgent))
            }
            "clientmetrics" -> JSONObject().apply {
                put("ty", "clientmetrics")
                put("webdriver", false)
                put(
                    "bot_detection_result",
                    JSONObject().apply {
                        put("bot_detected", false)
                        put("bot_kind", JSONObject.NULL)
                    }
                )
                put(
                    "browser_metrics",
                    JSONObject().apply {
                        put("client_data", "{}")
                        put("error_trace", JSONObject.NULL)
                    }
                )
                put("detector_results", JSONObject())
                put("v", 2)
            }
            "captcha" -> throw FoxyFastlyChallengeError("Firefox Accounts requires a CAPTCHA. Sign in again to continue.")
            else -> throw FoxyFastlyChallengeError("Unsupported Fastly challenge type '$type'")
        }
    }

    private suspend fun fetchPat(
        client: OkHttpClient,
        prefixUrl: String,
        token: String,
        userAgent: String
    ): String {
        val patUrl = "$prefixUrl/pat?token=${URLEncoder.encode(token, "UTF-8")}"
        val builder = Request.Builder().url(patUrl)
        val solverHeaders = FoxyRemoteConfig.snapshot.resolvedSolverHeaders()
        for ((key, value) in solverHeaders) {
            builder.header(key, value)
        }
        val effectiveUA = solverHeaders["User-Agent"] ?: userAgent
        val request = builder
            .header("Accept", "text/plain")
            .header("Content-Type", "application/json")
            .header("User-Agent", effectiveUA)
            .header("Origin", baseOrigin(prefixUrl))
            .post(ByteArray(0).toRequestBody(null))
            .build()
        client.newCall(request).awaitResponse().use { response ->
            if (response.code == 400 || response.code == 401) return ""
            if (!response.isSuccessful) {
                throw FoxyFastlyChallengeError("PAT request returned HTTP ${response.code}")
            }
            val json = runCatching { JSONObject(response.readBoundedBodyString()) }
                .getOrElse { throw FoxyFastlyChallengeError("Could not parse PAT response: ${it.message}") }
            val auth = json.optString("auth", "")
            if (auth.isEmpty()) throw FoxyFastlyChallengeError("Empty PAT auth token")
            return auth
        }
    }

    private fun installChallengeCookies(
        solverJar: FoxyControlPlaneHttp.InMemoryCookieJar,
        syncCookieJar: ((HttpUrl, List<Cookie>) -> Unit)?
    ) {
        val cookies = solverJar.snapshotAll()
        if (cookies.isEmpty()) throw FoxyFastlyChallengeError("Challenge completed but no cookies were issued")
        val targetHosts = allowedHosts()
        for (cookie in cookies) {
            val hostClean = cookie.domain.trimStart('.')
            runCatching { HttpUrl.Builder().scheme("https").host(hostClean).build() }.getOrNull()?.let { origin ->
                syncCookieJar?.invoke(origin, listOf(cookie))
            }
            if (hostClean.endsWith("firefox.com")) {
                val domainCookie = runCatching {
                    Cookie.Builder()
                        .name(cookie.name)
                        .value(cookie.value)
                        .domain("firefox.com")
                        .path("/")
                        .apply { if (cookie.secure) secure() }
                        .apply { if (cookie.httpOnly) httpOnly() }
                        .expiresAt(cookie.expiresAt)
                        .build()
                }.getOrNull()
                if (domainCookie != null) {
                    syncCookieJar?.invoke(
                        HttpUrl.Builder().scheme("https").host("firefox.com").build(),
                        listOf(domainCookie)
                    )
                }
            }
            for (targetHost in targetHosts) {
                val targetOrigin = runCatching { HttpUrl.Builder().scheme("https").host(targetHost).build() }.getOrNull()
                    ?: continue
                val hostCookie = runCatching {
                    Cookie.Builder()
                        .name(cookie.name)
                        .value(cookie.value)
                        .domain(targetHost)
                        .path("/")
                        .apply { if (cookie.secure) secure() }
                        .apply { if (cookie.httpOnly) httpOnly() }
                        .expiresAt(cookie.expiresAt)
                        .build()
                }.getOrNull()
                if (hostCookie != null) {
                    syncCookieJar?.invoke(targetOrigin, listOf(hostCookie))
                }
            }
        }
        solverJar.syncToWebView(cookies)
        runCatching { CookieManager.getInstance().flush() }
    }

    private suspend fun attemptSolveLegacyPowChallenge(
        client: OkHttpClient,
        originalRequest: Request,
        challengeHtml: String
    ): Boolean {
        val origin = "${originalRequest.url.scheme}://${originalRequest.url.host}" +
            if (originalRequest.url.port != 443 && originalRequest.url.port != 80) ":${originalRequest.url.port}" else ""
        val challengePrefix = CHALLENGE_PATH_REGEX.find(challengeHtml)?.groupValues?.getOrNull(1)
            ?.let { path ->
                val idx = path.indexOf("/_fs-ch-")
                val sub = if (idx >= 0) path.substring(idx) else path
                sub.split('/').take(2).joinToString("/")
            }
            ?: return false

        val verifyPath = if (challengeHtml.contains("verify", ignoreCase = true)) {
            "$origin$challengePrefix/verify"
        } else {
            "$origin$challengePrefix/challenge"
        }

        val challengeSeed = NONCE_REGEX.find(challengeHtml)?.groupValues?.getOrNull(1)
        val difficulty = DIFFICULTY_REGEX.find(challengeHtml)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val token = TOKEN_REGEX.find(challengeHtml)?.groupValues?.getOrNull(1)
        if (challengeSeed == null || difficulty == null || difficulty !in 1..28) return false

        val solution = solveSha256LeadingZeroBits(challengeSeed, difficulty) ?: return false
        val payload = JSONObject().apply {
            put("nonce", solution)
            put("challenge", challengeSeed)
            if (!token.isNullOrBlank()) put("token", token)
        }.toString().toRequestBody("application/json; charset=utf-8".toMediaType())

        val verifyReq = Request.Builder()
            .url(verifyPath)
            .post(payload)
            .header("User-Agent", FoxyRemoteConfig.snapshot.formattedControlPlaneUa())
            .header("Origin", origin)
            .header("Referer", originalRequest.url.toString())
            .build()

        return try {
            client.newCall(verifyReq).awaitResponse().use { it.isSuccessful || it.code == 204 }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    internal fun solvePowTwoChar(base: String, targetHex: String): String? {
        val target = try {
            targetHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        } catch (_: Exception) {
            return null
        }
        if (target.size != 32) return null
        val digest = MessageDigest.getInstance("SHA-256")
        for (a in POW_ALPHABET) {
            for (b in POW_ALPHABET) {
                val suffix = "$a$b"
                digest.reset()
                val hash = digest.digest((base + suffix).toByteArray(Charsets.UTF_8))
                if (hash.contentEquals(target)) return suffix
            }
        }
        return null
    }

    internal fun solveSha256LeadingZeroBits(seed: String, zeroBits: Int): String? {
        if (zeroBits <= 0) return "0"
        val digest = MessageDigest.getInstance("SHA-256")
        for (counter in 0L until MAX_POW_ITERATIONS) {
            val candidate = counter.toString()
            digest.reset()
            digest.update(seed.toByteArray(Charsets.UTF_8))
            digest.update(":".toByteArray(Charsets.UTF_8))
            val hash = digest.digest(candidate.toByteArray(Charsets.UTF_8))
            if (hasLeadingZeroBits(hash, zeroBits)) return candidate
        }
        return null
    }

    private fun hasLeadingZeroBits(bytes: ByteArray, zeroBits: Int): Boolean {
        val fullBytes = zeroBits / 8
        val remBits = zeroBits % 8
        for (i in 0 until fullBytes) {
            if (i >= bytes.size || bytes[i].toInt() != 0) return false
        }
        if (remBits > 0) {
            if (fullBytes >= bytes.size) return false
            val mask = (0xFF shl (8 - remBits)) and 0xFF
            if ((bytes[fullBytes].toInt() and mask) != 0) return false
        }
        return true
    }
}
