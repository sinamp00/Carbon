package com.carbonvpn.app.ui.carbon

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.domain.model.CarbonHomeStyle
import com.carbonvpn.app.domain.model.ConnectionState
import com.carbonvpn.app.ui.bento.Bento
import com.carbonvpn.app.ui.bento.BentoActiveServer
import com.carbonvpn.app.ui.components.MorphingBlob
import com.carbonvpn.app.ui.connection.ConnectionUiState
import com.carbonvpn.app.ui.glass.GlassIcons
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private fun ConnectionState.busy() = this == ConnectionState.Connecting || this == ConnectionState.Reconnecting ||
    this == ConnectionState.Disconnecting

private fun statusOf(state: ConnectionState, labels: CarbonHomeLabels): String = when (state) {
    ConnectionState.Connected -> labels.connected
    ConnectionState.Connecting, ConnectionState.Reconnecting -> labels.connecting
    ConnectionState.Disconnecting -> labels.disconnecting
    ConnectionState.Error -> labels.error
    else -> labels.disconnected
}

/**
 * Carbon 3's Modern card, Slide to connect, Centered button, Dock control and Easy homes in
 * Bento's colours: the wordmark, the style's own connection block, then the server and the
 * speed tiles. The page scrolls, so a short screen shows all of it.
 */
@Composable
fun CarbonStyledHome(
    style: CarbonHomeStyle,
    ui: ConnectionUiState,
    active: BentoActiveServer?,
    pingMs: Int?,
    contentPadding: PaddingValues,
    onToggleConnection: () -> Unit,
    onBrowseConfigs: () -> Unit,
    labels: CarbonHomeLabels = CarbonHomeLabels(),
    more: CarbonDashboardLabels = CarbonDashboardLabels(),
) {
    val c = Bento.colors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(contentPadding).padding(horizontal = 16.dp),
    ) {
        Text(
            "Carbon", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = c.ink, maxLines = 1,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 12.dp),
        )
        if (style == CarbonHomeStyle.Easy) {
            EasyHome(ui, active, pingMs, onToggleConnection, onBrowseConfigs, labels, more)
            Spacer(Modifier.height(24.dp))
            return@Column
        }
        when (style) {
            CarbonHomeStyle.Modern -> ModernCard(ui.state, labels, onToggleConnection)
            CarbonHomeStyle.Slider -> SliderCard(ui.state, labels, more, onToggleConnection)
            CarbonHomeStyle.Centered -> CenteredCard(ui.state, active, labels, onToggleConnection)
            else -> DockCard(ui, labels, more, onToggleConnection)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(labels.server, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
            Text(labels.changeServer, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.ink,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onBrowseConfigs).padding(6.dp))
        }
        ServerRow(active, labels, more, onBrowseConfigs)
        if (style != CarbonHomeStyle.Dock) {
            Spacer(Modifier.height(3.dp))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                SpeedTile(more.download, ui.downloadBps, ui.totalDownload, true,
                    RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomEnd = 6.dp, bottomStart = 28.dp),
                    Modifier.weight(1f).fillMaxHeight())
                SpeedTile(more.upload, ui.uploadBps, ui.totalUpload, false,
                    RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 6.dp, bottomEnd = 28.dp),
                    Modifier.weight(1f).fillMaxHeight())
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** The round power button the styles share; a spinner while busy. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PowerKnob(state: ConnectionState, size: androidx.compose.ui.unit.Dp, onTap: () -> Unit) {
    val c = Bento.colors
    val live = state == ConnectionState.Connected
    val morph = remember { Animatable(0f) }
    LaunchedEffect(live) { morph.animateTo(if (live) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 300f)) }
    Box(Modifier.size(size).clickable(role = Role.Button, onClick = onTap), contentAlignment = Alignment.Center) {
        MorphingBlob(
            progress = morph.value,
            brush = androidx.compose.ui.graphics.SolidColor(c.lime),
            modifier = Modifier.size(size),
            startShape = MaterialShapes.Cookie9Sided,
            endShape = MaterialShapes.SoftBurst,
        )
        if (state.busy()) CircularProgressIndicator(Modifier.size(size * 0.46f), color = c.onLime, strokeWidth = 3.dp)
        else Icon(GlassIcons.Power, contentDescription = null, tint = c.onLime, modifier = Modifier.size(size * 0.42f))
    }
}

