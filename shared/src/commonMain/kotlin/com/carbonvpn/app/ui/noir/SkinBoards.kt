package com.carbonvpn.app.ui.noir

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Seconds since the name changed, up to [length]; far past the end while nothing moves. */
@Composable
internal fun rememberReveal(label: String, replay: Int, length: Float): State<Float> {
    val motion = Noir.motion
    val time = remember { Animatable(1_000f) }
    var seen by remember { mutableStateOf(label to replay) }
    LaunchedEffect(label, replay) {
        if (seen == label to replay) return@LaunchedEffect
        seen = label to replay
        if (motion.reduced) return@LaunchedEffect
        time.snapTo(0f)
        time.animateTo(length, tween(motion.ms((length * 1000).toInt()), easing = LinearEasing))
        time.snapTo(1_000f)
    }
    return time.asState()
}

// ───────────────────────────── 8-bit ─────────────────────────────

private const val BLOCK = 14

/** The city on rows of blocks, as in a platform game: each one is hit from below, hops, and gives a coin. */
@Composable
internal fun ArcadeBoard(text: String, replay: Int, modifier: Modifier) {
    val c = Noir.colors
    val density = LocalDensity.current
    val rows = remember(text) { NoirBoardText.lines(text, 11) }
    val count = rows.sumOf { it.length }
    val lit = text != NoirBoardText.OFFLINE && text != NoirBoardText.CONNECTING
    val busy = text == NoirBoardText.CONNECTING && !Noir.motion.reduced
    val time = rememberReveal(text, replay, count * 0.07f + 0.7f)
    val walk: State<Float> = if (busy) rememberInfiniteTransition(label = "blocks").animateFloat(0f, 1f, infiniteRepeatable(tween(1_500, easing = LinearEasing)), label = "walk")
        else remember { mutableFloatStateOf(-1f) }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // A space between words is half a block; a row that is short is not blown up, and one that is long hardly shrinks.
        val wide = rows.maxOf { r -> r.sumOf { if (it == ' ') 0.5 else 1.0 } }.toFloat()
        val most = if (rows.size == 1) 36.dp else 32.dp
        val u = with(density) { min(most.toPx(), maxWidth.toPx() / wide) / BLOCK }
        val style = NoirType.wide(with(density) { (u * BLOCK * 0.66f).toSp() })
        val letters = remember(rows, u, style) { rows.map { r -> r.map { measurer.measure(it.toString(), style) } } }
        val asked = remember(u, style) { measurer.measure("?", style) }
        val body = if (lit) c.accent else c.raised3
        val ink = if (lit) ArcadePalette.night else c.text2
        Canvas(Modifier.fillMaxWidth().height(if (rows.size == 1) 60.dp else 84.dp)) {
            val side = u * BLOCK
            var i = 0
            rows.forEachIndexed { r, line ->
                val long = line.sumOf { if (it == ' ') 0.5 else 1.0 }.toFloat()
                var x = ((size.width - side * long) / 2f).roundToInt().toFloat()
                val floorY = size.height - u - (rows.size - r) * (side + u) + u
                line.forEachIndexed { k, ch ->
                    if (ch == ' ') { x += side / 2f; return@forEachIndexed }
                    val at = (time.value - i * 0.07f) / 0.28f
                    val hop = when {
                        at in 0f..1f -> sin(at * PI.toFloat()) * 5f
                        walk.value >= 0f -> sin(((walk.value * (count + 4) - i) / 2f).coerceIn(0f, 1f) * PI.toFloat()) * 4f
                        else -> 0f
                    }
                    val y = floorY - hop.roundToInt() * u
                    if (lit && at in 0.35f..1.9f) coin(x + side / 2f, y - ((at - 0.35f) * 9f).roundToInt() * u, u, ((at * 9).toInt()) % 3)
                    block(x, y, u, body)
                    val shown: TextLayoutResult = if (at < 0.5f) asked else letters[r][k]
                    drawText(shown, ink, Offset(x + (side - shown.size.width) / 2f, y + (side - shown.size.height) / 2f))
                    x += side
                    i++
                }
            }
        }
    }
}

private fun DrawScope.block(x: Float, y: Float, u: Float, body: Color) {
    fun px(cx: Int, cy: Int, w: Int, h: Int, color: Color) = drawRect(color, Offset(x + cx * u, y + cy * u), Size(w * u, h * u))
    val last = BLOCK - 1
    val edge = lerp(body, Color(0xFF12081C), 0.72f)
    val dark = lerp(body, ArcadePalette.brick, 0.55f).let { lerp(it, Color.Black, 0.12f) }
    px(1, 0, last - 1, BLOCK, edge)
    px(0, 1, BLOCK, last - 1, edge)
    px(1, 1, last - 1, last - 1, body)
    px(1, 1, last - 2, 1, lerp(body, Color.White, 0.6f))
    px(1, 1, 1, last - 2, lerp(body, Color.White, 0.6f))
    px(2, last - 1, last - 2, 1, dark)
    px(last - 1, 2, 1, last - 2, dark)
    for (cx in intArrayOf(2, last - 2)) for (cy in intArrayOf(2, last - 2)) px(cx, cy, 1, 1, edge)
}

