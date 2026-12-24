package com.carbonvpn.app.ui.map

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.data.map.WorldMap
import com.carbonvpn.app.ui.components.FlagBadge
import com.carbonvpn.app.ui.theme.CircleShape
import com.carbonvpn.app.ui.theme.PixelMode
import com.carbonvpn.app.shared.resources.xp_world
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class MapPoint(val x: Float, val y: Float, val label: String, val code: String = "")

data class MapLabel(

    val x: Float,
    val y: Float,
    val text: String,

    val span: Float,
)

/** What the map looks at: the point in the middle, and how many screen pixels a map unit takes. */
internal data class MapView(val x: Float, val y: Float, val scale: Float)

@Stable
internal class MapCamera {
    var size by mutableStateOf(Size.Zero)
    var view by mutableStateOf<MapView?>(null)
    private var flight: Job? = null

    fun left(v: MapView) = size.width / 2f - v.x * v.scale

    /** The world goes round: where [x] is nearest to the middle of the view, counted past the edge if need be. */
    fun near(x: Float, v: MapView): Float = x + WorldMap.WIDTH * kotlin.math.round((v.x - x) / WorldMap.WIDTH)
    fun top(v: MapView) = size.height / 2f - v.y * v.scale

    fun stop() { flight?.cancel() }

    /** Moves by [dx], [dy] screen pixels, and grows by [zoom] around [at]. */
    fun drag(dx: Float, dy: Float, zoom: Float = 1f, at: Offset = Offset(size.width / 2f, size.height / 2f)) {
        val v = view ?: return
        val floor = wholeWorldScale(size)
        val next = (v.scale * zoom).coerceIn(floor, floor * 14f)
        // The place under the fingers stays under them.
        val px = (at.x - left(v)) / v.scale
        val py = (at.y - top(v)) / v.scale
        set(MapView(px - (at.x + dx - size.width / 2f) / next, py - (at.y + dy - size.height / 2f) / next, next))
    }

    /** Lets go: the map glides on and slows down by itself, until it is touched. */
    fun glide(scope: kotlinx.coroutines.CoroutineScope, vx: Float, vy: Float) {
        flight?.cancel()
        if (hypot(vx, vy) < 120f) return
        flight = scope.launch {
            var last = Offset.Zero
            AnimationState(Offset.VectorConverter, Offset.Zero, Offset(vx, vy)).animateDecay(exponentialDecay(frictionMultiplier = 1.15f)) {
                drag(value.x - last.x, value.y - last.y)
                last = value
            }
        }
    }

    fun set(next: MapView) {
        view = clamp(next, size)
        remembered = view?.let { MapView(it.x, it.y, it.scale / wholeWorldScale(size)) }
    }

    /** Glides to [target]; far places are reached over a slight rise, as a plane would. */
    fun fly(scope: kotlinx.coroutines.CoroutineScope, target: MapView, still: Boolean) {
        flight?.cancel()
        val now = view
        if (now == null || still) { set(target); return }
        // The short way round.
        val from = now.copy(x = now.x + WorldMap.WIDTH * kotlin.math.round((target.x - now.x) / WorldMap.WIDTH))
        val far = hypot(target.x - from.x, target.y - from.y) * min(from.scale, target.scale) / max(1f, size.minDimension)
        if (far < 0.01f && kotlin.math.abs(ln(target.scale / from.scale)) < 0.02f) { set(target); return }
        val rise = 0.22f * min(1f, far)
        flight = scope.launch {
            Animatable(0f).animateTo(1f, tween((750 + 450 * min(1f, far)).roundToInt(), easing = Glide)) {
                val t = value
                val scale = exp(ln(from.scale) + (ln(target.scale) - ln(from.scale)) * t) * (1f - rise * sin(PI.toFloat() * t))
                set(MapView(from.x + (target.x - from.x) * t, from.y + (target.y - from.y) * t, scale))
            }
        }
    }

