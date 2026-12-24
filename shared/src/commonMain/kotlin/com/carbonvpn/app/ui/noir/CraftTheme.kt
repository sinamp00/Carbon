package com.carbonvpn.app.ui.noir

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ArtCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.domain.model.ArcadeWorld
import com.carbonvpn.app.domain.model.NoirAccent
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.app_name
import com.carbonvpn.app.ui.theme.PixelMode
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** The pixel-art design's other world: everything is a block, buttons are stone, and pages lie on earth. */
object CraftPalette {
    val grass = Color(0xFF6CC349)

    val accents: Map<NoirAccent, Color> = linkedMapOf(
        NoirAccent.Chalk to grass, NoirAccent.Ice to Color(0xFF4AEDD9), NoirAccent.Gold to Color(0xFFFCDB4A),
        NoirAccent.Rose to Color(0xFFFF6A5A), NoirAccent.Violet to Color(0xFFC28BFF), NoirAccent.Ember to Color(0xFFFF9A3C),
    )

    fun of(accent: Color) = NoirColors(
        ground = Color(0xFF1F1610), raised = Color(0xFF38332F), raised2 = Color(0xFF4A4541), raised3 = Color(0xFF625C57),
        line = Color(0xFF1C1815), line2 = Color(0xFF14100D),
        text = Color.White, text2 = Color(0xFFD2CCC4), text3 = Color(0xFFA39C93),
        accent = accent, onAccent = Color(0xFF132408).takeIf { accent == grass } ?: NoirPalette.onColor(accent),
        chalk = Color(0xFF6F6F6F), onChalk = Color.White,
        amber = Color(0xFFFFB03A), idle = Color(0xFFA39C93), good = Color(0xFF7FE04F), warn = Color(0xFFFFB03A), bad = Color(0xFFFF6A5A),
        sheet = Color(0xFF2B2521), menu = Color(0xFF4A4541), scrim = Color.Black.copy(alpha = 0.66f),
    )
}

/** Dark earth, sixteen by sixteen, over and over. */
internal object CraftGround {
    private val shades = listOf(Color(0xFF2A1D14), Color(0xFF241911), Color(0xFF32241A), Color(0xFF1E150E), Color(0xFF2E2622))

    fun Modifier.dirt(): Modifier = drawWithCache {
        val u = max(2, 3.5.dp.toPx().roundToInt())
        val tile = ImageBitmap(16 * u, 16 * u)
        val canvas = ArtCanvas(tile)
        val paint = Paint().apply { isAntiAlias = false }
        for (y in 0 until 16) for (x in 0 until 16) {
            // Clumps of two or three, as earth has, not stripes.
            val h = (hash(x / 2 + 40, y / 2 + 9) % 12 + hash(x + 3, y + 71) % 12)
            paint.color = shades[if (h < 7) 3 else if (h < 11) 1 else if (h < 15) 0 else if (h < 19) 2 else 4]
            canvas.drawRect(Rect((x * u).toFloat(), (y * u).toFloat(), ((x + 1) * u).toFloat(), ((y + 1) * u).toFloat()), paint)
        }
        val brush = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
        onDrawBehind {
            drawRect(brush)
        }
    }
}

/** What lies under Home in the designs that have more than a colour there. */
internal fun Modifier.skinPage(): Modifier = when {
    PixelMode.craft -> with(CraftGround) { dirt() }
    else -> this
}

/** Whether a bare row needs a panel of its own to be read over the page. */
internal val skinHasField: Boolean get() = PixelMode.craft || com.carbonvpn.app.ui.theme.SkinShape.xp

@Composable
internal fun Modifier.skinField(): Modifier {
    val c = Noir.colors
    return if (com.carbonvpn.app.ui.theme.SkinShape.xp) xpField() else if (PixelMode.craft) drawBehind { slab(c.raised, sunk = true) } else this
}

/** A panel with the light on its upper left, or pressed into the wall. */
internal fun DrawScope.slab(color: Color, sunk: Boolean = false, at: Offset = Offset.Zero, of: Size = size) {
    val u = PixelMode.unit
    val light = Color.White.copy(alpha = if (sunk) 0.16f else 0.34f)
    val dark = Color.Black.copy(alpha = 0.42f)
    drawRect(Color(0xFF0B0907), at, of)
    val a = Offset(at.x + u, at.y + u); val s = Size(of.width - 2 * u, of.height - 2 * u)
    drawRect(color, a, s)
    val tl = if (sunk) dark else light; val br = if (sunk) light else dark
    drawRect(tl, a, Size(s.width, u)); drawRect(tl, a, Size(u, s.height))
    drawRect(br, Offset(a.x, a.y + s.height - u * if (sunk) 1f else 1.6f), Size(s.width, u * if (sunk) 1f else 1.6f)); drawRect(br, Offset(a.x + s.width - u, a.y), Size(u, s.height))
}

