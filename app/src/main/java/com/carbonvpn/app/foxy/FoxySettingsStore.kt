package com.carbonvpn.app.foxy

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.InetAddress

class FoxySettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        // Carbon's Settings › Mozilla no longer shows TLS fragment, uTLS or LAN bypass. A value set
        // earlier would keep applying with no way to change it (fragment also turns the HTTP/2
        // relay off), so put them back to their defaults once.
        if (!prefs.getBoolean(KEY_HIDDEN_OPTIONS_RESET, false)) {
            prefs.edit()
                .remove(KEY_TLS_FRAGMENT_MODE)
                .remove(KEY_UTLS_FINGERPRINT)
                .remove(KEY_BYPASS_LAN)
                .putBoolean(KEY_HIDDEN_OPTIONS_RESET, true)
                .apply()
        }
    }

    private val _settings = MutableStateFlow(readSnapshot())
    val settings: StateFlow<FoxySettingsSnapshot> = _settings.asStateFlow()

    val current: FoxySettingsSnapshot
        get() = _settings.value

    private fun readSnapshot(): FoxySettingsSnapshot {
        val signedIn = prefs.getBoolean(KEY_ACCOUNT_SIGNED_IN, false)
        val email = prefs.getString(KEY_ACCOUNT_EMAIL, null)
        val quotaRemaining = if (prefs.contains(KEY_QUOTA_REMAINING)) {
            prefs.getLong(KEY_QUOTA_REMAINING, 0L)
        } else null
        val maxBytes = if (prefs.contains(KEY_QUOTA_MAX_BYTES)) {
            prefs.getLong(KEY_QUOTA_MAX_BYTES, 0L)
        } else null
        val isUnlimited = prefs.getBoolean(KEY_QUOTA_UNLIMITED, false)

        return FoxySettingsSnapshot(
            dnsProvider = FoxyDnsProvider.fromId(prefs.getString(KEY_DNS_PROVIDER, FoxyDnsProvider.CLOUDFLARE.id)),
            customDohUrl = prefs.getString(KEY_CUSTOM_DOH_URL, "") ?: "",
            bootstrapDnsProvider = FoxyDnsProvider.fromId(
                prefs.getString(KEY_BOOTSTRAP_DNS_PROVIDER, FoxyDnsProvider.CLOUDFLARE.id)
            ),
            customBootstrapDohUrl = prefs.getString(KEY_CUSTOM_BOOTSTRAP_DOH_URL, "") ?: "",
            relayerProvider = FoxyRelayerProvider.fromId(
                prefs.getString(KEY_RELAYER_PROVIDER, FoxyRelayerProvider.AUTOMATIC.id)
            ),
            customRelayerUrl = prefs.getString(KEY_CUSTOM_RELAYER_URL, "") ?: "",
            relayerFailoverEnabled = prefs.getBoolean(KEY_RELAYER_FAILOVER_ENABLED, true),
            relayedEndpoints = prefs.getStringSet(KEY_RELAYED_ENDPOINTS, emptySet())?.toSet() ?: emptySet(),
            tlsFragmentMode = FoxyTlsFragmentMode.fromId(
                prefs.getString(KEY_TLS_FRAGMENT_MODE, FoxyTlsFragmentMode.OFF.id)
            ),
            fragmentFallbackDelayMs = prefs.getInt(KEY_FRAGMENT_DELAY_MS, 300).coerceIn(50, 2000),
            utlsFingerprint = FoxyUtlsFingerprint.fromId(
                prefs.getString(KEY_UTLS_FINGERPRINT, FoxyUtlsFingerprint.FIREFOX.id)
            ),
            httpVersion = FoxyHttpVersion.fromId(
                prefs.getString(KEY_HTTP_VERSION, FoxyHttpVersion.HTTP_3.id)
            ),
            ipMode = FoxyIpMode.fromId(prefs.getString(KEY_IP_MODE, FoxyIpMode.DUAL_STACK.id)),
            customEdgeAddress = prefs.getString(KEY_CUSTOM_EDGE_ADDRESS, "") ?: "",
            mtu = prefs.getInt(KEY_MTU, 1280).coerceIn(1200, 1500),
            bypassLocalNetwork = prefs.getBoolean(KEY_BYPASS_LAN, true),
            h3PoolSize = prefs.getInt(KEY_H3_POOL_SIZE, 2).coerceIn(2, 4),
            fastPath = prefs.getString(KEY_FAST_PATH, null) ?: "AUTO",
            udpRelay = prefs.getBoolean(KEY_UDP_RELAY, true),
            skipFrontCore = prefs.getBoolean(KEY_SKIP_FRONT_CORE, false),
            localProxyEnabled = prefs.getBoolean(KEY_LOCAL_PROXY_ENABLED, false),
            localProxyPort = prefs.getInt(KEY_LOCAL_PROXY_PORT, 10808).coerceIn(1024, 65535),
            latencyProbeUrl = prefs.getString(KEY_LATENCY_PROBE_URL, FOXY_DEFAULT_LATENCY_PROBE_URL)
                ?.takeIf { isValidHttpsUrl(it) } ?: FOXY_DEFAULT_LATENCY_PROBE_URL,
            upstreamProxyEnabled = prefs.getBoolean(KEY_UPSTREAM_ENABLED, false),
            upstreamProxyType = FoxyUpstreamProxyType.fromId(
                prefs.getString(KEY_UPSTREAM_TYPE, FoxyUpstreamProxyType.SOCKS5.id)
            ),
            upstreamProxyHost = prefs.getString(KEY_UPSTREAM_HOST, "") ?: "",
            upstreamProxyPort = prefs.getInt(KEY_UPSTREAM_PORT, 1080).coerceIn(1, 65535),
            upstreamProxyUsername = prefs.getString(KEY_UPSTREAM_USER, "") ?: "",
            upstreamProxyPassword = prefs.getString(KEY_UPSTREAM_PASS, "") ?: "",
            selectedCountryCode = prefs.getString(KEY_SELECTED_COUNTRY, "") ?: "",
            selectedCityCode = prefs.getString(KEY_SELECTED_CITY, "") ?: "",
            selectedHost = prefs.getString(KEY_SELECTED_HOST, "") ?: "",
            selectedHostname = prefs.getString(KEY_SELECTED_HOSTNAME, "") ?: "",
            selectedPort = run {
                val host = (prefs.getString(KEY_SELECTED_HOST, "") ?: "").trim()
                val hostname = (prefs.getString(KEY_SELECTED_HOSTNAME, "") ?: "").trim()
                val rawPort = prefs.getInt(KEY_SELECTED_PORT, com.carbonvpn.core.config.builder.FoxyTunnelConfig.DEFAULT_PROXY_PORT)
                    .coerceIn(1, 65535)
                if (rawPort == 443 && (
                        hostname.endsWith("fastly-masque.net", ignoreCase = true) ||
                            host.endsWith("fastly-masque.net", ignoreCase = true) ||
                            (host.isEmpty() && hostname.isEmpty())
                        )
                ) {
                    prefs.edit().putInt(
                        KEY_SELECTED_PORT,
                        com.carbonvpn.core.config.builder.FoxyTunnelConfig.DEFAULT_PROXY_PORT
                    ).apply()
                    com.carbonvpn.core.config.builder.FoxyTunnelConfig.DEFAULT_PROXY_PORT
                } else {
                    rawPort
                }
            },
            autoFastest = prefs.getBoolean(KEY_AUTO_FASTEST, false),
            account = FoxyAccountSummary(
                signedIn = signedIn,
                email = email,
                quotaRemaining = quotaRemaining,
                maxBytes = maxBytes,
                isUnlimited = isUnlimited
            )
        )
    }

    private inline fun mutate(editor: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(editor).apply()
        _settings.value = readSnapshot()
    }

    fun setDns(provider: FoxyDnsProvider, customUrl: String = _settings.value.customDohUrl) {
        mutate {
            putString(KEY_DNS_PROVIDER, provider.id)
            if (provider == FoxyDnsProvider.CUSTOM) {
                putString(KEY_CUSTOM_DOH_URL, customUrl.trim())
            }
        }
    }

    fun setBootstrapDns(provider: FoxyDnsProvider, customUrl: String = _settings.value.customBootstrapDohUrl) {
        mutate {
            putString(KEY_BOOTSTRAP_DNS_PROVIDER, provider.id)
            if (provider == FoxyDnsProvider.CUSTOM) {
                putString(KEY_CUSTOM_BOOTSTRAP_DOH_URL, customUrl.trim())
            }
        }
    }

    fun setRelayer(
        provider: FoxyRelayerProvider,
        customUrl: String = _settings.value.customRelayerUrl,
        failoverEnabled: Boolean = _settings.value.relayerFailoverEnabled,
        endpoints: Set<String> = _settings.value.relayedEndpoints
    ) {
        mutate {
            putString(KEY_RELAYER_PROVIDER, provider.id)
            putString(KEY_CUSTOM_RELAYER_URL, customUrl.trim())
            putBoolean(KEY_RELAYER_FAILOVER_ENABLED, failoverEnabled)
            putStringSet(KEY_RELAYED_ENDPOINTS, endpoints)
        }
    }

    fun setTlsFragment(mode: FoxyTlsFragmentMode, fallbackDelayMs: Int = _settings.value.fragmentFallbackDelayMs) {
        mutate {
            putString(KEY_TLS_FRAGMENT_MODE, mode.id)
            putInt(KEY_FRAGMENT_DELAY_MS, fallbackDelayMs.coerceIn(50, 2000))
        }
    }

    fun setUtlsFingerprint(fingerprint: FoxyUtlsFingerprint) {
        mutate { putString(KEY_UTLS_FINGERPRINT, fingerprint.id) }
    }

    fun setHttpVersion(version: FoxyHttpVersion) {
        mutate { putString(KEY_HTTP_VERSION, version.id) }
    }

    fun setIpMode(mode: FoxyIpMode) {
        mutate { putString(KEY_IP_MODE, mode.id) }
    }

    fun setCustomEdgeAddress(address: String) {
        mutate { putString(KEY_CUSTOM_EDGE_ADDRESS, address.trim()) }
    }

    fun setMtu(mtu: Int) {
        mutate { putInt(KEY_MTU, mtu.coerceIn(1200, 1500)) }
    }

    val h3PoolSize: Int
        get() = current.h3PoolSize

    fun setH3PoolSize(size: Int) {
        mutate { putInt(KEY_H3_POOL_SIZE, size.coerceIn(2, 4)) }
    }

    val udpRelay: Boolean
        get() = current.udpRelay

    fun setUdpRelay(enabled: Boolean) {
        mutate { putBoolean(KEY_UDP_RELAY, enabled) }
    }

    val skipFrontCore: Boolean
        get() = current.skipFrontCore

    fun setFastPath(mode: String) {
        mutate { putString(KEY_FAST_PATH, mode) }
    }

    fun setSkipFrontCore(enabled: Boolean) {
        mutate { putBoolean(KEY_SKIP_FRONT_CORE, enabled) }
    }

    fun setBypassLocalNetwork(enabled: Boolean) {
        mutate { putBoolean(KEY_BYPASS_LAN, enabled) }
    }

    fun setLocalProxy(enabled: Boolean, port: Int = _settings.value.localProxyPort) {
        mutate {
            putBoolean(KEY_LOCAL_PROXY_ENABLED, enabled)
            putInt(KEY_LOCAL_PROXY_PORT, port.coerceIn(1024, 65535))
        }
    }

    fun setLatencyProbeUrl(url: String) {
        val clean = url.trim().takeIf { isValidHttpsUrl(it) } ?: FOXY_DEFAULT_LATENCY_PROBE_URL
        mutate { putString(KEY_LATENCY_PROBE_URL, clean) }
    }

    fun setUpstreamProxy(
        enabled: Boolean,
        type: FoxyUpstreamProxyType = _settings.value.upstreamProxyType,
        host: String = _settings.value.upstreamProxyHost,
        port: Int = _settings.value.upstreamProxyPort,
        username: String = _settings.value.upstreamProxyUsername,
        password: String = _settings.value.upstreamProxyPassword
    ) {
        mutate {
            putBoolean(KEY_UPSTREAM_ENABLED, enabled)
            putString(KEY_UPSTREAM_TYPE, type.id)
            putString(KEY_UPSTREAM_HOST, host.trim())
            putInt(KEY_UPSTREAM_PORT, port.coerceIn(1, 65535))
            putString(KEY_UPSTREAM_USER, username)
            putString(KEY_UPSTREAM_PASS, password)
        }
    }

    /**
     * [autoFastest] true keeps "Fastest here" as the user's choice while the city it found is
     * remembered; a city picked by hand turns it off.
     */
    fun setSelectedServer(candidate: FoxyProxyCandidate, autoFastest: Boolean = false) {
        mutate {
            putBoolean(KEY_AUTO_FASTEST, autoFastest)
            putString(KEY_SELECTED_COUNTRY, candidate.countryCode)
            putString(KEY_SELECTED_CITY, candidate.cityCode)
            putString(KEY_SELECTED_HOST, candidate.host)
            putString(KEY_SELECTED_HOSTNAME, candidate.hostname)
            putInt(KEY_SELECTED_PORT, candidate.port)
        }
    }

    fun saveAccountSignedIn(email: String?) {
        mutate {
            putBoolean(KEY_ACCOUNT_SIGNED_IN, true)
            if (!email.isNullOrBlank()) putString(KEY_ACCOUNT_EMAIL, email)
        }
    }

    fun saveAccountQuota(isUnlimited: Boolean, quotaRemaining: Long?, maxBytes: Long?) {
        mutate {
            putBoolean(KEY_ACCOUNT_SIGNED_IN, true)
            putBoolean(KEY_QUOTA_UNLIMITED, isUnlimited)
            if (quotaRemaining != null) putLong(KEY_QUOTA_REMAINING, quotaRemaining) else remove(KEY_QUOTA_REMAINING)
            if (maxBytes != null) putLong(KEY_QUOTA_MAX_BYTES, maxBytes) else remove(KEY_QUOTA_MAX_BYTES)
        }
    }

    fun clearAccount() {
        mutate {
            putBoolean(KEY_ACCOUNT_SIGNED_IN, false)
            remove(KEY_ACCOUNT_EMAIL)
            remove(KEY_QUOTA_REMAINING)
            remove(KEY_QUOTA_MAX_BYTES)
            remove(KEY_QUOTA_UNLIMITED)
        }
    }

    companion object {
        private const val PREFS_NAME = "foxyvpn_settings"
        private const val KEY_FAST_PATH = "fast_path"
        private const val KEY_DNS_PROVIDER = "dns_provider"
        private const val KEY_CUSTOM_DOH_URL = "custom_doh_url"
        private const val KEY_BOOTSTRAP_DNS_PROVIDER = "bootstrap_dns_provider"
        private const val KEY_CUSTOM_BOOTSTRAP_DOH_URL = "custom_bootstrap_doh_url"
        private const val KEY_RELAYER_PROVIDER = "relayer_provider"
        private const val KEY_CUSTOM_RELAYER_URL = "custom_relayer_url"
        private const val KEY_RELAYER_FAILOVER_ENABLED = "relayer_failover_enabled"
        private const val KEY_RELAYED_ENDPOINTS = "relayed_endpoints"
        private const val KEY_TLS_FRAGMENT_MODE = "tls_fragment_mode"
        private const val KEY_FRAGMENT_DELAY_MS = "fragment_delay_ms"
        private const val KEY_UTLS_FINGERPRINT = "utls_fingerprint"
        private const val KEY_HTTP_VERSION = "http_version"
        private const val KEY_IP_MODE = "ip_mode"
        private const val KEY_CUSTOM_EDGE_ADDRESS = "custom_edge_address"
        private const val KEY_MTU = "mtu"
        private const val KEY_H3_POOL_SIZE = "h3_pool_size"
        private const val KEY_UDP_RELAY = "udp_relay"
        private const val KEY_SKIP_FRONT_CORE = "skip_front_core"
        private const val KEY_BYPASS_LAN = "bypass_lan"
        private const val KEY_HIDDEN_OPTIONS_RESET = "carbon_hidden_options_reset"
        private const val KEY_LOCAL_PROXY_ENABLED = "local_proxy_enabled"
        private const val KEY_LOCAL_PROXY_PORT = "local_proxy_port"
        private const val KEY_LATENCY_PROBE_URL = "latency_probe_url"
        private const val KEY_UPSTREAM_ENABLED = "upstream_enabled"
        private const val KEY_UPSTREAM_TYPE = "upstream_type"
        private const val KEY_UPSTREAM_HOST = "upstream_host"
        private const val KEY_UPSTREAM_PORT = "upstream_port"
        private const val KEY_UPSTREAM_USER = "upstream_user"
        private const val KEY_UPSTREAM_PASS = "upstream_pass"
        private const val KEY_SELECTED_COUNTRY = "selected_country"
        private const val KEY_SELECTED_CITY = "selected_city"
        private const val KEY_SELECTED_HOST = "selected_host"
        private const val KEY_SELECTED_HOSTNAME = "selected_hostname"
        private const val KEY_SELECTED_PORT = "selected_port"
        private const val KEY_AUTO_FASTEST = "auto_fastest"
        private const val KEY_ACCOUNT_SIGNED_IN = "account_signed_in"
        private const val KEY_ACCOUNT_EMAIL = "account_email"
        private const val KEY_QUOTA_REMAINING = "quota_remaining"
        private const val KEY_QUOTA_MAX_BYTES = "quota_max_bytes"
        private const val KEY_QUOTA_UNLIMITED = "quota_unlimited"

        fun isValidHttpsUrl(raw: String): Boolean {
            val parsed = raw.trim().toHttpUrlOrNull() ?: return false
            return parsed.isHttps && parsed.host.isNotBlank()
        }

        fun isValidRelayerUrl(raw: String): Boolean {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return false
            val withScheme = if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) trimmed
            else "https://$trimmed"
            val parsed = withScheme.toHttpUrlOrNull() ?: return false
            return parsed.isHttps && parsed.host.contains('.')
        }

        fun isValidEdgeAddress(raw: String): Boolean {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return true
            if (trimmed.contains("://") || trimmed.contains('/')) return false
            return runCatching {
                InetAddress.getByName(trimmed.trim('[', ']'))
                true
            }.getOrElse { trimmed.contains('.') && !trimmed.contains(' ') }
        }
    }
}
