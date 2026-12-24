package com.carbonvpn.app.ui.noir

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.carbonvpn.app.data.map.WorldMap
import com.carbonvpn.app.ui.map.FlagPaint
import com.carbonvpn.app.ui.map.MapCamera
import com.carbonvpn.app.ui.map.MapDots
import com.carbonvpn.app.ui.map.MapLabel
import com.carbonvpn.app.ui.map.MapPoint
import com.carbonvpn.app.ui.map.MapRoute
import com.carbonvpn.app.ui.map.MapView
import com.carbonvpn.app.ui.map.caption
import com.carbonvpn.app.ui.map.placed
import com.carbonvpn.app.ui.map.rasterWorld
import com.carbonvpn.app.ui.map.wholeWorldScale
import com.carbonvpn.app.ui.theme.PixelMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/** The world as an old game's overworld: forests, deserts, snow and mountains, painted once. */
private class Overworld(val picture: ImageBitmap, private val cells: ShortArray, private val codes: List<String>) {
    fun of(code: String): IntArray { val k = codes.indexOf(code); return if (k < 0) IntArray(0) else cells.indices.filter { cells[it].toInt() == k }.toIntArray() }

    companion object {
        const val COLS = 576
        const val TOP = 10
        const val ROWS = 226
        const val CELL = WorldMap.WIDTH / COLS
        private val cached = HashMap<Boolean, Overworld>()
        fun peek(blocks: Boolean) = cached[blocks]

        suspend fun load(blocks: Boolean): Overworld? {
            cached[blocks]?.let { return it }
            val countries = WorldMap.countries()
            if (countries.isEmpty()) return null
            return withContext(Dispatchers.Default) { runCatching { val cells = rasterWorld(countries, COLS, TOP, ROWS); val codes = countries.map { it.code }; if (blocks) paintBlocks(cells, codes) else paint(cells, codes) }.getOrNull() }?.also { cached[blocks] = it }
        }

        fun hash(a: Int, b: Int): Int { var h = a * 374761393 + b * 668265263; h = (h xor (h ushr 13)) * 1274126177; return (h xor (h ushr 16)) and 0x7fffffff }

        private class Range(val lon: ClosedFloatingPointRange<Float>, val lat: ClosedFloatingPointRange<Float>)
        private val Dry = listOf(Range(-17f..52f, 14f..31f), Range(35f..62f, 13f..36f), Range(52f..75f, 24f..45f), Range(78f..112f, 37f..46f), Range(116f..144f, -32f..-19f), Range(-116f..-102f, 25f..38f), Range(13f..26f, -29f..-19f), Range(-71f..-68f, -28f..-16f))
        private val High = listOf(Range(72f..102f, 28f..37f), Range(-79f..-66f, -48f..8f), Range(-124f..-106f, 36f..62f), Range(6f..15f, 45f..47.6f), Range(39f..49f, 41f..43.5f), Range(45f..56f, 29f..37f), Range(66f..76f, 34f..40f), Range(5f..16f, 60f..67f))
        private fun List<Range>.has(lon: Float, lat: Float) = any { lon in it.lon && lat in it.lat }

        /** Smooth heights, for the light on a paper map: each square is brighter than its northern neighbour if it is higher. */
        private fun height(c: Int, r: Int): Float {
            var sum = 0f; var a = 1f; var size = 26f
            for (o in 0..3) {
                val x = c / size; val y = r / size
                val x0 = x.toInt(); val y0 = y.toInt(); val fx = x - x0; val fy = y - y0
                fun g(i: Int, j: Int) = hash(x0 + i + o * 977, y0 + j) % 1000 / 1000f
                val u = fx * fx * (3 - 2 * fx); val w = fy * fy * (3 - 2 * fy)
                sum += a * ((g(0, 0) * (1 - u) + g(1, 0) * u) * (1 - w) + (g(0, 1) * (1 - u) + g(1, 1) * u) * w)
                a *= 0.55f; size /= 2f
            }
            return sum
        }

        /** The world as a filled-in paper map of the world of blocks: few colours, four shades, every square a block. */
        private fun paintBlocks(cells: ShortArray, codes: List<String>): Overworld {
            val bitmap = ImageBitmap(COLS, ROWS)
            val canvas = Canvas(bitmap)
            val paint = Paint().apply { isAntiAlias = false }
            fun land(c: Int, r: Int) = r in 0 until ROWS && cells[r * COLS + (c + COLS) % COLS] >= 0
            // How far the sea is from land, up to six squares: it is lighter near the shore.
            val shore = ByteArray(COLS * ROWS) { if (cells[it] >= 0) 0 else 7 }
            for (step in 1..6) for (r in 0 until ROWS) for (c in 0 until COLS) {
                val i = r * COLS + c
                if (shore[i].toInt() == 7 && listOf(c - 1 to r, c + 1 to r, c to r - 1, c to r + 1).any { (a, b) -> b in 0 until ROWS && shore[b * COLS + (a + COLS) % COLS].toInt() == step - 1 }) shore[i] = step.toByte()
            }
            val shades = floatArrayOf(0.71f, 0.86f, 1f)
            for (r in 0 until ROWS) for (c in 0 until COLS) {
                val lon = (c + 0.5f) / COLS * 360f - 180f
                val lat = 90f - (r + TOP + 0.5f) / COLS * 360f
                val k = cells[r * COLS + c].toInt()
                val h = height(c, r)
                val slope = h - height(c, (r - 1).coerceAtLeast(0))
                val base: Color
                var shade = if (slope > 0.022f) 2 else if (slope < -0.022f) 0 else 1
                if (k < 0) {
                    base = Color(0xFF4A6CF0)
                    val d = shore[r * COLS + c]
                    shade = when { d <= 1 -> 2; d <= 3 -> if ((c + r) % 2 == 0) 2 else 1; d <= 4 -> 1; d <= 6 -> if ((c + r) % 2 == 0) 1 else 0; else -> 0 }
                } else {
                    val j = hash(c, r)
                    val la = lat + (j % 5 - 2) * 0.8f; val lo = lon + (j / 7 % 5 - 2) * 0.8f
                    base = when {
                        codes[k] == "GL" || abs(la) > 69f || la < -56f -> Color(0xFFFFFFFF)
                        High.has(lo, la) -> if (h > 1.28f) Color(0xFFFFFFFF) else Color(0xFF8E8E8E)
                        Dry.has(lo, la) -> if (h > 1.45f) Color(0xFFD88A44) else Color(0xFFF7E9A3)
                        abs(la) < 12f -> if (h > 1.0f) Color(0xFF1F8A1F) else Color(0xFF7FB238)
                        abs(la) > 52f -> if (h > 1.02f) Color(0xFF3F6E46) else Color(0xFF7FB238)
                        else -> if (h > 1.24f) Color(0xFF2C8C22) else Color(0xFF7FB238)
                    }
                }
                val right = if (c + 1 < COLS) cells[r * COLS + c + 1].toInt() else k
                val down = if (r + 1 < ROWS) cells[(r + 1) * COLS + c].toInt() else k
                val f = shades[shade]
                val tone = Color(base.red * f, base.green * f, base.blue * f)
                paint.color = if (k >= 0 && ((right >= 0 && right != k) || (down >= 0 && down != k))) lerp(tone, Color(0xFF3A2A14), 0.55f) else tone
                canvas.drawRect(Rect(c.toFloat(), r.toFloat(), c + 1f, r + 1f), paint)
            }
            bitmap.prepareToDraw()
            return Overworld(bitmap, cells, codes)
        }

        private fun paint(cells: ShortArray, codes: List<String>): Overworld {
            val bitmap = ImageBitmap(COLS, ROWS)
            val canvas = Canvas(bitmap)
            val paint = Paint().apply { isAntiAlias = false }
            fun land(c: Int, r: Int) = r in 0 until ROWS && cells[r * COLS + (c + COLS) % COLS] >= 0
            for (r in 0 until ROWS) for (c in 0 until COLS) {
                val lon = (c + 0.5f) / COLS * 360f - 180f
                val lat = 90f - (r + TOP + 0.5f) / COLS * 360f
                val k = cells[r * COLS + c].toInt()
                val h = hash(c, r)
                val color = if (k < 0) {
                    when {
                        land(c, r - 1) -> Color(0xFF122040)                                        // the coast's shadow
                        land(c - 1, r) || land(c + 1, r) || land(c, r + 1) || land(c, r - 2) -> Color(0xFF3568A8)
                        land(c - 2, r) || land(c + 2, r) || land(c, r + 2) || land(c, r - 3) -> Color(0xFF2A4C86)
                        else -> if ((c + r) % 2 == 0 && h % 9 == 0) Color(0xFF223563) else ArcadePalette.navy
                    }
                } else {
                    // Ragged edges between the zones, never a ruled line.
                    val la = lat + (h % 7 - 3) * 0.7f
                    val lo = lon + (h / 7 % 7 - 3) * 0.7f
                    val base = when {
                        codes[k] == "GL" || abs(la) > 70f || la < -56f -> if (h % 6 == 0) Color(0xFFD5DCEB) else ArcadePalette.cream
                        High.has(lo, la) && h % 5 < 3 -> when (h / 5 % 4) { 0 -> ArcadePalette.cream; 1 -> ArcadePalette.silver; else -> Color(0xFF7C7568) }
                        abs(la) > 60f -> if (h % 4 == 0) Color(0xFF3F7F63) else Color(0xFF5B9A78)
                        Dry.has(lo, la) -> when (h % 7) { 0 -> Color(0xFFC98A4B); 1 -> Color(0xFFF0C27E); else -> Color(0xFFE2A862) }
                        abs(la) < 11f -> if (h % 3 == 0) Color(0xFF005F3A) else Color(0xFF007A48)
                        else -> when (h % 8) { 0 -> Color(0xFF00743F); 1 -> Color(0xFF3FB56A); else -> Color(0xFF009B57) }
                    }
                    val right = if (c + 1 < COLS) cells[r * COLS + c + 1].toInt() else k
                    val down = if (r + 1 < ROWS) cells[(r + 1) * COLS + c].toInt() else k
                    if ((right >= 0 && right != k) || (down >= 0 && down != k)) lerp(base, Color(0xFF1A1230), 0.38f)
                    else if (!land(c, r - 1)) lerp(base, Color.White, 0.22f) else base
                }
                paint.color = color
                canvas.drawRect(Rect(c.toFloat(), r.toFloat(), c + 1f, r + 1f), paint)
            }
            bitmap.prepareToDraw()
            return Overworld(bitmap, cells, codes)
        }
    }
}

