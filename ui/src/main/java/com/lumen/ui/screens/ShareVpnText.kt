package com.lumen.ui.screens

/** Titles for the "Share VPN" settings page (Persian and English; other languages use English). */
internal object ShareVpnText {
    fun title(localeCode: String) = if (localeCode == "fa") "اشتراک VPN" else "Share VPN"

    fun summary(localeCode: String) = if (localeCode == "fa")
        "اینترنتِ VPN را با کامپیوتر، هات‌اسپات و کابل USB شریک شوید"
    else "Share the VPN with a PC, the hotspot or a USB cable"

    /** The Carbon releases page, where Carbon Share for Windows is published. */
    const val RELEASES_URL = "https://github.com/sinamp00/Carbon/releases"
}
