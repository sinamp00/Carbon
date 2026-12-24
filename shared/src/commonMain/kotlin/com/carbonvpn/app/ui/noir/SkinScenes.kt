package com.carbonvpn.app.ui.noir

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = (2 * PI).toFloat()

private fun ease(x: Float): Float = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

// ───────────────────────────── ASCII ─────────────────────────────

/**
 * The world in letters: a globe that turns to the exit country, a lit ring spinning while the VPN
 * connects, and a night sky behind. The idea of small animated pictures made of text comes from
 * ascii.rest (MIT, github.com/bas3line/ascii); the drawing here is Carbon's own.
 */
internal class AsciiScene(private val measurer: TextMeasurer, private val font: FontFamily) : SkinScene {
    private var atlas: Atlas? = null
    private var cols = 0
    private var rows = 0
    private var glyph = IntArray(0)
    private var tone = IntArray(0)
    private var depth = FloatArray(0)
    private var lon = 0.6f
    private var lat = 0.35f
    private var last = -1f

    /** Every letter once in every colour, so a frame is copies and not text layout. */
    private class Atlas(val key: Any, val cw: Int, val ch: Int, val image: ImageBitmap)

    private fun atlas(scope: DrawScope, cw: Int, ch: Int, colors: List<Color>): Atlas {
        val key = Triple(cw, ch, colors)
        atlas?.takeIf { it.key == key }?.let { return it }
        val image = ImageBitmap(cw * GLYPHS.length, ch * colors.size)
        val style = TextStyle(fontFamily = font, fontWeight = FontWeight.Medium, fontSize = with(scope) { (ch * 0.84f).toSp() })
        CanvasDrawScope().draw(scope, scope.layoutDirection, Canvas(image), Size(image.width.toFloat(), image.height.toFloat())) {
            GLYPHS.forEachIndexed { i, letter ->
                val laid = measurer.measure(letter.toString(), style)
                colors.forEachIndexed { row, color ->
                    drawText(laid, color, Offset(i * cw + (cw - laid.size.width) / 2f, row * ch + (ch - laid.size.height) / 2f))
                }
            }
        }
        return Atlas(key, cw, ch, image).also { atlas = it }
    }

    private fun put(col: Int, row: Int, letter: Int, color: Int, z: Float) {
        if (col !in 0 until cols || row !in 0 until rows) return
        val i = row * cols + col
        if (z < depth[i]) return
        depth[i] = z; glyph[i] = letter; tone[i] = color
    }

    override fun draw(scope: DrawScope, f: SkinFrame) = with(scope) {
        val cw = max(4f, size.width / COLS).roundToInt()
        val ch = (cw * 1.78f).roundToInt()
        val nc = ceil(size.width / cw).toInt(); val nr = floor(size.height / ch).toInt()
        if (nc != cols || nr != rows) { cols = nc; rows = nr; glyph = IntArray(nc * nr); tone = IntArray(nc * nr); depth = FloatArray(nc * nr) }
        glyph.fill(0); depth.fill(-9f)
        val c = f.colors
        val palette = listOf(c.line2, lerp(c.line2, c.text3, 0.7f), c.text3, c.text2, lerp(c.accent, c.ground, 0.35f), c.accent, c.text)
        val dt = if (last < 0f) 0f else (f.t - last).coerceIn(0f, 0.2f)
        last = f.t

        val shore = (rows * 0.735f).toInt()
        // Letters fall behind the world like rain on a window; the first of each streak is the brightest.
        for (col in 0 until cols step 2) {
            val speed = 3.2f + scatter(col, 21) * 6f
            val long = 5 + (scatter(col, 22) * 9).toInt()
            val span = shore + long + 6 + (scatter(col, 23) * 22).toInt()
            val head = ((f.t * speed + scatter(col, 24) * span) % span).toInt()
            for (k in 0 until long) {
                val row = head - k
                if (row >= shore) continue
                val letter = 20 + (hash(col * 31 + row, (f.t * (if (k == 0) 9f else 1.4f) + col).toInt()) % 36)
                put(col, row, letter, if (k == 0) (if (f.on) 4 else 2) else if (k < long / 2) 1 else 0, -7f)
            }
        }

        // Stars.
        for (i in 0 until 46) {
            val x = (scatter(i, 1) * cols).toInt(); val y = (scatter(i, 2) * rows * 0.8f).toInt()
            val blink = sin(f.t * (0.6f + scatter(i, 3)) + i)
            put(x, y, if (blink > 0.55f) STAR else DOT, if (blink > 0.7f) 2 else 1, -8f)
        }
        val cx = cols / 2f; val cy = rows * 0.44f
        val r = min(cols * 0.40f, rows * 0.395f * (ch.toFloat() / cw))
        val squash = cw.toFloat() / ch
        // While it connects the ring takes the globe's place, and hands it back.
        val ring = if (f.on) 1f - ease((f.level - 0.86f) / 0.12f) else ease(f.level / 0.22f)
        val spinRing = ring > 0.5f && (f.connecting || f.on) && f.level < 0.985f
        if (spinRing) ring(cx, cy, r, squash, f.t) else globe(f, cx, cy, r, squash, dt)

        sea(f, cx, r, shore)
        wire(f)

        val a = atlas(this, cw, ch, palette)
        val cell = IntSize(cw, ch)
        for (row in 0 until rows) for (col in 0 until cols) {
            val i = row * cols + col
            val g = glyph[i]
            if (g == 0) continue
            drawImage(a.image, IntOffset(g * cw, tone[i] * ch), cell, IntOffset(col * cw, row * ch), cell)
        }
    }