    companion object {
        /** Where the map was left, its scale counted from the whole world: opening the tab again starts there. */
        var remembered: MapView? = null
        private val Glide = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)
    }
}

private val MARKER: Dp = 28.dp

private const val MIN_CAPTION_PX = 10f

/** The road between the two places, cut into points once so nothing is measured while it moves. */
internal class MapRoute(origin: MapPoint, exit: MapPoint) {
    val points: List<Offset>
    val length = hypot(exit.x - origin.x, exit.y - origin.y)

    init {
        val dx = exit.x - origin.x
        val dy = exit.y - origin.y
        // Bowed towards the pole, as great circles look on a flat map.
        val bow = length * 0.24f * if (dx < 0) 1f else -1f
        val path = Path().apply {
            moveTo(origin.x, origin.y)
            quadraticTo((origin.x + exit.x) / 2f - dy / max(1f, length) * bow, (origin.y + exit.y) / 2f + dx / max(1f, length) * bow, exit.x, exit.y)
        }
        val measure = PathMeasure().apply { setPath(path, false) }
        points = (0..STEPS).map { measure.getPosition(measure.length * it / STEPS) }
    }

    fun at(t: Float): Offset {
        val f = t.coerceIn(0f, 1f) * STEPS
        val i = min(STEPS - 1, floor(f).toInt())
        return androidx.compose.ui.geometry.lerp(points[i], points[i + 1], f - i)
    }

    companion object { const val STEPS = 72 }
}

