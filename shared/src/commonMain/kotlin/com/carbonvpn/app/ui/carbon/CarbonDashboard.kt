package com.carbonvpn.app.ui.carbon

import com.carbonvpn.app.ui.onboarding.tourTarget
import com.carbonvpn.app.ui.onboarding.TourTargets
import com.carbonvpn.app.ui.format.ltrIsolate
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import com.carbonvpn.app.ui.theme.CircleShape
import com.carbonvpn.app.ui.theme.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.domain.model.ConnectionState
import com.carbonvpn.app.ui.bento.Bento
import com.carbonvpn.app.ui.bento.BentoActiveServer
import com.carbonvpn.app.ui.bento.BentoFlag
import com.carbonvpn.app.ui.components.MorphingBlob
import com.carbonvpn.app.ui.connection.ConnectionUiState
import com.carbonvpn.app.ui.format.formatBytes
import com.carbonvpn.app.ui.glass.GlassIcons
import com.carbonvpn.app.ui.glass.glassRate

/** Words of Carbon 3's home that [CarbonHomeLabels] does not have. */
data class CarbonDashboardLabels(
    val tapToConnect: String = "Tap to connect",
    val tapToCancel: String = "Tap to cancel",
    val tapToChange: String = "Tap to change server",
    val download: String = "Download",
    val upload: String = "Upload",
    val connect: String = "Connect",
    val disconnect: String = "Disconnect",
    val cancel: String = "Cancel",
    val slideOn: String = "Slide to connect",
    val slideOff: String = "Slide back to disconnect",
)