    /** The world stands in a sea of signs: waves that grow towards you, and its light lying broken on them. */
    private fun sea(f: SkinFrame, cx: Float, r: Float, shore: Int) {
        val last = rows - 2
        for (row in shore until last) {
            val near = (row - shore + 1f) / (last - shore)
            for (col in 0 until cols) {
                val x = (col - cx) / (0.35f + near)
                val swell = sin(x * 0.20f + f.t * 1.1f + row * 1.7f) + 0.7f * sin(x * 0.11f - f.t * 0.7f + row * 0.9f) + 0.4f * sin(x * 0.53f + f.t * 1.9f)
                val beam = 1f - abs(col + 0.5f - cx + sin(row * 2.1f + f.t * 1.6f) * (1f + near * 3f)) / (r * (0.42f + near * 0.5f))
                val glow = if (f.on) beam * f.level else beam * 0.35f
                val letter = when { swell > 1.15f -> CARET; swell > 0.35f -> TILDE; swell > -0.5f -> DASH; swell > -1.1f -> DOT; else -> 0 }
                val color = when { glow > 0.45f && swell > 0.2f -> 6; glow > 0.12f -> if (swell > 0f) 5 else 4; swell > 1.15f -> 3; swell > 0.2f -> 2; else -> 1 }
                put(col, row, letter, color, 8f)
            }
        }
    }

    /** The last line: the way from home to the exit, with what travels on it. */
    private fun wire(f: SkinFrame) {
        val row = rows - 1
        val from = (f.origin ?: "").uppercase().take(2); val to = if (f.on) (f.exit ?: "").uppercase().take(2) else ""
        for (col in 0 until cols) put(col, row, 0, 0, 9f)
        val left = 1; val right = cols - 2
        from.forEachIndexed { k, l -> GLYPHS.indexOf(l).takeIf { it > 0 }?.let { put(left + k, row, it, 3, 10f) } }
        to.forEachIndexed { k, l -> GLYPHS.indexOf(l).takeIf { it > 0 }?.let { put(right - 1 + k, row, it, 6, 10f) } }
        val a = left + 3; val b = right - 3
        val reach = a + ((b - a) * f.level).toInt()
        for (col in a..b) {
            if (col > reach) { put(col, row, DOT, 1, 10f); continue }
            val out = (col - f.t * 11f).mod(9f); val back = (col + f.t * 8f).mod(17f)
            put(col, row, when { f.connecting && col == reach -> GLYPHS.indexOf('>'); out < 1f -> GLYPHS.indexOf('>'); f.on && back < 1f -> GLYPHS.indexOf('<'); else -> DASH }, if (out < 1f || (f.on && back < 1f) || col == reach) 6 else 4, 10f)
        }
    }