private val Ink = mapOf(
    '#' to Color(0xFF1A1230), 'w' to ArcadePalette.cream, 'b' to ArcadePalette.brick, 'o' to ArcadePalette.orange, 'g' to ArcadePalette.forest,
    'G' to Color(0xFF00C46A), 's' to ArcadePalette.silver, 'k' to ArcadePalette.slate, 'r' to ArcadePalette.red, 'y' to ArcadePalette.yellow,
    'c' to Color(0xFF6B2F2A), 'l' to ArcadePalette.blue, 'p' to ArcadePalette.pink, 'h' to ArcadePalette.haze, 't' to Color(0xFF7A4A2E),
)

/** One drawing on the map: where it stands (longitude, latitude) and whether it floats. */
private class Prop(val lon: Float, val lat: Float, val art: Array<String>, val floats: Boolean = false)

private val Ship = arrayOf("....#....", "...w#....", "..ww#w...", ".www#ww..", "....#....", "#bbbbbbb#", ".#bbbbb#.", "..#####..")
private val Whale = arrayOf("..l......", ".l.l.....", "..hhhh..h", ".hhhhhhhh", "#hhwwhhh.")
private val Camel = arrayOf("......tt.", ".tt...t#t", "tttt..t..", "ttttttt..", "ttttttt..", "t.t.t.t..", "#.#.#.#..")
private val Palm = arrayOf(".GG.GG.", "GgGGGgG", "G..c..G", "...c...", "..cc...", "..c....")
private val Pine = arrayOf("...g...", "..ggg..", "..gGg..", ".ggggg.", ".gGggg.", "ggggggg", "...c...")
private val Peak = arrayOf("....w....", "...www...", "..wwsww..", "..wsskk..", ".sskkkkk.", "skkkkkkkk")
private val Castle = arrayOf("s.s.s.s", "sssssss", ".sskss.", ".sssss.", ".ss#ss.", ".s###s.")

