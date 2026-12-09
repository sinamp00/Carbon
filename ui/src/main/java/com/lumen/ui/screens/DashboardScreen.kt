package com.lumen.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.ui.components.AddServerSheet
import com.lumen.ui.components.expressiveButtonSemantics
import com.lumen.ui.components.BrandTopBar
import com.lumen.ui.components.ConnectionState
import com.lumen.ui.components.CountryFlagHelper
import com.lumen.ui.components.tourTarget
import com.lumen.ui.theme.IosEmoji
import com.lumen.ui.theme.LocalLumenColors
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun DashboardScreen(
    connectionState: ConnectionState,
    nodes: List<NodeUiModel>,
    @Suppress("UNUSED_PARAMETER") subscriptions: List<SubscriptionUiModel>,
    serverGroups: List<ServerGroupUiModel> = emptyList(),
    speedStatsEnabled: Boolean = true,
    downloadSpeed: Long = 0L,
    uploadSpeed: Long = 0L,
    pingingNodeIds: Set<String> = emptySet(),
    dashboardStyle: DashboardStyle = DashboardStyle.OLD,
    connectedPing: String? = null,
    isCheckingPing: Boolean = false,
    onCheckPing: () -> Unit = {},
    onToggleConnection: () -> Unit,
    onSelectNode: (NodeUiModel) -> Unit,
    onImportClipboard: () -> Unit,
    onImportFile: () -> Unit,
    onImportQr: () -> Unit,
    onAddManualNode: () -> Unit,
    onRefreshSubscription: (String) -> Unit = {},
    onDeleteSubscription: (String) -> Unit = {},
    onPingGroup: (String?) -> Unit = {},
    onEditNode: (NodeUiModel) -> Unit = {},
    onPingNode: (NodeUiModel) -> Unit = {},
    onCopyNodeLink: (NodeUiModel) -> Unit = {},
    onExportQrCode: (NodeUiModel) -> Unit = {},
    onDeleteNode: (NodeUiModel) -> Unit = {},
    onPingNodes: (List<NodeUiModel>) -> Unit = {},
    onStopPing: () -> Unit = {},
    onExportNodesText: (Set<String>) -> String = { "" },
    onExportSubscriptionText: (String?) -> String = { "" },
    onCopyText: (String) -> Unit = {},
    onShareText: (String) -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    onOpenServers: () -> Unit = {},
    announcement: CarbonAnnouncement? = null,
    announcementUnread: Boolean = false,
    onMarkAnnouncementRead: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    selectedGroupFilter: String = "all",
    speedValues: () -> DashboardSpeeds = { DashboardSpeeds(downloadSpeed, uploadSpeed) }
) {
    val lumenColors = LocalLumenColors.current
    val tick = rememberHapticTick()
    var showAddSheet by remember { mutableStateOf(false) }
    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var showActiveDirectGuide by remember { mutableStateOf(false) }
    var pendingDirectTableNode by remember { mutableStateOf<NodeUiModel?>(null) }

    val activeNode = nodes.firstOrNull { it.isSelected } ?: nodes.firstOrNull()
    val activeDirectKind = DirectBypassProtocolGuide.classify(activeNode)
    val strings = LocalStrings.current
    val isFa = strings.localeCode == "fa"
    val groupFilter = "all"
    val groupNodes = nodes
    val groupTitle = strings.allGroups
    val scanQr = rememberQrScanRequest(onImportQr)

    val isConnected = connectionState == ConnectionState.Connected
    val isConnecting = connectionState == ConnectionState.Connecting

    val scrollState = rememberScrollState()
    val tourVisible = com.lumen.ui.components.LocalCarbonTourCoordinator.current?.isVisible == true
    LaunchedEffect(tourVisible) {
        if (tourVisible && scrollState.value != 0) {
            scrollState.scrollTo(0)
        }
    }
    val expressivePreset = com.lumen.ui.theme.LocalExpressivePreset.current
    val scheme = MaterialTheme.colorScheme
    val isDarkBg = scheme.background.luminance() < 0.5f
    val isAmoledBg = scheme.background == Color.Black

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background)
            // The theme glows fill the whole page (drawRect): drawCircle without a radius
            // clipped them to a hard-edged circle half the screen wide behind the hero.
            .drawBehind {
                if (com.lumen.ui.theme.isGtaViVibeActive(expressivePreset, scheme.primary, isDarkBg)) {
                    val intensity = if (isAmoledBg) 0.62f else 1f
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFF4D94).copy(alpha = 0.25f * intensity),
                                Color(0xFFFF8547).copy(alpha = 0.14f * intensity),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.84f, size.height * 0.16f),
                            radius = size.maxDimension * 0.56f
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF1F7BFF).copy(alpha = 0.22f * intensity),
                                Color(0xFF3A1250).copy(alpha = 0.18f * intensity),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.16f, size.height * 0.36f),
                            radius = size.maxDimension * 0.54f
                        )
                    )
                } else if (com.lumen.ui.theme.isBarcelonaVibeActive(expressivePreset, scheme.primary, isDarkBg)) {
                    val intensity = if (isAmoledBg) 0.62f else 1f
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF004D98).copy(alpha = 0.32f * intensity),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.14f, size.height * 0.18f),
                            radius = size.maxDimension * 0.54f
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFA50044).copy(alpha = 0.30f * intensity),
                                Color(0xFFEDBB00).copy(alpha = 0.08f * intensity),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.86f, size.height * 0.34f),
                            radius = size.maxDimension * 0.52f
                        )
                    )
                }
            }
            .statusBarsPadding()
    ) {
        // Top Bar: Brand Wordmark + Live GitHub Broadcast Notice (only when active)
        BrandTopBar(
            onAddClick = null,
            showTrailingMotif = false,
            actions = if (announcement != null) {
                {
                    CarbonAnnouncementButton(
                        announcement = announcement,
                        hasUnread = announcementUnread,
                        onClick = {
                            showAnnouncementDialog = true
                            onMarkAnnouncementRead(announcement.id)
                        }
                    )
                }
            } else null
        )

        Box(modifier = Modifier.weight(1f)) {
        if (dashboardStyle == DashboardStyle.SLIDER) {
            androidx.compose.runtime.key(groupFilter) {
            DashboardServerTable(
                groupNodes,
                groupTitle,
                pingingNodeIds,
                { candidate ->
                    if (DirectBypassProtocolGuide.isDirectMode(candidate) && !candidate.isSelected) {
                        pendingDirectTableNode = candidate
                    } else {
                        onSelectNode(candidate)
                    }
                },
                onOpenServers,
                speedStatsEnabled,
                isConnected,
                speedValues,
                onPingAll = { onPingNodes(groupNodes) },
                onPingNode = { onPingNodes(listOf(it)) },
                onStopPing = onStopPing,
                connectionLatency = {}
            )
            }
        } else if (dashboardStyle == DashboardStyle.EASY) {
            EasySeniorDashboard(
                connectionState = connectionState,
                activeNode = activeNode,
                pingingNodeIds = pingingNodeIds,
                connectedPing = connectedPing,
                isCheckingPing = isCheckingPing,
                onToggleConnection = {
                    tick(HapticFeedbackType.LongPress)
                    onToggleConnection()
                },
                onOpenServers = onOpenServers,
                onCheckPing = {
                    val isCurrentlyPinging = isCheckingPing || (activeNode != null && activeNode.id in pingingNodeIds)
                    if (isCurrentlyPinging) {
                        onStopPing()
                    } else if (activeNode != null) {
                        onPingNode(activeNode)
                    } else {
                        onCheckPing()
                    }
                }
            )
        } else {
        val isOldStyle = dashboardStyle == DashboardStyle.OLD
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val directHintExtra = if (activeDirectKind != null) 46.dp else 0.dp
        // Server header + card + traffic cards + the dock's clearance, measured on a 363dp phone.
        val oldBelowReserve = (if (speedStatsEnabled) 368.dp else 250.dp) + directHintExtra
        val oldCrestSize = ((maxHeight - oldBelowReserve) * 0.86f).coerceIn(184.dp, minOf(300.dp, maxWidth - 40.dp))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = if (isOldStyle) 4.dp else 6.dp)
        ) {
            // Hero Connection Card based on DashboardStyle
            when (dashboardStyle) {
                DashboardStyle.SLIDER, DashboardStyle.EASY -> {}
                DashboardStyle.DEFAULT -> {
                    Box(Modifier.tourTarget(com.lumen.ui.components.CarbonTourTargets.CONNECT_BUTTON)) {
                        com.lumen.ui.components.ConnectionStage(connectionState, activeNode?.localizedName(strings), {
                            tick(HapticFeedbackType.LongPress)
                            onToggleConnection()
                        })
                    }
                }
                DashboardStyle.CENTERED -> Box(Modifier.tourTarget(com.lumen.ui.components.CarbonTourTargets.CONNECT_BUTTON)) {
                    OrbitConnectionCard(connectionState, onToggleConnection)
                }
                DashboardStyle.DOCK -> DockDashboardStatus(connectionState, activeNode?.localizedProtocol(strings))
                DashboardStyle.OLD -> com.lumen.ui.components.OldDashboardLayout(
                    state = connectionState,
                    activeNodeLabel = activeNode?.localizedName(strings),
                    onToggle = onToggleConnection,
                    crestSize = oldCrestSize
                )
            }

            Spacer(modifier = Modifier.height(if (isOldStyle) 4.dp else 12.dp))

            // 3. Section Header: "Твой сервер" ... "Все серверы"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.serverLabel,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = onOpenServers,
                    modifier = Modifier.height(48.dp).expressiveButtonSemantics(strings.changeServer, onOpenServers)
                ) {
                    Text(
                        text = strings.changeServer,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (isOldStyle) 2.dp else 8.dp))

            // 4. Selected Server Row Card
            if (activeNode != null) {
                val flagEmoji = CountryFlagHelper.getProtocolOrNodeEmoji(activeNode.name, activeNode.displayProtocol, activeNode.countryCode)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tourTarget(com.lumen.ui.components.CarbonTourTargets.SERVER_CARD)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .expressiveButtonSemantics(activeNode.name + ". " + activeNode.localizedProtocol(strings), onOpenServers)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onOpenServers)
                        .padding(start = 12.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Flag in a soft round badge that reads on any card colour.
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(lumenColors.onTonal.copy(alpha = 0.10f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = flagEmoji,
                            fontSize = 24.sp,
                            fontFamily = IosEmoji
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Server info
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeNode.localizedName(strings),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = lumenColors.onTonal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = activeNode.localizedProtocol(strings),
                                fontSize = 12.sp,
                                color = lumenColors.onTonal.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (activeDirectKind != null) {
                                Spacer(modifier = Modifier.width(6.dp))
                                DirectProtocolTagPill(isFa = isFa)
                            }
                        }
                    }

                    // Ping Badge
                    val pingMs = activeNode.pingMs
                    val liveConnectedMs = if (isConnected) {
                        connectedPing?.filter { it.isDigit() }?.toIntOrNull()?.takeIf { it > 0 }
                    } else null
                    val effectivePingMs = liveConnectedMs ?: pingMs?.takeIf { it > 0 }
                    val pingText = when {
                        activeNode.id in pingingNodeIds -> "..."
                        isConnected && !connectedPing.isNullOrBlank() -> connectedPing
                        pingMs != null && pingMs > 0 -> "$pingMs ms"
                        else -> "--"
                    }
                    val badgeColor = effectivePingMs?.let(::pingColor) ?: lumenColors.muted

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = .16f))
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = pingText,
                            color = badgeColor,
                            style = androidx.compose.ui.text.TextStyle(
                                fontFamily = com.lumen.ui.theme.LumenMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = (-0.5).sp,
                                textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                            )
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Checkmark icon
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = strings.changeServer,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tourTarget(com.lumen.ui.components.CarbonTourTargets.SERVER_CARD)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable(onClick = onOpenServers)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.noServerSelected,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (activeDirectKind != null && activeNode != null) {
                Spacer(modifier = Modifier.height(6.dp))
                DirectProtocolHomeHintCard(
                    kind = activeDirectKind,
                    isFa = isFa,
                    onClick = { showActiveDirectGuide = true }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (speedStatsEnabled) DashboardSpeedCards(isConnected, speedValues, compact = isOldStyle)

            Spacer(
                modifier = Modifier
                    .navigationBarsPadding()
                    .height(
                        when (dashboardStyle) {
                            DashboardStyle.OLD -> 88.dp
                            else -> 108.dp
                        }
                    )
            )
        }
        }
        }
        }
    }


    // Add Server Bottom Sheet
    if (showAddSheet) {
        AddServerSheet(
            onDismissRequest = { showAddSheet = false },
            onImportClipboard = onImportClipboard,
            onImportQr = scanQr,
            onImportFile = onImportFile,
            onAddManualNode = onAddManualNode
        )
    }
    if (showAnnouncementDialog && announcement != null) {
        CarbonAnnouncementDialog(
            announcement = announcement,
            onDismiss = { showAnnouncementDialog = false },
            onChangeServer = onOpenServers,
            onOpenUrl = onOpenUrl
        )
    }
    if (showActiveDirectGuide && activeNode != null && activeDirectKind != null) {
        DirectProtocolGuideDialog(
            node = activeNode,
            kind = activeDirectKind,
            confirmSelectionMode = false,
            onConfirm = { showActiveDirectGuide = false },
            onDismiss = { showActiveDirectGuide = false },
            onSwitchToFullVpn = onOpenServers
        )
    }
    pendingDirectTableNode?.let { candidate ->
        val kind = DirectBypassProtocolGuide.classify(candidate)
        if (kind != null) {
            DirectProtocolGuideDialog(
                node = candidate,
                kind = kind,
                confirmSelectionMode = true,
                onConfirm = {
                    pendingDirectTableNode = null
                    onSelectNode(candidate)
                },
                onDismiss = { pendingDirectTableNode = null }
            )
        } else {
            pendingDirectTableNode = null
        }
    }
}

