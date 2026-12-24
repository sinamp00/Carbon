package com.carbonvpn.app.ui.settings

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.carbonvpn.app.domain.model.AppDesign
import com.carbonvpn.app.ui.noir.ArcadePalette
import com.carbonvpn.app.ui.noir.XpHeart
import com.carbonvpn.app.ui.theme.LocalAppDesign
import com.carbonvpn.app.ui.theme.geistMonoFamily
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private const val COLS = 25
private const val ROWS = 15
private const val TAU = (2 * PI).toFloat()
private val HEART = listOf(
    "..###...###..",
    ".#####.#####.",
    "#############",
    "#############",
    "#############",
    ".###########.",
    "..#########..",
    "...#######...",
    "....#####....",
    ".....###.....",
    "......#......",
)
private val Rose = Color(0xFFFF6F9F)

/** The heart of the support page, drawn the way the chosen design draws everything else. */
@Composable
internal fun SupportHero(look: AiLook, still: Boolean, modifier: Modifier) {
    val beat: State<Float> = if (still) remember { mutableFloatStateOf(0.1f) }
        else rememberInfiniteTransition(label = "heart").animateFloat(0f, 1f, infiniteRepeatable(tween(2_400, easing = LinearEasing)), label = "beat")
    when (LocalAppDesign.current) {
        AppDesign.Noir -> DotHeart(look.text, beat, still, modifier)
        AppDesign.Arcade -> PixelHeart(beat, still, modifier)
        AppDesign.Xp -> XpHeart(beat, modifier)
        AppDesign.Ascii -> AsciiHeart(look.accent, beat, modifier)
        AppDesign.Glass -> GlassHeart(beat, modifier)
        AppDesign.Bento -> RingHeart(look.onAccent, beat, modifier)
        AppDesign.Pixel -> ShapeHeart(beat, modifier)
        AppDesign.Old -> Canvas(modifier.height(120.dp)) {
            val s = size.height * 0.42f * thump(beat.value)
            drawPath(heart(center, s), look.accent)
        }
    }
}

/** Two quick beats and a rest, about 1. */
private fun thump(t: Float): Float {
    fun kick(at: Float) = (t - at).let { if (it < 0f) 0f else exp(-it * 14f) * sin(min(it * 14f, PI.toFloat())) }
    return 1f + 0.26f * kick(0.04f) + 0.16f * kick(0.22f)
}

/** A heart about [c], [r] from its middle to its side. */
private fun heart(c: Offset, r: Float): Path = Path().apply {
    fun x(v: Float) = c.x + v * r
    fun y(v: Float) = c.y + v * r
    moveTo(x(0f), y(0.92f))
    cubicTo(x(-0.30f), y(0.66f), x(-1f), y(0.24f), x(-1f), y(-0.30f))
    cubicTo(x(-1f), y(-0.66f), x(-0.74f), y(-0.88f), x(-0.48f), y(-0.88f))
    cubicTo(x(-0.26f), y(-0.88f), x(-0.08f), y(-0.76f), x(0f), y(-0.54f))
    cubicTo(x(0.08f), y(-0.76f), x(0.26f), y(-0.88f), x(0.48f), y(-0.88f))
    cubicTo(x(0.74f), y(-0.88f), x(1f), y(-0.66f), x(1f), y(-0.30f))
    cubicTo(x(1f), y(0.24f), x(0.30f), y(0.66f), x(0f), y(0.92f))
    close()
}

/** Noir: a heart in the home screen's dots, with a beat that runs outwards from its middle. */
@Composable
private fun DotHeart(dot: Color, beat: State<Float>, still: Boolean, modifier: Modifier) {
    Canvas(modifier.height(190.dp)) {
        val step = min(size.width / COLS, size.height / ROWS)
        val left = (size.width - step * COLS) / 2f
        for (row in 0 until ROWS) for (col in 0 until COLS) {
            val inside = HEART.getOrNull(row - (ROWS - HEART.size) / 2)?.getOrNull(col - (COLS - HEART[0].length) / 2) == '#'
            val center = Offset(left + (col + 0.5f) * step, (row + 0.5f) * step)
            if (!inside) { drawCircle(dot.copy(alpha = 0.09f), step * 0.30f, center); continue }
            val wave = if (still) 0.6f else (sin((beat.value * 2 - hypot(col - (COLS - 1) / 2f, row - (ROWS - 1) / 2f) / 8f) * PI.toFloat()) + 1f) / 2f
            drawCircle(Rose.copy(alpha = 0.45f + 0.55f * wave), step * (0.31f + 0.09f * wave), center)
        }
    }
}

