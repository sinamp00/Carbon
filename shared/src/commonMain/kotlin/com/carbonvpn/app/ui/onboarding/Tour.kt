package com.carbonvpn.app.ui.onboarding

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import kotlin.math.exp
import kotlin.math.min
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import com.carbonvpn.app.ui.theme.CircleShape
import com.carbonvpn.app.ui.theme.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max
import kotlin.math.roundToInt

object TourTargets {
    private val bounds = mutableStateMapOf<String, Rect>()

    private val owners = mutableMapOf<String, Any>()

    private val scrollers = mutableStateMapOf<String, BringIntoViewRequester>()

    internal fun put(key: String, owner: Any, rect: Rect) {
        owners[key] = owner

        if (bounds[key] != rect) bounds[key] = rect
    }

    internal fun forget(key: String, owner: Any) {
        if (owners[key] === owner) {
            owners.remove(key)
            bounds.remove(key)
        }
    }

    operator fun get(key: String): Rect? = bounds[key]

    internal fun putScroller(key: String, requester: BringIntoViewRequester) {
        scrollers[key] = requester
    }

    internal fun removeScroller(key: String, requester: BringIntoViewRequester) {
        if (scrollers[key] === requester) scrollers.remove(key)
    }

    internal fun scroller(key: String): BringIntoViewRequester? = scrollers[key]

    fun nav(destination: String): String = "nav-$destination"

    const val CORE = "core"
    const val TRAFFIC = "traffic"
    const val CONFIG_CARD = "config-card"
    const val HOME_TOOLS = "home-tools"
    const val NAV_SERVERS = "nav-Servers"
    const val NAV_SETTINGS = "nav-Settings"
    const val SERVERS_ADD = "servers-add"
    const val SERVERS_SUBS = "servers-subs"
    const val SERVERS_PING = "servers-ping"
    const val SERVERS_MORE = "servers-more"
    const val SERVERS_GROUPS = "servers-groups"
    const val SERVER_CARD = "server-card"
    const val SETTINGS_SUPPORT = "settings-support"
    const val SETTINGS_LOOK = "settings-look"
    const val SETTINGS_ROUTING = "settings-routing"
    const val SETTINGS_TUNNELS = "settings-tunnels"
    const val SETTINGS_CORE = "settings-core"
    const val SETTINGS_TOOLS = "settings-tools"
    const val SETTINGS_ABOUT = "settings-about"
}

fun Modifier.tourTarget(key: String): Modifier = this then TourTargetElement(key)

private data class TourTargetElement(val key: String) : ModifierNodeElement<TourTargetNode>() {
    override fun create() = TourTargetNode(key)

    override fun update(node: TourTargetNode) {
        node.setKey(key)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "tourTarget"
        properties["key"] = key
    }
}