internal fun formatDashboardSpeed(bytesPerSecond: Long): Pair<String, String> {
    val speed = bytesPerSecond.coerceAtLeast(0L).toDouble()
    val (value, unit) = when {
        speed >= 1024.0 * 1024.0 * 1024.0 -> speed / (1024.0 * 1024.0 * 1024.0) to "GB/s"
        speed >= 1024.0 * 1024.0 -> speed / (1024.0 * 1024.0) to "MB/s"
        speed >= 1024.0 -> speed / 1024.0 to "KB/s"
        else -> speed to "B/s"
    }
    return (if (value < 10.0 && speed >= 1024.0) String.format(Locale.US, "%.1f", value)
            else String.format(Locale.US, "%.0f", value)) to unit
}

internal fun formatDashboardVolume(totalBytes: Long): Pair<String, String> {
    val bytes = totalBytes.coerceAtLeast(0L).toDouble()
    return when {
        bytes >= 1024.0 * 1024.0 * 1024.0 -> {
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            (if (gb < 10.0) String.format(Locale.US, "%.2f", gb)
             else if (gb < 100.0) String.format(Locale.US, "%.1f", gb)
             else String.format(Locale.US, "%.0f", gb)) to "GB"
        }
        bytes >= 1024.0 * 1024.0 -> {
            val mb = bytes / (1024.0 * 1024.0)
            (if (mb < 10.0) String.format(Locale.US, "%.2f", mb)
             else if (mb < 100.0) String.format(Locale.US, "%.1f", mb)
             else String.format(Locale.US, "%.0f", mb)) to "MB"
        }
        bytes >= 1024.0 -> {
            val kb = bytes / 1024.0
            (if (kb < 10.0) String.format(Locale.US, "%.1f", kb)
             else String.format(Locale.US, "%.0f", kb)) to "KB"
        }
        else -> String.format(Locale.US, "%.0f", bytes) to "B"
    }
}

