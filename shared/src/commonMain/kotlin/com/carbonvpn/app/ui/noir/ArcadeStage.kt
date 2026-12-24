package com.carbonvpn.app.ui.noir

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Fireworks last this many ticks. */
internal const val PARTY_OVER = 90

private const val Under = 36
private const val ShaftL = 35
private const val ShaftR = 92
private const val Bore = 13
private const val Deep = 25
private const val WallX = 64
private const val WallW = 20

/** The courier, who digs its way under the wall. */
private val Critter = arrayOf(
    ".########.",
    "##########",
    "##wo##wo##",
    "##oo##oo##",
    "##########",
    "##m####m##",
    "###oooo###",
    "##########",
    ".########.",
    ".##....##.",
)

internal fun hash(a: Int, b: Int): Int { var h = a * 374761393 + b * 668265263; h = (h xor (h ushr 13)) * 1274126177; return (h xor (h ushr 16)) and 0x7fffffff }

/**
 * The scene on the pixel-art home. What never moves is painted once, a pixel to a block, and stretched;
 * [draw] adds the rest: the light, the smoke, the guard, the digging, the parcels and the fireworks.
 */
internal class ArcadeStage(size: Size) : PixelStage(size) {
    private val ground = rows - Under
    private val tall = min(50, ground - 14)
    private val top = ground - tall
    private val floor = ground + Deep
    private val roof = floor - Bore

    private val shade = Color(0xFF12162E)
    private val soil = Color(0xFF3B2033)
    private val mortar = Color(0xFF5E2826)

