package com.carbonvpn.app.ui.carbon

import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.Icon
import com.carbonvpn.app.ui.onboarding.tourTarget
import com.carbonvpn.app.ui.onboarding.TourTargets
import com.carbonvpn.app.ui.glass.GlassIcons
import com.carbonvpn.app.ui.format.ltrIsolate
import com.carbonvpn.app.ui.format.formatBytes
import com.carbonvpn.app.ui.bento.BentoType
import com.carbonvpn.app.ui.bento.Bento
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.carbonvpn.app.ui.theme.CircleShape
import com.carbonvpn.app.ui.theme.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.domain.model.ConnectionState
import com.carbonvpn.app.ui.bento.BentoActiveServer
import com.carbonvpn.app.ui.components.FlagBadge
import com.carbonvpn.app.ui.connection.ConnectionUiState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The home's cards in the Bento palette the person chose, light or dark. */
private object CarbonColors {
    val amber: Color @Composable get() = Bento.colors.mid
    val idle: Color @Composable get() = Bento.colors.muted
    val serverCard: Color @Composable get() = Bento.colors.stage
    val onServerCard: Color @Composable get() = Bento.colors.onStage
    val downCard: Color @Composable get() = Bento.colors.blue.container
    val onDownCard: Color @Composable get() = Bento.colors.blue.content
    val upCard: Color @Composable get() = Bento.colors.violet.container
    val onUpCard: Color @Composable get() = Bento.colors.violet.content
    val pingGood: Color @Composable get() = Bento.colors.goodOnStage
    val pingMid: Color @Composable get() = Bento.colors.mid
    val pingBad: Color @Composable get() = Bento.colors.bad
}

/**
 * Carbon's home: the wordmark, the C emblem in its two crowns (tap to connect), the state pill,
 * the current server and the session's traffic. Nothing scrolls; the emblem takes the room left.
 */
@Composable
fun CarbonHome(
    ui: ConnectionUiState,
    active: BentoActiveServer?,
    pingMs: Int?,
    contentPadding: PaddingValues,
    onToggleConnection: () -> Unit,
    onBrowseConfigs: () -> Unit,
    headerAction: (@Composable () -> Unit)? = null,
    labels: CarbonHomeLabels = CarbonHomeLabels(),
    trouble: (@Composable () -> Unit)? = null,
) {
    val state = ui.state
    val connected = state == ConnectionState.Connected
    val busy = state == ConnectionState.Connecting || state == ConnectionState.Reconnecting ||
        state == ConnectionState.Disconnecting
    val accent by animateColorAsState(
        when {
            // Carbon's own white or black in its own palette; the bright colour of any other.
            connected -> if (Bento.prefs.palette == com.carbonvpn.app.domain.model.BentoPalette.Brand) CarbonMarkColors.tile() else Bento.colors.lime
            busy -> CarbonColors.amber
            state == ConnectionState.Error -> CarbonColors.pingBad
            else -> CarbonColors.idle
        },
        tween(420), label = "carbon_accent",
    )
    // Landscape or a short window: scroll, with the crest at a fixed size.
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val short = maxHeight < 600.dp
    Column(
        Modifier
            .fillMaxSize()
            .then(if (short) Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()) else Modifier)
            .padding(contentPadding)
            .padding(horizontal = 16.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Carbon", style = BentoType.display(), maxLines = 1,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            headerAction?.invoke()
        }
        trouble?.invoke()
        BoxWithConstraints((if (short) Modifier.height(320.dp) else Modifier.weight(1f)).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val crest = min(maxWidth.value - 24f, maxHeight.value - 56f).coerceIn(160f, 320f).dp
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.tourTarget(TourTargets.CORE)) { CarbonCrest(crest, accent, state, onToggleConnection) }
                Spacer(Modifier.height(10.dp))
                StatePill(
                    when {
                        connected -> labels.connected
                        state == ConnectionState.Connecting || state == ConnectionState.Reconnecting -> labels.connecting
                        state == ConnectionState.Disconnecting -> labels.disconnecting
                        state == ConnectionState.Error -> labels.error
                        else -> labels.disconnected
                    },
                    accent,
                    dim = !connected && !busy,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(labels.server, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            Text(labels.changeServer, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = if (Bento.colors.dark) Bento.colors.lime else Bento.colors.stage,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onBrowseConfigs).padding(4.dp))
        }
        Box(Modifier.tourTarget(TourTargets.CONFIG_CARD)) { ServerCard(active, if (connected) pingMs else null, labels, onBrowseConfigs) }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().tourTarget(TourTargets.TRAFFIC), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            TrafficCard(labels.downloaded, ui.totalDownload, down = true, Modifier.weight(1.06f))
            TrafficCard(labels.uploaded, ui.totalUpload, down = false, Modifier.weight(0.94f))
        }
        Spacer(Modifier.height(12.dp))
    }
    }
}