private val Props = listOf(
    Prop(17.5f, 35.2f, Ship, true), Prop(34f, 43.3f, Ship, true), Prop(63f, 17f, Ship, true), Prop(-22f, 47f, Ship, true), Prop(-45f, 34f, Ship, true),
    Prop(-150f, 30f, Ship, true), Prop(150f, 35f, Ship, true), Prop(82f, -8f, Ship, true),
    Prop(-9f, 58f, Whale, true), Prop(-30f, 10f, Whale, true), Prop(66f, -20f, Whale, true), Prop(-125f, 5f, Whale, true), Prop(165f, 48f, Whale, true),
    Prop(9f, 27f, Camel), Prop(28f, 24f, Camel), Prop(47f, 22f, Camel), Prop(-4f, 22f, Camel),
    Prop(31f, 27.6f, Palm), Prop(56f, 21.5f, Palm), Prop(19f, 3f, Palm), Prop(105f, 14f, Palm), Prop(-60f, -6f, Palm),
    Prop(45f, 58f, Pine), Prop(55f, 61f, Pine), Prop(38f, 61f, Pine), Prop(27f, 63.5f, Pine), Prop(80f, 60f, Pine), Prop(110f, 58f, Pine), Prop(-100f, 55f, Pine), Prop(-75f, 50f, Pine),
    Prop(10.5f, 46.4f, Peak), Prop(44f, 42.6f, Peak), Prop(86f, 30f, Peak), Prop(78f, 33.5f, Peak), Prop(-111f, 44f, Peak), Prop(-70f, -20f, Peak), Prop(60f, 58f, Peak),
    Prop(18f, 50.5f, Castle), Prop(-3f, 40.5f, Castle),
)