/** Modern card: the state large on the left, the power button on the right. */
@Composable
private fun ModernCard(state: ConnectionState, labels: CarbonHomeLabels, onToggle: () -> Unit) {
    val c = Bento.colors
    val live = state == ConnectionState.Connected
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp, bottomEnd = 36.dp, bottomStart = 12.dp))
            .background(c.stage).padding(18.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(labels.server.uppercase(), fontSize = 11.sp, letterSpacing = 1.sp, color = c.onStage.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (live) c.good else c.onStage.copy(alpha = 0.4f)))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.heightIn(min = 72.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(statusOf(state, labels), fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold,
                color = c.onStage, maxLines = 2, modifier = Modifier.weight(1f))
            PowerKnob(state, 64.dp, onToggle)
        }
    }
}

/** Slide to connect: drag the knob to the end of the rail. */
@Composable
private fun SliderCard(state: ConnectionState, labels: CarbonHomeLabels, more: CarbonDashboardLabels, onToggle: () -> Unit) {
    val c = Bento.colors
    val live = state == ConnectionState.Connected
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(c.stage).padding(18.dp),
    ) {
        Text(statusOf(state, labels), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = c.onStage, maxLines = 1)
        Spacer(Modifier.height(16.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(32.dp)).background(c.lime)) {
            val knob = 56.dp
            val density = LocalDensity.current
            val travel = with(density) { (maxWidth - knob - 8.dp).toPx() }
            val scope = rememberCoroutineScope()
            val offset = remember { Animatable(0f) }
            LaunchedEffect(live) { offset.snapTo(if (live) travel else 0f) }
            Text(
                if (live) "‹  ${labels.connected}" else "${more.tapToConnect}  ›",
                color = c.onLime, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center),
            )
            Box(
                Modifier.padding(4.dp).offset { IntOffset(offset.value.roundToInt(), 0) }
                    .size(knob).clip(CircleShape).background(c.onLime)
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { d -> scope.launch { offset.snapTo((offset.value + d).coerceIn(0f, travel)) } },
                        onDragStopped = {
                            val end = if (live) offset.value < travel * 0.15f else offset.value > travel * 0.85f
                            if (end) onToggle()
                            offset.animateTo(if (end != live) travel else 0f, spring())
                        },
                    )
                    .clickable(role = Role.Button, onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                if (state.busy()) CircularProgressIndicator(Modifier.size(24.dp), color = c.lime, strokeWidth = 3.dp)
                else Icon(GlassIcons.Power, contentDescription = null, tint = c.lime, modifier = Modifier.size(24.dp))
            }
        }
    }
}