/** A stone face over whatever colour the button has: grain, and an edge that catches the light. */
internal fun Modifier.craftFace(): Modifier = drawWithCache {
    val u = PixelMode.unit
    // One tile of stone, laid over and over: thousands of little squares would be drawn again with every second.
    val step = max(1, (u * 1.5f).roundToInt()); val n = 42
    val tile = ImageBitmap(n * step, n * step); val art = ArtCanvas(tile); val paint = Paint().apply { isAntiAlias = false }
    for (y in 0 until n) for (x in 0 until n) {
        val h = hash(x / 3, y * 7 + x / 7) % 11
        if (h >= 3) continue
        paint.color = if (h == 0) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.10f)
        art.drawRect(Rect((x * step).toFloat(), (y * step).toFloat(), ((x + 1) * step).toFloat(), ((y + 1) * step).toFloat()), paint)
    }
    val grain = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    onDrawBehind {
    drawRect(grain)
    // The button's own colour shows through: only the edge is laid on it.
    drawRect(Color.White.copy(alpha = 0.36f), Offset(u, u), Size(size.width - 2 * u, u)); drawRect(Color.White.copy(alpha = 0.36f), Offset(u, u), Size(u, size.height - 2 * u))
    drawRect(Color.Black.copy(alpha = 0.34f), Offset(u, size.height - 2.6f * u), Size(size.width - 2 * u, 1.6f * u)); drawRect(Color.Black.copy(alpha = 0.34f), Offset(size.width - 2 * u, u), Size(u, size.height - 2 * u))
    val rim = Color(0xFF0B0907)
    drawRect(rim, size = Size(size.width, u)); drawRect(rim, Offset(0f, size.height - u), Size(size.width, u)); drawRect(rim, size = Size(u, size.height)); drawRect(rim, Offset(size.width - u, 0f), Size(u, size.height))
    }
}

/** The dock as a belt of slots; the chosen one stands in a white frame. */
internal fun DrawScope.hotbar(count: Int, left: Float, width: Float, alpha: Float) {
    val slot = size.width / count
    for (i in 0 until count) slab(Color(0xFF4A4541), sunk = true, at = Offset(i * slot, 0f), of = Size(slot, size.height))
    val u = PixelMode.unit
    val o = u
    fun frame(inset: Float, thick: Float, color: Color) {
        val x = left - o + inset; val y = -o + inset; val w = width + 2 * o - 2 * inset; val h = size.height + 2 * o - 2 * inset
        drawRect(color, Offset(x, y), Size(w, thick)); drawRect(color, Offset(x, y + h - thick), Size(w, thick))
        drawRect(color, Offset(x, y), Size(thick, h)); drawRect(color, Offset(x + w - thick, y), Size(thick, h))
    }
    drawRect(Color.White.copy(alpha = 0.10f * alpha), Offset(left, 0f), Size(width, size.height))
    frame(0f, 3 * u, Color(0xFF14100D).copy(alpha = alpha))
    frame(u * 0.6f, 1.8f * u, Color(0xFFF2F2F2).copy(alpha = alpha))
}

/** The name in stone, and a yellow word that will not sit still. */
@Composable
internal fun CraftHeader(onTitle: () -> Unit, modifier: Modifier) {
    val still = Noir.motion.reduced
    val beat: State<Float> = if (still) remember { mutableFloatStateOf(0f) }
        else androidx.compose.runtime.produceState(0f) {
            // A dozen steps a second, as in the game; a smooth pulse would keep the phone drawing all the time.
            var k = 0
            while (true) { kotlinx.coroutines.delay(85); k++; value = 0.5f - 0.5f * kotlin.math.cos(k * PI.toFloat() / 6f) }
        }
    val hard = PixelMode.unit * 1.6f
    val splash = remember { (com.carbonvpn.app.platform.currentTimeMillis() / 60_000L % 6).toInt() }
    val words = if (Noir.latin) listOf("Unblocked!", "Now with blocks!", "Mind the wall!", "100% tunnel!", "Dig straight on!", "Also try 8-bit!")
        else listOf("بدون دیوار!", "همه‌اش بلوک!", "مستقیم بکن!", "صددرصد تونل!", "سلام دنیا!", "الماس پیدا شد!")
    Row(modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        NoirFitTitle(
            stringResource(Res.string.app_name),
            NoirType.hero(40.sp).copy(fontFamily = Noir.fonts.wide, fontWeight = FontWeight.Bold, letterSpacing = 0.sp, shadow = Shadow(Color(0xFF0B0907), Offset(hard, hard), 0.1f)),
            Color(0xFFE6E6E6),
            Modifier.padding(start = 4.dp).clickable(interactionSource = null, indication = null, onClick = onTitle).weight(1f, fill = false),
        )
        Text(
            words[splash],
            style = NoirType.label(13.sp, FontWeight.Bold).copy(shadow = Shadow(Color(0xFF3F3F00), Offset(hard * 0.6f, hard * 0.6f), 0.1f)),
            color = Color(0xFFFFFF3C),
            maxLines = 1,
            modifier = Modifier.padding(start = 10.dp).graphicsLayer { rotationZ = -9f; val s = 1f + 0.07f * beat.value; scaleX = s; scaleY = s },
        )
    }
}