@Composable
fun WorldMapCanvas(
    countries: List<WorldMap.Country>,
    origin: MapPoint?,
    exit: MapPoint?,

    accent: Color,

    originColor: Color,

    landColor: Color,
    landStrength: Float = 0.30f,
    reduceMotion: Boolean,

    labels: List<MapLabel> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val dots = rememberMapDots(countries)
    val camera = remember { MapCamera() }
    val scope = rememberCoroutineScope()
    val linked = origin != null && exit != null
    val route = remember(origin?.x, origin?.y, exit?.x, exit?.y) { if (origin != null && exit != null && hypot(exit.x - origin.x, exit.y - origin.y) > MapDots.CELL) MapRoute(origin, exit) else null }

    // Everything below is read in the draw blocks alone: a frame redraws, and never recomposes.
    val shown = animateFloatAsState(if (dots != null) 1f else 0f, tween(if (reduceMotion) 0 else 420), label = "map-in")
    val reveal = remember(route) { Animatable(if (reduceMotion || route == null) 1f else 0f) }
    LaunchedEffect(route) { if (route != null && !reduceMotion) reveal.animateTo(1f, tween(1500, delayMillis = 260, easing = FastOutSlowInEasing)) }
    val clock = remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(linked, reduceMotion) {
        if (!linked || reduceMotion) return@LaunchedEffect
        var last = -1L
        var drawn = -1L
        while (isActive) { kotlinx.coroutines.delay(20); withFrameNanos { now ->
            if (last < 0) last = now
            // Half the frames are plenty for a light that drifts, and leave the rest for scrolling.
            if (drawn < 0 || now - drawn >= 30_000_000L) { clock.doubleValue += min((now - last) / 1e9, 0.1); last = now; drawn = now }
        } }
    }

    val home = remember(camera.size, origin?.x, origin?.y, exit?.x, exit?.y) { framing(camera.size, listOfNotNull(origin, exit)) }
    LaunchedEffect(home) {
        if (camera.size.width <= 0f || camera.size.height <= 0f) return@LaunchedEffect
        if (camera.view == null) {
            val whole = wholeWorldScale(camera.size)
            camera.set(MapCamera.remembered?.let { it.copy(scale = it.scale * whole) } ?: framing(camera.size, emptyList()))
        }
        // Nothing found yet: stay where the map was left instead of falling back to the whole world.
        if (origin != null || exit != null) camera.fly(scope, home, reduceMotion)
    }

    val measurer = rememberTextMeasurer()
    val captionStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 14.sp,
        letterSpacing = TextUnit(0.18f, TextUnitType.Em),
    )
    val captions = remember(labels, captionStyle, measurer) { labels.map { it to measurer.measure(it.text, captionStyle) } }

    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { camera.size = Size(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(home) { detectTapGestures(onDoubleTap = { camera.fly(scope, home, reduceMotion) }) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    camera.stop()
                    val speed = VelocityTracker()
                    var waiting = Offset.Zero
                    var moving = false
                    var fingers = 1
                    do {
                        val event = awaitPointerEvent()
                        val down = event.changes.count { it.pressed }
                        val pan = event.calculatePan()
                        val zoom = event.calculateZoom()
                        waiting += pan
                        // Half the usual hesitation, and what was held back is given at once: the map never lags the finger.
                        if (!moving && (waiting.getDistance() > viewConfiguration.touchSlop * 0.5f || down > 1)) { moving = true; camera.drag(waiting.x, waiting.y); waiting = Offset.Zero }
                        else if (moving) camera.drag(pan.x, pan.y, zoom, event.calculateCentroid(useCurrent = false).takeIf { it.isSpecified } ?: Offset(camera.size.width / 2f, camera.size.height / 2f))
                        // A finger more or less jumps the middle point: the speed starts over.
                        if (down != 0 && down != fingers) { speed.resetTracking(); fingers = down }
                        if (down == 1) event.changes.first { it.pressed }.let { speed.addPosition(it.uptimeMillis, it.position) }
                        if (moving) event.changes.forEach { if (it.positionChanged()) it.consume() }
                    } while (event.changes.any { it.pressed })
                    if (moving) speed.calculateVelocity().let { camera.glide(scope, it.x, it.y) }
                }
            },
    ) {
        if (PixelMode.on) {
            com.carbonvpn.app.ui.noir.ArcadeMap(dots, camera, route, origin, exit, { reveal.value }, { clock.doubleValue }, reduceMotion, accent, captions)
            return@Box
        }
        val exitCells = remember(dots, exit?.code) { exit?.code?.let { dots?.of(it) } ?: IntArray(0) }
        val originCells = remember(dots, origin?.code) { origin?.code?.let { dots?.of(it) } ?: IntArray(0) }
        val flags = com.carbonvpn.app.ui.noir.rememberNoirFlagGrids()
        // On a light page a white stripe would vanish, so there the accent stands in for the flag.
        val exitFlag = remember(exitCells, flags, landColor.luminance() > 0.5f) {
            flags?.takeIf { landColor.luminance() > 0.5f && exit != null }
                ?.let { FlagPaint(exitCells, MapDots.COLS, it.of(exit!!.code), it.cols, it.rows, (exit.x / MapDots.CELL).toInt()) }
        }
        val xp = com.carbonvpn.app.ui.theme.SkinShape.xp
        val atlas = if (xp) org.jetbrains.compose.resources.imageResource(com.carbonvpn.app.shared.resources.Res.drawable.xp_world) else null
        if (atlas != null) Canvas(Modifier.fillMaxSize().graphicsLayer {}.background(Color(0xFF12387E))) {
            val v = camera.view ?: return@Canvas
            for (k in -1..1) {
                val x = camera.left(v) + k * WorldMap.WIDTH * v.scale
                if (x < size.width && x + WorldMap.WIDTH * v.scale > 0f) drawImage(
                    atlas, dstOffset = IntOffset(x.roundToInt(), camera.top(v).roundToInt()),
                    dstSize = IntSize((WorldMap.WIDTH * v.scale).roundToInt() + 1, (WorldMap.HEIGHT * v.scale).roundToInt()), filterQuality = FilterQuality.Medium,
                )
            }
            placed(camera, v) { captions.forEach { (label, layout) -> caption(label.copy(x = camera.near(label.x, v)), layout, v.scale, Color.White) } }
            // The country itself is lifted out of the map, as a chosen zone was.
            fun lift(cells: IntArray, color: Color) = cells.forEach { i ->
                val cell = MapDots.CELL * v.scale
                val x = camera.left(v) + camera.near((i % MapDots.COLS + 0.5f) * MapDots.CELL, v) * v.scale - cell / 2f
                val y = camera.top(v) + (i / MapDots.COLS + MapDots.TOP) * cell
                if (x > -cell && y > -cell && x < size.width && y < size.height) drawRect(color, Offset(x, y), androidx.compose.ui.geometry.Size(cell + 0.7f, cell + 0.7f))
            }
            lift(originCells, Color(0xFFFFF3A0).copy(alpha = 0.30f))
            lift(exitCells, Color.White.copy(alpha = 0.42f * ((reveal.value - 0.72f) / 0.28f).coerceIn(0f, 1f)))
        } else Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }) {
            val v = camera.view ?: return@Canvas
            val d = dots ?: return@Canvas
            // The world beside the world, so there is always a next part.
            for (k in -1..1) {
                val x = camera.left(v) + k * WorldMap.WIDTH * v.scale
                if (x < size.width && x + WorldMap.WIDTH * v.scale > 0f) withTransform({ translate(x, camera.top(v)); scale(v.scale, v.scale, pivot = Offset.Zero) }) { land(d, v, x, camera.top(v), landColor, landStrength) }
            }
            placed(camera, v) {
                captions.forEach { (label, layout) -> caption(label.copy(x = camera.near(label.x, v)), layout, v.scale, landColor) }
                country(originCells, v, camera, lerp(landColor, originColor, 0.8f).copy(alpha = 0.95f), null, null, 0f)
                // The exit's dots light up from its middle outwards when the road arrives.
                country(exitCells, v, camera, accent, exitFlag, exit, ((reveal.value - 0.72f) / 0.28f).coerceIn(0f, 1f))
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val v = camera.view ?: return@Canvas
            val t = clock.doubleValue
            placed(camera, v) {
                if (route != null) {
                    val middle = route.points[MapRoute.STEPS / 2].x
                    withTransform({ translate(camera.near(middle, v) - middle, 0f) }) { road(route, reveal.value, t, if (xp) Color(0xFFFFD84A) else accent, if (xp) Color.White else originColor, v.scale) }
                }
                exit?.let { ring(it.copy(x = camera.near(it.x, v)), accent, if (reveal.value >= 1f && linked) t else null, v.scale) }
                origin?.let { ring(it.copy(x = camera.near(it.x, v)), originColor, null, v.scale) }
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(Modifier.fillMaxSize()) {
                origin?.let { key("from", it.code) { FlagMarker(it, camera, originColor, reduceMotion, 0) } }
                exit?.let { key("to", it.code) { FlagMarker(it, camera, accent, reduceMotion, if (route != null) 1200 else 0) } }
            }
        }
    }
}