private val Courier = arrayOf(".#######.", "#########", "##o###o##", "#########", "##o###o##", "###ooo###", ".#######.", ".##...##.")

private fun DrawScope.sprite(art: Array<String>, x: Float, y: Float, u: Float, paint: (Char) -> Color?) {
    val left = (x / u).roundToInt() * u
    val top = (y / u).roundToInt() * u
    art.forEachIndexed { j, line ->
        var i = 0
        while (i < line.length) {
            var n = i + 1
            while (n < line.length && line[n] == line[i]) n++
            paint(line[i])?.let { drawRect(it, Offset(left + i * u, top + j * u), Size((n - i) * u + 0.4f, u + 0.4f)) }
            i = n
        }
    }
}

@Composable
internal fun ArcadeMap(
    dots: MapDots?,
    camera: MapCamera,
    route: MapRoute?,
    origin: MapPoint?,
    exit: MapPoint?,
    reveal: () -> Float,
    clock: () -> Double,
    still: Boolean,
    accent: Color,
    captions: List<Pair<MapLabel, TextLayoutResult>>,
) {
    val blocks = PixelMode.craft
    val world by produceState(Overworld.peek(blocks), dots, blocks) { value = Overworld.load(blocks) }
    val flags = rememberNoirFlagGrids()
    val exitCells = remember(world, exit?.code) { exit?.code?.let { world?.of(it) } ?: IntArray(0) }
    val originCells = remember(world, origin?.code) { origin?.code?.let { world?.of(it) } ?: IntArray(0) }
    val exitFlag = remember(exitCells, flags) { exit?.let { e -> flags?.let { FlagPaint(exitCells, Overworld.COLS, it.of(e.code), it.cols, it.rows, (e.x / Overworld.CELL).toInt()) } } }
    val u = PixelMode.unit
    val onAccent = Noir.colors.onAccent

    // In a layer of its own: what moves over the land does not paint the land again.
    Canvas(Modifier.fillMaxSize().graphicsLayer {}) {
        drawRect(if (blocks) Color(0xFF344DAA) else ArcadePalette.navy)
        val v = camera.view ?: return@Canvas
        val w = world ?: return@Canvas
        val left = camera.left(v)
        val top = camera.top(v)
        val cell = Overworld.CELL * v.scale
        val wide = (Overworld.COLS * cell).roundToInt()
        for (k in -1..1) {
            val x = left.roundToInt() + k * wide
            if (x < size.width && x + wide > 0) drawImage(
                w.picture,
                dstOffset = IntOffset(x, (top + Overworld.TOP * cell).roundToInt()),
                dstSize = IntSize(wide, (Overworld.ROWS * cell).roundToInt()),
                filterQuality = FilterQuality.None,
            )
        }
        fun block(i: Int, color: Color) {
            val x = left + camera.near((i % Overworld.COLS) * Overworld.CELL, v) * v.scale
            val y = top + (i / Overworld.COLS + Overworld.TOP) * cell
            if (x > -cell && y > -cell && x < size.width && y < size.height) drawRect(color, Offset(x, y), Size(cell + 0.6f, cell + 0.6f))
        }
        originCells.forEach { i -> block(i, accent.copy(alpha = if ((i % Overworld.COLS + i / Overworld.COLS) % 2 == 0) 0.62f else 0.42f)) }
        val lit = ((reveal() - 0.72f) / 0.28f).coerceIn(0f, 1f)
        if (lit > 0f) exitCells.forEach { i -> block(i, (exitFlag?.at(i % Overworld.COLS, i / Overworld.COLS) ?: accent).copy(alpha = lit)) }
        placed(camera, v) { captions.forEach { (label, layout) -> caption(label.copy(x = camera.near(label.x, v)), layout, v.scale, ArcadePalette.cream) } }
        // What stands on the land, once it is near enough to make out.
        if (!blocks && v.scale > wholeWorldScale(camera.size) * 1.9f) Props.forEach { p -> if (!p.floats) prop(p, v, camera, u * 0.62f, 0f) }
    }
    Canvas(Modifier.fillMaxSize()) {
        val v = camera.view ?: return@Canvas
        if (world == null) return@Canvas
        val t = clock()
        val s = u * 0.62f
        // The road stays whole wherever the view is: it moves with its middle.
        val turn = (route?.points?.get(MapRoute.STEPS / 2)?.x ?: exit?.x ?: origin?.x ?: 0f).let { camera.near(it, v) - it }
        fun spot(o: Offset) = Offset(camera.left(v) + (o.x + turn) * v.scale, camera.top(v) + o.y * v.scale)
        // Waves come and go on the open sea.
        val beat = (t * 1.6).toInt()
        for (k in 0 until 26) {
            val x = Overworld.hash(k, beat / 3 + k % 3) % size.width.toInt().coerceAtLeast(1)
            val y = Overworld.hash(beat / 3 + k % 3, k * 7) % size.height.toInt().coerceAtLeast(1)
            val col = floor((x - camera.left(v)) / (MapDots.CELL * v.scale)).toInt().mod(MapDots.COLS)
            val row = floor((y - camera.top(v)) / (MapDots.CELL * v.scale)).toInt() - MapDots.TOP
            if (dots != null && (-1..1).all { a -> (-1..1).all { b -> dots.at(col + a, row + b) < 0 } }) {
                drawRect(Color(0xFF5C8FD0).copy(alpha = 0.7f), Offset(x.toFloat(), y.toFloat()), Size(s * 3, s))
                drawRect(Color(0xFF5C8FD0).copy(alpha = 0.7f), Offset(x + s * 3, y - s), Size(s * 2, s))
            }
        }
        if (v.scale > wholeWorldScale(camera.size) * 1.9f) Props.forEach { p -> if (p.floats && !(blocks && p.art === Whale)) prop(p, v, camera, s, sin(t * 1.7 + p.lon).toFloat()) }

        if (route != null && origin != null && exit != null) {
            // A dotted road, drawn as on a treasure map, with a cross at its end.
            val shownTo = reveal()
            val n = (route.length * v.scale / (u * 2.6f)).toInt().coerceIn(6, 90)
            for (i in 1 until n) {
                val f = i / n.toFloat()
                if (f > shownTo) break
                val at = spot(route.at(f))
                val march = (i + (t * 5).toInt()) % 4 == 0
                drawRect(Color(0xFF1A1230), Offset(at.x - u * 0.55f, at.y - u * 0.2f), Size(u * 1.1f, u * 1.1f))
                drawRect(if (march && shownTo >= 1f) ArcadePalette.cream else if (blocks) Color(0xFFFF3B2E) else accent, Offset(at.x - u * 0.55f, at.y - u * 0.55f), Size(u * 1.1f, u * 1.1f))
            }
            val from = spot(route.at(0f))
            for (k in 0..1) drawRect(if (k == 0) Color(0xFF1A1230) else accent, Offset(from.x - u * (1.5f - k * 0.5f), from.y - u * (1.5f - k * 0.5f)), Size(u * (3f - k), u * (3f - k)))

            // The courier walks it, rests, and walks it again.
            val f = if (still) 1f else if (shownTo < 1f) shownTo else ((t / 6.0) % 1.25).toFloat().coerceAtMost(1f)
            if (exit.code.length == 2 && shownTo > 0.72f) mast(spot(Offset(exit.x, exit.y)), u, t, flags?.of(exit.code), flags?.cols ?: 24, flags?.rows ?: 15, accent)
            val at = spot(route.at(f))
            val hop = if (f < 1f) abs(sin(f * n * 0.9f)) * u * 1.6f else 0f
            drawRect(Color(0xFF1A1230).copy(alpha = 0.45f), Offset(at.x - s * 4f, at.y - s * 0.4f), Size(s * 8f, s * 1.4f))
            if (blocks) {
                // The white arrow every paper map of that world has, turned the way it goes.
                val ahead = spot(route.at((f + 0.02f).coerceAtMost(1f))); val behind = spot(route.at((f - 0.02f).coerceAtLeast(0f)))
                val turned = kotlin.math.atan2(ahead.y - behind.y, ahead.x - behind.x) * 180f / Math.PI.toFloat() + 90f
                val z = u * 0.9f
                withTransform({ rotate((turned / 22.5f).roundToInt() * 22.5f, at) }) {
                    Arrow.forEachIndexed { j, line -> line.forEachIndexed { i, ch -> if (ch != '.') drawRect(if (ch == '#') Color(0xFF14100D) else if (ch == 'w') Color.White else Color(0xFFC8C8C8), Offset(at.x + (i - 3.5f) * z, at.y + (j - 4f) * z), Size(z + 0.5f, z + 0.5f)) } }
                }
            } else sprite(Courier, at.x - s * 4.5f, at.y - s * 8f - hop, s) { if (it == '#') accent else if (it == 'o') onAccent else null }
        } else (exit ?: origin)?.let { p ->
            val at = spot(Offset(p.x, p.y))
            mast(at, u, t, flags?.of(p.code), flags?.cols ?: 24, flags?.rows ?: 15, accent)
        }

        // Clouds pass over everything, with their shadows on the ground.
        if (!still) for (k in 0..2) {
            val span = size.width + u * 40
            val x = ((t * (5 + k * 2) * u * 0.35 + k * 0.41 * span) % span).toFloat() - u * 20
            val y = size.height * (0.16f + 0.27f * k)
            cloud(x + u * 3, y + u * 7, u, Color(0xFF0D1020).copy(alpha = 0.18f))
            cloud(x, y, u, Color.White.copy(alpha = 0.30f))
        }
        if (blocks) return@Canvas
        compass(if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) u * 9f else size.width - u * 9f, size.height - u * 10f, u * 0.8f, accent)
    }
    if (blocks) Canvas(Modifier.fillMaxSize().graphicsLayer {}) { paper(u) }
}

