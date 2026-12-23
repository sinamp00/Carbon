package com.carbonvpn.app.foxy

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.carbonvpn.app.ui.screens.CarbonGlobalText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale

enum class FoxySelectionReason { FASTEST, FAILOVER, SWITCHED }

data class FoxySwitchResult(val candidate: FoxyProxyCandidate, val needsReconnect: Boolean)

sealed interface FoxyEvent {
    /**
     * Carbon picked another Carbon Global server by itself. [needsReconnect] is set when no
     * relay could be moved in place, so the tunnel has to be restarted to use it.
     */
    data class SelectionChanged(
        val candidate: FoxyProxyCandidate,
        val reason: FoxySelectionReason,
        val needsReconnect: Boolean = false
    ) : FoxyEvent
}

/** The "This server got filtered" notification and its "Switch to a working server" action. */
object FoxyAlerts {
    private const val CHANNEL_ID = "carbon_connection_alerts"
    private const val NOTIFICATION_ID = 0x0C4B
    const val ACTION_SWITCH = "com.carbonvpn.app.foxy.ACTION_SWITCH_SERVER"

    fun language(context: Context): String =
        context.getSharedPreferences("carbon_prefs", Context.MODE_PRIVATE)
            .getString("language", Locale.getDefault().language).orEmpty()

    private fun ensureChannel(context: Context, lang: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CarbonGlobalText.ALERT_CHANNEL.inLanguage(lang),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply { setShowBadge(false) }
        runCatching { manager.createNotificationChannel(channel) }
    }

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showServerFiltered(context: Context, serverName: String) {
        if (!canNotify(context)) return
        val lang = language(context)
        ensureChannel(context, lang)
        val switch = PendingIntent.getBroadcast(
            context,
            NOTIFICATION_ID,
            Intent(context, FoxySwitchReceiver::class.java).setAction(ACTION_SWITCH).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.carbonvpn.app.R.drawable.ic_tile_carbon)
            .setContentTitle(CarbonGlobalText.ALERT_FILTERED_TITLE.inLanguage(lang))
            .setContentText(CarbonGlobalText.ALERT_FILTERED_TEXT.format(lang, serverName))
            .setStyle(NotificationCompat.BigTextStyle().bigText(CarbonGlobalText.ALERT_FILTERED_TEXT.format(lang, serverName)))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .addAction(0, CarbonGlobalText.ALERT_SWITCH.inLanguage(lang), switch)
            .setContentIntent(switch)
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build()) }
    }

    /**
     * A short follow-up in place of the alert. With [openAppToReconnect] tapping it opens the app,
     * which reconnects on the new server (Android does not let a receiver open an activity itself).
     */
    fun showStatus(context: Context, text: String, openAppToReconnect: Boolean = false) {
        if (!canNotify(context)) return
        val lang = language(context)
        ensureChannel(context, lang)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.carbonvpn.app.R.drawable.ic_tile_carbon)
            .setContentTitle(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setAutoCancel(true)
        if (openAppToReconnect) {
            context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                ?.putExtra(FoxySwitchReceiver.EXTRA_RECONNECT, true)
                ?.let { launch ->
                    builder.setContentIntent(
                        PendingIntent.getActivity(
                            context, NOTIFICATION_ID + 1, launch,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    )
                }
        } else {
            builder.setTimeoutAfter(8_000L)
        }
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build()) }
    }

    fun cancelServerFiltered(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
    }
}

/**
 * Handles the alert's button without the app being open: the running relay is moved to a
 * server that answers. When no relay can be moved, the app is opened to reconnect.
 */
class FoxySwitchReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != FoxyAlerts.ACTION_SWITCH) return
        val app = context.applicationContext
        val lang = FoxyAlerts.language(app)
        FoxyAlerts.showStatus(app, CarbonGlobalText.ALERT_SWITCHING.inLanguage(lang))
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val manager = FoxyManager.getInstance(app)
                val result = runCatching { manager.switchToHealthyServer() }.getOrNull()
                if (result == null) {
                    FoxyAlerts.showStatus(app, CarbonGlobalText.ALERT_NO_ALTERNATIVE.inLanguage(lang))
                } else {
                    val name = "${result.candidate.countryName} · ${result.candidate.cityName}"
                    FoxyAlerts.showStatus(
                        app,
                        CarbonGlobalText.ALERT_SWITCHED.format(lang, name),
                        openAppToReconnect = result.needsReconnect
                    )
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_RECONNECT = "com.carbonvpn.app.foxy.EXTRA_RECONNECT"
    }
}