/** The city carved in a hanging board of planks. */
@Composable
internal fun CraftBoard(text: String, replay: Int, modifier: Modifier) {
    val density = LocalDensity.current
    val lines = remember(text) { NoirBoardText.lines(text, 13) }
    val lit = text != NoirBoardText.OFFLINE && text != NoirBoardText.CONNECTING
    val time = rememberReveal(text, replay, 0.9f)
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val most = if (lines.size == 1) 31.sp else 23.sp
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val width = with(density) { maxWidth.toPx() }
        val style = NoirType.wide(most).copy(letterSpacing = 0.sp)
        val laid = remember(lines, style, width) {
            val room = width - with(density) { 44.dp.toPx() }
            val wide = lines.maxOf { measurer.measure(it, style).size.width }
            val fitted = if (wide > room) style.copy(fontSize = style.fontSize * (room / wide)) else style
            lines.map { measurer.measure(it, fitted) }
        }
        Canvas(Modifier.fillMaxWidth().height(if (lines.size == 1) 62.dp else 78.dp)) {
            val u = PixelMode.unit
            val chain = 5 * u
            val board = Size(max(laid.maxOf { it.size.width } + 16 * u, 90 * u).coerceAtMost(size.width), size.height - chain)
            val sway = if (time.value < 1f) (sin(time.value * 5 * PI.toFloat()) * (1f - time.value) * 3f).roundToInt() * u else 0f
            val left = ((size.width - board.width) / 2f / u).roundToInt() * u + sway
            for (x in floatArrayOf(left + 9 * u, left + board.width - 11 * u)) for (k in 0..4) drawRect(if (k % 2 == 0) Color(0xFF9A9A9A) else Color(0xFF4A4A4A), Offset(x + (if (k % 2 == 0) 0f else 0.5f * u), k * u), Size(if (k % 2 == 0) 2 * u else u, u))
            val wood = if (lit) listOf(Color(0xFF8F6B3A), Color(0xFF876435), Color(0xFF7F5D30)) else listOf(Color(0xFF63543E), Color(0xFF5D4F3A), Color(0xFF574A36))
            drawRect(Color(0xFF2C1F10), Offset(left, chain), board)
            val planks = 3
            val each = (board.height - 2 * u) / planks
            for (p in 0 until planks) {
                val y = chain + u + p * each
                drawRect(wood[p % 3], Offset(left + u, y), Size(board.width - 2 * u, each - u * 0.35f))
                for (k in 0 until (board.width / (9 * u)).toInt()) {
                    val x = left + u + (hash(k, p * 31) % 9 + k * 9) * u
                    if (x + 5 * u < left + board.width) drawRect(Color.Black.copy(alpha = 0.05f), Offset(x, y + (hash(p, k) % 3 + 1) * u), Size(5 * u, u * 0.7f))
                }
            }
            for ((x, y) in listOf(2 to 2, 0 to 2, 2 to 0, 0 to 0)) drawRect(Color(0xFF5B5148), Offset(if (x == 0) left + board.width - 4 * u else left + 2.4f * u, if (y == 0) size.height - 4 * u else chain + 2.4f * u), Size(1.6f * u, 1.6f * u))
            val total = laid.sumOf { it.size.height }
            var y = chain + (board.height - total) / 2f
            val fade = (time.value / 0.35f).coerceIn(0f, 1f)
            laid.forEach { line ->
                val x = left + (board.width - line.size.width) / 2f
                drawText(line, Color(0xFF1C0F03).copy(alpha = 0.85f * fade), Offset(x + u, y + u))
                drawText(line, Color(0xFFFFF7E6).copy(alpha = fade), Offset(x, y))
                y += line.size.height
            }
        }
    }
}

/** Which of the two worlds, each with its own picture. */
@Composable
internal fun ArcadeWorldRow(chosen: ArcadeWorld, fa: Boolean, onPick: (ArcadeWorld) -> Unit) {
    val flags = rememberNoirFlagGrids()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (fa) "دنیا" else "World", style = NoirType.body(16.sp, FontWeight.Medium), color = Noir.colors.text)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (world in ArcadeWorld.entries) {
                val on = world == chosen
                Column(Modifier.weight(1f).selectable(on, role = Role.RadioButton) { onPick(world) }, verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(104.dp).border(if (on) 3.dp else 1.dp, if (on) Noir.colors.accent else Noir.colors.line2).padding(3.dp).clipToBounds()) {
                        StillArt(Triple("world", world, flags != null)) {
                            val accent = if (world == ArcadeWorld.Blocks) CraftPalette.grass else ArcadePalette.yellow
                            pixelStage(world, size).draw(this, 4, 1f, true, false, PARTY_OVER, flags?.of("NL"), flags?.cols ?: 24, flags?.rows ?: 15, accent, ArcadePalette.night)
                        }
                    }
                    Text(
                        if (world == ArcadeWorld.Blocks) (if (fa) "بلوکی" else "Blocks") else if (fa) "کلاسیک" else "Classic",
                        style = NoirType.label(14.sp), color = if (on) Noir.colors.text else Noir.colors.text2,
                    )
                }
            }
        }
    }
}

