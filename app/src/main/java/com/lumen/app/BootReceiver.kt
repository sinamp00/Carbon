package com.lumen.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat
import com.lumen.core.vpn.LumenVpnService
import com.lumen.core.vpn.VpnLogBus
import com.lumen.core.vpn.VpnStartIntentFactory

/**
 * Starts the last active Carbon tunnel on device boot when the user enabled
 * "Auto-connect on boot" in Settings or Onboarding and Android already holds VPN consent.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) return
        val prefs = context.getSharedPreferences(VpnStartIntentFactory.PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("boot_auto_connect", false)) return
        if (LumenVpnService.isRunning.value || LumenVpnService.isStarting.value) return
        val params = VpnStartIntentFactory.startParamsFromPrefs(context)
        if (!VpnStartIntentFactory.hasUsableConfig(context)) return
        if (!params.proxyOnly && VpnService.prepare(context) != null) return
        val startIntent = VpnStartIntentFactory.buildStartIntent(context, params)
        runCatching {
            ContextCompat.startForegroundService(context, startIntent)
        }.onFailure { err ->
            VpnLogBus.warning("BOOT", "Auto-connect on boot skipped: ${err.message}")
        }
    }
}