/** Centered button: the wavy button with the state and the server beside it. */
@Composable
private fun CenteredCard(state: ConnectionState, active: BentoActiveServer?, labels: CarbonHomeLabels, onToggle: () -> Unit) {
    val c = Bento.colors
    val live = state == ConnectionState.Connected
    val spin = rememberInfiniteTransition(label = "orbit")
    val sweep by spin.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "sweep")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(c.stage).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PowerKnob(state, 92.dp, onToggle)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(statusOf(state, labels), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = c.onStage, maxLines = 2)
                active?.name?.let { Text(it, fontSize = 14.sp, color = c.onStage.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        Spacer(Modifier.height(16.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(c.onStage.copy(alpha = 0.16f))) {
            val fill = when {
                live -> 1f
                state.busy() -> sweep
                else -> 0f
            }
            Box(Modifier.fillMaxHeight().width(maxWidth * fill).clip(CircleShape).background(c.lime))
        }
    }
}

/** Dock control: the speeds on top and a control bar with the state steps and the power button. */
@Composable
private fun DockCard(ui: ConnectionUiState, labels: CarbonHomeLabels, more: CarbonDashboardLabels, onToggle: () -> Unit) {
    val c = Bento.colors
    val state = ui.state
    val step = when (state) {
        ConnectionState.Connected -> 4
        ConnectionState.Connecting, ConnectionState.Reconnecting -> 2
        ConnectionState.Disconnecting -> 1
        else -> 0
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(c.stage).padding(14.dp)) {
        Text(statusOf(state, labels), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.onStage, maxLines = 1,
            modifier = Modifier.padding(start = 6.dp, bottom = 10.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(more.download to ui.totalDownload, more.upload to ui.totalUpload).forEach { (label, total) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(c.onStage.copy(alpha = 0.1f)).padding(12.dp)) {
                    Text(label, fontSize = 12.sp, color = c.onStage.copy(alpha = 0.7f))
                    Text(com.carbonvpn.app.ui.format.formatBytes(total), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.onStage)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().clip(CircleShape).background(c.onStage.copy(alpha = 0.12f)).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(4) { i ->
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (i < step) c.lime else c.onStage.copy(alpha = 0.3f)))
                Spacer(Modifier.width(10.dp))
            }
            Spacer(Modifier.weight(1f))
            PowerKnob(state, 52.dp, onToggle)
        }
    }
}

/** Easy (Senior Mode): big words and one big button. */
@Composable
private fun EasyHome(
    ui: ConnectionUiState,
    active: BentoActiveServer?,
    pingMs: Int?,
    onToggle: () -> Unit,
    onServers: () -> Unit,
    labels: CarbonHomeLabels,
    more: CarbonDashboardLabels,
) {
    val c = Bento.colors
    val live = ui.state == ConnectionState.Connected
    val panel by animateColorAsState(if (live) c.stage else c.surface, label = "easy-panel")
    val ink = if (live) c.onStage else c.ink
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(panel).padding(20.dp)) {
            Text(statusOf(ui.state, labels), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = ink)
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(38.dp)).background(c.lime)
                    .clickable(role = Role.Button, onClick = onToggle),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                if (ui.state.busy()) CircularProgressIndicator(Modifier.size(28.dp), color = c.onLime, strokeWidth = 3.dp)
                else Icon(GlassIcons.Power, contentDescription = null, tint = c.onLime, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(12.dp))
                Text(if (live) more.disconnect else more.connect,
                    fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.onLime, maxLines = 1)
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(c.surface2).clickable(onClick = onServers).padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(if (live) c.good else c.muted))
            Spacer(Modifier.width(14.dp))
            Text(active?.name ?: labels.noServer, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = c.ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("›", fontSize = 26.sp, color = c.muted)
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(c.blue.container).padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (live) pingMs?.takeIf { it > 0 }?.let { "$it ms" } ?: "—" else "—", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.blue.content)
            Spacer(Modifier.weight(1f))
            Text("↓ ${com.carbonvpn.app.ui.format.formatBytes(ui.totalDownload)}   ↑ ${com.carbonvpn.app.ui.format.formatBytes(ui.totalUpload)}",
                fontSize = 15.sp, color = c.blue.content)
        }
    }
}

/** The names Carbon 3 gave the styles. */
fun carbonHomeStyleName(style: CarbonHomeStyle, fa: Boolean): String = when (style) {
    CarbonHomeStyle.Crest -> if (fa) "نشان کربن (پیش‌فرض)" else "Carbon Crest (Default)"
    CarbonHomeStyle.Modern -> if (fa) "کارت مدرن" else "Modern card"
    CarbonHomeStyle.Slider -> if (fa) "کشیدن برای اتصال" else "Slide to connect"
    CarbonHomeStyle.Centered -> if (fa) "دکمهٔ وسط" else "Centered button"
    CarbonHomeStyle.Dock -> if (fa) "کنترل داک" else "Dock control"
    CarbonHomeStyle.Easy -> if (fa) "ساده (حالت سالمندان)" else "Easy (Senior Mode)"
    CarbonHomeStyle.Pixel -> if (fa) "اکسپرسیو (Pixel)" else "Expressive (Pixel)"
}