private class TourTargetNode(private var key: String) :
    Modifier.Node(), GlobalPositionAwareModifierNode {
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        TourTargets.put(key, this, coordinates.boundsInRoot())
    }

    override fun onDetach() {
        TourTargets.forget(key, this)
    }

    fun setKey(next: String) {
        if (next != key) {
            TourTargets.forget(key, this)
            key = next
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.tourTargetInPage(key: String): Modifier {
    val requester = remember(key) { BringIntoViewRequester() }
    DisposableEffect(key, requester) {
        TourTargets.putScroller(key, requester)
        onDispose { TourTargets.removeScroller(key, requester) }
    }
    return this.bringIntoViewRequester(requester).tourTarget(key)
}

data class TourStep(
    val target: String,
    val title: String,
    val body: String,

    val destination: TourDestination,
)

enum class TourDestination { Home, Servers, Settings }

/** How long a part that this design does not have is waited for, with the last one still lit. */
private const val TARGET_WAIT_MS = 900L

private const val SCROLLER_WAIT_MS = 260L

/** How quickly the light catches up with what it points at; higher is quicker. */
private const val FOLLOW = 13f

/**
 * The tour's light and its card. Everything that moves is read while drawing or placing, never while
 * composing: a part that slides into its page moves the light, and nothing else has to be built again.
 */
@Composable
fun TourOverlay(
    step: TourStep,
    index: Int,
    total: Int,
    nextLabel: String,
    skipLabel: String,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onTargetMissing: () -> Unit,
) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val look = com.carbonvpn.app.ui.settings.AiLook.current()
    val still = !com.carbonvpn.app.ui.noir.Noir.motion.animate
    val holeShape = tourShape(22.dp)

    var origin by remember { mutableStateOf(Offset.Zero) }
    var overlay by remember { mutableStateOf(IntSize.Zero) }
    var caption by remember { mutableStateOf(IntSize.Zero) }

    val side = with(density) { 16.dp.toPx() }
    val pad = with(density) { 8.dp.toPx() }
    val arm = with(density) { 40.dp.toPx() }
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val topLimit = with(density) { safe.calculateTopPadding().toPx() } + side
    val bottomInset = with(density) { safe.calculateBottomPadding().toPx() } + side

    // What is lit now, and where the card stands; both glide to where they should be.
    val hole = remember { mutableStateOf<Rect?>(null) }
    val captionTop = remember { mutableFloatStateOf(-1f) }
    val below = remember { mutableStateOf(true) }
    val target by rememberUpdatedState(step.target)

    fun wanted(): Rect? = TourTargets[target]?.takeIf { it.width > 1f && it.height > 1f }?.translate(-origin)?.let { r ->
        val room = Rect(pad * 0.5f, pad * 0.5f, overlay.width - pad * 0.5f, overlay.height - pad * 0.5f)
        r.inflate(pad).let { Rect(max(it.left, room.left), max(it.top, room.top), min(it.right, room.right), min(it.bottom, room.bottom)) }
            .takeIf { it.width > 1f && it.height > 1f }
    }

    LaunchedEffect(topLimit, bottomInset, still) {
        // The parts of a page keep moving while it opens, so this follows frame by frame and rests when nothing moves.
        while (true) {
            var last = withFrameNanos { it }
            var resting = false
            while (!resting) {
                val now = withFrameNanos { it }
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                if (overlay == IntSize.Zero || caption == IntSize.Zero) continue
                val k = if (still) 1f else 1f - exp(-dt * FOLLOW)
                val to = wanted()
                val from = hole.value
                if (to != null) hole.value = if (from == null || near(from, to)) to else lerp(from, to, k)
                val place = tourCaptionPlacement(to ?: from, caption.height.toFloat(), overlay.height.toFloat(), topLimit, overlay.height - bottomInset, arm)
                below.value = place.below
                val y = captionTop.floatValue
                captionTop.floatValue = if (y < 0f || kotlin.math.abs(place.top - y) < 0.6f) place.top else y + (place.top - y) * k
                resting = captionTop.floatValue == place.top && (to == null || hole.value == to)
            }
            val at = wanted(); val card = caption; val screen = overlay; val key = target
            snapshotFlow { wanted() != at || caption != card || overlay != screen || target != key }.first { it }
        }
    }

    val missing by rememberUpdatedState(onTargetMissing)
    LaunchedEffect(step.target) {
        val found = withTimeoutOrNull(TARGET_WAIT_MS) {
            snapshotFlow { TourTargets[step.target] != null }.first { it }
        }
        if (found == null) {
            missing()
            return@LaunchedEffect
        }
        val scroller = withTimeoutOrNull(SCROLLER_WAIT_MS) {
            snapshotFlow { TourTargets.scroller(step.target) }.filterNotNull().first()
        } ?: return@LaunchedEffect
        // Room above and below it as well, so the bars at the edges do not cover it.
        val at = TourTargets[step.target]
        val spare = with(density) { 110.dp.toPx() }
        @OptIn(ExperimentalFoundationApi::class)
        runCatching { scroller.bringIntoView(Rect(0f, -spare, at?.width ?: 1f, (at?.height ?: 1f).coerceAtMost(overlay.height * 0.3f) + spare)) }
    }

    val advance by rememberUpdatedState(onNext)
    val pulse = rememberInfiniteTransition(label = "tour").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "tour-pulse",
    )
    val enter = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(260)) }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot(); overlay = it.size }
            .graphicsLayer { alpha = enter.value }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val start = down.position
                    down.consume()
                    var dragged = false
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { change ->
                            if ((change.position - start).getDistance() > viewConfiguration.touchSlop) dragged = true
                            change.consume()
                        }
                        if (event.changes.none { it.pressed }) break
                    }
                    val y = captionTop.floatValue
                    if (!dragged && (start.y < y || start.y > y + caption.height)) advance()
                }
            },
    ) {
        val scrim = remember { Path() }
        Canvas(Modifier.fillMaxSize()) {
            val lit = hole.value
            if (lit == null) {
                drawRect(TourScrim)
                return@Canvas
            }
            scrim.reset()
            scrim.fillType = PathFillType.EvenOdd
            scrim.addRect(Rect(Offset.Zero, size))
            scrim.addOutline(holeShape.createOutline(lit.size, layoutDirection, this).at(lit.topLeft))
            drawPath(scrim, TourScrim)
        }
        // Apart from the shade, so the breathing line does not repaint the whole screen.
        val ring = remember { Path() }
        Canvas(Modifier.fillMaxSize()) {
            val lit = hole.value ?: return@Canvas
            val p = if (still) 0.5f else pulse.value
            ring.reset()
            ring.addOutline(holeShape.createOutline(lit.size, layoutDirection, this).at(lit.topLeft))
            drawPath(ring, look.accent.copy(alpha = 0.55f + 0.4f * p), style = Stroke((1.75f + 1f * p) * density.density))
            val top = captionTop.floatValue
            if (caption == IntSize.Zero || top < 0f) return@Canvas
            val x = lit.center.x.coerceIn(side * 2.4f, max(side * 2.4f, size.width - side * 2.4f))
            val sway = 3f * density.density * p
            val tail = if (below.value) top - 5f else top + caption.height + 5f
            val tip = if (below.value) lit.bottom + 6f + sway else lit.top - 6f - sway
            val points = if (below.value) tail > tip else tail < tip
            if (points && kotlin.math.abs(tip - tail) > 10f * density.density) drawTourArrow(x, tail, tip, look.accent, density.density)
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                Modifier
                    .offset { IntOffset(0, captionTop.floatValue.roundToInt()) }
                    .fillMaxWidth()
                    .padding(horizontal = with(density) { side.toDp() })
                    .graphicsLayer { alpha = if (captionTop.floatValue < 0f) 0f else 1f },
                contentAlignment = Alignment.TopCenter,
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    TourCaption(step, index, total, nextLabel, skipLabel, look, still, onNext, onSkip, Modifier.widthIn(max = 520.dp).onSizeChanged { caption = it })
                }
            }
        }
    }
}