/**
 * A world of blocks seen from its corner: an island in the air with a black gate on it. The gate is dark
 * while nothing is connected, takes fire while the VPN connects, and then stands open to another country.
 */
internal class CraftStage(size: Size) : PixelStage(size, max(204, (size.width / (size.height / 162f)).toInt())) {
    private val cx = cols / 2 - 2
    private val cy = rows / 2 - 47

    private enum class Kind(val top: List<Long>, val side: List<Long> = top, val gem: Long? = null) {
        Grass(listOf(0xFF6DB445, 0xFF63A83D, 0xFF78C04E, 0xFF5A9C37), listOf(0xFF8A6245, 0xFF7C573C, 0xFF966C4C, 0xFF6B4A32)),
        Dirt(listOf(0xFF8A6245, 0xFF7C573C, 0xFF966C4C, 0xFF6B4A32)),
        Stone(listOf(0xFF8C8C8C, 0xFF808080, 0xFF999999, 0xFF747474)),
        Deep(listOf(0xFF5B5B63, 0xFF505058, 0xFF676770, 0xFF46464D)),
        Diamond(Stone.top, gem = 0xFF4AEDD9), Gold(Stone.top, gem = 0xFFFCDB4A), Ruby(Deep.top, gem = 0xFFFF4A3A),
        Gate(listOf(0xFF1E1730, 0xFF17111F, 0xFF2B2146, 0xFF3C2E63)),
        Planks(listOf(0xFFC09A62, 0xFFB08A54, 0xFFC9A46E, 0xFF97743F)),
        Log(listOf(0xFFB08A54, 0xFF97743F, 0xFFC09A62, 0xFF7E5F33), listOf(0xFF6B5130, 0xFF5B4426, 0xFF78603B, 0xFF4B371E)),
        Leaves(listOf(0xFF4C9A35, 0xFF408A2C, 0xFF5AAA41, 0xFF347524)),
        Roof(listOf(0xFFA84A34, 0xFF97402C, 0xFFB65640, 0xFF843624)),
        Sand(listOf(0xFFE4D8A0, 0xFFDBCD92, 0xFFECE2B0, 0xFFCFC084)),
        Water(listOf(0xFF3F76E4, 0xFF386CD6, 0xFF4C84EE, 0xFF5E94F4)),
        Path(listOf(0xFFA98F56, 0xFF9C834D, 0xFFB59B62, 0xFF8C7543), listOf(0xFF8A6245, 0xFF7C573C, 0xFF966C4C, 0xFF6B4A32)),
        Lamp(listOf(0xFFFFE9A0, 0xFFFFD36B, 0xFFFFF3C4, 0xFFF2B84B)),
    }

    private fun at(x: Float, y: Float, z: Float): Pair<Int, Int> = (cx + (x - y) * 8f).roundToInt() to (cy + (x + y) * 4f - z * 9f).roundToInt()

    /** The blocks, by place; what is hidden is never painted. */
    private val blocks: Map<Triple<Int, Int, Int>, Kind> = buildMap {
        for (x in 0 until N) for (y in 0 until N) {
            // A rounded island, ragged at the rim.
            val dx = x - (N - 1) / 2f; val dy = y - (N - 1) / 2f
            val d = kotlin.math.sqrt(dx * dx + dy * dy) + hash(x, y) % 10 / 14f
            if (d > N * 0.60f) continue
            val pond = x in 7..9 && y in 5..7
            put(Triple(x, y, 0), when { pond -> Kind.Water; x in 6..10 && y in 4..8 && hash(x, y) % 3 > 0 -> Kind.Sand; x == 4 && y >= GateY || (y == 7 && x in 2..4) -> Kind.Path; else -> Kind.Grass })
            val deep = ((N * 0.62f - d) * 1.15f + hash(y, x) % 3).toInt().coerceIn(1, 7)
            for (z in 1..deep) put(Triple(x, y, -z), if (z == 1) Kind.Dirt else when (hash(x * 7 + z, y) % 9) { 0 -> Kind.Diamond; 1 -> Kind.Gold; 2 -> if (z > 3) Kind.Ruby else Kind.Stone; else -> if (z > 3) Kind.Deep else Kind.Stone })
        }
        // The gate: four wide, five high, one thick.
        for (x in 3..6) for (z in 1..5) if (x == 3 || x == 6 || z == 1 || z == 5) put(Triple(x, GateY, z), Kind.Gate)
        // A cabin.
        for (x in 0..2) for (y in 0..2) for (z in 1..2) if (x == 0 || y == 0 || x == 2 || y == 2) put(Triple(x, y + 3, z), if ((x == 0 || x == 2) && (y == 0 || y == 2)) Kind.Log else Kind.Planks)
        for (x in 0..2) for (y in 0..2) put(Triple(x, y + 3, 3), Kind.Roof)
        put(Triple(1, 4, 4), Kind.Roof)
        // Trees.
        for ((x, y) in listOf(1 to 8, 4 to 10)) {
            for (z in 1..3) put(Triple(x, y, z), Kind.Log)
            for (a in -1..1) for (b in -1..1) { put(Triple(x + a, y + b, 4), Kind.Leaves); if (a == 0 || b == 0) put(Triple(x + a, y + b, 5), Kind.Leaves) }
            put(Triple(x, y, 6), Kind.Leaves)
        }
        put(Triple(2, GateY + 1, 1), Kind.Lamp); put(Triple(7, GateY + 1, 1), Kind.Lamp)
    }

