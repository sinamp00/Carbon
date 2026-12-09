package com.lumen.app.foxy

import kotlinx.coroutines.CancellationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Base64
import kotlin.math.abs

class FoxyQuotaExceededError(message: String) : Exception(message)
class FoxyTokenInvalidError(message: String) : Exception(message)
class FoxyGuardianHttpError(val code: Int, message: String) : Exception(message)

class FoxyGuardianClient(
    private val http: FoxyControlPlaneHttp
) {
    private fun Request.Builder.applyGuardianHeaders(): Request.Builder {
        FoxyRemoteConfig.snapshot.resolvedGuardianHeaders().forEach { (key, value) ->
            header(key, value)
        }
        return this
    }

    suspend fun mintProxyPass(accessToken: String): FoxyProxyPass {
        val guardian = FoxyRemoteConfig.snapshot.endpoints.guardian
        val tokenReq = Request.Builder()
            .url(guardian.token)
            .get()
            .applyGuardianHeaders()
            .header("Authorization", "Bearer $accessToken")
            .build()

        var response = FoxyFastlyChallengeSolver.executeWithChallengeRetry(
            client = http.client,
            request = tokenReq,
            syncCookieJar = http::saveChallengeCookies
        )
        if (response.code == 401 || response.code == 403) {
            response.close()
            // Mozilla FPN requires activating the IPN/FPN service on first login
            try {
                activateGuardian(guardian.activate, accessToken)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
            }
            response = FoxyFastlyChallengeSolver.executeWithChallengeRetry(
                client = http.client,
                request = tokenReq,
                syncCookieJar = http::saveChallengeCookies
            )
        }

        response.use { r ->
            val body = r.readBoundedBodyString()
            val headerLimit = r.header("X-Quota-Limit")?.toLongOrNull()
                ?: r.header("Quota-Limit")?.toLongOrNull()
            val headerRemaining = r.header("X-Quota-Remaining")?.toLongOrNull()
                ?: r.header("Quota-Remaining")?.toLongOrNull()

            if (r.code == 402 || r.code == 429 || (headerRemaining != null && headerRemaining <= 0L)) {
                throw FoxyQuotaExceededError("Mozilla Guardian monthly proxy quota exceeded")
            }
            if (r.code == 401 || r.code == 403) {
                throw FoxyTokenInvalidError("Guardian rejected Firefox OAuth token (HTTP ${r.code})")
            }
            if (!r.isSuccessful) {
                throw FoxyGuardianHttpError(r.code, "Guardian ProxyPass failed (HTTP ${r.code}): $body")
            }

            val json = runCatching { JSONObject(body) }.getOrNull()
            val jwt = json?.optString("token")?.takeIf { it.isNotBlank() }
                ?: body.trim().takeIf { it.count { ch -> ch == '.' } == 2 }
                ?: throw FoxyGuardianHttpError(r.code, "Guardian response did not include a ProxyPass token")

            val exp = json?.optLong("expires_at", 0L)?.takeIf { it > 0L }
                ?: extractJwtExpiryEpochSeconds(jwt)

            val jsonLimit = json?.optLong("max_bytes", -1L)?.takeIf { it >= 0L } ?: headerLimit
            val jsonRemaining = json?.optLong("quota_remaining", -1L)?.takeIf { it >= 0L } ?: headerRemaining

            return FoxyProxyPass(
                token = jwt,
                expiresAtEpochSeconds = exp,
                quotaLimit = jsonLimit,
                quotaRemaining = jsonRemaining
            )
        }
    }

    suspend fun fetchUserInfo(accessToken: String): FoxyGuardianUserInfo {
        val statusUrl = FoxyRemoteConfig.snapshot.endpoints.guardian.status
        val req = Request.Builder()
            .url(statusUrl)
            .get()
            .applyGuardianHeaders()
            .header("Authorization", "Bearer $accessToken")
            .build()

        FoxyFastlyChallengeSolver.executeWithChallengeRetry(
            client = http.client,
            request = req,
            syncCookieJar = http::saveChallengeCookies
        ).use { r ->
            val body = r.readBoundedBodyString()
            if (r.code == 401 || r.code == 403) {
                throw FoxyTokenInvalidError("Guardian status returned HTTP ${r.code}")
            }
            if (!r.isSuccessful) {
                throw FoxyGuardianHttpError(r.code, "Guardian status failed (HTTP ${r.code})")
            }
            val headerLimit = r.header("X-Quota-Limit")?.toLongOrNull()
                ?: r.header("Quota-Limit")?.toLongOrNull()
            val headerRemaining = r.header("X-Quota-Remaining")?.toLongOrNull()
                ?: r.header("Quota-Remaining")?.toLongOrNull()

            val json = runCatching { JSONObject(body) }.getOrElse { JSONObject() }
            val email = json.optString("email").takeIf { it.isNotBlank() }
            val maxBytes = json.optLong("max_bytes", -1L).takeIf { it >= 0L }
                ?: json.optLong("quota_limit", -1L).takeIf { it >= 0L }
                ?: headerLimit
            val remaining = json.optLong("quota_remaining", -1L).takeIf { it >= 0L }
                ?: json.optLong("remaining_bytes", -1L).takeIf { it >= 0L }
                ?: headerRemaining
            val limited = if (json.has("limited_bandwidth")) {
                json.optBoolean("limited_bandwidth", maxBytes != null || remaining != null)
            } else {
                maxBytes != null || remaining != null
            }

            return FoxyGuardianUserInfo(
                email = email,
                quotaRemaining = remaining,
                maxBytes = maxBytes,
                limitedBandwidth = limited
            )
        }
    }

    private suspend fun activateGuardian(activateUrl: String, accessToken: String): Boolean {
        val req = Request.Builder()
            .url(activateUrl)
            .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
            .applyGuardianHeaders()
            .header("Authorization", "Bearer $accessToken")
            .build()
        FoxyFastlyChallengeSolver.executeWithChallengeRetry(
            client = http.client,
            request = req,
            syncCookieJar = http::saveChallengeCookies
        ).use { resp ->
            return resp.isSuccessful
        }
    }

    companion object {
        fun extractJwtExpiryEpochSeconds(
            jwt: String,
            nowSeconds: Long = System.currentTimeMillis() / 1_000L
        ): Long? {
            val parts = jwt.split('.')
            if (parts.size < 2) return null
            return runCatching {
                val payloadBytes = Base64.getUrlDecoder().decode(padBase64Url(parts[1]))
                val json = JSONObject(String(payloadBytes, Charsets.UTF_8))
                val exp = json.optLong("exp", 0L)
                if (exp <= 0L) return@runCatching null
                val iat = json.optLong("iat", 0L)
                val nbf = json.optLong("nbf", 0L)
                val start = when {
                    nbf > 0L -> nbf
                    iat > 0L -> iat
                    else -> 0L
                }
                if (start > 0L && exp > start && abs(nowSeconds - start) > 60L) {
                    nowSeconds + (exp - start)
                } else {
                    exp
                }
            }.getOrNull()
        }

        private fun padBase64Url(input: String): String {
            val rem = input.length % 4
            return if (rem == 0) input else input + "=".repeat(4 - rem)
        }
    }
}