internal inline fun DrawScope.placed(camera: MapCamera, v: MapView, crossinline draw: DrawScope.() -> Unit) = withTransform({
    translate(camera.left(v), camera.top(v))
    scale(v.scale, v.scale, pivot = Offset.Zero)
}) { draw() }

/** The land: one picture moved about, or the dots themselves once they are too large for it. */
private fun DrawScope.land(d: MapDots, v: MapView, left: Float, top: Float, color: Color, strength: Float) {
    val cell = MapDots.CELL * v.scale
    val tint = color.copy(alpha = color.alpha * strength)
    if (cell < 26f * density.coerceAtLeast(1f) / 2f) {
        val image = if (cell < 7.5f) d.far else d.near
        val step = if (image === d.far) MapDots.FAR else MapDots.NEAR
        val k = MapDots.CELL / step
        withTransform({
            translate(0f, MapDots.TOP * MapDots.CELL)
            scale(k, k, pivot = Offset.Zero)
        }) {
            drawImage(image, dstSize = IntSize(image.width, image.height), colorFilter = ColorFilter.tint(tint), filterQuality = FilterQuality.Low)
        }
        return
    }
    val x0 = floor(-left / cell).toInt() - 1
    val y0 = floor(-top / cell).toInt() - MapDots.TOP - 1
    for (row in y0..y0 + (size.height / cell).toInt() + 3) for (col in x0..x0 + (size.width / cell).toInt() + 3) {
        if (d.at(col, row) >= 0) drawCircle(tint, MapDots.CELL * MapDots.DOT, Offset((col + 0.5f) * MapDots.CELL, (row + MapDots.TOP + 0.5f) * MapDots.CELL))
    }
}

