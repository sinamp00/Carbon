package com.carbonvpn.core.vpn

import android.net.Network
import android.net.VpnService

data class FoxyTokenRenewal(
    val newJwt: String,
    val newExpiresAtEpochSeconds: Long,
    val updatedSourceConfigJson: String,
    val hotSwappedInRelay: Boolean
)

/**
 * Decouples :core:vpn from OkHttp/FxA/Guardian classes in :app while allowing
 * CarbonVpnService to:
 * 1) Protect FoxyVPN control-plane sockets via VpnService.protect
 * 2) Start/stop the optional in-process HTTP/2 CONNECT local relay
 * 3) Refresh short-lived Mozilla Guardian ProxyPass JWT tokens during long sessions
 */
interface FoxyRuntimeBridge {
    fun bindService(service: VpnService?, underlyingNetwork: () -> Network?)

    fun prepareRuntimeConfig(service: VpnService, rawConfigJson: String): String

    suspend fun renewConfigIfNeeded(sourceConfigJson: String): FoxyTokenRenewal?

    fun stopRelay()
}
