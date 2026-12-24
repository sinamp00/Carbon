package com.carbonvpn.app.foxy

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.RemoteViews
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import com.carbonvpn.app.R

/**
 * Signing in to Mozilla in the phone's own browser. Google and Apple sign people in only there, and a
 * browser hands nothing back by itself: so the browser opens on top of Carbon with a bar of Carbon's
 * under the page. A tap on it sends Carbon the address of the page, and Mozilla's last page carries the
 * one-time code in its address.
 */
internal data class FoxyBrowserSignIn(val url: String, val state: String, val verifier: String) {

    /** The one-time code in [address], or null when it is not the last page of this very sign-in. */
    fun codeIn(address: Uri?): String? {
        if (address == null || !address.isHierarchical) return null
        if (address.scheme != "https" || address.host != "accounts.firefox.com") return null
        if (address.path?.trimEnd('/') != Uri.parse(FOXY_BROWSER_REDIRECT).path) return null
        if (address.getQueryParameter("state") != state) return null
        return address.getQueryParameter("code")?.takeIf { it.matches(Regex("^[0-9A-Za-z_-]{16,256}$")) }
    }

    /** Opens the browser over [activity]; false when the phone has none. */
    fun open(activity: Activity, fa: Boolean, white: Boolean): Boolean {
        val back = PendingIntent.getActivity(
            activity, REQUEST,
            Intent(activity, FoxySignInActivity::class.java).setAction(ACTION_BACK)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            // The browser writes the page's address into it, so it has to stay open to changes.
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0,
        )
        val title = if (fa) "برگشت به کربن" else "Back to Carbon"
        val note = if (fa) "وقتی نوشت Device connected اینجا بزنید" else "Tap here once it says Device connected"
        val bar = RemoteViews(activity.packageName, R.layout.browser_return).apply {
            setTextViewText(R.id.browser_return_title, title)
            setTextViewText(R.id.browser_return_note, note)
            if (white) {
                setInt(R.id.browser_return, "setBackgroundColor", 0xFFFFFFFF.toInt())
                setInt(R.id.browser_return_mark, "setColorFilter", 0xFF111113.toInt())
                setTextColor(R.id.browser_return_title, 0xFF111113.toInt())
                setTextColor(R.id.browser_return_note, 0xFF66666B.toInt())
            }
        }
        val tab = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .setUrlBarHidingEnabled(false)
            .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
            .setSecondaryToolbarViews(bar, intArrayOf(R.id.browser_return), back)
            // Browsers without a bottom bar still have the menu.
            .addMenuItem(title, back)
            .build()
        val chosen = runCatching { CustomTabsClient.getPackageName(activity, KNOWN) }.getOrNull()
        tab.intent.setPackage(chosen)
        return runCatching { tab.launchUrl(activity, Uri.parse(url)) }.isSuccess
    }

    companion object {
        const val ACTION_BACK = "com.carbonvpn.app.MOZILLA_BACK"
        private const val REQUEST = 71
        private val KNOWN = listOf("com.android.chrome", "com.chrome.beta", "com.brave.browser", "com.microsoft.emmx", "com.sec.android.app.sbrowser")
    }
}