/**
 * Carbon 3's home, in Bento's colours: the wordmark, a large rounded card with the wavy connect
 * button (a clock once connected) and the state, the server card and the two speed tiles. The
 * page scrolls, so a short screen shows all of it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CarbonDashboard(
    ui: ConnectionUiState,
    active: BentoActiveServer?,
    pingMs: Int?,
    contentPadding: PaddingValues,
    onToggleConnection: () -> Unit,
    onBrowseConfigs: () -> Unit,
    labels: CarbonHomeLabels = CarbonHomeLabels(),
    more: CarbonDashboardLabels = CarbonDashboardLabels(),
    extra: com.carbonvpn.app.ui.bento.HomeMore? = null,
) {
    val c = Bento.colors
    val state = ui.state
    val live = state == ConnectionState.Connected
    val busy = state == ConnectionState.Connecting || state == ConnectionState.Reconnecting ||
        state == ConnectionState.Disconnecting
    val card by animateColorAsState(if (live) c.stage else c.surface, tween(420), label = "dash-card")
    val ink by animateColorAsState(if (live) c.onStage else c.ink, tween(420), label = "dash-ink")
    val sub = ink.copy(alpha = 0.72f)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(contentPadding).padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CarbonHomeTitle(extra)
        extra?.let { com.carbonvpn.app.ui.bento.BentoHomeTrouble(ui, it.info, onToggleConnection, onBrowseConfigs, it.onLogs) }
        // The hero card: as tall as a phone allows, never shorter than its content.
        BoxWithConstraints(Modifier.fillMaxWidth().tourTarget(TourTargets.CORE)) {
            val door = (maxWidth * 0.5f).coerceIn(120.dp, 200.dp)
            Column(
                Modifier.fillMaxWidth().heightIn(min = door + 150.dp)
                    .clip(RoundedCornerShape(44.dp)).background(card)
                    .padding(vertical = 26.dp, horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                ConnectDoor(state, ui.elapsedSeconds, door, onToggleConnection)
                Spacer(Modifier.height(18.dp))
                Text(
                    when (state) {
                        ConnectionState.Connected -> labels.connected
                        ConnectionState.Connecting, ConnectionState.Reconnecting -> labels.connecting
                        ConnectionState.Disconnecting -> labels.disconnecting
                        ConnectionState.Error -> labels.error
                        else -> labels.disconnected
                    },
                    fontSize = 30.sp, fontWeight = FontWeight.Bold, color = ink, textAlign = TextAlign.Center, maxLines = 1,
                )
                Spacer(Modifier.height(6.dp))
                val hint = when {
                    live -> pingMs?.takeIf { it > 0 }?.let { ltrIsolate("%d ms".format(it)) }
                    busy -> more.tapToCancel
                    else -> more.tapToConnect
                }
                if (hint != null) Text(hint, fontSize = 15.sp, color = sub, textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.tourTarget(TourTargets.CONFIG_CARD)) { ServerRow(active, labels, more, onBrowseConfigs, joined = Bento.prefs.homeSpeed) }
        if (Bento.prefs.homeSpeed) Spacer(Modifier.height(3.dp))
        if (Bento.prefs.homeSpeed) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).tourTarget(TourTargets.TRAFFIC), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            SpeedTile(more.download, ui.downloadBps, ui.totalDownload, true,
                RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomEnd = 6.dp, bottomStart = 28.dp),
                Modifier.weight(1f).fillMaxHeight())
            SpeedTile(more.upload, ui.uploadBps, ui.totalUpload, false,
                RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 6.dp, bottomEnd = 28.dp),
                Modifier.weight(1f).fillMaxHeight())
        }
        extra?.let { HomeRest(ui, it) }
        // Room for the floating dock.
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectDoor(state: ConnectionState, elapsed: Int, size: androidx.compose.ui.unit.Dp, onTap: () -> Unit) {
    val c = Bento.colors
    val live = state == ConnectionState.Connected
    val busy = state == ConnectionState.Connecting || state == ConnectionState.Reconnecting ||
        state == ConnectionState.Disconnecting
    val morph = remember { Animatable(0f) }
    LaunchedEffect(live) { morph.animateTo(if (live) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 260f)) }
    // It turns only while connecting; an open home then rests.
    val turn = if (busy) rememberInfiniteTransition(label = "door-spin").animateFloat(0f, 360f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "turn") else null
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val squash by animateFloatAsState(if (pressed) 0.9f else 1f, spring(stiffness = 700f), label = "squash")
    Box(
        Modifier.size(size).graphicsLayer { scaleX = squash; scaleY = squash }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        MorphingBlob(
            progress = morph.value,
            brush = Brush.linearGradient(listOf(c.lime, c.lime.copy(alpha = 0.86f))),
            modifier = Modifier.size(size).graphicsLayer { rotationZ = turn?.value ?: 0f },
            startShape = MaterialShapes.Cookie12Sided,
            endShape = MaterialShapes.SoftBurst,
        )
        if (live) {
            Text(ltrIsolate(com.carbonvpn.app.ui.format.formatElapsed(elapsed)), color = c.onLime, fontSize = (size.value * 0.14f).sp, fontWeight = FontWeight.Bold, maxLines = 1)
        } else {
            Icon(GlassIcons.Power, contentDescription = null, tint = c.onLime, modifier = Modifier.size(size * 0.3f))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ServerRow(active: BentoActiveServer?, labels: CarbonHomeLabels, more: CarbonDashboardLabels, onClick: () -> Unit, joined: Boolean = true) {
    val c = Bento.colors
    val foot = if (joined) 6.dp else 28.dp
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = foot, bottomEnd = foot))
            .background(c.surface2).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            val country = active?.country
            if (country != null && country.length == 2) {
                Box(Modifier.matchParentSize().clip(MaterialShapes.Cookie4Sided.toShape()).background(c.lime))
                BentoFlag(country, size = 24.dp, corner = 6.dp)
            } else {
                CarbonBadge(44.dp, 14.dp)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(active?.name ?: labels.noServer, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(active?.detail ?: more.tapToChange, fontSize = 13.sp, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(34.dp).clip(CircleShape).background(c.ink.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
            Icon(GlassIcons.ChevronRight, contentDescription = null, tint = c.muted, modifier = Modifier.size(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpeedTile(label: String, bps: Long, total: Long, down: Boolean, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier) {
    val c = Bento.colors
    val tone = if (down) c.blue else c.violet
    Row(
        modifier.clip(shape).background(c.surface2).padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(MaterialShapes.Cookie4Sided.toShape()).background(tone.container), contentAlignment = Alignment.Center) {
            Icon(if (down) GlassIcons.Down else GlassIcons.Up, contentDescription = null, tint = tone.content, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, fontSize = 13.sp, color = c.muted, maxLines = 1)
            val (n, unit) = com.carbonvpn.app.ui.format.formatRate(bps)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(n, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.ink, maxLines = 1)
                Spacer(Modifier.width(3.dp))
                Text(unit, fontSize = 12.sp, color = c.muted, maxLines = 1, modifier = Modifier.padding(bottom = 3.dp))
            }
            Text(ltrIsolate(formatBytes(total)), fontSize = 12.sp, color = c.muted, maxLines = 1)
        }
    }
}