    private fun globe(f: SkinFrame, cx: Float, cy: Float, r: Float, squash: Float, dt: Float) {
        val dots = f.globe
        val exit = f.exit?.uppercase()?.let { dots?.anchors?.get(it) }
        if (f.on && exit != null) {
            val toLon = atan2(exit[0], exit[2]) + sin(f.t * 0.3f) * 0.16f
            val toLat = asin(exit[1].coerceIn(-1f, 1f)).coerceIn(-0.4f, 0.8f)
            var d = toLon - lon
            while (d > PI) d -= TAU
            while (d < -PI) d += TAU
            val k = if (dt == 0f) 1f else 1f - exp(-dt * 2.2f)
            lon += d * k; lat += (toLat - lat) * k
        } else {
            lon += dt * 0.22f; lat += (0.35f - lat) * 0.04f
        }
        // The sea: a ball lit from the upper left.
        val top = floor(cy - r * squash).toInt(); val bottom = ceil(cy + r * squash).toInt()
        for (row in top..bottom) for (col in floor(cx - r).toInt()..ceil(cx + r).toInt()) {
            val x = (col + 0.5f - cx) / r; val y = (row + 0.5f - cy) / (r * squash)
            val d = x * x + y * y
            if (d > 1f) continue
            val z = sqrt(1f - d)
            val light = (-0.5f * x - 0.55f * y + 0.67f * z).coerceIn(0f, 1f)
            // Mostly empty, or the land would not stand out.
            if (d > 0.93f) put(col, row, COLON, if (x + y < 0f) 4 else 1, 0f) else if ((col + row * 2) % 3 == 0) put(col, row, if (light > 0.75f) TILDE else DOT, 0, 0f)
        }
        if (dots == null) return
        val cl = cos(lon); val sl = sin(lon); val ca = cos(lat); val sa = sin(lat)
        val lit = if (f.on) f.exit?.uppercase()?.let { dots.index[it] } ?: -1 else -1
        for (i in dots.x.indices) {
            val z1 = dots.x[i] * sl + dots.z[i] * cl
            val z = dots.y[i] * sa + z1 * ca
            if (z < 0.06f) continue
            val x = dots.x[i] * cl - dots.z[i] * sl
            val y = dots.y[i] * ca - z1 * sa
            val here = dots.country[i] == lit
            val light = (-0.5f * x + 0.55f * y + 0.67f * z).coerceIn(0f, 1f)
            put(
                floor(cx + x * r).toInt(), floor(cy - y * r * squash).toInt(),
                if (here) AT else LAND + (light * 4.99f).toInt(), if (here) 6 else if (f.on) (if (light > 0.35f) 5 else 4) else if (light > 0.4f) 3 else 2,
                if (here) 3f else 1f + light,
            )
        }
        if (f.on && exit != null) {
            val z1 = exit[0] * sl + exit[2] * cl
            val x = cx + (exit[0] * cl - exit[2] * sl) * r; val y = cy - (exit[1] * ca - z1 * sa) * r * squash
            // A small country is one letter wide, so a mark blinks on it.
            val phase = (f.t * 0.9f) % 1f
            put(floor(x).toInt(), floor(y).toInt(), if (phase < 0.6f) AT else PLUS, 6, 5f)
            f.exit.uppercase().take(2).forEachIndexed { k, letter ->
                val g = GLYPHS.indexOf(letter)
                for (pad in if (k == 0) -1..0 else 0..1) put(floor(x).toInt() + 3 + k + pad, floor(y).toInt() - 1, 0, 6, 7f)
                if (g > 0) put(floor(x).toInt() + 3 + k, floor(y).toInt() - 1, g, 6, 8f)
            }
            for (k in 0 until 12) {
                val a = k / 12f * TAU
                put(floor(x + cos(a) * (1.5f + phase * 5f)).toInt(), floor(y + sin(a) * (1.5f + phase * 5f) * squash).toInt(), DOT, 5, 4f)
            }
        }
        // Something small goes round it.
        for (k in 0 until if (f.on) 9 else 3) {
            val a = f.t * 0.8f - k * 0.09f
            val z = sin(a)
            put(floor(cx + cos(a) * r * 1.22f).toInt(), floor(cy + (z * 0.34f - cos(a) * 0.3f) * r * squash).toInt(), if (k == 0) STAR else DOT, if (k == 0) 6 else 4, if (z > 0) 6f - k * 0.1f else -1f)
        }
    }

    private fun ring(cx: Float, cy: Float, r: Float, squash: Float, t: Float) {
        val a = t * 1.5f; val b = t * 0.85f
        val sa = sin(a); val ca = cos(a); val sb = sin(b); val cb = cos(b)
        var u = 0f
        while (u < TAU) {
            val cu = cos(u); val su = sin(u)
            var v = 0f
            while (v < TAU) {
                val cv = cos(v); val sv = sin(v)
                val ring = 1f + 0.46f * cv
                val x0 = ring * cu; val y0 = ring * su; val z0 = 0.46f * sv
                val y1 = y0 * ca - z0 * sa; val z1 = y0 * sa + z0 * ca
                val x2 = x0 * cb - y1 * sb; val y2 = x0 * sb + y1 * cb
                val nx0 = cv * cu; val ny0 = cv * su
                val ny1 = ny0 * ca - sv * sa; val nz1 = ny0 * sa + sv * ca
                val nx2 = nx0 * cb - ny1 * sb; val ny2 = nx0 * sb + ny1 * cb
                val light = (-0.45f * nx2 - 0.55f * ny2 + 0.7f * nz1).coerceIn(0f, 1f)
                val p = 3.2f / (3.2f - z1)
                put(
                    floor(cx + x2 * p * r * 0.62f).toInt(), floor(cy + y2 * p * r * 0.62f * squash).toInt(),
                    SHADE + (light * 7.99f).toInt(), if (light > 0.7f) 6 else if (light > 0.3f) 5 else 4, 2f + z1,
                )
                v += 0.16f
            }
            u += 0.055f
        }
    }

    private companion object {
        const val COLS = 70f

        /** A blank, then the sky, then the land from dim to bright, then the ring's eight shades. */
        const val GLYPHS = " .:~*+@" + "-=o%#" + ".,-=+*#@" + "ABCDEFGHIJKLMNOPQRSTUVWXYZ" + "0123456789" + "^><"
        const val DOT = 1
        const val COLON = 2
        const val TILDE = 3
        const val STAR = 4
        const val PLUS = 5
        const val AT = 6
        const val LAND = 7
        const val SHADE = 12
        const val DASH = 7
        const val CARET = 56
    }
}