    private fun shade(kind: Kind, side: Int, u: Int, v: Int, seed: Int): Color {
        val list = if (side == 0) kind.top else kind.side
        val h = hash(seed + u * 3, v * 5 + seed) % 100
        var i = if (h < 46) 0 else if (h < 72) 1 else if (h < 92) 2 else 3
        if (kind == Kind.Planks || kind == Kind.Roof) i = if (v % 3 == 2) 3 else if (h < 30) 1 else 0
        if (kind == Kind.Log && side != 0) i = if (u % 3 == 0) 3 else if (h < 40) 1 else 0
        var c = Color(list[i])
        if (kind == Kind.Grass && side != 0 && v < 2 + hash(u, seed) % 2) c = Color(kind.top[hash(u, v) % 4])
        kind.gem?.let { g -> if (side != 0 && (u to v) in Ore) c = if ((u + v) % 3 == 0) lerp(Color(g), Color.White, 0.5f) else Color(g) }
        return when (side) { 0 -> c; 1 -> lerp(c, Color.Black, 0.18f); else -> lerp(c, Color.Black, 0.36f) }
    }

    /** One block, sixteen wide: its top, its left face and its right one. */
    private fun Px.block(kind: Kind, x: Int, y: Int, z: Int, top: Boolean, left: Boolean, right: Boolean, rimL: Boolean, rimR: Boolean) {
        val (sx, sy) = at(x.toFloat(), y.toFloat(), z.toFloat())
        val seed = x * 131 + y * 37 + z * 17
        val low = if (kind == Kind.Water) 2 else 0
        if (top) for (j in 0 until 8) {
            val half = if (j < 4) 2 + j * 2 else 16 - j * 2
            for (i in -half until half) this(sx + i, sy + j + low, 1, 1, shade(kind, 0, (i + 8) / 2 + j, j, seed).let { if ((rimL && j >= 4 && i < -half + 2) || (rimR && j >= 4 && i >= half - 2)) lerp(it, Color.White, 0.22f) else it })
        }
        for (i in 0 until 8) for (v in low until 9) {
            if (left) this(sx - 8 + i, sy + 4 + i / 2 + v, 1, 1, shade(kind, 1, i, v, seed))
            if (right) this(sx + i, sy + 7 - i / 2 + v, 1, 1, shade(kind, 2, i, v, seed + 5))
        }
    }

    override fun paintStill(px: Px) {
        val order = blocks.keys.sortedWith(compareBy({ it.first + it.second + it.third }, { it.third }))
        for (key in order) {
            val (x, y, z) = key
            val top = Triple(x, y, z + 1) !in blocks; val left = Triple(x, y + 1, z) !in blocks; val right = Triple(x + 1, y, z) !in blocks
            if (top || left || right) px.block(blocks.getValue(key), x, y, z, top, left, right, left && z == 0, right && z == 0)
        }
        // A door and a window on the cabin, and soft shadows of what stands on the grass.
        at(2f, 4f, 1f).let { (x, y) -> for (i in 1 until 6) for (v in -3 until 8) px(x + i, y + 7 - i / 2 + v, 1, 1, if (i == 4 && v == 2) Color(0xFFEFE3B0) else if (v % 3 == 2) Color(0xFF54391F) else Color(0xFF6E4C2A)) }
        // Flowers and tufts.
        for ((x, y, c) in listOf(Triple(3f, 10f, 0xFFFF5050), Triple(6f, 9f, 0xFFFFE14A), Triple(9f, 3f, 0xFFFF5050), Triple(6f, 1f, 0xFFFFE14A), Triple(5f, 8.4f, 0xFFF2F2F2), Triple(1f, 7f, 0xFFFFE14A))) if (Triple(x.toInt(), y.toInt(), 0) in blocks) {
            val (sx, sy) = at(x, y, 0f); px(sx, sy + 1, 1, 3, Color(0xFF3F8A2C)); px(sx - 1, sy, 3, 1, Color(c)); px(sx, sy - 1, 1, 3, Color(c)); px(sx, sy, 1, 1, Color(0xFFFFF6C8))
        }
    }