private val TourScrim = Color(0xC2000000)

private fun near(a: Rect, b: Rect) = kotlin.math.abs(a.left - b.left) < 0.6f && kotlin.math.abs(a.top - b.top) < 0.6f &&
    kotlin.math.abs(a.right - b.right) < 0.6f && kotlin.math.abs(a.bottom - b.bottom) < 0.6f

private fun Outline.at(offset: Offset): Outline = when (this) {
    is Outline.Rectangle -> Outline.Rectangle(rect.translate(offset))
    is Outline.Rounded -> Outline.Generic(Path().also { it.addRoundRect(roundRect); it.translate(offset) })
    is Outline.Generic -> Outline.Generic(Path().also { it.addPath(path, offset) })
}

/** The corner the design itself would give a card of this kind. */
@Composable
private fun tourShape(usual: Dp): Shape = when {
    com.carbonvpn.app.ui.noir.Noir.active -> com.carbonvpn.app.ui.theme.RoundedCornerShape(com.carbonvpn.app.ui.noir.Noir.corner.coerceAtMost(usual + 6.dp))
    com.carbonvpn.app.ui.bento.Bento.active -> com.carbonvpn.app.ui.bento.BentoShapes.block()
    else -> com.carbonvpn.app.ui.theme.RoundedCornerShape(usual)
}

