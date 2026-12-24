package com.carbonvpn.app.foxy

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.atomic.AtomicReference

class FoxyTokenStore(context: Context) {

    private val appContext = context.applicationContext
    private val sessionLock = Any()

    @Volatile
    private var epoch: Long = 0L

    private val _storageError = MutableStateFlow<String?>(null)
    val storageError: StateFlow<String?> = _storageError.asStateFlow()

    private val invalidationListener = AtomicReference<(() -> Unit)?>(null)
    var onSessionInvalidated: (() -> Unit)?
        get() = invalidationListener.get()
        set(value) {
            invalidationListener.set(value)
        }

    @Volatile
    private var memoryOnlyAuth: FoxyRuntimeAuth? = null

    @Volatile
    private var memoryOnlySessionToken: String? = null

    @Volatile
    private var memoryOnlyProxyPass: FoxyProxyPass? = null

    private var authCacheLoaded = false
    private var cachedAuth: FoxyRuntimeAuth? = null
    private var sessionTokenCacheLoaded = false
    private var cachedSessionToken: String? = null
    private var proxyPassCacheLoaded = false
    private var cachedProxyPass: FoxyProxyPass? = null

    val sessionEpoch: Long
        get() = epoch

    private val prefs: SharedPreferences? by lazy { openEncryptedPrefs() }

    private fun openEncryptedPrefs(): SharedPreferences? {
        return runCatching { createEncryptedPrefs() }.getOrElse { firstErr ->
            // Recover once if Android Keystore key was invalidated after OS restore/reinstall
            runCatching {
                File(appContext.filesDir.parentFile, "shared_prefs/$PREFS_NAME.xml").delete()
            }
            runCatching { createEncryptedPrefs() }.getOrElse { secondErr ->
                _storageError.value = secondErr.message ?: firstErr.message ?: "Encrypted token storage unavailable"
                null
            }
        }
    }

    private fun createEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            appContext,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun <T> withCurrentSession(expectedEpoch: Long, block: () -> T): T =
        synchronized(sessionLock) {
            check(epoch == expectedEpoch && hasStoredSession()) { "Mozilla session changed" }
            block()
        }

    fun saveAuth(auth: FoxyRuntimeAuth) {
        synchronized(sessionLock) {
            cachedAuth = auth
            authCacheLoaded = true
            val secure = prefs
            if (secure == null) {
                memoryOnlyAuth = auth
                return
            }
            secure.edit()
                .putString(KEY_ACCESS_TOKEN, auth.accessToken)
                .putString(KEY_REFRESH_TOKEN, auth.refreshToken)
                .putLong(KEY_EXPIRES_AT, auth.expiresAtEpochSeconds)
                .putString(KEY_CLIENT_ID, auth.clientId)
                .apply {
                    if (!auth.email.isNullOrBlank()) putString(KEY_EMAIL, auth.email)
                }
                .apply()
        }
    }

    fun saveAuthIfCurrent(auth: FoxyRuntimeAuth, expectedEpoch: Long) {
        synchronized(sessionLock) {
            check(epoch == expectedEpoch) { "Mozilla session changed while refreshing credentials" }
            saveAuth(auth)
        }
    }

    fun loadAuth(): FoxyRuntimeAuth? =
        synchronized(sessionLock) {
            if (authCacheLoaded) return@synchronized cachedAuth
            val secure = prefs ?: return@synchronized memoryOnlyAuth.also {
                cachedAuth = it
                authCacheLoaded = true
            }
            runCatching {
                val access = secure.getString(KEY_ACCESS_TOKEN, null)?.takeIf { it.isNotBlank() }
                val refresh = secure.getString(KEY_REFRESH_TOKEN, null)?.takeIf { it.isNotBlank() }
                if (access == null && refresh == null) return@runCatching null
                val expiresAt = secure.getLong(KEY_EXPIRES_AT, 0L)
                val email = secure.getString(KEY_EMAIL, null)?.takeIf { it.isNotBlank() }
                _storageError.value = null
                FoxyRuntimeAuth(
                    accessToken = access ?: "",
                    refreshToken = refresh,
                    expiresAtEpochSeconds = expiresAt,
                    email = email,
                    clientId = secure.getString(KEY_CLIENT_ID, null)?.takeIf { it.isNotBlank() } ?: FOXY_FIREFOX_CLIENT_ID
                )
            }.onSuccess { loaded ->
                cachedAuth = loaded
                authCacheLoaded = true
            }.onFailure { err ->
                _storageError.value = err.message ?: "Failed reading stored Firefox session"
            }.getOrNull()
        }

