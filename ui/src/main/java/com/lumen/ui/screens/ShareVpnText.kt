package com.lumen.ui.screens

/** Titles for the "Share VPN" settings page (Persian and English; other languages use English). */
internal object ShareVpnText {
    fun title(localeCode: String) = if (localeCode == "fa") "اشتراک VPN" else "Share VPN"

    fun summary(localeCode: String) = if (localeCode == "fa")
        "اشتراک اینترنت VPN با هات‌اسپات، کابل USB یا بلوتوث"
    else "Share the VPN over the hotspot, USB or Bluetooth"

    /** The Carbon releases page, where Carbon Share for Windows is published. */
    const val RELEASES_URL = "https://github.com/sinamp00/Carbon/releases"
}
