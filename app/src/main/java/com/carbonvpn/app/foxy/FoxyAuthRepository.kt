package com.carbonvpn.app.foxy

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class FxaRefreshFailure(message: String, val isInvalidGrant: Boolean = false) : Exception(message)

class FoxyAuthRepository(
    private val http: FoxyControlPlaneHttp,
    private val tokenStore: FoxyTokenStore,
    private val settingsStore: FoxySettingsStore
) {
    private val refreshMutex = Mutex()
    private val random = SecureRandom()

    data class DerivedSessionKeys(
        val tokenIdHex: String,
        val reqHmacKey: ByteArray
    )

    fun loginFromSessionToken(
        sessionTokenHex: String,
        emailHint: String? = null
    ): Flow<FoxyLoginEvent> = flow {
        val cleanHex = sessionTokenHex.trim().lowercase()
        require(cleanHex.matches(Regex("^[0-9a-f]{64}$"))) {
            "Invalid Firefox session token format"
        }
        tokenStore.saveSessionToken(cleanHex)
        val keys = deriveSessionKeys(cleanHex)

        // Check recovery email / 2FA status and wait briefly if email verification is in progress
        var verified = false
        var resolvedEmail = emailHint?.takeIf { it.isNotBlank() }
        var emittedPending = false
        val deadlineMs = System.currentTimeMillis() + 90_000L
        while (System.currentTimeMillis() < deadlineMs) {
            val status = runCatching { fetchRecoveryStatus(keys) }.getOrNull()
            if (status != null) {
                resolvedEmail = resolvedEmail ?: status.first
                if (status.second) {
                    verified = true
                    break
                }
                if (!emittedPending) {
                    emittedPending = true
                    emit(FoxyLoginEvent.PendingVerification(resolvedEmail))
                }
                delay(2_500L)
            } else {
                // If endpoint unavailable/rate-limited, attempt OAuth authorization directly
                verified = true
                break
            }
        }
        if (!verified) {
            emit(FoxyLoginEvent.Failed("Firefox Account verification timed out"))
            return@flow
        }

        val directTokens = try {
            exchangeSessionDirect(keys)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        val auth = if (directTokens != null) {
            directTokens
        } else {
            val (codeVerifier, codeChallenge) = generatePkcePair()
            val state = randomHex(16)
            val authCode = requestOAuthAuthorizationCode(keys, codeChallenge, state)
            exchangeCodeForTokens(authCode, codeVerifier, resolvedEmail)
        }
        val finalEmail = auth.email ?: fetchFirefoxProfileEmail(auth.accessToken)
        val savedAuth = auth.copy(email = finalEmail)
        tokenStore.saveAuth(savedAuth)
        settingsStore.saveAccountSignedIn(finalEmail)
        emit(FoxyLoginEvent.Authenticated(finalEmail))
    }.flowOn(Dispatchers.IO)

    /** A sign-in for the phone's browser; [completeFromOAuthCode] finishes it. */
    internal fun browserSignIn(): FoxyBrowserSignIn {
        val (verifier, challenge) = generatePkcePair()
        val state = randomHex(16)
        val url = "https://accounts.firefox.com/authorization".toHttpUrl().newBuilder()
            .addQueryParameter("client_id", FOXY_BROWSER_CLIENT_ID)
            .addQueryParameter("redirect_uri", FOXY_BROWSER_REDIRECT)
            .addQueryParameter("scope", FOXY_OAUTH_SCOPE)
            .addQueryParameter("response_type", "code")
            .addQueryParameter("access_type", "offline")
            .addQueryParameter("state", state)
            .addQueryParameter("code_challenge", challenge)
            .addQueryParameter("code_challenge_method", "S256")
            .addQueryParameter("action", "email")
            .build().toString()
        return FoxyBrowserSignIn(url, state, verifier)
    }

    suspend fun completeFromOAuthCode(
        code: String,
        codeVerifier: String,
        emailHint: String? = null,
        accept: suspend (accessToken: String) -> Unit = {}
    ): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val auth = exchangeCodeForTokens(code, codeVerifier, emailHint, FOXY_BROWSER_CLIENT_ID)
            accept(auth.accessToken)
            val finalEmail = auth.email ?: fetchFirefoxProfileEmail(auth.accessToken)
            val savedAuth = auth.copy(email = finalEmail)
            tokenStore.saveAuth(savedAuth)
            settingsStore.saveAccountSignedIn(finalEmail)
            finalEmail
        }
    }

    suspend fun currentAccessToken(forceRefresh: Boolean = false): String? = withContext(Dispatchers.IO) {
        val current = tokenStore.loadAuth() ?: return@withContext null
        val nowSeconds = System.currentTimeMillis() / 1000L
        if (
            !forceRefresh &&
            current.accessToken.isNotBlank() &&
            (current.expiresAtEpochSeconds <= 0L || current.expiresAtEpochSeconds - nowSeconds > 90L)
        ) {
            return@withContext current.accessToken
        }
        refreshAccessToken(forceRefresh = forceRefresh)?.accessToken?.takeIf { it.isNotBlank() }
    }

    suspend fun refreshAccessToken(forceRefresh: Boolean = false): FoxyRuntimeAuth? =
        refreshMutex.withLock {
            withContext(Dispatchers.IO) {
                val epochAtStart = tokenStore.sessionEpoch
                val existing = tokenStore.loadAuth() ?: return@withContext null
                val nowSeconds = System.currentTimeMillis() / 1000L
                if (
                    !forceRefresh &&
                    existing.accessToken.isNotBlank() &&
                    (existing.expiresAtEpochSeconds <= 0L || existing.expiresAtEpochSeconds - nowSeconds > 90L)
                ) {
                    return@withContext existing
                }
                val refreshToken = existing.refreshToken?.takeIf { it.isNotBlank() }
                    ?: return@withContext if (
                        existing.accessToken.isBlank() ||
                        forceRefresh ||
                        (existing.expiresAtEpochSeconds in 1L..nowSeconds)
                    ) null else existing

                val remote = FoxyRemoteConfig.snapshot.endpoints.controlPlane
                val payload = JSONObject().apply {
                    put("client_id", existing.clientId)
                    put("grant_type", "refresh_token")
                    put("refresh_token", refreshToken)
                }.toString()

                val endpoints = listOf(remote.oauthToken, resolveOAuthFallback(remote.oauthToken)).distinct()
                var lastError: Throwable? = null
                for (endpoint in endpoints) {
                    try {
                        val req = Request.Builder()
                            .url(endpoint)
                            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                            .applyControlPlaneHeaders()
                            .build()
                        val resp = FoxyFastlyChallengeSolver.executeWithChallengeRetry(
                            client = http.client,
                            request = req,
                            userAgentOverride = FoxyRemoteConfig.snapshot.formattedBrowserUa(FoxyRemoteConfig.cachedFirefoxMajor),
                            syncCookieJar = http::saveChallengeCookies
                        )
                        resp.use { r ->
                            val body = r.readBoundedBodyString()
                            if (r.isSuccessful) {
                                val json = JSONObject(body)
                                val access = json.optString("access_token").takeIf { it.isNotBlank() }
                                    ?: throw FxaRefreshFailure("Missing access_token in refresh response")
                                val newRefresh = json.optString("refresh_token").takeIf { it.isNotBlank() }
                                    ?: refreshToken
                                val expiresIn = json.optLong("expires_in", 3600L).coerceAtLeast(60L)
                                val updated = FoxyRuntimeAuth(
                                    accessToken = access,
                                    refreshToken = newRefresh,
                                    expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + expiresIn,
                                    email = existing.email,
                                    clientId = existing.clientId
                                )
                                tokenStore.saveAuthIfCurrent(updated, epochAtStart)
                                return@withContext updated
                            }
                            if (r.code == 400) {
                                val errObj = runCatching { JSONObject(body) }.getOrNull()
                                val errno = errObj?.optInt("errno", -1) ?: -1
                                val errorStr = errObj?.optString("error", "").orEmpty()
                                val msgStr = errObj?.optString("message", "").orEmpty()
                                val invalidGrant = errno == 108 ||
                                    errno == 110 ||
                                    errorStr.contains("invalid_grant", ignoreCase = true) ||
                                    errorStr.contains("invalid token", ignoreCase = true) ||
                                    msgStr.contains("invalid_grant", ignoreCase = true) ||
                                    msgStr.contains("invalid token", ignoreCase = true)
                                if (invalidGrant) {
                                    tokenStore.clearIfCurrent(epochAtStart)
                                    settingsStore.clearAccount()
                                    throw FxaRefreshFailure("Firefox session expired. Sign in again.", isInvalidGrant = true)
                                }
                            }
                            lastError = FxaRefreshFailure("FxA refresh HTTP ${r.code}")
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (e: FxaRefreshFailure) {
                        if (e.isInvalidGrant) throw e
                        lastError = e
                    } catch (e: Exception) {
                        lastError = e
                    }
                }
                // The account server is filtered on some networks (Iran). An access token that is
                // close to expiry but not past it still works: use it instead of failing the connect.
                if (!forceRefresh && existing.accessToken.isNotBlank() &&
                    existing.expiresAtEpochSeconds > System.currentTimeMillis() / 1000L
                ) {
                    return@withContext existing
                }
                throw FxaRefreshFailure(lastError?.message ?: "Failed to refresh Firefox session")
            }
        }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        val sessionHex = tokenStore.loadSessionToken()
        if (!sessionHex.isNullOrBlank()) {
            try {
                val keys = deriveSessionKeys(sessionHex)
                val destroyUrl = FoxyRemoteConfig.snapshot.endpoints.controlPlane.sessionDestroy.toHttpUrl()
                val bodyStr = "{}"
                val bodyBytes = bodyStr.toByteArray(Charsets.UTF_8)
                val hawk = buildHawkHeader(
                    method = "POST",
                    url = destroyUrl,
                    tokenIdHex = keys.tokenIdHex,
                    reqHmacKey = keys.reqHmacKey,
                    payloadBytes = bodyBytes,
                    contentType = "application/json"
                )
                val req = Request.Builder()
                    .url(destroyUrl)
                    .post(bodyStr.toRequestBody(JSON_MEDIA_TYPE))
                    .applyControlPlaneHeaders()
                    .header("Authorization", hawk)
                    .build()
                http.client.newCall(req).awaitResponse().close()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
            }
        }
        // A browser sign-in has no session of its own here; its renewal token is what stays valid at Mozilla.
        tokenStore.loadAuth()?.takeIf { it.clientId == FOXY_BROWSER_CLIENT_ID }?.refreshToken?.takeIf { it.isNotBlank() }?.let { refresh ->
            try {
                val req = Request.Builder()
                    .url("https://oauth.accounts.firefox.com/v1/destroy")
                    .post(JSONObject().put("refresh_token", refresh).toString().toRequestBody(JSON_MEDIA_TYPE))
                    .applyControlPlaneHeaders()
                    .build()
                http.client.newCall(req).awaitResponse().close()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
            }
        }
        tokenStore.clear()
        settingsStore.clearAccount()
        http.clearCookies()
    }

    private fun Request.Builder.applyControlPlaneHeaders(): Request.Builder {
        FoxyRemoteConfig.snapshot.resolvedControlPlaneHeaders().forEach { (key, value) ->
            header(key, value)
        }
        return this
    }

    private fun resolveOAuthFallback(primaryUrl: String): String {
        val configured = FoxyRemoteConfig.snapshot.endpoints.controlPlane.oauthFallback
        return when {
            configured != primaryUrl -> configured
            primaryUrl.contains("oauth.accounts.firefox.com") -> "https://api.accounts.firefox.com/v1/oauth/token"
            else -> "https://oauth.accounts.firefox.com/v1/token"
        }
    }

    private suspend fun exchangeSessionDirect(keys: DerivedSessionKeys): FoxyRuntimeAuth {
        val remote = FoxyRemoteConfig.snapshot.endpoints.controlPlane
        val payload = JSONObject().apply {
            put("client_id", FOXY_FIREFOX_CLIENT_ID)
            put("grant_type", "fxa-credentials")
            put("scope", FOXY_OAUTH_SCOPE)
            put("access_type", "offline")
        }.toString()
        val bodyBytes = payload.toByteArray(Charsets.UTF_8)
        val endpoints = listOf(remote.oauthToken, resolveOAuthFallback(remote.oauthToken)).distinct()
        var lastError: Exception? = null
        for (endpoint in endpoints) {
            try {
                val url = endpoint.toHttpUrl()
                val hawk = buildHawkHeader(
                    method = "POST",
                    url = url,
                    tokenIdHex = keys.tokenIdHex,
                    reqHmacKey = keys.reqHmacKey,
                    payloadBytes = bodyBytes,
                    contentType = "application/json"
                )
                val req = Request.Builder()
                    .url(url)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .applyControlPlaneHeaders()
                    .header("Authorization", hawk)
                    .build()
                FoxyFastlyChallengeSolver.executeWithChallengeRetry(
                    client = http.client,
                    request = req,
                    userAgentOverride = FoxyRemoteConfig.snapshot.formattedBrowserUa(FoxyRemoteConfig.cachedFirefoxMajor),
                    syncCookieJar = http::saveChallengeCookies
                ).use { resp ->
                    val body = resp.readBoundedBodyString()
                    if (resp.isSuccessful) {
                        val json = JSONObject(body)
                        val access = json.optString("access_token").takeIf { it.isNotBlank() }
                            ?: error("Direct token exchange missing access_token")
                        val refresh = json.optString("refresh_token").takeIf { it.isNotBlank() }
                        val expiresIn = json.optLong("expires_in", 3600L).coerceAtLeast(60L)
                        return FoxyRuntimeAuth(
                            accessToken = access,
                            refreshToken = refresh,
                            expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + expiresIn
                        )
                    }
                    lastError = IllegalStateException("Direct session exchange HTTP ${resp.code}")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Direct session exchange failed")
    }

    private suspend fun fetchRecoveryStatus(keys: DerivedSessionKeys): Pair<String?, Boolean> {
        val url = FoxyRemoteConfig.snapshot.endpoints.controlPlane.recoveryStatus.toHttpUrl()
        val hawk = buildHawkHeader("GET", url, keys.tokenIdHex, keys.reqHmacKey)
        val req = Request.Builder()
            .url(url)
            .get()
            .header("Authorization", hawk)
            .header("User-Agent", FoxyRemoteConfig.snapshot.formattedControlPlaneUa())
            .header("Accept", "application/json")
            .build()
        http.client.newCall(req).awaitResponse().use { resp ->
            val body = resp.readBoundedBodyString()
            check(resp.isSuccessful) { "Recovery status check failed: HTTP ${resp.code}" }
            val json = JSONObject(body)
            val email = json.optString("email").takeIf { it.isNotBlank() }
            val verified = json.optBoolean("verified", false)
            return email to verified
        }
    }

    private suspend fun requestOAuthAuthorizationCode(
        keys: DerivedSessionKeys,
        codeChallenge: String,
        state: String
    ): String {
        val url = FoxyRemoteConfig.snapshot.endpoints.controlPlane.authorization.toHttpUrl()
        val payload = JSONObject().apply {
            put("client_id", FOXY_FIREFOX_CLIENT_ID)
            put("scope", FOXY_OAUTH_SCOPE)
            put("access_type", "offline")
            put("state", state)
            put("code_challenge", codeChallenge)
            put("code_challenge_method", "S256")
        }.toString()
        val bodyBytes = payload.toByteArray(Charsets.UTF_8)
        val hawk = buildHawkHeader(
            method = "POST",
            url = url,
            tokenIdHex = keys.tokenIdHex,
            reqHmacKey = keys.reqHmacKey,
            payloadBytes = bodyBytes,
            contentType = "application/json"
        )
        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .applyControlPlaneHeaders()
            .header("Authorization", hawk)
            .build()
        FoxyFastlyChallengeSolver.executeWithChallengeRetry(
            client = http.client,
            request = req,
            userAgentOverride = FoxyRemoteConfig.snapshot.formattedBrowserUa(FoxyRemoteConfig.cachedFirefoxMajor),
            syncCookieJar = http::saveChallengeCookies
        ).use { resp ->
            val body = resp.readBoundedBodyString()
            check(resp.isSuccessful) { "Firefox OAuth authorization failed (HTTP ${resp.code}): $body" }
            val json = JSONObject(body)
            return json.optString("code").takeIf { it.isNotBlank() }
                ?: error("Firefox OAuth authorization returned empty code")
        }
    }

    private suspend fun exchangeCodeForTokens(
        code: String,
        codeVerifier: String,
        emailHint: String?,
        clientId: String = FOXY_FIREFOX_CLIENT_ID
    ): FoxyRuntimeAuth {
        val remote = FoxyRemoteConfig.snapshot.endpoints.controlPlane
        val payload = JSONObject().apply {
            put("client_id", clientId)
            put("grant_type", "authorization_code")
            put("code", code)
            put("code_verifier", codeVerifier)
        }.toString()

        var lastError: Exception? = null
        for (endpoint in listOf(remote.oauthToken, resolveOAuthFallback(remote.oauthToken)).distinct()) {
            try {
                val req = Request.Builder()
                    .url(endpoint)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .applyControlPlaneHeaders()
                    .build()
                FoxyFastlyChallengeSolver.executeWithChallengeRetry(
                    client = http.client,
                    request = req,
                    userAgentOverride = FoxyRemoteConfig.snapshot.formattedBrowserUa(FoxyRemoteConfig.cachedFirefoxMajor),
                    syncCookieJar = http::saveChallengeCookies
                ).use { resp ->
                    val body = resp.readBoundedBodyString()
                    if (resp.isSuccessful) {
                        val json = JSONObject(body)
                        val access = json.optString("access_token").takeIf { it.isNotBlank() }
                            ?: error("OAuth token response missing access_token")
                        val refresh = json.optString("refresh_token").takeIf { it.isNotBlank() }
                        val expiresIn = json.optLong("expires_in", 3600L).coerceAtLeast(60L)
                        return FoxyRuntimeAuth(
                            accessToken = access,
                            refreshToken = refresh,
                            expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + expiresIn,
                            email = emailHint,
                            clientId = clientId
                        )
                    }
                    lastError = IllegalStateException("Token exchange HTTP ${resp.code}: $body")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Failed to exchange Firefox OAuth code")
    }

    private suspend fun fetchFirefoxProfileEmail(accessToken: String): String? =
        runCatching {
            val req = Request.Builder()
                .url("https://profile.accounts.firefox.com/v1/profile")
                .applyControlPlaneHeaders()
                .header("Authorization", "Bearer $accessToken")
                .build()
            FoxyFastlyChallengeSolver.executeWithChallengeRetry(
                client = http.client,
                request = req,
                syncCookieJar = http::saveChallengeCookies
            ).use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.readBoundedBodyString())
                json.optString("email").takeIf { it.isNotBlank() }
                    ?: json.optString("displayName").takeIf { it.isNotBlank() }
            }
        }.getOrNull()

    fun generatePkcePair(): Pair<String, String> {
        val bytes = ByteArray(48)
        random.nextBytes(bytes)
        val verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        val challengeDigest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(challengeDigest)
        return verifier to challenge
    }

    private fun randomHex(numBytes: Int): String {
        val bytes = ByteArray(numBytes)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val NONCE_CHARS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"

        fun deriveSessionKeys(sessionTokenHex: String): DerivedSessionKeys {
            val clean = sessionTokenHex.trim()
            require(clean.length == 64) { "sessionToken must be 64 hex characters" }
            val ikm = ByteArray(32) { i ->
                clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            val salt = ByteArray(32) // zero-filled 32 bytes for FxA HKDF
            val info = "${FOXY_FXA_PROTOCOL_VERSION}sessionToken".toByteArray(Charsets.UTF_8)
            val okm = hkdfSha256(salt = salt, ikm = ikm, info = info, length = 64)
            val tokenIdHex = okm.copyOfRange(0, 32).joinToString("") { "%02x".format(it) }
            val reqHmacKey = okm.copyOfRange(32, 64)
            return DerivedSessionKeys(tokenIdHex = tokenIdHex, reqHmacKey = reqHmacKey)
        }

        fun buildHawkHeader(
            method: String,
            url: HttpUrl,
            tokenIdHex: String,
            reqHmacKey: ByteArray,
            payloadBytes: ByteArray? = null,
            contentType: String = "application/json",
            timestampSeconds: Long = System.currentTimeMillis() / 1000L,
            nonceOverride: String? = null
        ): String {
            val nonce = nonceOverride ?: buildString(8) {
                val sr = SecureRandom()
                repeat(8) { append(NONCE_CHARS[sr.nextInt(NONCE_CHARS.length)]) }
            }
            val payloadHash = if (payloadBytes != null) {
                val digest = MessageDigest.getInstance("SHA-256")
                digest.update("hawk.1.payload\n$contentType\n".toByteArray(Charsets.UTF_8))
                digest.update(payloadBytes)
                digest.update("\n".toByteArray(Charsets.UTF_8))
                Base64.getEncoder().encodeToString(digest.digest())
            } else {
                ""
            }
            val requestUri = buildString {
                append(url.encodedPath)
                url.encodedQuery?.let { append('?').append(it) }
            }
            val normalized = buildString {
                append("hawk.1.header\n")
                append(timestampSeconds).append('\n')
                append(nonce).append('\n')
                append(method.uppercase()).append('\n')
                append(requestUri).append('\n')
                append(url.host.lowercase()).append('\n')
                append(url.port).append('\n')
                append(payloadHash).append('\n')
                append('\n')
            }
            val mac = Base64.getEncoder().encodeToString(
                hmacSha256(reqHmacKey, normalized.toByteArray(Charsets.UTF_8))
            )
            return buildString {
                append("""Hawk id="$tokenIdHex", ts="$timestampSeconds", nonce="$nonce"""")
                if (payloadHash.isNotEmpty()) {
                    append(""", hash="$payloadHash"""")
                }
                append(""", mac="$mac"""")
            }
        }

        private fun hkdfSha256(salt: ByteArray, ikm: ByteArray, info: ByteArray, length: Int): ByteArray {
            val prk = hmacSha256(salt, ikm)
            val result = ByteArray(length)
            var t = ByteArray(0)
            var offset = 0
            var blockIndex = 1
            while (offset < length) {
                val mac = Mac.getInstance("HmacSHA256").apply {
                    init(SecretKeySpec(prk, "HmacSHA256"))
                }
                mac.update(t)
                mac.update(info)
                mac.update(blockIndex.toByte())
                t = mac.doFinal()
                val copyLen = minOf(t.size, length - offset)
                System.arraycopy(t, 0, result, offset, copyLen)
                offset += copyLen
                blockIndex++
            }
            return result
        }

        private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray =
            Mac.getInstance("HmacSHA256").run {
                init(SecretKeySpec(key, "HmacSHA256"))
                doFinal(data)
            }
    }
}