internal fun downloadedVolumeLabel(localeCode: String): String = when (localeCode) {
    "fa" -> "حجم دانلود شده"
    "ru" -> "Скачано"
    "zh" -> "已下载"
    else -> "Downloaded"
}

internal fun uploadedVolumeLabel(localeCode: String): String = when (localeCode) {
    "fa" -> "حجم آپلود شده"
    "ru" -> "Отправлено"
    "zh" -> "已上传"
    else -> "Uploaded"
}


/** Collected traffic state is read here, leaving the dashboard and server table untouched. */
@Composable
private fun DashboardSpeedCards(
    isConnected: Boolean,
    values: () -> DashboardSpeeds,
    @Suppress("UNUSED_PARAMETER") compact: Boolean = false
) {
    val strings = LocalStrings.current
    val art = com.lumen.ui.theme.expressivePalette()
    val speeds = if (isConnected) values() else DashboardSpeeds()
    // Two equal cards with one shared rhythm: label row, the session total with its unit on the
    // same baseline, then the live rate. Both cards always have the same height.
    Row(
        modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TrafficCard(
            label = downloadedVolumeLabel(strings.localeCode),
            icon = Icons.Default.ArrowDownward,
            total = formatDashboardVolume(speeds.totalDownloaded),
            rate = formatDashboardSpeed(speeds.download),
            live = isConnected,
            container = art.blue,
            content = art.onBlue,
            modifier = Modifier.weight(1f).fillMaxSize()
        )
        TrafficCard(
            label = uploadedVolumeLabel(strings.localeCode),
            icon = Icons.Default.ArrowUpward,
            total = formatDashboardVolume(speeds.totalUploaded),
            rate = formatDashboardSpeed(speeds.upload),
            live = isConnected,
            container = art.lavender,
            content = art.onLavender,
            modifier = Modifier.weight(1f).fillMaxSize()
        )
    }
    Spacer(modifier = Modifier.height(6.dp))
}