private fun DrawScope.prop(p: Prop, v: MapView, camera: MapCamera, u: Float, bob: Float) {
    val (gx, gy) = WorldMap.gridOf(p.lon, p.lat)
    val x = camera.left(v) + camera.near(gx, v) * v.scale - p.art[0].length * u / 2f
    val y = camera.top(v) + gy * v.scale - p.art.size * u + if (bob > 0.2f) u else 0f
    if (x < -u * 12 || y < -u * 12 || x > size.width || y > size.height) return
    sprite(p.art, x, y, u) { Ink[it] }
}

private fun DrawScope.cloud(x: Float, y: Float, u: Float, color: Color) {
    drawRect(color, Offset(x + u * 3, y), Size(u * 6, u))
    drawRect(color, Offset(x + u, y + u), Size(u * 12, u))
    drawRect(color, Offset(x, y + u * 2), Size(u * 16, u * 2))
}

/** The exit's flag on a mast, waving. */
private fun DrawScope.mast(at: Offset, u: Float, t: Double, flag: ByteArray?, cols: Int, rows: Int, accent: Color) {
    val s = u * 0.72f
    val w = cols / 2
    val h = rows / 2
    val x = at.x
    val y = at.y - s * (h + 7)
    drawRect(Color(0xFF1A1230), Offset(x - s, y - s), Size(s * 3, s * (h + 8)))
    drawRect(ArcadePalette.silver, Offset(x, y), Size(s, s * (h + 7)))
    drawRect(ArcadePalette.yellow, Offset(x - s, y - s * 2), Size(s * 3, s * 2))
    for (i in 0 until w) {
        val wave = (sin(i * 0.75 - t * 5.0) * 0.8 * (i / w.toFloat() + 0.25f)).roundToInt()
        drawRect(Color(0xFF1A1230), Offset(x + s * (i + 1), y + s * (wave - 1)), Size(s * 1.9f, s * (h + 2)))
        for (j in 0 until h) {
            val color = if (flag != null) { val o = (j * 2 * cols + i * 2) * 3; Color(flag[o].toInt() and 255, flag[o + 1].toInt() and 255, flag[o + 2].toInt() and 255) } else if ((i + j) % 2 == 0) accent else ArcadePalette.cream
            drawRect(if (wave > 0) lerp(color, Color.Black, 0.15f) else color, Offset(x + s * (i + 1), y + s * (j + wave)), Size(s + 0.4f, s + 0.4f))
        }
    }
}