    private fun day(dug: Float, on: Boolean) = if (on) dug else dug * 0.30f

    override fun paintSky(px: Px, tick: Int, dug: Float, on: Boolean) {
        // The day breaks as the gate opens.
        val day = day(dug, on)
        val bands = 26
        for (k in 0 until bands) {
            val f = k / (bands - 1f)
            val night = lerp(Color(0xFF060914), Color(0xFF232C58), f)
            val dawn = lerp(Color(0xFF6E9BFF), Color(0xFFD5E6FF), f)
            px(0, rows * k / bands, cols, rows / bands + 2, lerp(night, dawn, day))
        }
        if (day < 0.95f) for (i in 0 until 70) px(hash(i, 7) % cols, hash(i, 13) % (rows * 3 / 4), if (i % 11 == 0) 2 else 1, if (i % 11 == 0) 2 else 1, Color.White.copy(alpha = (1f - day) * if ((tick / 5 + i) % 13 == 0) 0.2f else 0.75f))
        val my = 14 + (day * rows * 0.8f).roundToInt()
        if (my < rows * 0.7f) { val mx = cols / 5; val a = 1f - day; px(mx, my, 18, 18, Color(0xFFE9EEF7).copy(alpha = a)); px(mx + 3, my + 3, 5, 4, Color(0xFFC3CBDB).copy(alpha = a)); px(mx + 11, my + 9, 4, 5, Color(0xFFC3CBDB).copy(alpha = a)); px(mx + 5, my + 12, 3, 3, Color(0xFFC3CBDB).copy(alpha = a)) }
        if (day > 0.05f) { val s = cols / 5; val sy = (rows * 0.75f - day * (rows * 0.75f - 13)).roundToInt(); px(s - 7, sy - 7, 36, 36, Color(0xFFFFF4B0).copy(alpha = 0.16f * day)); px(s - 3, sy - 3, 28, 28, Color(0xFFFFF4B0).copy(alpha = 0.28f * day)); px(s, sy, 22, 22, Color(0xFFFFEE78).copy(alpha = day)); px(s + 3, sy + 3, 16, 16, Color(0xFFFFFCE0).copy(alpha = day)) }
        // Clouds are slabs too, with a shaded underside.
        for (k in 0..4) {
            val w = 34 + k * 13 % 26
            val x = (tick / (5 + k % 3 * 2) + k * 67) % (cols + 90) - 80
            val y = intArrayOf(12, 38, 24, 120, 142)[k] * rows / 200
            val a = 0.13f + 0.72f * day
            px(x, y, w, 5, Color.White.copy(alpha = a)); px(x + 8, y - 4, w / 2, 4, Color.White.copy(alpha = a)); px(x + 4, y + 5, w - 12, 3, lerp(Color(0xFF9FB4DC), Color(0xFFD4E2F8), day).copy(alpha = a))
        }
    }