private fun DrawScope.country(cells: IntArray, v: MapView, camera: MapCamera, color: Color, flag: FlagPaint?, from: MapPoint?, lit: Float) {
    if (cells.isEmpty()) return
    val r = MapDots.CELL * MapDots.DOT * 1.14f
    val left = -camera.left(v) / v.scale - MapDots.CELL
    val top = -camera.top(v) / v.scale - MapDots.CELL
    val right = left + camera.size.width / v.scale + MapDots.CELL * 2
    val bottom = top + camera.size.height / v.scale + MapDots.CELL * 2
    for (i in cells) {
        val own = (i % MapDots.COLS + 0.5f) * MapDots.CELL
        val x = camera.near(own, v)
        val y = (i / MapDots.COLS + MapDots.TOP + 0.5f) * MapDots.CELL
        if (x < left || x > right || y < top || y > bottom) continue
        val a = if (from == null) 1f else (lit * 26f - hypot(own - from.x, y - from.y) / MapDots.CELL * 0.8f).coerceIn(0f, 1f)
        if (a <= 0f) continue
        // Black stripes would be holes in the land.
        val paint = flag?.at(i % MapDots.COLS, i / MapDots.COLS)?.let { lerp(it, Color.White, if (it.luminance() < 0.05f) 0.28f else 0.06f) } ?: color
        drawCircle(paint.copy(alpha = paint.alpha * a), r, Offset(x, y))
    }
}

private fun DrawScope.road(route: MapRoute, reveal: Float, t: Double, accent: Color, start: Color, scale: Float) {
    val last = reveal * MapRoute.STEPS
    val w = 2.2f * density / scale
    for (i in 0 until MapRoute.STEPS) {
        if (i >= last) break
        val a = route.points[i]
        val b = if (i + 1 > last) route.at(reveal) else route.points[i + 1]
        val tone = lerp(start, accent, i / MapRoute.STEPS.toFloat())
        drawLine(tone.copy(alpha = 0.13f), a, b, w * 4f, StrokeCap.Round)
        drawLine(tone.copy(alpha = 0.55f), a, b, w, StrokeCap.Round)
    }
    // Light running along it: at the tip while the road is drawn, then again and again.
    val head = if (reveal < 1f) reveal else ((t / 2.8) % 1.0).toFloat() * 1.25f
    val tail = 0.22f
    for (k in 0 until 14) {
        val f = head - tail * (k + 1) / 14f
        val g = head - tail * k / 14f
        if (g <= 0f || f >= reveal) continue
        val a = (1f - k / 14f)
        drawLine(lerp(accent, Color.White, 0.35f * a).copy(alpha = a * a), route.at(max(0f, f)), route.at(min(reveal, g)), w * (0.8f + 0.9f * a), StrokeCap.Round)
    }
    if (head in 0f..reveal) {
        val at = route.at(head)
        drawCircle(accent.copy(alpha = 0.25f), w * 4f, at)
        drawCircle(lerp(accent, Color.White, 0.5f), w * 1.35f, at)
    }
}