/** 8-bit: an extra life over a brick floor, with coins jumping on both sides. */
@Composable
private fun PixelHeart(beat: State<Float>, still: Boolean, modifier: Modifier) {
    Canvas(modifier.height(180.dp).clip(androidx.compose.ui.graphics.RectangleShape)) {
        val u = floor(size.height / 25f).coerceAtLeast(1f)
        val ox = floor(size.width / 2f - 6.5f * u)
        val up = if (!still && (beat.value * 4).toInt() % 2 == 0) 1 else 0
        fun px(x: Float, y: Float, w: Float, h: Float, c: Color) = drawRect(c, Offset(x, y), Size(w * u, h * u))
        val floorY = 21 * u
        var x = 0f
        while (x < size.width) {
            px(x, floorY, 8f, 4f, Color(0xFF5A1F2A))
            px(x, floorY, 7f, 1.6f, ArcadePalette.brick); px(x, floorY, 7f, 0.5f, ArcadePalette.peach)
            px(x - 4 * u, floorY + 2 * u, 7f, 1.6f, ArcadePalette.brick)
            x += 8 * u
        }
        val oy = (6 - up) * u
        fun full(i: Int, j: Int) = HEART.getOrNull(j)?.getOrNull(i) == '#'
        for (j in -1..HEART.size) for (i in -1..13) {
            val at = Offset(ox + i * u, oy + j * u)
            when {
                full(i, j) -> px(at.x, at.y, 1.05f, 1.05f, when {
                    (i == 2 && j in 2..3) || (i == 3 && j == 1) || (i == 2 && j == 1) -> ArcadePalette.cream
                    !full(i + 1, j) || !full(i, j + 1) -> Color(0xFFB0003A)
                    i <= 5 && j <= 2 -> ArcadePalette.pink
                    else -> ArcadePalette.red
                })
                full(i - 1, j) || full(i + 1, j) || full(i, j - 1) || full(i, j + 1) -> px(at.x, at.y, 1.05f, 1.05f, Color(0xFF1A0A18))
            }
        }
        // A shadow on the bricks, smaller while the heart is up.
        px(ox + (3 + up) * u, floorY - u, 7f - 2 * up, 0.6f, Color(0x66000000))
        for (side in 0..3) {
            val phase = if (still) 0.5f else (beat.value * 2 + side * 0.25f) % 1f
            val cx = size.width / 2f + (if (side % 2 == 0) -1 else 1) * (11 + side / 2 * 6) * u
            val cy = floorY - (5 + floor(sin(phase * PI.toFloat()) * 9f)) * u
            val half = intArrayOf(2, 1, 0, 1)[((beat.value * 16).toInt() + side) % 4]
            px(cx - (half + 1) * u, cy - 2 * u, half * 2 + 2f, 5f, Color(0xFF7A3B00))
            px(cx - (half + 0.5f) * u, cy - 1.5f * u, half * 2 + 1f, 4f, ArcadePalette.yellow)
            if (half > 0) px(cx - half * u, cy - u, 1f, 2f, ArcadePalette.cream)
        }
    }
}

/** ASCII: the heart as a terminal would print it, in a few frames laid out once. */
@Composable
private fun AsciiHeart(tone: Color, beat: State<Float>, modifier: Modifier) {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val mono = geistMonoFamily()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.height(190.dp)) {
        val line = with(density) { 190.dp.toPx() } / 17f
        val style = with(density) { TextStyle(fontFamily = mono, fontWeight = FontWeight.Medium, fontSize = (line * 0.92f).toSp(), lineHeight = line.toSp(), textDirection = TextDirection.Ltr) }
        val frames = remember(style) {
            List(12) { f ->
                val r = 0.86f * thump(f / 12f)
                val text = (0 until 17).joinToString("\n") { row ->
                    (0 until 41).joinToString("") { col ->
                        val x = (col - 20) * 0.56f / 8.5f / r * 1.12f
                        val y = -(row - 8.6f) / 8.5f / r * 1.18f + 0.12f
                        val q = x * x + y * y - 1f
                        val v = q * q * q - x * x * y * y * y
                        if (v > 0f) (if ((col * 13 + row * 31) % 29 == 0) "." else " ")
                        else "-=+*#%@"[((-q).coerceIn(0f, 0.99f) * 7).toInt()].toString()
                    }
                }
                measurer.measure(text, style, constraints = Constraints(maxWidth = Constraints.Infinity), layoutDirection = LayoutDirection.Ltr)
            }
        }
        Canvas(Modifier.fillMaxWidth().height(190.dp)) {
            val laid = frames[(beat.value * 12).toInt().coerceIn(0, 11)]
            drawText(laid, Brush.verticalGradient(listOf(lerp(tone, Color.White, 0.35f), tone.copy(alpha = 0.55f))), Offset((size.width - laid.size.width) / 2f, 0f))
        }
    }
}