/** Carbon 3's "Dashboard style" picker: two columns of small previews. */
@Composable
fun CarbonHomeStylePicker(selected: CarbonHomeStyle, fa: Boolean, onSelect: (CarbonHomeStyle) -> Unit) {
    val c = Bento.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (fa) "سبک داشبورد" else "Dashboard style", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.ink)
        CarbonHomeStyle.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { style ->
                    val on = style == selected
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(26.dp))
                            .background(if (on) c.selected else c.surface)
                            .border(2.dp, if (on) c.lime else Color.Transparent, RoundedCornerShape(26.dp))
                            .clickable(role = Role.RadioButton) { onSelect(style) }
                            .padding(10.dp),
                    ) {
                        Box(Modifier.fillMaxWidth().height(86.dp).clip(RoundedCornerShape(18.dp)).background(c.stage).padding(10.dp)) {
                            StylePreview(style)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(carbonHomeStyleName(style, fa), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink,
                            maxLines = 2, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StylePreview(style: CarbonHomeStyle) {
    val c = Bento.colors
    val line = c.onStage.copy(alpha = 0.9f)
    val faint = c.onStage.copy(alpha = 0.25f)
    @Composable fun bar(w: Float, color: Color, h: Int = 8) =
        Box(Modifier.fillMaxWidth(w).height(h.dp).clip(CircleShape).background(color))
    when (style) {
        CarbonHomeStyle.Crest -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)).background(faint), contentAlignment = Alignment.Center) {
                CarbonMarkTile(32.dp)
            }
        }
        CarbonHomeStyle.Modern -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            bar(0.25f, faint, 5)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { bar(0.4f, line) }
                Box(Modifier.size(18.dp).clip(RoundedCornerShape(6.dp)).background(c.lime))
            }
            bar(1f, c.lime, 10)
        }
        CarbonHomeStyle.Slider -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            bar(0.25f, faint, 5); bar(0.65f, line)
            Box(Modifier.fillMaxWidth().height(18.dp).clip(CircleShape).background(c.lime)) {
                Box(Modifier.padding(2.dp).size(14.dp).clip(CircleShape).background(c.onLime))
            }
        }
        CarbonHomeStyle.Centered -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            bar(0.25f, faint, 5)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(c.lime))
                Spacer(Modifier.width(8.dp)); bar(1f, line)
            }
            bar(1f, faint, 8)
        }
        CarbonHomeStyle.Dock -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            bar(0.4f, faint, 5)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.weight(1f).height(18.dp).clip(RoundedCornerShape(6.dp)).background(faint))
                Box(Modifier.weight(1f).height(18.dp).clip(RoundedCornerShape(6.dp)).background(faint))
            }
            Row(Modifier.fillMaxWidth().height(20.dp).clip(CircleShape).background(faint).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(4) { Box(Modifier.size(5.dp).clip(CircleShape).background(line)); Spacer(Modifier.width(4.dp)) }
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(14.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(c.lime))
            }
        }
        CarbonHomeStyle.Easy -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.fillMaxWidth().height(26.dp).clip(RoundedCornerShape(10.dp)).background(faint).padding(4.dp)) {
                Box(Modifier.fillMaxSize().clip(CircleShape).background(c.lime))
            }
            bar(1f, faint, 10)
            bar(1f, c.blue.container, 10)
        }
        CarbonHomeStyle.Pixel -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(34.dp).clip(MaterialShapes.Cookie12Sided.toShape()).background(c.lime))
            bar(0.5f, line, 6)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.weight(1f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(faint))
                Box(Modifier.weight(1f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(faint))
            }
        }
    }
}
