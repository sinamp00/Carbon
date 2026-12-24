package com.carbonvpn.app.core

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.util.Log

/** Does nothing: it is switched on and off so that the launcher looks at this app's icon again. */
class IconRefresh : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Unit
}

/**
 * The icon on the phone's home screen. Each one is a launcher entry of its own in the manifest
 * (written by tools/app_icons.py) and one of them is on.
 */
object AppIcons {
    /** The icon that follows the phone's theme. */
    const val AUTO = "auto"

    private const val DEFAULT_ENTRY = "dev.cluvex.zedsecure.MainActivity"
    private const val PREFIX = "com.carbonvpn.app.icon."
    private const val PREFS = "app_icon"
    private const val KEY_NIGHT = "night"
    private const val ON = PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    private const val OFF = PackageManager.COMPONENT_ENABLED_STATE_DISABLED

    private fun entry(ctx: Context, id: String) = ComponentName(ctx.packageName, if (id == AUTO) DEFAULT_ENTRY else PREFIX + id)

    private fun entries(ctx: Context): List<ComponentName> = launcherEntries(ctx).ifEmpty { listOf(entry(ctx, AUTO)) }

    @Suppress("DEPRECATION")
    private fun launcherEntries(ctx: Context): List<ComponentName> = ctx.packageManager.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(ctx.packageName),
        0,
    ).map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }

    fun current(ctx: Context): String = entries(ctx).first().className.let { if (it.startsWith(PREFIX)) it.removePrefix(PREFIX) else AUTO }

    /** Puts [id] on. False when this version has no such icon, or the phone refused. */
    fun set(ctx: Context, id: String): Boolean {
        val pm = ctx.packageManager
        val wanted = entry(ctx, id)
        val now = entries(ctx)
        if (now == listOf(wanted)) return true
        val done = runCatching {
            // The new one first: with none on, even for a moment, the launcher drops the app.
            if (Build.VERSION.SDK_INT >= 33) {
                pm.setComponentEnabledSettings(
                    (listOf(wanted to ON) + (now - wanted).map { it to OFF }).map { (c, state) -> PackageManager.ComponentEnabledSetting(c, state, PackageManager.DONT_KILL_APP) },
                )
            } else {
                pm.setComponentEnabledSetting(wanted, ON, PackageManager.DONT_KILL_APP)
                (now - wanted).forEach { pm.setComponentEnabledSetting(it, OFF, PackageManager.DONT_KILL_APP) }
            }
        }.onFailure { Log.w("Carbon", "Icon $id could not be put on", it) }.isSuccess
        // The widget and the notification open the app by the entry that was on when they were drawn.
        if (done) runCatching { CarbonWidgetProvider.refresh(ctx, force = true) }
        return done
    }

    /** An app with no icon at all could never be opened again; and only one should be on. */
    fun heal(ctx: Context) {
        val on = launcherEntries(ctx)
        if (on.isEmpty()) ctx.packageManager.setComponentEnabledSetting(entry(ctx, AUTO), ON, PackageManager.DONT_KILL_APP)
        else if (on.size > 1) set(ctx, on.first { it.className.startsWith(PREFIX) }.className.removePrefix(PREFIX))
    }

    /** Launchers keep the picture they drew first; when the phone's theme has changed, this makes them draw it anew. */
    fun followTheme(ctx: Context, config: Configuration = ctx.resources.configuration) {
        val night = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.contains(KEY_NIGHT) && prefs.getBoolean(KEY_NIGHT, false) == night) return
        prefs.edit().putBoolean(KEY_NIGHT, night).apply()
        if (current(ctx) != AUTO) return
        val bell = ComponentName(ctx, IconRefresh::class.java)
        val pm = ctx.packageManager
        val next = if (pm.getComponentEnabledSetting(bell) == ON) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else ON
        runCatching { pm.setComponentEnabledSetting(bell, next, PackageManager.DONT_KILL_APP) }
    }
}
