package com.carbonvpn.app.core

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import com.carbonvpn.app.domain.model.CapsuleWhen
import com.carbonvpn.app.domain.model.NotifChip
import androidx.core.graphics.drawable.IconCompat
import com.carbonvpn.app.R
import com.carbonvpn.app.ui.format.formatBytes
import com.carbonvpn.app.ui.format.formatRate

class VpnNotifications(private val ctx: Context) {
    enum class Stage { Preparing, Interface, Engine, Tunnel, Connected }

    data class Colors(
        val accent: Int,
        val deep: Int,
        val good: Int,
        val error: Int,
    )

    private var colorsKey: Any? = null
    private var colorsCache: Colors? = null

    private fun colors(): Colors {
        val settings = runCatching { (ctx.applicationContext as com.carbonvpn.app.CarbonApp).container.settingsRepository.settings.value }
            .getOrNull() ?: return FALLBACK
        val night = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val key = listOf(settings.appDesign, settings.bento.palette, settings.noir, settings.glass, settings.accentColor, settings.colorStyle, settings.colorContrast, settings.dynamicColor, night)
        colorsCache?.takeIf { key == colorsKey }?.let { return it }
        val computed = runCatching { themeColors(settings, night) }.getOrDefault(FALLBACK)
        colorsKey = key
        colorsCache = computed
        return computed
    }

    private fun themeColors(settings: com.carbonvpn.app.domain.model.AppSettings, night: Boolean): Colors {
        val dynamic = settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val seed = if (settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            androidx.compose.ui.graphics.Color(ctx.getColor(android.R.color.system_accent1_500))
        } else {
            com.carbonvpn.app.ui.theme.accentSeed(settings.accentColor)
        }
        // The shade is white by day, where a white accent would not be seen.
        fun seen(color: androidx.compose.ui.graphics.Color): Int {
            val light = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
            return if (!night && light > 0.8f) 0xFF1B1B1B.toInt() else color.toArgb()
        }
        return when (settings.appDesign) {
            com.carbonvpn.app.domain.model.AppDesign.Noir -> com.carbonvpn.app.ui.noir.NoirPalette.of(settings.noir, night).let { c ->
                Colors(accent = seen(c.accent), deep = seen(c.accent), good = c.good.toArgb(), error = c.bad.toArgb())
            }
            com.carbonvpn.app.domain.model.AppDesign.Arcade -> com.carbonvpn.app.ui.noir.ArcadePalette.of(settings.noir).let { c ->
                Colors(accent = if (night) c.accent.toArgb() else 0xFF1D2B53.toInt(), deep = seen(c.accent), good = c.good.toArgb(), error = c.bad.toArgb())
            }
            com.carbonvpn.app.domain.model.AppDesign.Ascii, com.carbonvpn.app.domain.model.AppDesign.Xp ->
                com.carbonvpn.app.ui.noir.NoirSkins.colors(settings.appDesign, settings.noir)!!.let { c ->
                    Colors(accent = if (night) c.accent.toArgb() else c.raised3.toArgb(), deep = seen(c.accent), good = c.good.toArgb(), error = c.bad.toArgb())
                }
            com.carbonvpn.app.domain.model.AppDesign.Glass -> com.carbonvpn.app.ui.glass.GlassPalette.of(night, settings.glass).let { c ->
                Colors(accent = seen(c.tint), deep = seen(c.tint), good = c.green.toArgb(), error = c.red.toArgb())
            }
            com.carbonvpn.app.domain.model.AppDesign.Bento -> com.carbonvpn.app.ui.bento.BentoPalettes.of(settings.bento.palette, night, seed, false).let { c ->
                Colors(accent = seen(c.lime), deep = seen(c.lime), good = c.good.toArgb(), error = c.bad.toArgb())
            }
            else -> com.carbonvpn.app.ui.theme.carbonColorScheme(night, settings.accentColor, settings.colorStyle, settings.colorContrast).let { c ->
                val primary = if (dynamic) seed else c.primary
                Colors(accent = seen(primary), deep = seen(primary), good = c.tertiary.toArgb(), error = c.error.toArgb())
            }
        }
    }

