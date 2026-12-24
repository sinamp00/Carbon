package com.carbonvpn.app.core

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import com.carbonvpn.app.CarbonApp
import com.carbonvpn.app.R
import com.carbonvpn.app.data.net.NetworkInfoRepository
import com.carbonvpn.app.domain.config.CarbonBuiltIns
import com.carbonvpn.app.domain.config.VpnProfile
import com.carbonvpn.app.domain.model.ConnectionState
import com.carbonvpn.app.ui.widget.WidgetArt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The widgets the app paints itself: the way out on a map, the exit country's flag, the speeds as a
 * living graph, and four servers to switch between. They follow the chosen design like the app does.
 */
abstract class CarbonPictureWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) = refresh(ctx, true)

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: Bundle) = refresh(ctx, true)

    override fun onDeleted(ctx: Context, ids: IntArray) { present = null }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == ACTION_PICK) intent.getStringExtra(EXTRA_ID)?.let { pick(ctx.applicationContext, it) }
    }

    /** Makes a server the active one; a running VPN goes over to it, an idle one connects. */
    private fun pick(ctx: Context, id: String) {
        val pending = goAsync()
        scope.launch {
            try {
                val repo = (ctx as CarbonApp).container.configRepository
                if (repo.profile(id) == null) return@launch
                val same = repo.activeId.value == id
                val state = VpnManager.status.value.state
                if (same && state.isActive) return@launch
                repo.setActive(id)
                refresh(ctx, true)
                if (state.isActive || state.isTransitioning) {
                    if (Ikev2Controller.isActive) Ikev2Controller.stop(ctx) else AndroidVpn.stop(ctx)
                    // A broadcast may stay open for about ten seconds.
                    withTimeoutOrNull(6_000) { VpnManager.status.first { !it.state.isActive && !it.state.isTransitioning } } ?: return@launch
                    delay(350)
                }
                if (repo.profile(id)?.isSystemIkev2 == true || !VpnConsent.granted(ctx)) {
                    ctx.startActivity(LocalSecrets.connectIntent(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } else {
                    val start = Intent(ctx, CarbonVpnService::class.java).putExtra(VpnManager.EXTRA_COMMAND, VpnManager.CMD_START_ACTIVE)
                    if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(start) else ctx.startService(start)
                }
            } catch (_: Exception) {
                // Android may refuse a start from the background; the server is chosen all the same.
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val ACTION_PICK = "com.carbonvpn.app.widget.PICK"
        private const val EXTRA_ID = "id"
        private const val KEEP = 90
        private const val GRAPH_EVERY_MS = 2_000L

        private val kinds = listOf(CarbonMapWidget::class.java, CarbonFlagWidget::class.java, CarbonGraphWidget::class.java, CarbonServersWidget::class.java)
        fun of(kind: String): Class<out CarbonPictureWidget> = when (kind) {
            "map" -> CarbonMapWidget::class.java
            "flag" -> CarbonFlagWidget::class.java
            "graph" -> CarbonGraphWidget::class.java
            else -> CarbonServersWidget::class.java
        }

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val lock = Mutex()
        private val down = ArrayDeque<Long>()
        private val up = ArrayDeque<Long>()
        private val shown = HashMap<Int, String>()

        @Volatile private var present: Boolean? = null
        @Volatile private var graphAt = 0L
        private var askedFor: String? = null
        private var asked = 0
        private var askAt = 0L

        /** Called about once a second while connected; it paints only what changed, and nothing without a widget. */
        fun refresh(ctx: Context, force: Boolean) {
            if (!force && present == false) return
            val app = ctx.applicationContext
            val s = VpnManager.status.value
            synchronized(down) {
                if (s.state == ConnectionState.Connected) {
                    down.addLast(s.downloadBps); up.addLast(s.uploadBps)
                    while (down.size > KEEP) { down.removeFirst(); up.removeFirst() }
                } else if (!s.state.isTransitioning) { down.clear(); up.clear() }
            }
            scope.launch { lock.withLock { runCatching { paint(app, force) } } }
        }

        private suspend fun paint(base: Context, force: Boolean) {
            val mgr = AppWidgetManager.getInstance(base) ?: return
            val ids = kinds.map { it to mgr.getAppWidgetIds(ComponentName(base, it)) }
            present = ids.any { it.second.isNotEmpty() }
            if (present != true) { shown.clear(); return }
            if (ids.any { (kind, list) -> list.isNotEmpty() && (kind == CarbonMapWidget::class.java || kind == CarbonFlagWidget::class.java) }) findExit(base)
            val ctx = CarbonWidgetProvider.localized(base)
            val snap = CarbonWidgetProvider.snapshot(ctx)
            val theme = CarbonWidgetProvider.theme(ctx)
            for ((kind, list) in ids) for (id in list) {
                val (key, views) = render(ctx, base, kind, mgr, id, snap, theme, force) ?: continue
                shown[id] = key
                mgr.updateAppWidget(id, views)
            }
        }

        /** The app looks the exit country up when it is open; with it closed, the map and the flag ask themselves. */
        private fun findExit(app: Context) {
            if (VpnManager.status.value.state != ConnectionState.Connected || NetworkInfoRepository.exitCountry() != null) return
            if ((app as CarbonApp).container.configRepository.activeProfile()?.isDnsTunnel == true) return
            val key = NetworkInfoRepository.currentExitKey()
            if (askedFor != key) { askedFor = key; asked = 0; askAt = 0L }
            val now = SystemClock.elapsedRealtime()
            // The first moments of a tunnel often answer nothing, so it asks again, and then lets it be.
            if (asked >= 4 || now < askAt) return
            asked++; askAt = now + 9_000L
            scope.launch {
                runCatching { NetworkInfoRepository().fetchInfo() }
                if (NetworkInfoRepository.exitCountry() != null) refresh(app, true)
            }
        }

        private suspend fun render(
            ctx: Context, app: Context, kind: Class<*>, mgr: AppWidgetManager, id: Int,
            snap: CarbonWidgetProvider.Companion.Snapshot, theme: CarbonWidgetProvider.Companion.Theme, force: Boolean,
        ): Pair<String, RemoteViews>? {
            val p = theme.now
            val settings = (app as CarbonApp).container.settingsRepository.settings.value
            val exit = NetworkInfoRepository.exitCountry().takeIf { snap.connected } ?: (app.container.configRepository.activeProfile()?.countryCode).takeIf { snap.connected }
            val options = mgr.getAppWidgetOptions(id)
            val density = ctx.resources.displayMetrics.density
            // Upright: the smallest width goes with the largest height.
            val wdp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 300
            val hdp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 150
            // Two pixels to a unit are plenty here and keep the picture small enough to hand over.
            val scale = minOf(density, 2f)
            val w = (wdp * scale).toInt().coerceIn(80, 1100); val h = (hdp * scale).toInt().coerceIn(60, 900)
            val corner = (if (Build.VERSION.SDK_INT >= 31) ctx.resources.getDimension(android.R.dimen.system_app_widget_background_radius) / density else 24f) * scale
            val look = WidgetArt.Look(Color(p.surface), Color(p.ink), Color(p.muted).copy(alpha = 0.42f), Color(p.accent))
            val base = listOf(kind.simpleName, w, h, p.surface, p.accent, p.ink, snap.state, snap.server, snap.label, snap.on, exit, settings.appDesign, settings.noir.accent)

            return when (kind) {
                CarbonServersWidget::class.java -> servers(ctx, app, snap, p, base, id, force)
                CarbonGraphWidget::class.java -> {
                    val now = SystemClock.elapsedRealtime()
                    val key = (base + snap.down + snap.up).joinToString("|")
                    if (!force && (key == shown[id] || now - graphAt < GRAPH_EVERY_MS)) return null
                    graphAt = now
                    val (d, u) = synchronized(down) { down.toList() to up.toList() }
                    val v = RemoteViews(ctx.packageName, R.layout.widget_graph)
                    v.setImageViewBitmap(R.id.wp_art, WidgetArt.graph(d, u, w, h, corner, scale, look, Color(p.good)).asAndroidBitmap())
                    v.setTextViewText(R.id.wb_down, if (snap.connected) BidiText.ltr("↓ ${snap.down}") else snap.label)
                    v.setTextViewText(R.id.wb_up, if (snap.connected) BidiText.ltr("↑ ${snap.up}") else snap.server)
                    v.setTextColor(R.id.wb_down, p.ink); v.setTextColor(R.id.wb_up, p.muted)
                    power(ctx, v, snap, p)
                    key to v
                }
                else -> {
                    val key = base.joinToString("|")
                    if (!force && key == shown[id]) return null
                    val art = if (kind == CarbonMapWidget::class.java) WidgetArt.world(exit, w, h, corner, scale, look)
                    else WidgetArt.scene(settings.appDesign, settings.noir, exit, snap.connected, snap.busy, w, h, corner, scale) ?: WidgetArt.flag(exit, w, h, corner, scale, look)
                    val v = RemoteViews(ctx.packageName, R.layout.widget_picture)
                    if (art != null) v.setImageViewBitmap(R.id.wp_art, art.asAndroidBitmap())
                    v.setTextViewText(R.id.wb_server, snap.server)
                    v.setTextViewText(R.id.wb_line, snap.label)
                    v.setTextColor(R.id.wb_server, p.ink); v.setTextColor(R.id.wb_line, p.muted); v.setTextColor(R.id.wb_timer, p.muted)
                    CarbonWidgetProvider.timer(v, snap)
                    // A small square has room for the clock or the word, not both.
                    v.setViewVisibility(R.id.wb_line, if (snap.connected && wdp < 200) View.GONE else View.VISIBLE)
                    power(ctx, v, snap, p)
                    key to v
                }
            }
        }

        private fun power(ctx: Context, v: RemoteViews, snap: CarbonWidgetProvider.Companion.Snapshot, p: CarbonWidgetProvider.Companion.Palette) {
            v.setInt(R.id.wb_power_bg, "setColorFilter", if (snap.on) p.accent else p.ink)
            v.setInt(R.id.wb_power_icon, "setColorFilter", if (snap.on) p.onAccent else p.surface)
            CarbonWidgetProvider.clicks(ctx, v, snap, rootToggles = false)
        }

        private fun servers(
            ctx: Context, app: CarbonApp, snap: CarbonWidgetProvider.Companion.Snapshot, p: CarbonWidgetProvider.Companion.Palette, base: List<Any?>, id: Int, force: Boolean,
        ): Pair<String, RemoteViews>? {
            val repo = app.container.configRepository
            val active = repo.activeId.value
            val list = choose(repo.profiles.value, active)
            val key = (base + active + list.map { it.id + it.lastPingMs }).joinToString("|")
            if (!force && key == shown[id]) return null
            val v = RemoteViews(ctx.packageName, R.layout.widget_servers)
            v.setInt(R.id.wb_bg, "setColorFilter", p.surface)
            v.setTextViewText(R.id.wb_line, snap.label); v.setTextColor(R.id.wb_line, p.ink)
            ROWS.forEachIndexed { i, (row, dot, name, ping) ->
                val profile = list.getOrNull(i)
                v.setViewVisibility(row, if (profile == null) View.INVISIBLE else View.VISIBLE)
                if (profile == null) return@forEachIndexed
                val here = profile.id == active
                v.setInt(dot, "setColorFilter", if (here && snap.connected) p.good else if (here) p.accent else androidx.core.graphics.ColorUtils.blendARGB(p.surface, p.muted, 0.45f))
                v.setTextViewText(name, BidiText.auto(shownServerName(ctx, profile.name)))
                v.setTextColor(name, if (here) p.ink else p.muted)
                v.setTextViewText(ping, profile.lastPingMs?.takeIf { it > 0 }?.let { BidiText.ltr("$it ms") } ?: "")
                v.setTextColor(ping, p.muted)
                v.setOnClickPendingIntent(
                    row,
                    PendingIntent.getBroadcast(
                        ctx, 200 + i,
                        // The address keeps the four apart; Android would hand out one for all otherwise.
                        Intent(ctx, CarbonServersWidget::class.java).setAction(ACTION_PICK).setData(Uri.parse("carbon-widget:" + Uri.encode(profile.id))).putExtra(EXTRA_ID, profile.id),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
            }
            power(ctx, v, snap, p)
            return key to v
        }

        /** The active server, then the quickest ones that answered, then Carbon's own best known. */
        private fun choose(all: List<VpnProfile>, active: String?): List<VpnProfile> {
            val open = all.filter { !it.isLocked }
            val known = listOf("masque-h2", "masque-h3", "foxy", "lantern").mapNotNull { k -> open.firstOrNull { it.id == CarbonBuiltIns.ID_PREFIX + k } }
            return (open.filter { it.id == active } + open.filter { (it.lastPingMs ?: 0) > 0 }.sortedBy { it.lastPingMs } + known + open).distinctBy { it.id }.take(ROWS.size)
        }

        private class Row(val row: Int, val dot: Int, val name: Int, val ping: Int) {
            operator fun component1() = row
            operator fun component2() = dot
            operator fun component3() = name
            operator fun component4() = ping
        }

        private val ROWS = listOf(
            Row(R.id.ws_row1, R.id.ws_dot1, R.id.ws_name1, R.id.ws_ping1), Row(R.id.ws_row2, R.id.ws_dot2, R.id.ws_name2, R.id.ws_ping2),
            Row(R.id.ws_row3, R.id.ws_dot3, R.id.ws_name3, R.id.ws_ping3), Row(R.id.ws_row4, R.id.ws_dot4, R.id.ws_name4, R.id.ws_ping4),
        )
    }
}

class CarbonMapWidget : CarbonPictureWidget()
class CarbonFlagWidget : CarbonPictureWidget()
class CarbonGraphWidget : CarbonPictureWidget()
class CarbonServersWidget : CarbonPictureWidget()