/** Text the home shows; the app passes its own translations. */
data class CarbonHomeLabels(
    val connected: String = "Connected",
    val connecting: String = "Connecting",
    val disconnecting: String = "Disconnecting",
    val disconnected: String = "Not connected",
    val error: String = "Could not connect",
    val server: String = "Server",
    val changeServer: String = "Change server",
    val noServer: String = "Pick a server",
    val downloaded: String = "Downloaded",
    val uploaded: String = "Uploaded",
)

@Composable
private fun CarbonCrest(crestSize: Dp, accent: Color, state: ConnectionState, onToggle: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val sink by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 600f), label = "sink")
    val spinning = state == ConnectionState.Connecting || state == ConnectionState.Reconnecting ||
        state == ConnectionState.Disconnecting
    // The crowns turn while connecting and come to rest on a petal when it settles.
    val outer = remember { Animatable(0f) }
    val inner = remember { Animatable(0f) }
    LaunchedEffect(spinning) {
        if (spinning) {
            while (true) {
                outer.animateTo(outer.value + 30f, tween(900, easing = LinearEasing))
            }
        } else {
            outer.animateTo((outer.value / 30f).let { kotlin.math.round(it) } * 30f, spring(stiffness = 120f))
        }
    }
    LaunchedEffect(spinning) {
        if (spinning) {
            while (true) {
                inner.animateTo(inner.value - 36f, tween(1300, easing = LinearEasing))
            }
        } else {
            inner.animateTo((inner.value / 36f).let { kotlin.math.round(it) } * 36f, spring(stiffness = 120f))
        }
    }
    // The glow swells once as the connection stands and then rests: a home left open costs no battery.
    val breathe = remember { Animatable(0.92f) }
    LaunchedEffect(state == ConnectionState.Connected) {
        if (state == ConnectionState.Connected) repeat(3) { breathe.animateTo(1.12f, tween(900)); breathe.animateTo(1f, tween(1100)) }
    }
    val ink = if (accent.luminance() > 0.4f) Color(0xFF0B0B0C) else Color.White
    val outerPath = remember { Path() }
    val innerPath = remember { Path() }
    val plateClip = remember { Path() }
    val facet = remember { Path() }
    val mark = remember { Path() }
    val connected = state == ConnectionState.Connected
    Box(
        Modifier
            .size(crestSize)
            .graphicsLayer { val s = 1f - 0.05f * sink; scaleX = s; scaleY = s }
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSizeCompat()) {
            val glow = if (connected) breathe.value else 0.6f
            drawCircle(
                Brush.radialGradient(listOf(accent.copy(alpha = 0.22f * glow), Color.Transparent), center, size.minDimension / 2f),
                radius = size.minDimension / 2f,
            )
            val tint = accent.copy(alpha = 1f)
            buildFlower(outerPath, 12, size.minDimension * 0.96f / 2f, 0.095f, 0.006f, 15f + outer.value, center.x, center.y)
            drawPath(outerPath, tint.copy(alpha = if (connected) 0.40f else 0.30f))
            drawPath(outerPath, tint.copy(alpha = 0.36f), style = Stroke(1.25.dp.toPx()))
            buildFlower(innerPath, 10, size.minDimension * 0.84f / 2f, 0.09f, 0.005f, inner.value, center.x, center.y)
            drawPath(innerPath, Brush.radialGradient(
                listOf(tint.copy(alpha = if (connected) 0.62f else 0.45f), tint.copy(alpha = 0.32f)), center, size.minDimension * 0.41f))
            drawPath(innerPath, tint.copy(alpha = 0.95f), style = Stroke(2.4.dp.toPx()))

            // The keycap plate.
            val plate = size.minDimension * 0.52f
            val topLeft = Offset(center.x - plate / 2f, center.y - plate / 2f)
            val corner = plate * 0.305f
            drawRoundRect(Color.Black.copy(alpha = 0.30f), topLeft + Offset(-5.dp.toPx(), -3.dp.toPx()),
                Size(plate + 10.dp.toPx(), plate + 10.dp.toPx()), CornerRadius(corner + 5.dp.toPx()))
            plateClip.reset()
            plateClip.addRoundRect(RoundRect(topLeft.x, topLeft.y, topLeft.x + plate, topLeft.y + plate, CornerRadius(corner)))
            clipPath(plateClip) {
                drawRect(Brush.verticalGradient(listOf(lighten(accent, 0.10f), darken(accent, 0.10f)), topLeft.y, topLeft.y + plate),
                    topLeft, Size(plate, plate))
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                    topLeft.y, topLeft.y + plate * 0.5f), topLeft, Size(plate, plate * 0.5f))
                facet.reset()
                facet.moveTo(topLeft.x + plate * 0.74f, topLeft.y)
                facet.lineTo(topLeft.x + plate, topLeft.y)
                facet.lineTo(topLeft.x + plate, topLeft.y + plate)
                facet.lineTo(topLeft.x + plate * 0.30f, topLeft.y + plate)
                facet.close()
                drawPath(facet, Color.White.copy(alpha = 0.07f))
            }
            drawRoundRect(darken(accent, 0.35f).copy(alpha = 0.6f), topLeft, Size(plate, plate), CornerRadius(corner),
                style = Stroke(2.dp.toPx()))
            drawCarbonC(mark, ink.copy(alpha = if (state == ConnectionState.Connecting) 0.45f else 1f),
                center, plate * 0.60f * 0.88f)
        }
    }
}