    fun saveSessionToken(sessionTokenHex: String) {
        synchronized(sessionLock) {
            cachedSessionToken = sessionTokenHex
            sessionTokenCacheLoaded = true
            val secure = prefs
            if (secure == null) {
                memoryOnlySessionToken = sessionTokenHex
                return
            }
            secure.edit().putString(KEY_SESSION_TOKEN, sessionTokenHex).apply()
        }
    }

    fun loadSessionToken(): String? =
        synchronized(sessionLock) {
            if (sessionTokenCacheLoaded) return@synchronized cachedSessionToken
            val secure = prefs ?: return@synchronized memoryOnlySessionToken.also {
                cachedSessionToken = it
                sessionTokenCacheLoaded = true
            }
            runCatching { secure.getString(KEY_SESSION_TOKEN, null) }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                .also {
                    cachedSessionToken = it
                    sessionTokenCacheLoaded = true
                }
        }

    fun saveCachedProxyPass(proxyPass: FoxyProxyPass) {
        synchronized(sessionLock) {
            cachedProxyPass = proxyPass
            proxyPassCacheLoaded = true
            val secure = prefs
            if (secure == null) {
                memoryOnlyProxyPass = proxyPass
                return
            }
            secure.edit()
                .putString(KEY_PROXY_PASS, proxyPass.token)
                .putLong(KEY_PROXY_PASS_EXPIRY, proxyPass.expiresAtEpochSeconds ?: 0L)
                .apply()
        }
    }

    fun loadCachedProxyPass(): FoxyProxyPass? =
        synchronized(sessionLock) {
            if (proxyPassCacheLoaded) return@synchronized cachedProxyPass
            val secure = prefs ?: return@synchronized memoryOnlyProxyPass.also {
                cachedProxyPass = it
                proxyPassCacheLoaded = true
            }
            val token = runCatching { secure.getString(KEY_PROXY_PASS, null) }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: run {
                cachedProxyPass = null
                proxyPassCacheLoaded = true
                return@synchronized null
            }
            val exp = runCatching { secure.getLong(KEY_PROXY_PASS_EXPIRY, 0L) }.getOrDefault(0L)
                .takeIf { it > 0L }
            FoxyProxyPass(token = token, expiresAtEpochSeconds = exp).also {
                cachedProxyPass = it
                proxyPassCacheLoaded = true
            }
        }

    fun hasValidAccessToken(): Boolean {
        val auth = loadAuth() ?: return false
        if (auth.accessToken.isBlank() || auth.expiresAtEpochSeconds <= 0L) return false
        val nowSeconds = System.currentTimeMillis() / 1000L
        return auth.expiresAtEpochSeconds - nowSeconds > CLOCK_SKEW_TOLERANCE_SECONDS
    }

    fun hasStoredSession(): Boolean = loadAuth() != null

    fun clear() {
        clearIfCurrent(null)
    }

    fun clearIfCurrent(expectedEpoch: Long?): Boolean {
        val listener = synchronized(sessionLock) {
            if (expectedEpoch != null && epoch != expectedEpoch) return false
            memoryOnlyAuth = null
            memoryOnlySessionToken = null
            memoryOnlyProxyPass = null
            cachedAuth = null
            authCacheLoaded = true
            cachedSessionToken = null
            sessionTokenCacheLoaded = true
            cachedProxyPass = null
            proxyPassCacheLoaded = true
            prefs?.edit()?.clear()?.apply()
            epoch++
            onSessionInvalidated
        }
        listener?.invoke()
        return true
    }

    companion object {
        private const val PREFS_NAME = "foxyvpn_secure_tokens"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_EXPIRES_AT = "expires_at"
        private const val KEY_CLIENT_ID = "client_id"
        private const val KEY_EMAIL = "account_email"
        private const val KEY_SESSION_TOKEN = "fxa_session_token"
        private const val KEY_PROXY_PASS = "proxy_pass_token"
        private const val KEY_PROXY_PASS_EXPIRY = "proxy_pass_expires_at"
        private const val CLOCK_SKEW_TOLERANCE_SECONDS = 60L
    }
}