    override fun paintStill(px: (Int, Int, Int, Int, Color) -> Unit) {
        // The sky darkens upwards; each step dissolves into the next.
        val sky = listOf(Color(0xFF0B0E20), Color(0xFF10152C), Color(0xFF161D3B), Color(0xFF1C2749), Color(0xFF263459), Color(0xFF354069))
        for (y in 0 until ground) for (x in 0 until Cols) {
            val f = y / ground.toFloat() * (sky.size - 1)
            val i = f.toInt()
            val part = f - i
            val dither = ((x % 2) * 2 + (if ((x + y) % 2 == 0) 0 else 1) + (y % 2)) / 4f
            px(x, y, 1, 1, sky[if (part > 0.55f + dither * 0.4f) min(i + 1, sky.lastIndex) else i])
        }
        // The Milky Way, a slanting band of faint dots.
        for (i in 0 until 150) {
            val x = hash(i, 91) % Cols
            val y = (ground * 0.52f - x * 0.24f).toInt() + hash(i, 92) % 13 - 6
            if (y in 1 until ground - 12) px(x, y, 1, 1, (if (i % 5 == 0) ArcadePalette.haze else Color(0xFF3A4570)))
        }
        // The moon, round by the row, with seas and a dark limb.
        val my = max(9, ground / 6)
        for (dy in -7..7) for (dx in -7..7) {
            val d = dx * dx + dy * dy
            if (d <= 52) px(48 + dx, my + dy, 1, 1, when {
                dx > 3 && d > 30 -> Color(0xFFD9A98B)
                (dx + 2) * (dx + 2) + (dy + 2) * (dy + 2) <= 4 || (dx - 2) * (dx - 2) + (dy - 3) * (dy - 3) <= 2 || (dx == 2 && dy == -4) -> Color(0xFFE8B495)
                else -> ArcadePalette.peach
            })
            else if (d in 53..88 && (dx + dy) % 2 == 0) px(48 + dx, my + dy, 1, 1, Color(0xFF3B3B5C))
        }
        // Three ranges of hills, the nearest with a tree line.
        for (x in 0 until Cols) {
            val a = (17 + 6 * sin(x * 0.052f + 1f) + 3 * sin(x * 0.17f)).roundToInt()
            val b = (11 + 4.5f * sin(x * 0.075f + 4f) + 2 * sin(x * 0.23f + 1f)).roundToInt()
            val c = (6 + 2.6f * sin(x * 0.11f) + 1.6f * sin(x * 0.31f + 2f)).roundToInt()
            px(x, ground - a, 1, a, Color(0xFF2A3767)); if (a > 21) px(x, ground - a, 1, 2, Color(0xFF7D8BB8))
            px(x, ground - b, 1, b, Color(0xFF22305C))
            px(x, ground - c, 1, c, Color(0xFF1A2650))
            if (x % 5 == 2) { val t = 3 + hash(x, 5) % 4; for (k in 0 until t) px(x - k / 2, ground - c - t + k, 1 + k / 2 * 2, 1, Color(0xFF1A2650)) }
        }
        // The earth in its layers, with stones, bones, roots and gems.
        px(0, ground, Cols, Under, soil)
        for (x in 0 until Cols) {
            px(x, ground + 15 + (1.6f * sin(x * 0.13f)).roundToInt(), 1, Under, Color(0xFF301A2C))
            px(x, ground + 29 + (1.4f * sin(x * 0.19f + 2f)).roundToInt(), 1, Under, Color(0xFF251425))
        }
        px(0, ground, Cols, 2, Color(0xFF00A35C))
        px(0, ground + 2, Cols, 1, ArcadePalette.forest)
        for (x in 0 until Cols) { val d = hash(x, 3) % 4; if (d > 1) px(x, ground + 3, 1, d - 1, ArcadePalette.forest); if (hash(x, 8) % 5 == 0) px(x, ground - 1, 1, 1, Color(0xFF00C46A)) }
        for (i in 0 until 62) {
            val x = hash(i, 21) % Cols
            val y = ground + 6 + hash(i, 33) % (Under - 7)
            when (i % 5) { 0 -> { px(x, y, 3, 2, ArcadePalette.slate); px(x, y, 2, 1, Color(0xFF7D746A)) }; 1 -> px(x, y, 2, 1, Color(0xFF5A3347)); else -> px(x, y, 1, 1, Color(0xFF52304A)) }
        }
        for ((x, d) in listOf(4 to 9, 29 to 7, 58 to 8, 88 to 6, 140 to 9)) for (k in 0 until d) px(x + (sin(k * 0.9f) * 1.4f).roundToInt(), ground + 3 + k, 1, 1, Color(0xFF6E4A3A))
        // A sleeping fossil.
        val fx = 8; val fy = ground + 21
        px(fx, fy, 5, 4, ArcadePalette.silver); px(fx + 1, fy + 1, 1, 1, soil); px(fx + 3, fy + 1, 1, 1, soil); px(fx + 1, fy + 3, 3, 1, soil)
        for (k in 0..3) { px(fx + 7 + k * 3, fy, 1, 4, ArcadePalette.silver); px(fx + 6 + k * 3, fy + 2, 3, 1, ArcadePalette.silver) }

        // The far city, dark until someone gets through.
        for ((x, w, h) in City) { px(x, ground - h, w, h, shade); px(x, ground - h, w, 1, Color(0xFF27305A)) }
        px(108, ground - 32, 1, 5, Color(0xFF27305A))

        // Home: a cottage, its fence, a tree, a letter box.
        px(8, ground - 13, 20, 13, Color(0xFF8A7F74)); px(8, ground - 13, 20, 1, Color(0xFF6B6259)); px(8, ground - 2, 20, 2, ArcadePalette.slate)
        for (y in 0..2) for (x in 0..3) px(10 + x * 5 + y % 2 * 2, ground - 11 + y * 4, 2, 1, Color(0xFF7A7066))
        for (k in 0..8) { px(5 + k, ground - 14 - k, 26 - k * 2, 1, if (k % 3 == 2) Color(0xFF8E4330) else ArcadePalette.brick) }
        px(23, ground - 25, 4, 7, Color(0xFF7C3A2C)); px(22, ground - 26, 6, 1, ArcadePalette.slate)
        px(20, ground - 9, 6, 9, Color(0xFF4A2A22)); px(21, ground - 8, 4, 8, Color(0xFF6E4030)); px(24, ground - 4, 1, 1, ArcadePalette.yellow)
        px(10, ground - 9, 7, 6, Color(0xFF4A2A22))
        px(1, ground - 9, 2, 9, Color(0xFF5B3A2E)); for ((x, y, w) in listOf(Triple(-3, 19, 10), Triple(-4, 17, 12), Triple(-4, 14, 12), Triple(-2, 11, 8))) px(x, ground - y, w, 3, ArcadePalette.forest)
        px(-1, ground - 18, 3, 1, Color(0xFF00C46A)); px(3, ground - 15, 3, 1, Color(0xFF00C46A)); px(5, ground - 13, 1, 1, ArcadePalette.red); px(0, ground - 13, 1, 1, ArcadePalette.red)
        px(31, ground - 7, 1, 7, ArcadePalette.slate); px(29, ground - 9, 5, 3, ArcadePalette.blue); px(33, ground - 11, 1, 2, ArcadePalette.red)

        // The wall: courses of brick, moss at the foot, a barred window, battlements.
        for (y in 0 until tall) for (x in 0 until WallW) {
            val row = y / 4
            val seam = y % 4 == 3 || (x + row % 2 * 4) % 8 == 7
            val h = hash((x + row % 2 * 4) / 8 + row * 7, row)
            px(WallX + x, top + y, 1, 1, when {
                seam -> mortar
                y > tall - 7 && hash(x, y) % 9 < 7 - (tall - y) -> ArcadePalette.forest
                x > WallW - 4 -> Color(0xFF8E4330)
                y % 4 == 0 -> Color(0xFFC4694A)
                h % 7 == 0 -> Color(0xFF94452F)
                else -> ArcadePalette.brick
            })
        }
        px(WallX - 3, top - 3, WallW + 6, 3, ArcadePalette.slate); px(WallX - 3, top - 3, WallW + 6, 1, Color(0xFF7D746A))
        for (k in 0..4) { px(WallX - 3 + k * 6 - k / 4, top - 6, 3, 3, ArcadePalette.slate); px(WallX - 3 + k * 6 - k / 4, top - 6, 3, 1, Color(0xFF7D746A)) }
        px(WallX + 7, top + 9, 6, 7, shade); for (k in 0..2) px(WallX + 7 + k * 2, top + 9, 1, 7, ArcadePalette.slate); px(WallX + 6, top + 16, 8, 1, ArcadePalette.slate)
        // A sign: no way through.
        px(WallX + 5, top + 23, 10, 6, ArcadePalette.cream); px(WallX + 6, top + 25, 8, 2, ArcadePalette.red); px(WallX + 5, top + 23, 10, 1, ArcadePalette.silver)

        // The mast and its stone.
        px(MAST - 3, ground - 2, 7, 2, ArcadePalette.slate); px(MAST - 2, ground - 3, 5, 1, Color(0xFF7D746A))
        px(MAST, ground - 36, 1, 34, ArcadePalette.silver); px(MAST - 1, ground - 38, 3, 2, ArcadePalette.yellow)
    }