/** Canvas fills its Box; Compose's matchParentSize is only on BoxScope, so size it directly. */
private fun Modifier.matchParentSizeCompat(): Modifier = this.fillMaxSize()

@Composable
private fun StatePill(label: String, accent: Color, dim: Boolean) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.clip(CircleShape).background(accent.copy(alpha = 0.13f))
            .border(1.dp, accent.copy(alpha = 0.28f), CircleShape)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (dim) onSurface.copy(alpha = 0.45f) else accent))
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = onSurface.copy(alpha = 0.88f), maxLines = 1)
    }
}

@Composable
private fun ServerCard(active: BentoActiveServer?, pingMs: Int?, labels: CarbonHomeLabels, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(CarbonColors.serverCard)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(CarbonColors.onServerCard.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center) {
            if (active?.country != null) FlagBadge(active.country, size = 18.dp) else CarbonBadge(30.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(active?.name ?: labels.noServer, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                color = CarbonColors.onServerCard, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val detail = active?.detail?.takeIf { it.isNotBlank() } ?: active?.engine
            if (detail != null) {
                Text(detail, fontSize = 12.sp, color = CarbonColors.onServerCard.copy(alpha = 0.7f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val badge = when {
            pingMs == null || pingMs <= 0 -> null
            pingMs < 300 -> CarbonColors.pingGood
            pingMs < 800 -> CarbonColors.pingMid
            else -> CarbonColors.pingBad
        }
        Box(Modifier.clip(CircleShape).background((badge ?: CarbonColors.onServerCard).copy(alpha = 0.16f))
            .padding(horizontal = 11.dp, vertical = 5.dp)) {
            Text(if (pingMs != null && pingMs > 0) ltrIsolate("%d ms".format(pingMs)) else "--", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                color = badge ?: CarbonColors.onServerCard.copy(alpha = 0.7f))
        }
        Spacer(Modifier.width(6.dp))
        Icon(GlassIcons.ChevronRight, null, tint = CarbonColors.onServerCard.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun TrafficCard(label: String, bytes: Long, down: Boolean, modifier: Modifier) {
    val container = if (down) CarbonColors.downCard else CarbonColors.upCard
    val content = if (down) CarbonColors.onDownCard else CarbonColors.onUpCard
    val shape = if (down) RoundedCornerShape(30.dp, 30.dp, 30.dp, 10.dp) else RoundedCornerShape(30.dp, 10.dp, 30.dp, 30.dp)
    val (value, unit) = formatBytes(bytes).let { it.substringBefore(' ') to it.substringAfter(' ') }
    Box(modifier.clip(shape).background(container).padding(14.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(content.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center) {
                    Icon(if (down) GlassIcons.Down else GlassIcons.Up, null, tint = content, modifier = Modifier.size(13.dp))
                }
                Spacer(Modifier.width(7.dp))
                Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = content.copy(alpha = 0.84f))
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, style = BentoType.number(32.sp, FontWeight.Bold), color = content, maxLines = 1)
                Spacer(Modifier.width(4.dp))
                Text(unit, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = content.copy(alpha = 0.82f), modifier = Modifier.padding(bottom = 6.dp))
            }
        }
    }
}

private fun lighten(c: Color, f: Float) = Color(c.red + (1 - c.red) * f, c.green + (1 - c.green) * f, c.blue + (1 - c.blue) * f, c.alpha)
private fun darken(c: Color, f: Float) = Color(c.red * (1 - f), c.green * (1 - f), c.blue * (1 - f), c.alpha)

/** Carbon's C, normalized to a 0..1 box of aspect [C_ASPECT]; the launcher and splash use the same. */
private val C_MARK = listOf(
    0.21668f to 0.00000f, 0.81683f to 0.00000f, 1.00000f to 0.18411f, 0.21668f to 0.18411f,
    0.21668f to 0.81219f, 1.00000f to 0.81219f, 0.81683f to 1.00000f, 0.00000f to 1.00000f, 0.00000f to 0.18411f,
)
private const val C_ASPECT = 0.82697f
/** The C's ink sits on its heavy left bar, so a box-centred C reads shifted left; nudge it right. */
private const val C_OPTICAL_SHIFT = 0.06f

private fun DrawScope.drawCarbonC(path: Path, color: Color, at: Offset, height: Float) {
    val width = height * C_ASPECT
    val left = at.x - width / 2f + width * C_OPTICAL_SHIFT
    val top = at.y - height / 2f
    path.reset()
    C_MARK.forEachIndexed { i, (x, y) ->
        if (i == 0) path.moveTo(left + x * width, top + y * height) else path.lineTo(left + x * width, top + y * height)
    }
    path.close()
    drawPath(path, color)
}

/** A smooth, symmetric rosette with [petals] lobes (Carbon 3's crown). */
private fun buildFlower(
    path: Path, petals: Int, radius: Float, depth: Float, round: Float, rotationDeg: Float, cx: Float, cy: Float,
) {
    path.reset()
    val segments = petals * 4
    val norm = 1f + round
    val mean = radius * (1f - depth) / norm
    val a1 = radius * depth / norm
    val a2 = radius * round / norm
    val step = (2.0 * PI / segments).toFloat()
    val handle = step / 3f
    val rot = (rotationDeg * PI / 180.0).toFloat()
    val n = petals.toFloat()
    var px = 0f; var py = 0f; var pdx = 0f; var pdy = 0f
    for (i in 0..segments) {
        val local = i * step
        val theta = rot + local
        val r = mean + a1 * cos(n * local) + a2 * cos(2f * n * local)
        val dr = -n * a1 * sin(n * local) - 2f * n * a2 * sin(2f * n * local)
        val ct = cos(theta); val st = sin(theta)
        val x = cx + r * ct; val y = cy + r * st
        val dx = dr * ct - r * st; val dy = dr * st + r * ct
        if (i == 0) path.moveTo(x, y)
        else path.cubicTo(px + handle * pdx, py + handle * pdy, x - handle * dx, y - handle * dy, x, y)
        px = x; py = y; pdx = dx; pdy = dy
    }
    path.close()
}

/** Carbon's C on a lime tile; stands in for a flag on servers with no country. */
@Composable
fun CarbonBadge(size: Dp, corner: Dp = size * 0.34f) {
    val mark = remember { Path() }
    val tile = CarbonMarkColors.tile()
    val ink = CarbonMarkColors.mark()
    Canvas(Modifier.size(size).clip(RoundedCornerShape(corner)).background(tile)) {
        drawCarbonC(mark, ink, center, this.size.minDimension * 0.52f)
    }
}