    override fun paintMoving(
        px: Px, tick: Int, dug: Float, on: Boolean, connecting: Boolean, party: Int,
        flag: ByteArray?, flagCols: Int, flagRows: Int, accent: Color, onAccent: Color,
    ) {
        val day = day(dug, on)
        // Water runs, and falls over the rim.
        for (k in 0 until 10) { val x = 7 + hash(k, 2) % 3; val y = 5 + hash(k, 3) % 3; if (blocks[Triple(x, y, 0)] == Kind.Water && (tick / 6 + k * 3) % 8 < 4) { val (sx, sy) = at(x.toFloat(), y.toFloat(), 0f); px(sx - 4 + hash(k, tick / 6) % 7, sy + 4 + hash(tick / 6, k) % 3, 3, 1, Color(0xFFBFD8FF)) } }
        val rim = (7..10).lastOrNull { Triple(it, 6, 0) in blocks } ?: 9
        at(rim.toFloat(), 6f, 0f).let { (sx, sy) ->
            for (i in 0 until 8) for (v in 0 until 52) {
                val y = sy + 8 - i / 2 + v
                val a = (1f - (v - 26).coerceAtLeast(0) / 26f) * 0.92f
                px(sx + i, y, 1, 1, (if ((v - tick * 2 + hash(i, 1) % 9).mod(9) < 2) Color(0xFFCFE3FF) else if ((i + (v - tick * 2) / 3).mod(3) == 0) Color(0xFF6BA0F8) else Color(0xFF3F76E4)).copy(alpha = a))
            }
        }
        // Lamps burn at night.
        for (x in intArrayOf(2, 7)) { val (sx, sy) = at(x.toFloat(), GateY + 1f, 1f); val a = (1f - day) * (0.18f + 0.03f * (hash(tick / 4, x) % 3)); for (r in intArrayOf(12, 8, 5)) for (j in -r..r) { val half = (r - abs(j)) * 2; if (half > 0) px(sx - half, sy + 8 + j, half * 2, 1, Color(0xFFFFC35C).copy(alpha = a)) } }
        at(2f, 5f, 2f).let { (sx, sy) -> for (i in 2 until 6) for (v in 2 until 6) px(sx - 8 + i, sy + 4 + i / 2 + v, 1, 1, if (tick / 19 % 11 == 10) Color(0xFFFFB03A) else Color(0xFFFFE27A)) }

        // The gate: its pane fills from the ground up, and then it turns and turns.
        val lit = if (on) 1f else dug
        if (lit > 0f) {
            val (gx, gy) = at(4f, GateY.toFloat(), 4f)
            val high = 27
            for (i in 0 until 16) for (v in 0 until high) {
                if ((high - v) / high.toFloat() > lit * 1.06f + (hash(i, 4) % 5) * 0.012f) continue
                val s = sin(i * 0.55f + v * 0.36f + tick * 0.16f) + sin(v * 0.5f - tick * 0.21f + sin(i * 0.4f + tick * 0.07f) * 2f)
                val c = when { s > 1.25f -> Color(0xFFE7C2FF); s > 0.55f -> Color(0xFFB464FF); s > -0.4f -> Color(0xFF8430E8); s > -1.2f -> Color(0xFF6420C4); else -> Color(0xFF48129A) }
                px(gx - 8 + i, gy + 4 + i / 2 + v, 1, 1, c.copy(alpha = 0.94f))
            }
            // Its light on the grass in front, and sparks drawn into it.
            for (r in 0..2) for (j in -5 - r * 3..5 + r * 3) { val half = (6 + r * 3 - abs(j)) * 2; px(gx - 10 - half, gy + 50 + j, half * 2, 1, Color(0xFFA050FF).copy(alpha = 0.10f * lit)) }
            for (k in 0 until 16) {
                val p = ((tick + k * 11) % 44) / 44f
                val ex = gx + hash(k, tick / 44) % 60 - 34; val ey = gy + hash(k, 8 + tick / 44) % 46 - 2
                px((ex + (gx - ex) * p).roundToInt(), (ey + (gy + 20 - ey) * p).roundToInt(), if (k % 4 == 0) 2 else 1, if (k % 4 == 0) 2 else 1, Color(0xFFCF93FF).copy(alpha = (1f - p) * lit))
            }
        }

        // The exit's flag, on a pole beside the gate.
        val (fx, fy) = at(9.6f, 3.4f, 0f)
        for (v in 0 until 58) { px(fx, fy + 3 - v, 2, 1, if (v % 7 == 0) Color(0xFF7E5F33) else Color(0xFFB08A54)); px(fx + 1, fy + 3 - v, 1, 1, Color(0xFF7E5F33)) }
        px(fx - 1, fy - 56, 4, 2, Color(0xFFFCDB4A))
        val risen = if (on) ((dug - 0.75f) * 4f).coerceIn(0f, 1f) else 0f
        if (risen > 0f) {
            val wide = min(cols - fx - 4, 40); val high = 25
            val top = fy - 12 - high - (17 * risen).roundToInt()
            for (i in 0 until wide) {
                val s = sin(i * 0.26f - tick * 0.30f)
                val wave = if (i < 3) 0 else (s * 1.7f * min(1f, i / 14f)).roundToInt()
                for (j in 0 until high) {
                    val color = if (flag != null) { val o = ((j * flagRows / high) * flagCols + i * flagCols / wide) * 3; Color(flag[o].toInt() and 255, flag[o + 1].toInt() and 255, flag[o + 2].toInt() and 255) } else if ((i / 5 + j / 5) % 2 == 0) accent else Color.White
                    px(fx + 2 + i, top + j + wave, 1, 1, if (s > 0.35f) lerp(color, Color.Black, 0.17f) else if (s < -0.5f) lerp(color, Color.White, 0.12f) else color)
                }
            }
        }

        // A pig on its way nowhere.
        val stroll = tick / 3 % 120
        val go = if (stroll < 60) stroll / 60f else (120 - stroll) / 60f
        val rest = tick / 90 % 3 == 2
        at(6.4f + (if (rest) 1f else go) * 1.6f, 9.2f, 0f).let { (x, y) -> pig(px, x, y + 5, stroll < 60, if (rest) 0 else tick) }

        // The miner lights the gate, walks through it, and comes back with news.
        val there = on && dug >= 1f
        val y0 = GateY + 3.1f
        val (mx, my) = if (there) at(8.2f, 3.4f, 0f) else at(3.5f, y0 - (if (connecting) 1f else 0f), 0f)
        miner(px, mx, my + 5, tick, accent, connecting, there)
        if (connecting && tick / 3 % 4 == 0) for (k in 0..4) px(mx + 6 + hash(k, tick) % 7, my - 8 - hash(tick, k) % 7, 1, 1, if (k % 2 == 0) Color(0xFFFFE27A) else Color(0xFFFF9A3C))

        if (there && party < PARTY_OVER) for (k in 0..4) {
            val age = party - k * 13
            if (age !in 0..30) continue
            val bx = 30 + k * 53 % (cols - 60); val by = 22 + hash(k, 62) % max(4, rows / 4)
            val r = 3 + age * 2 / 3
            val c = listOf(accent, Color(0xFFFCDB4A), Color(0xFFFF6A5A), Color(0xFF4AEDD9), Color(0xFFCF93FF))[k].copy(alpha = 1f - age / 31f)
            for (d in 0 until 16) { val a = d * PI.toFloat() / 8; for (q in 0..1) { val rr = r * (1f - q * 0.35f); px((bx + rr * sin(a)).roundToInt(), (by + rr * sin(a + PI.toFloat() / 2) + age * age * 0.008f).roundToInt(), 2 - q, 2 - q, c) } }
        }
    }