@Composable
private fun TourCaption(
    step: TourStep,
    index: Int,
    total: Int,
    nextLabel: String,
    skipLabel: String,
    look: com.carbonvpn.app.ui.settings.AiLook,
    still: Boolean,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier,
) {
    val progress = animateFloatAsState(if (total <= 0) 0f else (index + 1f) / total, tween(if (still) 0 else 340), label = "tour-progress")
    val glass = com.carbonvpn.app.ui.glass.Glass.active
    val shape = if (glass) com.carbonvpn.app.ui.theme.RoundedCornerShape(30.dp) else tourShape(26.dp)
    val fill = when {
        glass -> MaterialTheme.colorScheme.surfaceContainerHigh
        com.carbonvpn.app.ui.noir.Noir.active -> com.carbonvpn.app.ui.noir.Noir.colors.sheet
        else -> look.fill
    }
    // The words of a step fade in; the card itself stays and only changes its height.
    val words = remember { Animatable(1f) }
    LaunchedEffect(step.target) { if (!still) { words.snapTo(0f); words.animateTo(1f, tween(240)) } }
    Column(
        modifier.fillMaxWidth().clip(shape).background(fill.copy(alpha = 1f)).border(1.dp, look.line, shape).padding(18.dp),
    ) {
        Column(Modifier.graphicsLayer { alpha = words.value; translationY = (1f - words.value) * 8f * density }) {
            // No numbers: a design without one of the parts passes over it, and the bar below tells enough.
            Text(step.title, style = look.body.copy(fontSize = 19.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold), color = look.text)
            Spacer(Modifier.height(6.dp))
            Text(step.body, style = look.body.copy(fontSize = 14.5.sp, lineHeight = 23.sp), color = look.soft)
        }
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth().height(4.dp).clip(com.carbonvpn.app.ui.theme.RoundedCornerShape(2.dp)).background(look.soft.copy(alpha = 0.25f))
                .drawBehind {
                    val w = size.width * progress.value.coerceIn(0f, 1f)
                    drawRect(look.accent, Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f, 0f), androidx.compose.ui.geometry.Size(w, size.height))
                },
        )
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            com.carbonvpn.app.ui.settings.AiButton(skipLabel, primary = false, enabled = true, modifier = Modifier.weight(0.8f), onClick = onSkip)
            com.carbonvpn.app.ui.settings.AiButton(nextLabel, primary = true, enabled = true, modifier = Modifier.weight(1.2f), onClick = onNext)
        }
    }
}

data class TourCaptionPlacement(val top: Float, val below: Boolean)

fun tourCaptionPlacement(
    hole: Rect?,
    captionHeight: Float,
    overlayHeight: Float,
    topLimit: Float,
    bottomLimit: Float,
    arm: Float,
): TourCaptionPlacement {
    val lowest = max(topLimit, bottomLimit - captionHeight)
    if (hole == null) {
        return TourCaptionPlacement(
            top = ((overlayHeight - captionHeight) / 2f).coerceIn(topLimit, lowest),
            below = true,
        )
    }
    val roomBelow = bottomLimit - (hole.bottom + arm)
    val roomAbove = (hole.top - arm) - topLimit
    val below = roomBelow >= captionHeight || roomBelow >= roomAbove
    val top = if (below) hole.bottom + arm else hole.top - arm - captionHeight
    return TourCaptionPlacement(top = top.coerceIn(topLimit, lowest), below = below)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTourArrow(
    x: Float,
    tailY: Float,
    tipY: Float,
    color: Color,
    scale: Float,
) {
    val down = tipY > tailY
    val bow = 9f * scale * if (down) 1f else -1f
    val head = 9f * scale
    val stop = tipY + if (down) -head else head
    val shaft = Path().apply {
        moveTo(x, tailY)
        quadraticTo(x + bow, (tailY + stop) / 2f, x, stop)
    }
    drawPath(
        path = shaft,
        color = color,
        style = Stroke(width = 3.5f * scale, cap = StrokeCap.Round),
    )
    drawPath(
        path = Path().apply {
            moveTo(x, tipY)
            lineTo(x - head * 0.8f, stop)
            lineTo(x + head * 0.8f, stop)
            close()
        },
        color = color,
    )
    drawCircle(color = color, radius = 3f * scale, center = Offset(x, tailY))
}
