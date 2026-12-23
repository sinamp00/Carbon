package com.carbonvpn.core.vpn

import com.carbonvpn.app.core.LogBus

/** Carbon 3's log calls, written to the app's log. */
object VpnLogBus {
    fun info(tag: String, message: String) { LogBus.append("I/$tag $message"); android.util.Log.i("Carbon", "$tag $message") }
    fun warning(tag: String, message: String) { LogBus.append("W/$tag $message"); android.util.Log.w("Carbon", "$tag $message") }
    fun error(tag: String, message: String) { LogBus.append("E/$tag $message"); android.util.Log.e("Carbon", "$tag $message") }
}