@Composable
private fun TrafficCard(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    total: Pair<String, String>,
    rate: Pair<String, String>,
    live: Boolean,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(container, container.copy(alpha = 0.82f))
                )
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(content.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(15.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = content.copy(alpha = 0.86f)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
        ) {
            Row {
                Text(
                    text = total.first,
                    fontSize = 28.sp,
                    lineHeight = 30.sp,
                    fontFamily = com.lumen.ui.theme.LumenMono,
                    letterSpacing = (-1).sp,
                    fontWeight = FontWeight.Bold,
                    color = content,
                    modifier = Modifier.alignByBaseline()
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = total.second,
                    fontSize = 14.sp,
                    fontFamily = com.lumen.ui.theme.LumenMono,
                    fontWeight = FontWeight.SemiBold,
                    color = content.copy(alpha = 0.78f),
                    modifier = Modifier.alignByBaseline()
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (live) "${rate.first} ${rate.second}" else "—",
            fontSize = 12.sp,
            fontFamily = com.lumen.ui.theme.LumenMono,
            fontWeight = FontWeight.Medium,
            color = content.copy(alpha = 0.66f),
            style = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
        )
    }
}


@Composable
private fun OrbitConnectionCard(connectionState: ConnectionState, onToggleConnection: () -> Unit) {
    val strings = LocalStrings.current
    val tick = rememberHapticTick()
    val isConnected = connectionState == ConnectionState.Connected
    val isConnecting = connectionState == ConnectionState.Connecting

                    // 3. Orbit Hero (.orb-hero: 164x164dp organic power button centered with morphing shape)
                    val art = com.lumen.ui.theme.expressivePalette()
                    val orbBg = if (isConnected) art.lime else art.stage
                    val orbFg = if (isConnected) art.onLime else art.onStage
                    val orbScale = remember { Animatable(1f) }
                    val scope = rememberCoroutineScope()
                    val rotationSpeed = animateFloatAsState(
                        targetValue = if (isConnecting) 200f else 0f,
                        animationSpec = tween(900, easing = FastOutSlowInEasing),
                        label = "orbit_speed"
                    )
                    var orbRotation by remember { mutableFloatStateOf(-6f) }
                    val spinActive by remember(isConnecting, isConnected) {
                        androidx.compose.runtime.derivedStateOf { isConnecting || rotationSpeed.value > 0.1f }
                    }
                    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
                    LaunchedEffect(spinActive, lifecycle) {
                        if (spinActive) {
                            lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                                var lastFrame = withFrameNanos { it }
                                while (true) {
                                    val frame = withFrameNanos { it }
                                    val elapsed = ((frame - lastFrame) / 1_000_000_000f).coerceAtMost(0.05f)
                                    orbRotation = (orbRotation + rotationSpeed.value * elapsed) % 360f
                                    lastFrame = frame
                                }
                            }
                        }
                    }

                    val onOrbitClick: () -> Unit = {
                        scope.launch {
                            orbScale.snapTo(0.88f)
                            orbScale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 600f))
                        }
                        tick(HapticFeedbackType.LongPress)
                        onToggleConnection()
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 36.dp, topEnd = 12.dp, bottomEnd = 36.dp, bottomStart = 36.dp))
                            .background(art.lavender).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .expressiveButtonSemantics(when { isConnecting -> strings.cancel; isConnected -> strings.centerDisconnect; else -> strings.centerConnect }, onOrbitClick)
                                .size(168.dp)
                                .graphicsLayer {
                                    scaleX = orbScale.value
                                    scaleY = orbScale.value
                                }
                                .clip(CircleShape)
                                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onOrbitClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier.matchParentSize()
                                    .graphicsLayer { rotationZ = orbRotation }
                                    .clip(com.lumen.ui.components.expressiveShape(com.lumen.ui.components.Motif.Flower))
                                    .background(orbBg)
                            )
                            if (isConnecting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(56.dp),
                                    color = orbFg,
                                    strokeWidth = 4.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.PowerSettingsNew,
                                    contentDescription = null,
                                    tint = orbFg,
                                    modifier = Modifier.size(54.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                        Text(strings.connection.uppercase(), style = MaterialTheme.typography.labelSmall,
                            color = art.onLavender.copy(alpha = .7f))
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = when {
                                isConnecting -> strings.centerConnecting
                                isConnected -> strings.centerDisconnect
                                else -> strings.centerConnect
                            },
                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp, lineHeight = 26.sp),
                            color = art.onLavender, maxLines = 2
                        )
                        }
                    }

}

