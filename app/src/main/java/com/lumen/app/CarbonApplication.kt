package com.lumen.app

import android.app.Application
import com.lumen.app.foxy.FoxyManager
import com.lumen.core.vpn.LumenVpnService
import com.lumen.core.vpn.VpnLogBus

/**
 * Process-level initializer so VpnLogBus and the shared FoxyManager bridge are bound
 * before any service, tile, widget, or Activity entrypoint starts the VPN.
 */
class CarbonApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        VpnLogBus.init(this)
        LumenVpnService.foxyRuntimeBridge = FoxyManager.getInstance(this)
    }
}