private fun DrawScope.ring(p: MapPoint, color: Color, t: Double?, scale: Float) {
    val at = Offset(p.x, p.y)
    val r = 14f * density / scale
    drawCircle(color.copy(alpha = 0.16f), r * 1.45f, at)
    if (t == null) return
    for (k in 0..1) {
        val f = ((t / 2.8 + 0.2 + k * 0.5) % 1.0).toFloat()
        drawCircle(color.copy(alpha = 0.42f * (1f - f) * (1f - f)), r * (1f + 2.1f * f), at, style = Stroke(1.6f * density / scale))
    }
}

@Composable
private fun FlagMarker(point: MapPoint, camera: MapCamera, ring: Color, still: Boolean, wait: Int) {
    if (point.code.length != 2) return
    val pop = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (still) return@LaunchedEffect
        kotlinx.coroutines.delay(wait.toLong())
        pop.animateTo(1f, spring(0.55f, Spring.StiffnessMediumLow))
    }
    val half = with(LocalDensity.current) { MARKER.toPx() / 2f }
    Box(
        Modifier
            .absoluteOffset {
                val v = camera.view ?: return@absoluteOffset IntOffset(-9999, 0)
                IntOffset((camera.left(v) + camera.near(point.x, v) * v.scale - half).roundToInt(), (camera.top(v) + point.y * v.scale - half).roundToInt())
            }
            .graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f) }
            .size(MARKER)
            .clip(CircleShape)
            .background(ring)
            .border(2.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        FlagBadge(point.code, size = MARKER - 4.dp, modifier = Modifier.clip(CircleShape))
    }
}

internal fun DrawScope.caption(label: MapLabel, layout: TextLayoutResult, scale: Float, color: Color) {
    val w = layout.size.width.toFloat()
    val h = layout.size.height.toFloat()
    if (w <= 0f || h <= 0f) return

    val k = label.span / w
    // Fades in as it grows large enough to read.
    val seen = ((h * k * scale - MIN_CAPTION_PX) / 6f).coerceIn(0f, 1f)
    if (seen <= 0f) return

    withTransform({
        translate(label.x, label.y)
        scale(k, k, pivot = Offset.Zero)
    }) {
        drawText(textLayoutResult = layout, color = color.copy(alpha = 0.55f * seen), topLeft = Offset(-w / 2f, -h / 2f))
    }
}

internal fun wholeWorldScale(size: Size): Float =
    if (size.width <= 0f || size.height <= 0f) 1f
    else min(size.width / WorldMap.WIDTH, size.height / WorldMap.HEIGHT)

private fun clamp(v: MapView, size: Size): MapView {
    if (size.width <= 0f || size.height <= 0f) return v
    val halfH = size.height / 2f / v.scale
    val x = v.x.mod(WorldMap.WIDTH)
    val y = if (halfH * 2f >= WorldMap.HEIGHT) WorldMap.HEIGHT / 2f else v.y.coerceIn(halfH, WorldMap.HEIGHT - halfH)
    return MapView(x, y, v.scale)
}

private fun framing(size: Size, focus: List<MapPoint>): MapView {
    val w = WorldMap.WIDTH
    val h = WorldMap.HEIGHT
    val whole = wholeWorldScale(size)
    if (focus.isEmpty()) return clamp(MapView(w / 2f, h * 0.42f, whole * 1.02f), size)
    val cx = (focus.minOf { it.x } + focus.maxOf { it.x }) / 2f
    val cy = (focus.minOf { it.y } + focus.maxOf { it.y }) / 2f
    if (focus.size < 2) return clamp(MapView(cx, cy, whole * 3.2f), size)
    val spanX = (focus.maxOf { it.x } - focus.minOf { it.x }) * 1.55f + w * 0.05f
    // The road bows above the two places, and the names sit under them.
    val spanY = (focus.maxOf { it.y } - focus.minOf { it.y }) * 2.1f + h * 0.13f
    val scale = min(size.width / spanX, size.height / spanY).coerceIn(whole * 1.02f, whole * 5f)
    return clamp(MapView(cx, cy - (focus.maxOf { it.x } - focus.minOf { it.x }) * 0.05f, scale), size)
}