/**
 * Senior-Friendly / Easy Mode ("حالت راحت (سالمندان)"):
 * Warm, spacious, crystal-clear layout built directly with Carbon's Material 3
 * Expressive design language — asymmetric tonal cards, calm motion motifs,
 * large human language copy, and unmistakable high-contrast touch targets.
 */
@Composable
private fun EasySeniorDashboard(
    connectionState: ConnectionState,
    activeNode: NodeUiModel?,
    pingingNodeIds: Set<String>,
    connectedPing: String?,
    isCheckingPing: Boolean,
    onToggleConnection: () -> Unit,
    onOpenServers: () -> Unit,
    onCheckPing: () -> Unit
) {
    val strings = LocalStrings.current
    val isFa = strings.localeCode == "fa"
    val scheme = MaterialTheme.colorScheme
    val art = com.lumen.ui.theme.expressivePalette()
    val isConnected = connectionState == ConnectionState.Connected
    val isConnecting = connectionState == ConnectionState.Connecting
    val isError = connectionState == ConnectionState.Error

    val heroContainer by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            isConnected -> art.lime
            isConnecting -> scheme.tertiaryContainer
            isError -> art.coral
            else -> art.stage
        },
        label = "easy_hero_bg"
    )
    val heroInk by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            isConnected -> art.onLime
            isConnecting -> scheme.onTertiaryContainer
            isError -> art.onCoral
            else -> art.onStage
        },
        label = "easy_hero_ink"
    )
    val actionBg by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            isConnected -> art.stage
            isConnecting -> heroInk.copy(alpha = 0.14f)
            else -> art.lime
        },
        label = "easy_action_bg"
    )
    val actionInk by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            isConnected -> art.onStage
            isConnecting -> heroInk
            else -> art.onLime
        },
        label = "easy_action_ink"
    )
    val actionRadius by androidx.compose.animation.core.animateDpAsState(
        targetValue = when {
            isConnected -> 22.dp
            isConnecting -> 28.dp
            else -> 36.dp
        },
        label = "easy_action_radius"
    )

    val lang = strings.localeCode
    val badgeLabel = when {
        isConnected -> InterfaceText.EASY_CONNECTED_BADGE.inLanguage(lang)
        isConnecting -> InterfaceText.EASY_CONNECTING_BADGE.inLanguage(lang)
        isError -> InterfaceText.EASY_ERROR_BADGE.inLanguage(lang)
        else -> InterfaceText.EASY_OFF_BADGE.inLanguage(lang)
    }
    val statusHeadline = when {
        isConnected -> InterfaceText.EASY_CONNECTED_HEAD.inLanguage(lang)
        isConnecting -> InterfaceText.EASY_CONNECTING_HEAD.inLanguage(lang)
        isError -> InterfaceText.EASY_ERROR_HEAD.inLanguage(lang)
        else -> InterfaceText.EASY_OFF_HEAD.inLanguage(lang)
    }
    val statusGuide = when {
        isConnected -> InterfaceText.EASY_CONNECTED_GUIDE.inLanguage(lang)
        isConnecting -> InterfaceText.EASY_CONNECTING_GUIDE.inLanguage(lang)
        isError -> InterfaceText.EASY_ERROR_GUIDE.inLanguage(lang)
        else -> InterfaceText.EASY_OFF_GUIDE.inLanguage(lang)
    }
    val actionLabel = when {
        isConnected -> InterfaceText.EASY_TURN_OFF.inLanguage(lang)
        isConnecting -> strings.cancel
        isError -> InterfaceText.EASY_TRY_AGAIN.inLanguage(lang)
        else -> InterfaceText.EASY_TURN_ON.inLanguage(lang)
    }

    val motifAngle by com.lumen.ui.components.rememberForegroundAngle(
        enabled = isConnected || isConnecting
    ) { 360_000f / 42_000f }

    val pingMs = activeNode?.pingMs
    val isNodePinging = isCheckingPing || (activeNode != null && activeNode.id in pingingNodeIds)
    val livePingMs = pingMs?.takeIf { it > 0 } ?: connectedPing
        ?.substringBefore(" ")
        ?.trim()
        ?.toIntOrNull()
        ?.takeIf { it > 0 }

    val healthHeadline = when {
        isNodePinging -> InterfaceText.EASY_PINGING.inLanguage(lang)
        livePingMs != null && livePingMs <= 250 -> InterfaceText.EASY_PING_FAST.inLanguage(lang).format(livePingMs)
        livePingMs != null -> InterfaceText.EASY_PING_FAIR.inLanguage(lang).format(livePingMs)
        pingMs != null && pingMs <= 0 -> InterfaceText.EASY_PING_FAIL.inLanguage(lang)
        else -> InterfaceText.EASY_PING_IDLE.inLanguage(lang)
    }
    val healthActionLabel = when {
        isNodePinging -> strings.cancel
        livePingMs != null -> InterfaceText.EASY_RETEST.inLanguage(lang)
        else -> InterfaceText.EASY_CHECK.inLanguage(lang)
    }

    val serverName = activeNode?.localizedName(strings) ?: strings.noServerSelected
    val flagEmoji = if (activeNode != null) {
        CountryFlagHelper.getProtocolOrNodeEmoji(activeNode.name, activeNode.displayProtocol, activeNode.countryCode)
    } else "🌐"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Calm Asymmetric Hero Stage (matches Carbon's expressive ConnectionStage)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp, bottomEnd = 36.dp, bottomStart = 12.dp))
                .background(heroContainer)
                .padding(horizontal = 24.dp, vertical = 22.dp)
        ) {
            com.lumen.ui.components.ExpressiveMotif(
                motif = com.lumen.ui.components.Motif.Flower,
                color = heroInk.copy(alpha = 0.08f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(136.dp)
                    .graphicsLayer { rotationZ = motifAngle }
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                // Status Pill
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(heroInk.copy(alpha = 0.13f))
                        .padding(start = 6.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(com.lumen.ui.components.connectionMorphShape(connectionState))
                            .background(if (isConnected) art.stage else art.lime),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isConnecting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.2.dp,
                                color = art.onLime
                            )
                        } else {
                            Icon(
                                imageVector = if (isConnected) Icons.Default.CheckCircle else Icons.Default.Shield,
                                contentDescription = null,
                                tint = if (isConnected) art.onStage else art.onLime,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = badgeLabel,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = heroInk
                    )
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    text = statusHeadline,
                    fontSize = 27.sp,
                    lineHeight = 35.sp,
                    fontWeight = FontWeight.Bold,
                    color = heroInk
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = statusGuide,
                    fontSize = 15.sp,
                    lineHeight = 23.sp,
                    color = heroInk.copy(alpha = 0.84f)
                )

                Spacer(Modifier.height(22.dp))

                // One-Tap High-Contrast Morphing Power Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                        .tourTarget(com.lumen.ui.components.CarbonTourTargets.CONNECT_BUTTON)
                        .clip(RoundedCornerShape(actionRadius))
                        .background(actionBg)
                        .expressiveButtonSemantics(actionLabel, onToggleConnection)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onToggleConnection)
                        .padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (isConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 3.dp,
                            color = actionInk
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.PowerSettingsNew,
                            contentDescription = null,
                            tint = actionInk,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = actionLabel,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = actionInk
                    )
                }
            }
        }

        // 2. Clean Active Server Card (Lavender Expressive Surface)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .tourTarget(com.lumen.ui.components.CarbonTourTargets.SERVER_CARD)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomEnd = 12.dp, bottomStart = 28.dp))
                .background(art.lavender)
                .expressiveButtonSemantics(serverName, onOpenServers)
                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onOpenServers)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(com.lumen.ui.components.expressiveShape(com.lumen.ui.components.Motif.Clover))
                    .background(scheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = flagEmoji,
                    fontSize = 23.sp,
                    fontFamily = IosEmoji
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isFa) "سرور انتخاب‌شده" else "Selected Server",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = art.onLavender.copy(alpha = 0.72f)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = serverName,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = art.onLavender,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(scheme.surface.copy(alpha = 0.75f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (isFa) "تغییر" else "Change",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface
                )
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // 3. Simple Line Health Check Card (Blue Expressive Surface)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .tourTarget(com.lumen.ui.components.CarbonTourTargets.PING_TILE)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 12.dp, bottomEnd = 28.dp, bottomStart = 28.dp))
                .background(art.blue)
                .expressiveButtonSemantics(healthHeadline, onCheckPing)
                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onCheckPing)
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            com.lumen.ui.components.ExpressiveMotif(
                motif = com.lumen.ui.components.Motif.Pebble,
                color = art.onBlue.copy(alpha = 0.08f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(72.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(com.lumen.ui.components.expressiveShape(com.lumen.ui.components.Motif.Sun))
                        .background(scheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    if (isNodePinging) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.4.dp,
                            color = scheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Filled.Shield,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isFa) "سلامت و سرعت خط" else "Line Health",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = art.onBlue.copy(alpha = 0.72f)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = healthHeadline,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = art.onBlue,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(scheme.surface.copy(alpha = 0.78f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = healthActionLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface
                    )
                }
            }
        }

        Spacer(Modifier.height(100.dp))
    }
}

