package com.lumen.app.glass

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumen.app.vm.MainViewModel
import com.lumen.core.vpn.LumenVpnService
import com.lumen.core.vpn.VpnStartIntentFactory
import com.lumen.ui.screens.localizedName
import com.lumen.ui.screens.localizedProtocol
import com.lumen.ui.components.ConnectionState as CarbonState
import dev.cluvex.zedsecure.data.net.NetworkInfo
import dev.cluvex.zedsecure.domain.model.ConnectionState
import dev.cluvex.zedsecure.ui.bento.BentoActiveServer
import dev.cluvex.zedsecure.ui.connection.ConnectionUiState
import dev.cluvex.zedsecure.ui.glass.GlassHome
import kotlinx.coroutines.delay

/** ZedSecure's Glass home, fed from Carbon's connection, traffic and exit-network state. */
@Composable
internal fun GlassHomeRoute(
    main: MainViewModel,
    contentPadding: PaddingValues,
    onToggleConnection: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenNetwork: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenUrl: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val carbonState by main.connectionState.collectAsStateWithLifecycle()
    val server by main.activeNode.collectAsStateWithLifecycle()
    val traffic by LumenVpnService.trafficStats.collectAsStateWithLifecycle()
    val ping by main.connectedPing.collectAsStateWithLifecycle()
    val checkingPing by main.checkingConnectedPing.collectAsStateWithLifecycle()
    val settings by main.settings.collectAsStateWithLifecycle()
    val pingingIds by main.pingingNodeIds.collectAsStateWithLifecycle()
    // Carbon's broadcast notice, shown beside the wordmark exactly as on the classic home.
    val announcement by main.announcement.collectAsStateWithLifecycle()
    val readAnnouncementIds by main.readAnnouncementIds.collectAsStateWithLifecycle()
    var showAnnouncement by remember { androidx.compose.runtime.mutableStateOf(false) }
    val strings = com.lumen.ui.screens.LocalStrings.current

    val connected = carbonState == CarbonState.Connected
    val state = when (carbonState) {
        CarbonState.Disconnected -> ConnectionState.Idle
        CarbonState.Connecting -> ConnectionState.Connecting
        CarbonState.Connected -> ConnectionState.Connected
        CarbonState.Error -> ConnectionState.Error
    }

    // Session clock: the VPN service records when the tunnel came up.
    var startedAt by remember { mutableLongStateOf(0L) }
    var elapsed by remember { mutableIntStateOf(0) }
    LaunchedEffect(connected) {
        if (!connected) { startedAt = 0L; elapsed = 0; return@LaunchedEffect }
        val recorded = context.getSharedPreferences(VpnStartIntentFactory.PREFS_NAME, Context.MODE_PRIVATE)
            .getLong("session_started_at", 0L)
        startedAt = recorded.takeIf { it > 0L && it <= System.currentTimeMillis() } ?: System.currentTimeMillis()
        while (true) {
            elapsed = ((System.currentTimeMillis() - startedAt) / 1000L).toInt().coerceAtLeast(0)
            delay(1000L)
        }
    }

    // The home no longer shows the exit IP card, so no network lookup runs here; only the live
    // ping for the server card is measured (quietly) once the tunnel is up.
    LaunchedEffect(connected) { if (connected) main.checkConnectedPing("0 ms", "", quiet = true) }
    val info = NetworkInfo(pingMs = ping?.filter { it.isDigit() }?.toIntOrNull()?.takeIf { it > 0 }, pingLoading = checkingPing)

    val ui = ConnectionUiState(
        state = state,
        sessionId = startedAt,
        elapsedSeconds = elapsed,
        downloadBps = if (connected) traffic.downloadSpeed else 0L,
        uploadBps = if (connected) traffic.uploadSpeed else 0L,
        downloadTotal = traffic.totalDownloaded,
        uploadTotal = traffic.totalUploaded,
    )
    val livePing = ping?.filter { ch -> ch.isDigit() }?.toIntOrNull()?.takeIf { ms -> ms > 0 }
    val active = server?.let {
        BentoActiveServer(
            name = it.localizedName(strings),
            detail = it.localizedProtocol(strings),
            country = com.lumen.ui.components.CountryFlagHelper.getProtocolOrNodeEmoji(it.name, it.displayProtocol, it.countryCode),
            engine = it.protocol,
            // Same rule as Carbon's dashboard card: the live ping while connected, else the last test.
            pingMs = (if (connected) livePing else null) ?: it.pingMs?.takeIf { ms -> ms > 0 },
            pinging = it.id in pingingIds || (connected && checkingPing && livePing == null),
        )
    }

    GlassHome(
        ui = ui,
        info = info,
        active = active,
        showLocation = true,
        lockedNote = null,
        localProxyAddress = null,
        showConnectionInfo = settings.enableSpeedStats,
        animate = true,
        contentPadding = contentPadding,
        onToggleConnection = onToggleConnection,
        onBrowseConfigs = onOpenServers,
        onOpenSpeedTest = null,
        onOpenMap = onOpenNetwork,
        onRefreshInfo = { if (connected) main.checkConnectedPing("0 ms", "", quiet = true) },
        onShowLogs = onOpenLogs,
        onStatusTap = {},
        headerAction = announcement?.let { notice ->
            {
                com.lumen.ui.screens.CarbonAnnouncementButton(
                    announcement = notice,
                    hasUnread = notice.id !in readAnnouncementIds,
                    onClick = {
                        showAnnouncement = true
                        main.markAnnouncementRead(notice.id)
                    },
                )
            }
        },
    )
    val notice = announcement
    if (showAnnouncement && notice != null) {
        com.lumen.ui.screens.CarbonAnnouncementDialog(
            announcement = notice,
            onDismiss = { showAnnouncement = false },
            onChangeServer = onOpenServers,
            onOpenUrl = onOpenUrl,
        )
    }
}