    override fun paintMoving(
        px: (Int, Int, Int, Int, Color) -> Unit,
        tick: Int,
        dug: Float,
        on: Boolean,
        connecting: Boolean,
        party: Int,
        flag: ByteArray?,
        flagCols: Int,
        flagRows: Int,
        accent: Color,
        onAccent: Color,
    ) {

        // Stars: some blink, a few are crosses, and now and then one falls.
        for (i in 0 until 40) {
            val x = hash(i, 7) % Cols
            val y = 1 + hash(i, 13) % max(1, ground - 26)
            val blink = (tick / 5 + i * 5) % 19
            px(x, y, 1, 1, if (blink == 0) Color.White else if (i % 3 == 0) ArcadePalette.silver.copy(alpha = 0.75f) else ArcadePalette.haze.copy(alpha = 0.75f))
            if (i % 9 == 0 && blink < 3) { val c = Color.White.copy(alpha = if (blink == 1) 0.7f else 0.3f); px(x - 1, y, 1, 1, c); px(x + 1, y, 1, 1, c); px(x, y - 1, 1, 1, c); px(x, y + 1, 1, 1, c) }
        }
        val fall = tick % 210
        if (fall < 14) for (k in 0 until 7) px(100 - fall * 4 + k * 2, 4 + fall * 2 - k, 2, 1, Color.White.copy(alpha = 0.8f - k * 0.11f))
        // Clouds cross slowly, behind the wall.
        for (k in 0..2) {
            val x = (tick / (5 + k * 2) + k * 71) % (Cols + 40) - 26
            val y = ground / 5 + k * (ground / 7)
            val c = Color(0xFF44527F).copy(alpha = 0.55f)
            px(x + 5, y, 7, 1, c); px(x + 2, y + 1, 15, 1, c); px(x, y + 2, 22, 2, c); px(x + 3, y + 4, 14, 1, c.copy(alpha = 0.3f))
        }
        // Bats above the battlements.
        if (!on) for (k in 0..1) {
            val x = (tick / 2 + k * 83) % (Cols + 30) - 10
            val y = top - 14 - k * 7 + (sin((tick + k * 9) * 0.22f) * 3).roundToInt()
            val up = tick / 2 % 2 == 0
            px(x, y, 2, 1, Color(0xFF0B0E20)); px(x - 2, if (up) y - 1 else y + 1, 2, 1, Color(0xFF0B0E20)); px(x + 2, if (up) y - 1 else y + 1, 2, 1, Color(0xFF0B0E20))
        }

        // City lights: a few by night, all of them for a guest.
        City.forEachIndexed { b, (x, w, h) ->
            for (j in 0 until (h - 3) / 3) for (i in 0 until (w - 1) / 2) {
                val s = hash(b * 31 + i, j)
                val lit = if (on) s % 10 < 8 || (s + tick / 14) % 13 == 0 else s % 10 == 0
                if (lit) px(x + 1 + i * 2, ground - h + 3 + j * 3, 1, 1, if (on) (if (s % 4 == 0) ArcadePalette.blue else if (s % 7 == 0) ArcadePalette.pink else ArcadePalette.yellow) else Color(0xFF8A7440))
            }
        }
        px(108, ground - 33, 1, 1, if (tick / 7 % 2 == 0) ArcadePalette.red else Color(0xFF5A1530))

        // The watchtower's lamp sweeps the near side; once the tunnel is through it looks the wrong way.
        px(WallX + 9, top - 11, 2, 5, ArcadePalette.silver); px(WallX + 7, top - 14, 6, 4, Color(0xFF3B4470)); px(WallX + 8, top - 13, 4, 2, if (on) ArcadePalette.green else ArcadePalette.yellow)
        if (!on) {
            val swing = sin(tick * 0.035f)
            val ax = WallX + 8f
            val ay = top - 12f
            val angle = PI.toFloat() * (0.80f + 0.12f * swing)
            for (y in top - 11 until ground) for (x in 0 until WallX) {
                if ((x + y) % 2 != 0) continue
                val dx = x - ax
                val dy = y - ay
                val off = abs(kotlin.math.atan2(dy, dx) - angle)
                if (off < 0.10f) px(x, y, 1, 1, ArcadePalette.yellow.copy(alpha = if (off < 0.05f) 0.26f else 0.14f))
            }
        }
        // Torches on the wall.
        for (x in intArrayOf(WallX + 1, WallX + WallW - 3)) {
            px(x, top + 14, 2, 4, Color(0xFF6E4030))
            val f = hash(tick / 2, x) % 3
            px(x - 1, top + 10 + f % 2, 4, 4 - f % 2, ArcadePalette.orange); px(x, top + 9 + f, 2, 3, ArcadePalette.yellow); px(x + f - 1, top + 8, 1, 1, ArcadePalette.red)
        }
        // The guard walks his round; when the courier is through he only wonders.
        val lap = WallW - 2
        val walk = if (on) lap / 2 else (tick / 3 % (lap * 2)).let { if (it < lap) it else lap * 2 - it }
        val gx = WallX - 1 + walk
        if (abs(gx + 1 - (WallX + 9)) > 2 || on) {
            val g = if (on) WallX + 14 else gx
            px(g, top - 9, 3, 2, Color(0xFF27305A)); px(g, top - 7, 3, 2, ArcadePalette.peach); px(g, top - 5, 3, 2, ArcadePalette.plum); px(g + if (tick / 3 % 2 == 0 && !on) 0 else 2, top - 4, 1, 1, shade)
            if (on && tick / 10 % 4 != 3) { px(g + 1, top - 17, 3, 1, ArcadePalette.cream); px(g + 3, top - 16, 1, 2, ArcadePalette.cream); px(g + 2, top - 14, 1, 1, ArcadePalette.cream); px(g + 2, top - 12, 1, 1, ArcadePalette.cream) }
        }

        // The cottage: a window with someone home, and smoke.
        val glow = if (tick / 23 % 7 == 6) ArcadePalette.orange else ArcadePalette.yellow
        px(11, ground - 8, 5, 4, glow); px(13, ground - 8, 1, 4, Color(0xFF4A2A22)); px(11, ground - 6, 5, 1, Color(0xFF4A2A22))
        for (k in 0..3) {
            val f = (tick + k * 12) % 48
            px(24 + (sin((tick + k * 12) * 0.12f) * (1 + f / 14)).roundToInt(), ground - 28 - f / 3, 1 + f / 16, 1 + f / 16, ArcadePalette.silver.copy(alpha = (0.55f - f / 90f).coerceAtLeast(0f)))
        }
        // Fireflies.
        for (k in 0..5) {
            val x = 32 + hash(k, 40) % 28 + (sin(tick * 0.06f + k * 2) * 4).roundToInt()
            val y = ground - 4 - hash(k, 41) % 9 + (cos(tick * 0.08f + k) * 2).roundToInt()
            if ((tick / 4 + k * 3) % 9 < 5) px(x, y, 1, 1, Color(0xFFD6FF7A))
        }
        // Gems glint in the earth.
        for ((k, spot) in Gems.withIndex()) {
            val (x, y, color) = spot
            px(x, ground + y, 3, 1, color); px(x + 1, ground + y - 1, 1, 3, color); px(x + 1, ground + y, 1, 1, Color.White.copy(alpha = if ((tick / 4 + k * 5) % 14 < 2) 1f else 0.35f))
        }

        // The tunnel: down, along, up.
        val along = ShaftR + Bore - ShaftL
        val length = Deep + along + Deep
        val at = (dug * length).roundToInt()
        val hollow = Color(0xFF0A0C18)
        val rim = if (on) accent else ArcadePalette.haze
        val n = Critter.size
        var hx = ShaftL + 1
        var hy = ground - n
        if (at > 0) {
            val down = min(at, Deep)
            val level = (at - Deep).coerceIn(0, along)
            val up = (at - Deep - along).coerceIn(0, Deep)
            px(ShaftL - 1, ground, Bore + 2, down + 1, rim)
            if (level > 0) px(ShaftL - 1, roof - 1, max(level, Bore) + 2, Bore + 2, rim)
            if (up > 0) px(ShaftR - 1, floor - up, Bore + 2, up, rim)
            px(ShaftL, ground, Bore, down, hollow)
            if (level > 0) px(ShaftL, roof, max(level, Bore), Bore, hollow)
            if (up > 0) px(ShaftR, floor - up, Bore, up, hollow)
            // Ladders in the shafts, timbers and lanterns along the way.
            val wood = Color(0xFF6E4030)
            for (y in ground + 1 until ground + down step 3) px(ShaftL + 1, y, 3, 1, wood)
            if (down > 2) { px(ShaftL + 1, ground, 1, down, wood); px(ShaftL + 3, ground, 1, down, wood) }
            if (up > 2) { for (y in floor - up until floor step 3) px(ShaftR + Bore - 4, y, 3, 1, wood); px(ShaftR + Bore - 4, floor - up, 1, up, wood); px(ShaftR + Bore - 2, floor - up, 1, up, wood) }
            for (x in ShaftL + Bore + 3 until ShaftL + level - 2 step 13) {
                if (x >= ShaftR - 2) break
                px(x, roof, 1, Bore, wood); px(x - 1, roof, 3, 1, wood)
                val warm = if ((tick / 3 + x) % 11 == 0) 0.14f else 0.22f
                px(x + 4, roof + 1, 5, 4, ArcadePalette.orange.copy(alpha = warm)); px(x + 5, roof + 1, 3, 3, ArcadePalette.orange.copy(alpha = warm)); px(x + 6, roof, 1, 1, ArcadePalette.slate); px(x + 6, roof + 1, 1, 2, ArcadePalette.yellow)
            }
            if (level > Bore) for (x in ShaftL + 1 until ShaftL + level - 1 step 3) px(x, floor - 1, 2, 1, Color(0xFF3F3448))
            hx = when { up > 0 -> ShaftR + 1; level > Bore -> ShaftL + level - n - 1; else -> ShaftL + 2 }
            hy = when { up > 0 -> floor - max(up, n); level > 0 -> floor - n - 1; else -> ground + down - n }
            if (on) {
                // Parcels, each with its string, going out and coming back.
                val colors = listOf(accent, ArcadePalette.blue, ArcadePalette.pink, ArcadePalette.green, ArcadePalette.orange)
                for (k in 0 until 11) {
                    val s = (tick * 2 + k * length / 11) % length
                    val home = k % 3 == 2
                    val p = if (home) length - 1 - s else s
                    val lane = if (home) 7 else 2
                    val (x, y) = when {
                        p < Deep - Bore / 2 -> ShaftL + lane + 2 to ground + p
                        p < Deep + along - Bore / 2 -> ShaftL + (p - Deep + Bore / 2) to roof + lane + 1
                        else -> ShaftR + lane to floor - Bore / 2 - (p - Deep - along + Bore / 2)
                    }
                    if (y > ground && p < at - 3) { val c = colors[k % 5]; px(x, y, 4, 3, c); px(x, y + 2, 4, 1, lerp(c, Color.Black, 0.35f)); px(x + 1, y, 1, 3, lerp(c, Color.White, 0.55f)) }
                }
            }
        }

        // The exit country's flag goes up.
        val risen = if (on) ((dug - 0.8f) * 5f).coerceIn(0f, 1f) else 0f
        if (risen > 0f) {
            val fy = ground - 5 - flagRows - ((36 - flagRows - 6) * risen).roundToInt()
            for (i in 0 until min(flagCols, Cols - MAST - 2)) {
                val f = sin(i * 0.42f - tick * 0.5f)
                val wave = (f * min(1.6f, i * 0.16f)).roundToInt()
                for (j in 0 until flagRows) {
                    val color = if (flag != null) {
                        val o = (j * flagCols + i) * 3
                        Color(flag[o].toInt() and 255, flag[o + 1].toInt() and 255, flag[o + 2].toInt() and 255)
                    } else if ((i / 3 + j / 3) % 2 == 0) accent else ArcadePalette.cream
                    px(MAST + 1 + i, fy + j + wave, 1, 1, if (f > 0.5f) lerp(color, Color.Black, 0.18f) else if (f < -0.6f) lerp(color, Color.White, 0.14f) else color)
                }
            }
        }

        // The courier.
        val there = on && dug >= 1f
        if (there) { hx = MAST + 8; hy = ground - n - if (party < PARTY_OVER) (if (tick / 3 % 2 == 0) 3 else 0) else if (tick / 4 % 11 == 0) 2 else 0 }
        val shut = tick % 34 < 2
        val step = tick / 2 % 2 == 0
        px(hx + 1, if (at > 0 && !there) hy + n - 1 else ground - 1, n - 2, 1, Color.Black.copy(alpha = 0.25f))
        Critter.forEachIndexed { j, line ->
            line.forEachIndexed { i, ch ->
                val color = when (ch) {
                    '#' -> if (j == n - 2 || i == 9) lerp(accent, Color.Black, 0.18f) else if (j == 0) lerp(accent, Color.White, 0.3f) else accent
                    'o' -> if (shut && j < 4) accent else onAccent
                    'w' -> if (shut) accent else Color.White
                    'm' -> if (on) onAccent else accent
                    else -> null
                }
                if (color != null && !(connecting && step && j == n - 1 && i < 4)) px(hx + i, hy + j, 1, 1, color)
            }
        }
        if (connecting) {
            // A helmet with a lamp, a pick that swings, and what it knocks loose.
            px(hx, hy - 1, 10, 2, ArcadePalette.orange); px(hx + 2, hy - 2, 6, 1, ArcadePalette.orange); px(hx + 8, hy - 1, 2, 2, ArcadePalette.cream)
            for (k in 1..5) px(hx + 9 + k, hy + 1 - k / 3, 1, 1 + k / 2, ArcadePalette.yellow.copy(alpha = 0.3f - k * 0.04f))
            val swing = tick / 2 % 3
            if (swing == 0) { px(hx + 9, hy + 1, 1, 6, Color(0xFF8E5A3C)); px(hx + 7, hy, 5, 1, ArcadePalette.silver) }
            else if (swing == 1) { for (k in 0..4) px(hx + 9 + k, hy + 6 - k, 1, 1, Color(0xFF8E5A3C)); px(hx + 12, hy, 1, 4, ArcadePalette.silver); px(hx + 13, hy + 2, 1, 2, ArcadePalette.silver) }
            else { px(hx + 9, hy + 6, 5, 1, Color(0xFF8E5A3C)); px(hx + 13, hy + 4, 1, 5, ArcadePalette.silver) }
            if (at > 4) for (k in 0 until 9) {
                val age = (tick + k) % 5
                px(hx + 11 + hash(tick / 5, k) % 6 - age / 2, hy + 2 + hash(k, tick / 5) % 6 + age, 1, 1, listOf(ArcadePalette.peach, ArcadePalette.brick, Color(0xFF6B3B55))[k % 3])
            }
        }

        // Through! Fireworks over the city.
        if (there && party < PARTY_OVER) for (k in 0..4) {
            val age = party - k * 15
            if (age !in 0..32) continue
            val cx = 90 + k * 29 % 44
            val cy = 22 + hash(k, 62) % max(4, ground / 4)
            val color = listOf(accent, ArcadePalette.pink, ArcadePalette.blue, ArcadePalette.green, ArcadePalette.orange)[k]
            if (age < 8) { px(cx, ground - 20 - (ground - 20 - cy) * age / 8, 1, 3, ArcadePalette.cream); continue }
            val r = (age - 8) * 0.8f
            val fade = (1f - (age - 8) / 25f).coerceIn(0f, 1f)
            val drop = (age - 8) * (age - 8) * 0.012f
            if (age < 12) px(cx - 2, cy - 2, 5, 5, Color.White.copy(alpha = 0.7f - (age - 8) * 0.15f))
            for (a in 0 until 18) {
                val th = a / 18f * 2 * PI.toFloat()
                val big = if (age < 20) 2 else 1
                px((cx + cos(th) * r).roundToInt(), (cy + sin(th) * r + drop).roundToInt(), big, big, color.copy(alpha = fade))
                // Each spark drags a tail.
                for (q in 1..3) px((cx + cos(th) * (r - q * 1.5f)).roundToInt(), (cy + sin(th) * (r - q * 1.5f) + drop).roundToInt(), 1, 1, color.copy(alpha = fade * (0.6f - q * 0.16f)))
                if (a % 2 == 0) px((cx + cos(th + 0.17f) * r * 0.5f).roundToInt(), (cy + sin(th + 0.17f) * r * 0.5f + drop).roundToInt(), 1, 1, Color.White.copy(alpha = fade))
            }
        }
    }

    private companion object {
        const val MAST = 113
        /** The far city's blocks: where, how wide, how tall. */
        val City = listOf(Triple(87, 7, 16), Triple(95, 9, 22), Triple(105, 7, 27), Triple(113, 8, 18), Triple(122, 9, 25), Triple(132, 6, 15), Triple(138, 7, 21))
        val Gems = listOf(Triple(22, 13, ArcadePalette.blue), Triple(56, 30, ArcadePalette.pink), Triple(118, 12, ArcadePalette.green), Triple(130, 26, ArcadePalette.blue), Triple(82, 32, ArcadePalette.yellow), Triple(6, 31, ArcadePalette.pink))
    }
}