private fun DrawScope.coin(cx: Float, bottom: Float, u: Float, turn: Int) {
    val half = 2 - turn
    drawRect(Color(0xFF7A3B00), Offset(cx - (half + 1) * u, bottom - 6 * u), Size((half * 2 + 2) * u, 6 * u))
    drawRect(ArcadePalette.yellow, Offset(cx - (half + 0.5f) * u, bottom - 5.5f * u), Size((half * 2 + 1) * u, 5 * u))
    if (half > 0) drawRect(ArcadePalette.cream, Offset(cx - half * u, bottom - 5 * u), Size(u, 3 * u))
}

// ───────────────────────────── ASCII ─────────────────────────────

private const val ROWS = 7
private const val ADVANCE = 6
private const val Noise = ".:-=+*#%@"

/** Five by seven, one row in two hex digits. */
private val Banner: Map<Char, IntArray> = (
    "A0E11111F111111 B1E11111E11111E C0E11101010110E D1E11111111111E E1F10101E10101F F1F10101E101010 G0E11101711110F " +
        "H1111111F111111 I0E04040404040E J0702020202120C K11121418141211 L1010101010101F M111B1515111111 N11191513111111 " +
        "O0E11111111110E P1E11111E101010 Q0E11111115120D R1E11111E141211 S0F10100E01011E T1F040404040404 U1111111111110E " +
        "V11111111110A04 W1111111515150A X11110A040A1111 Y11110A04040404 Z1F01020408101F 00E11131519110E 1040C040404040E " +
        "20E11010608101F 31E01010E01011E 402060A121F0202 51F101E0101110E 60608101E11110E 71F010204080808 80E11110E11110E " +
        "90E11110F01020C -0000001F000000"
    ).split(' ').associate { g -> g[0] to IntArray(ROWS) { g.substring(1 + it * 2, 3 + it * 2).toInt(16) } }

/** The answer to a command: the city as a banner, every letter built out of itself. */
@Composable
internal fun AsciiBoard(text: String, tone: Color, replay: Int, modifier: Modifier) {
    val c = Noir.colors
    val density = LocalDensity.current
    val rows = remember(text) { NoirBoardText.lines(text, 11) }
    val label = rows.joinToString("")
    // A space is half a letter wide, or two words would look like two names.
    fun wide(line: String) = line.sumOf { if (it == ' ') 3 else ADVANCE }
    val columns = rows.maxOf { wide(it) } - 1
    val time = rememberReveal(label, replay, columns * 0.012f + 0.35f)
    val still = Noir.motion.reduced
    val blink: State<Float> = if (still) remember { mutableFloatStateOf(0f) }
        else androidx.compose.runtime.produceState(0f) { while (true) { kotlinx.coroutines.delay(530); value = 1f - value } }
    val asking = text != NoirBoardText.OFFLINE && text != NoirBoardText.CONNECTING
    val measurer = rememberTextMeasurer(cacheSize = 0)
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (asking) "$ carbon --where" else "$ carbon --status", style = NoirType.body(12.sp), color = c.text2, maxLines = 1)
            Spacer(Modifier.size(7.dp, 13.dp).drawBehind { if (blink.value < 0.5f) drawRect(c.accent) })
        }
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cw = with(density) { min(6.6.dp.toPx(), maxWidth.toPx() / columns) }
            val ch = cw * 1.42f
            val style = NoirType.body(with(density) { (ch * 1.12f).toSp() }).copy(fontWeight = FontWeight.SemiBold)
            val glyphs = remember(label, style) { (label + Noise).toSet().filter { it != ' ' }.associateWith { measurer.measure(it.toString(), style) } }
            Canvas(Modifier.fillMaxWidth().height(66.dp * rows.size)) {
                rows.forEachIndexed { r, line ->
                val top = size.height / rows.size * r + (size.height / rows.size - ch * ROWS) / 2f
                val now = time.value
                var from = 0
                line.forEach { letter ->
                    val start = from
                    from += if (letter == ' ') 3 else ADVANCE
                    val art = Banner[letter] ?: return@forEach
                    for (col in 0 until ADVANCE - 1) {
                        val at = start + col
                        val age = now - at * 0.012f
                        if (age < 0f) continue
                        for (row in 0 until ROWS) {
                            if (art[row] shr (4 - col) and 1 == 0) continue
                            val raw = age < 0.3f
                            val glyph = glyphs[if (raw) Noise[(at * 7 + row * 5 + (now * 22).toInt()) % Noise.length] else letter] ?: continue
                            val color = if (raw) c.accent else lerp(tone, c.ground, row * 0.05f)
                            drawText(glyph, color, Offset(at * cw + (cw - glyph.size.width) / 2f, top + row * ch + (ch - glyph.size.height) / 2f))
                        }
                    }
                }
                }
            }
        }
    }
}