/** Liquid Glass: a drop of rose glass that takes the light on its upper left. */
@Composable
private fun GlassHeart(beat: State<Float>, modifier: Modifier) {
    Canvas(modifier.height(190.dp)) {
        val r = size.height * 0.40f * (1f + (thump(beat.value) - 1f) * 0.6f)
        val c = Offset(size.width / 2f, size.height / 2f + sin(beat.value * TAU) * 3.dp.toPx())
        drawCircle(Brush.radialGradient(listOf(Color(0x66FF4F8B), Color.Transparent), c + Offset(-r * 0.5f, r * 0.1f), r * 1.9f), r * 1.9f, c + Offset(-r * 0.5f, r * 0.1f))
        drawCircle(Brush.radialGradient(listOf(Color(0x553D8BFF), Color.Transparent), c + Offset(r * 0.8f, r * 0.2f), r * 1.5f), r * 1.5f, c + Offset(r * 0.8f, r * 0.2f))
        val shape = heart(c, r)
        drawPath(shape, Brush.linearGradient(listOf(Color(0xF2FF9CC0), Color(0xE6FF3D7F), Color(0xE6B0207A)), c + Offset(-r, -r), c + Offset(r * 0.8f, r)))
        clipPath(shape) {
            drawCircle(Brush.radialGradient(listOf(Color(0x99FFC46B), Color.Transparent), c + Offset(r * 0.45f, r * 0.45f), r * 0.8f), r * 0.8f, c + Offset(r * 0.45f, r * 0.45f), blendMode = BlendMode.Plus)
            drawOval(Brush.verticalGradient(listOf(Color(0xCCFFFFFF), Color(0x00FFFFFF)), c.y - r * 0.84f, c.y - r * 0.12f), Offset(c.x - r * 0.88f, c.y - r * 0.82f), Size(r * 0.80f, r * 0.72f))
            drawOval(Brush.verticalGradient(listOf(Color(0x77FFFFFF), Color(0x00FFFFFF)), c.y - r * 0.84f, c.y - r * 0.3f), Offset(c.x + r * 0.16f, c.y - r * 0.82f), Size(r * 0.64f, r * 0.54f))
            drawPath(shape, Brush.linearGradient(listOf(Color(0x99FFFFFF), Color(0x11FFFFFF), Color(0x66FFFFFF)), c + Offset(-r, -r), c + Offset(r, r)), style = Stroke(r * 0.12f))
        }
        drawPath(shape, Brush.linearGradient(listOf(Color.White, Color(0x33FFFFFF), Color(0xB3FFFFFF)), c + Offset(-r, -r), c + Offset(r, r)), style = Stroke(1.2.dp.toPx()))
    }
}

/** Bento: one flat heart sending out rings of itself across its tile. */
@Composable
private fun RingHeart(ink: Color, beat: State<Float>, modifier: Modifier) {
    Canvas(modifier.height(170.dp).clip(androidx.compose.ui.graphics.RectangleShape)) {
        val r = size.height * 0.30f
        for (k in 0..3) {
            val t = (k + beat.value) / 4f
            drawPath(heart(center, r * (1f + t * 1.9f)), ink.copy(alpha = 0.34f * (1f - t)), style = Stroke(2.5.dp.toPx()))
        }
        drawPath(heart(center, r * thump(beat.value)), ink)
    }
}

/** Pixel: Material's own soft shapes. Each turns by one of its own steps a beat, so it never seems to jump back. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ShapeHeart(beat: State<Float>, modifier: Modifier) {
    val m = MaterialTheme.colorScheme
    Box(modifier.height(190.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(180.dp).graphicsLayer { rotationZ = beat.value * 30f }.clip(MaterialShapes.Cookie12Sided.toShape()).background(m.primaryContainer))
        Box(Modifier.align(Alignment.TopStart).size(46.dp).graphicsLayer { rotationZ = -beat.value * 90f }.clip(MaterialShapes.Cookie4Sided.toShape()).background(m.tertiaryContainer))
        Box(Modifier.align(Alignment.BottomEnd).size(38.dp).graphicsLayer { rotationZ = beat.value * 90f }.clip(MaterialShapes.Clover4Leaf.toShape()).background(m.secondaryContainer))
        Canvas(Modifier.size(104.dp)) { drawPath(heart(center, size.minDimension * 0.44f * thump(beat.value)), m.primary) }
    }
}