    private fun String.latin(): String = buildString(length) {
        for (ch in this@latin) {
            append(
                when (ch) {
                    in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
                    in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
                    '\u066B' -> '.'
                    '\u066C' -> ','
                    else -> ch
                },
            )
        }
    }

    sealed interface Phase {
        data class Connecting(val stage: Stage) : Phase
        data object Connected : Phase

        data class Failed(val reason: String, val retryable: Boolean = true) : Phase
    }

    fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            ctx.getString(R.string.notif_channel_name),

            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = ctx.getString(R.string.notif_channel_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        ctx.getSystemService(NotificationManager::class.java)?.apply {
            createNotificationChannel(channel)
            deleteNotificationChannel("zed_vpn") // its former name
        }
    }

    fun build(
        server: String,
        phase: Phase,
        protocolLabel: String = "",
        downBps: Long = 0,
        upBps: Long = 0,
        totalDown: Long = 0,
        totalUp: Long = 0,
        connectedAt: Long = 0,
        showSpeed: Boolean = true,
        livePromotion: Boolean = true,
        chip: NotifChip = NotifChip.Speed,
        capsuleWhen: CapsuleWhen = CapsuleWhen.Always,
        /** The speeds as a moving graph, for when the capsule is off. */
        cardStyle: Boolean = false,
        stop: PendingIntent? = null,
    ): android.app.Notification {
        @Suppress("NAME_SHADOWING") val server = shownServerName(ctx, server)
        val disconnect = stop ?: stopTunnel()
        val title = BidiText.auto(server.ifBlank { ctx.getString(R.string.app_name) })
        val colors = colors()
        // Asking for a Live Update the system will not show left a plain two-line text in its place.
        // While connecting it is always asked for: only then does the shade open the notification with
        // its progress bar. Once connected the capsule stays for those who chose it.
        val raised = phase is Phase.Connecting ||
            livePromotion && (phase !is Phase.Connected || capsuleWhen == CapsuleWhen.Always || busy)
        val live = raised && liveUpdatesAllowed(ctx) == true
        val b = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_carbon)
            .setContentTitle(title)
            .setColor(colors.accent)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openApp())

            .setRequestPromotedOngoing(live)

        if (raised) {
            val (status, detail) = when (phase) {
                is Phase.Connecting -> ctx.getString(R.string.notif_chip_connecting) to ctx.getString(stageLabel(phase.stage))
                Phase.Connected -> ctx.getString(R.string.state_connected) to
                    if (showSpeed) speedLine(downBps, upBps) else title.toString()
                is Phase.Failed -> ctx.getString(R.string.notif_title_disconnected) to phase.reason
            }
            b.addSamsungLive(status, detail, colors)
        }

        return when (phase) {
            is Phase.Connecting -> b.applyConnecting(phase.stage, protocolLabel, colors, disconnect).build()
            Phase.Connected -> when {
                live -> b.applyConnected(
                    protocolLabel, downBps, upBps, totalDown, totalUp, connectedAt, showSpeed, chip,
                    title, colors, meter = true, disconnect,
                ).build()
                cardStyle && showSpeed -> b.applyGraph(
                    protocolLabel, downBps, upBps, totalDown, totalUp, connectedAt, title, colors, disconnect,
                ).build()
                else -> b.applyConnected(
                    protocolLabel, downBps, upBps, totalDown, totalUp, connectedAt, showSpeed, chip,
                    title, colors, meter = false, disconnect,
                ).build()
            }
            is Phase.Failed -> b.applyFailed(phase, colors, disconnect).build()
        }
    }

    private val samples = ArrayDeque<Long>()
    private var busyUntil = 0L
    private val busy: Boolean get() = android.os.SystemClock.elapsedRealtime() < busyUntil

    /** One second's speeds: they move the graph, and tell whether the capsule has something to say. */
    @Synchronized
    fun sample(downBps: Long, upBps: Long) {
        samples.addLast(downBps + upBps)
        while (samples.size > GRAPH_COLS) samples.removeFirst()
        // It stays a little after the traffic stops, so it does not blink between two pages.
        if (downBps + upBps > BUSY_BPS) busyUntil = android.os.SystemClock.elapsedRealtime() + BUSY_KEEP_MS
    }

    /** Changes whenever what [build] draws from the samples does. */
    @Synchronized
    fun liveKey(): String = samples.joinToString("") { level(it, GRAPH_ROWS).toString() } + busy

    @Synchronized
    fun forget() { samples.clear(); busyUntil = 0L }

    /** How far up of [top] steps a speed goes: each step is a multiple, so slow and fast lines both move. */
    private fun level(bps: Long, top: Int): Int {
        if (bps < 200) return 0
        val part = kotlin.math.ln(bps / 200.0) / kotlin.math.ln(METER_TOP_BPS / 200.0)
        return kotlin.math.ceil(part * top).toInt().coerceIn(1, top)
    }

    /** The last speeds as columns of dots, like the flag on the home screen. */
    @Synchronized
    private fun graph(colors: Colors, rows: Int): android.graphics.Bitmap {
        val cell = 12
        val bitmap = android.graphics.Bitmap.createBitmap(GRAPH_COLS * cell, rows * cell, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val night = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val on = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = colors.accent }
        val off = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = if (night) 0x24FFFFFF else 0x1F000000 }
        val pad = GRAPH_COLS - samples.size
        for (col in 0 until GRAPH_COLS) {
            val lit = if (col < pad) 0 else level(samples[col - pad], rows)
            // Older columns fade, so the eye lands on now.
            on.alpha = 90 + 165 * col / (GRAPH_COLS - 1)
            for (row in 0 until rows) {
                val filled = rows - row <= lit
                canvas.drawCircle((col + 0.5f) * cell, (row + 0.5f) * cell, cell * if (filled) 0.40f else 0.30f, if (filled) on else off)
            }
        }
        return bitmap
    }

    private fun speedLine(downBps: Long, upBps: Long): String {
        val (dl, dlU) = formatRate(downBps).let { (n, u) -> n.latin() to u }
        val (ul, ulU) = formatRate(upBps).let { (n, u) -> n.latin() to u }
        return BidiText.ltr("↓ $dl $dlU  ↑ $ul $ulU").toString()
    }

    /**
     * Samsung's own live notifications and Now Bar (One UI 7 and later) read these extras instead of
     * Android's. Samsung shows them only for apps it has approved, unless its developer option for
     * them is on; elsewhere they mean nothing.
     */
    private fun NotificationCompat.Builder.addSamsungLive(status: String, detail: String, colors: Colors) {
        if (!Build.MANUFACTURER.equals("samsung", ignoreCase = true)) return
        val icon = android.graphics.drawable.Icon.createWithResource(ctx, R.drawable.ic_tile_carbon)
        addExtras(
            android.os.Bundle().apply {
                val p = "android.ongoingActivityNoti."
                putInt(p + "style", 1)
                putString(p + "primaryInfo", status)
                putString(p + "secondaryInfo", detail)
                putInt(p + "chipBgColor", colors.deep)
                putParcelable(p + "chipIcon", icon)
                putString(p + "chipExpandedText", status)
                putInt(p + "actionType", 1)
                putInt(p + "actionPrimarySet", 0)
                putString(p + "nowbarPrimaryInfo", status)
                putString(p + "nowbarSecondaryInfo", detail)
            },
        )
    }

    private fun NotificationCompat.Builder.applyConnecting(
        stage: Stage,
        protocolLabel: String,
        colors: Colors,
        disconnect: PendingIntent,
    ): NotificationCompat.Builder {
        val step = stage.ordinal.coerceIn(0, STAGE_COUNT)
        val progress = step * SEGMENT_LEN
        val stageText = ctx.getString(stageLabel(stage))

        val style = NotificationCompat.ProgressStyle()
            .setProgressSegments(
                listOf(colors.deep, colors.deep, colors.accent, colors.good)
                    .map { NotificationCompat.ProgressStyle.Segment(SEGMENT_LEN).setColor(it) },
            )
            .setProgressPoints(
                (1 until STAGE_COUNT).map { i ->
                    NotificationCompat.ProgressStyle.Point(i * SEGMENT_LEN).setColor(colors.accent)
                },
            )
            .setProgress(progress)
            .setProgressTrackerIcon(IconCompat.createWithResource(ctx, R.drawable.ic_bolt))
            .setProgressStartIcon(IconCompat.createWithResource(ctx, R.drawable.ic_home))
            .setProgressEndIcon(IconCompat.createWithResource(ctx, R.drawable.ic_public))

        return setContentText(stageText)
            .setStyle(style)

            .setShortCriticalText(ctx.getString(R.string.notif_chip_connecting))
            .setSubText(protocolLabel.takeIf { it.isNotBlank() }?.let(BidiText::ltr))
            .setShowWhen(false)
            .addAction(R.drawable.ic_close, ctx.getString(R.string.action_cancel), disconnect)
    }

    private fun NotificationCompat.Builder.applyConnected(
        protocolLabel: String,
        downBps: Long,
        upBps: Long,
        totalDown: Long,
        totalUp: Long,
        connectedAt: Long,
        showSpeed: Boolean,
        chip: NotifChip,
        configName: String,
        colors: Colors,
        /** Android's own live look, with the bar as a speedometer. */
        meter: Boolean,
        disconnect: PendingIntent,
    ): NotificationCompat.Builder {
        val (dl, dlU) = formatRate(downBps).let { (n, u) -> n.latin() to u }
        val (ul, ulU) = formatRate(upBps).let { (n, u) -> n.latin() to u }

        setShortCriticalText(chipText(chip, downBps, upBps, totalDown + totalUp, connectedAt, configName))
        setSubText(protocolLabel.takeIf { it.isNotBlank() }?.let(BidiText::ltr))
        addAction(R.drawable.ic_close, ctx.getString(R.string.action_disconnect), disconnect)
        // In the live look some phones write the running clock in place of the speeds.
        val timed = showSpeed && connectedAt > 0 && !meter
        setShowWhen(timed).setUsesChronometer(timed)
        if (timed) setWhen(connectedAt)
        if (!showSpeed) return setContentText(ctx.getString(R.string.state_connected))

        val speeds = BidiText.ltr(ctx.getString(R.string.notif_speeds, "$dl $dlU", "$ul $ulU"))
        setContentText(speeds)
        if (meter) {
            setSubText(BidiText.ltr("${elapsedShort(connectedAt)} · ${formatBytes(totalDown + totalUp).latin()}"))
            return setStyle(
                NotificationCompat.ProgressStyle()
                    .setProgressSegments(List(STAGE_COUNT) { NotificationCompat.ProgressStyle.Segment(SEGMENT_LEN).setColor(colors.accent) })
                    .setProgress(level(downBps + upBps, STAGE_COUNT * SEGMENT_LEN))
                    .setProgressTrackerIcon(IconCompat.createWithResource(ctx, R.drawable.ic_bolt))
                    .setProgressStartIcon(IconCompat.createWithResource(ctx, R.drawable.ic_home))
                    .setProgressEndIcon(IconCompat.createWithResource(ctx, R.drawable.ic_public)),
            )
        }
        val totals = ctx.getString(
            R.string.notif_totals,
            BidiText.ltr(formatBytes(totalDown).latin()),
            BidiText.ltr(formatBytes(totalUp).latin()),
        )
        return setStyle(NotificationCompat.BigTextStyle().bigText("$speeds\n$totals"))
    }

    private fun NotificationCompat.Builder.applyGraph(
        protocolLabel: String,
        downBps: Long,
        upBps: Long,
        totalDown: Long,
        totalUp: Long,
        connectedAt: Long,
        title: String,
        colors: Colors,
        disconnect: PendingIntent,
    ): NotificationCompat.Builder {
        val (dl, dlU) = formatRate(downBps).let { (n, u) -> n.latin() to u }
        val (ul, ulU) = formatRate(upBps).let { (n, u) -> n.latin() to u }
        val since = if (connectedAt > 0) (System.currentTimeMillis() - connectedAt).coerceAtLeast(0) else 0L
        val base = android.os.SystemClock.elapsedRealtime() - since
        val small = android.widget.RemoteViews(ctx.packageName, R.layout.notif_live_small).apply {
            setTextViewText(R.id.notif_title, title)
            setTextViewText(R.id.notif_down, BidiText.ltr("↓ $dl $dlU"))
            setImageViewBitmap(R.id.notif_graph, graph(colors, 3))
        }
        val big = android.widget.RemoteViews(ctx.packageName, R.layout.notif_live_big).apply {
            setTextViewText(R.id.notif_title, title)
            setChronometer(R.id.notif_timer, base, null, connectedAt > 0)
            setImageViewBitmap(R.id.notif_graph, graph(colors, GRAPH_ROWS))
            setTextViewText(R.id.notif_down, BidiText.ltr("↓ $dl $dlU"))
            setTextViewText(R.id.notif_up, BidiText.ltr("↑ $ul $ulU"))
            setTextViewText(R.id.notif_down_total, BidiText.ltr(formatBytes(totalDown).latin()))
            setTextViewText(R.id.notif_up_total, BidiText.ltr(formatBytes(totalUp).latin()))
        }
        // Read out, and shown by watches and cars, which do not draw the views above.
        return setContentText(BidiText.ltr(ctx.getString(R.string.notif_speeds, "$dl $dlU", "$ul $ulU")))
            .setSubText(protocolLabel.takeIf { it.isNotBlank() && it != ctx.getString(R.string.app_name) }?.let(BidiText::ltr))
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(small)
            .setCustomBigContentView(big)
            .setShowWhen(false)
            .addAction(R.drawable.ic_close, ctx.getString(R.string.action_disconnect), disconnect)
    }

    /** What the capsule says. */
    private fun chipText(
        chip: NotifChip,
        downBps: Long,
        upBps: Long,
        totalBytes: Long,
        connectedAt: Long,
        configName: String,
    ): String {
        fun rate(bps: Long) = formatRate(bps).let { (n, u) -> n.latin() + "\u202F" + u }
        // The capsule cuts what is longer than some nine letters, so two speeds go without "B/s", and
        // without the decimals or the space when they still would not fit.
        fun short(bps: Long, decimals: Boolean) = formatRate(bps).let { (n, u) ->
            n.latin().let { if (decimals) it else it.substringBefore('.') } + u.take(1).takeIf { it != "B" }.orEmpty()
        }
        fun both(): String {
            val full = "↓${short(downBps, true)} ↑${short(upBps, true)}"
            if (full.length <= CHIP_FITS) return full
            val whole = "↓${short(downBps, false)} ↑${short(upBps, false)}"
            return if (whole.length <= CHIP_FITS) whole else whole.replace(" ", "")
        }
        return when (chip) {
            NotifChip.Speed -> BidiText.ltr("↓ ${rate(downBps)}").toString()
            NotifChip.BothSpeeds -> BidiText.ltr(both()).toString()
            NotifChip.ConfigName -> BidiText.auto(shorten(configName)).toString()
            NotifChip.Duration -> BidiText.ltr(elapsedShort(connectedAt)).toString()
            NotifChip.Total -> BidiText.ltr(formatBytes(totalBytes).latin()).toString()
            // With no text at all some phones write the title instead: this one takes no room.
            NotifChip.None -> "\u200B"
        }
    }

    private fun shorten(name: String): String {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return ctx.getString(R.string.app_name)
        return if (trimmed.length <= CHIP_MAX_CHARS) trimmed
        else trimmed.take(CHIP_MAX_CHARS - 1).trimEnd() + "…"
    }

    private fun elapsedShort(connectedAt: Long): String {
        if (connectedAt <= 0) return "<1m"
        val seconds = ((System.currentTimeMillis() - connectedAt) / 1000).coerceAtLeast(0)
        return when {
            seconds < 60 -> "<1m"
            seconds < 3600 -> "${seconds / 60}m"
            else -> "${seconds / 3600}h ${seconds % 3600 / 60}m"
        }
    }

    private fun NotificationCompat.Builder.applyFailed(
        phase: Phase.Failed,
        colors: Colors,
        disconnect: PendingIntent,
    ): NotificationCompat.Builder {
        val reason = BidiText.auto(phase.reason)
        val b = setContentTitle(ctx.getString(R.string.notif_title_disconnected))
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setShortCriticalText(ctx.getString(R.string.notif_chip_off))
            .setShowWhen(false)
            .setColor(colors.error)
        if (phase.retryable) {
            b.addAction(R.drawable.ic_sync, ctx.getString(R.string.action_retry), reconnect())
        }
        return b.addAction(R.drawable.ic_close, ctx.getString(R.string.action_disconnect), disconnect)
    }

    private fun openApp(): PendingIntent =
        PendingIntent.getActivity(
            ctx, REQ_OPEN, ctx.packageManager.getLaunchIntentForPackage(ctx.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun stopTunnel(): PendingIntent =
        PendingIntent.getService(
            ctx, REQ_STOP,
            Intent(ctx, CarbonVpnService::class.java)
                .putExtra(VpnManager.EXTRA_COMMAND, VpnManager.CMD_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun reconnect(): PendingIntent =
        PendingIntent.getActivity(
            ctx, REQ_RETRY,
            LocalSecrets.connectIntent(ctx),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun stageLabel(stage: Stage): Int = when (stage) {
        Stage.Preparing -> R.string.notif_stage_preparing
        Stage.Interface -> R.string.notif_stage_interface
        Stage.Engine -> R.string.notif_stage_engine
        Stage.Tunnel -> R.string.notif_stage_tunnel
        Stage.Connected -> R.string.state_connected
    }

    companion object {
        private const val CHIP_MAX_CHARS = 14
        private const val CHIP_FITS = 9
        private const val GRAPH_COLS = 40
        private const val GRAPH_ROWS = 6
        private const val METER_TOP_BPS = 20_000_000.0
        private const val BUSY_BPS = 50_000L
        private const val BUSY_KEEP_MS = 15_000L

        /**
         * Whether Android draws this app's Live Updates: null before Android 16, which has none,
         * and false while the switch in Android's own settings is off, as some makers ship it.
         */
        fun liveUpdatesAllowed(context: Context): Boolean? =
            if (Build.VERSION.SDK_INT < 36) null
            else runCatching { androidx.core.app.NotificationManagerCompat.from(context).canPostPromotedNotifications() }.getOrDefault(false)

        const val CHANNEL_ID = "carbon_vpn"
        const val NOTIFICATION_ID = 1
        const val IKEV2_NOTIFICATION_ID = 2

        const val ACTION_CONNECT = "com.carbonvpn.app.action.CONNECT"

        private const val REQ_OPEN = 0
        private const val REQ_STOP = 1
        private const val REQ_RETRY = 2

        private const val STAGE_COUNT = 4
        private const val SEGMENT_LEN = 25

        private val FALLBACK = Colors(
            accent = 0xFFC7F24E.toInt(),
            deep = 0xFF311B6B.toInt(),
            good = 0xFF7BE495.toInt(),
            error = 0xFFB3261E.toInt(),
        )
    }
}

/** A server's name as the app itself writes it: Carbon's own have Persian names too. */
internal fun shownServerName(ctx: Context, stored: String): String = runCatching {
    com.carbonvpn.app.domain.config.CarbonBuiltIns.displayName(
        stored,
        (ctx.applicationContext as com.carbonvpn.app.CarbonApp).container.configRepository.profiles.value,
        java.util.Locale.getDefault().language == "fa",
    )
}.getOrDefault(stored)