private val Arrow = arrayOf("...##...", "..#ww#..", "..#ww#..", ".#wwww#.", ".#wwww#.", "#wwllww#", "#wl##lw#", "##....##")

/** The edge of the paper: pale, worn, never quite straight. */
private fun DrawScope.paper(u: Float) {
    val z = u * 1.1f
    fun edge(n: Int, along: (Int) -> Offset, inward: Offset) {
        for (i in 0 until n) for (d in 0 until 4) {
            val deep = 2 + Overworld.hash(i / 2, n + d / 4) % 2
            if (d > deep) continue
            val h = Overworld.hash(i, d * 31 + n) % 9
            val c = if (d == deep) Color(0xFF8A7048) else if (h < 2) Color(0xFFBFA878) else if (h < 5) Color(0xFFD8C493) else Color(0xFFE6D5A8)
            val at = along(i)
            drawRect(c, Offset(at.x + inward.x * d * z, at.y + inward.y * d * z), Size(z + 0.6f, z + 0.6f))
        }
    }
    val w = (size.width / z).toInt() + 1; val h = (size.height / z).toInt() + 1
    edge(w, { Offset(it * z, 0f) }, Offset(0f, 1f)); edge(w, { Offset(it * z, size.height - z) }, Offset(0f, -1f))
    edge(h, { Offset(0f, it * z) }, Offset(1f, 0f)); edge(h, { Offset(size.width - z, it * z) }, Offset(-1f, 0f))
}

private val Rose = arrayOf("....r....", "....r....", "...rrr...", "...#w#...", "sss#w#sss", "...#w#...", "...sss...", "....s....", "....s....")

private fun DrawScope.compass(x: Float, y: Float, u: Float, accent: Color) = sprite(Rose, x - u * 4.5f, y - u * 4.5f, u) { if (it == 'r') accent else Ink[it] }