    private fun pig(px: Px, x: Int, y: Int, right: Boolean, tick: Int) {
        val pink = Color(0xFFF2ABA8); val dim = Color(0xFFD98A88); val dark = Color(0xFFC77775)
        val step = tick / 4 % 2
        px(x - 1, y, 14, 2, Color.Black.copy(alpha = 0.18f))
        for (k in 0..1) { px(x + 1 + k * 7 + step, y - 3, 3, 4, dark); px(x + 1 + k * 7 + 1 - step, y - 3, 2, 3, dim) }
        px(x, y - 10, 12, 8, pink); px(x, y - 10, 12, 2, Color(0xFFFAC1BE)); px(x, y - 4, 12, 2, dim)
        val hx = if (right) x + 9 else x - 5
        px(hx, y - 13, 8, 8, pink); px(hx, y - 13, 8, 1, Color(0xFFFAC1BE)); px(hx, y - 6, 8, 1, dim)
        val nose = if (right) hx + 5 else hx
        px(nose, y - 9, 3, 3, Color(0xFFE07F7D)); px(nose, y - 8, 1, 1, dark); px(nose + 2, y - 8, 1, 1, dark)
        px(if (right) hx + 3 else hx + 4, y - 11, 1, 1, Color(0xFF231010)); px(if (right) hx + 7 else hx, y - 11, 1, 1, Color(0xFF231010))
    }

    /** Square all over; the shirt is the chosen colour. [y] is the ground under the feet. */
    private fun miner(px: Px, x: Int, y: Int, tick: Int, shirt: Color, work: Boolean, wave: Boolean) {
        val skin = Color(0xFFC99472); val hair = Color(0xFF3B2415); val jeans = Color(0xFF3F4FA6)
        px(x - 1, y, 11, 2, Color.Black.copy(alpha = 0.22f))
        px(x + 1, y - 7, 3, 8, jeans); px(x + 4, y - 7, 4, 8, lerp(jeans, Color.Black, 0.22f)); px(x + 1, y - 1, 7, 2, Color(0xFF4C4C4C))
        px(x + 1, y - 16, 4, 9, shirt); px(x + 5, y - 16, 3, 9, lerp(shirt, Color.Black, 0.2f)); px(x + 1, y - 8, 7, 1, lerp(shirt, Color.Black, 0.4f))
        px(x, y - 25, 5, 9, skin); px(x + 5, y - 25, 4, 9, lerp(skin, Color.Black, 0.14f)); px(x, y - 25, 9, 3, hair); px(x, y - 22, 1, 2, hair); px(x + 8, y - 22, 1, 3, hair)
        val away = work
        if (!away) {
            if (tick % 44 > 2) for (e in intArrayOf(1, 5)) { px(x + e, y - 21, 1, 1, Color.White); px(x + e + 1, y - 21, 1, 1, Color(0xFF4A3FA0)) }
            px(x + 3, y - 19, 2, 1, Color(0xFF9C6A4C)); px(x + 2, y - 18, 4, 1, Color(0xFF6E3F28))
        } else px(x, y - 23, 9, 5, hair)
        when {
            work -> { px(x - 2, y - 16, 3, 8, lerp(shirt, Color.Black, 0.1f)); px(x + 7, y - 18 - tick / 3 % 2, 3, 6, skin); px(x + 9, y - 20 - tick / 3 % 2, 3, 3, Color(0xFFB8B8C0)); px(x + 10, y - 19 - tick / 3 % 2, 1, 1, Color(0xFF3A3A40)) }
            wave && tick / 5 % 9 < 6 -> { px(x - 2, y - 16, 3, 8, skin); px(x + 8, y - 22 - tick / 5 % 2 * 2, 3, 8, skin) }
            else -> { px(x - 2, y - 16, 3, 8, skin); px(x + 8, y - 16, 3, 8, lerp(skin, Color.Black, 0.14f)) }
        }
    }

    private companion object {
        /** The island is this many blocks across, and the gate stands in this row. */
        const val N = 12
        const val GateY = 3
        val Ore = setOf(1 to 2, 2 to 2, 2 to 3, 5 to 1, 6 to 1, 5 to 5, 5 to 6, 6 to 6, 2 to 7, 1 to 6)
    }
}
