package com.carbonvpn.app.ui.widget

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.carbonvpn.app.data.map.WorldMap
import com.carbonvpn.app.domain.model.AppDesign
import com.carbonvpn.app.domain.model.NoirPrefs
import com.carbonvpn.app.ui.map.FlagPaint
import com.carbonvpn.app.ui.map.MapDots
import com.carbonvpn.app.ui.noir.ArcadePalette
import com.carbonvpn.app.ui.noir.NoirColors
import com.carbonvpn.app.ui.noir.NoirFlagData
import com.carbonvpn.app.ui.noir.NoirPalette
import com.carbonvpn.app.ui.noir.NoirSkins
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** The pictures of the home-screen widgets, drawn off screen with what the app itself draws with. */
object WidgetArt {
    class Look(val ground: Color, val ink: Color, val dim: Color, val accent: Color)

    /** The colours of a design built on Noir's layout, or null for the others. */
    fun noirColors(design: AppDesign, prefs: NoirPrefs, dark: Boolean = true): NoirColors? = when {
        design == AppDesign.Noir -> NoirPalette.of(prefs, dark)
        design == AppDesign.Arcade -> ArcadePalette.of(prefs)
        else -> NoirSkins.colors(design, prefs)
    }

    private fun picture(w: Int, h: Int, corner: Float, density: Float, draw: DrawScope.() -> Unit): ImageBitmap {
        val image = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(image), Size(w.toFloat(), h.toFloat())) {
            val round = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(corner))) }
            clipPath(round) { draw() }
        }
        return image
    }

    /** The dotted world; connected, it closes in on the way from Iran to the exit country in its flag's colours. */
    suspend fun world(exit: String?, w: Int, h: Int, corner: Float, density: Float, look: Look): ImageBitmap? {
        val dots = MapDots.load(WorldMap.countries()) ?: return null
        val flags = NoirFlagData.load()
        return picture(w, h, corner, density) {
            drawRect(look.ground)
            val cols = MapDots.COLS; val rows = MapDots.ROWS
            fun middle(code: String): Offset? = dots.of(code).takeIf { it.isNotEmpty() }?.let { cells ->
                Offset(cells.map { it % cols }.sorted()[cells.size / 2] + 0.5f, cells.map { it / cols }.sorted()[cells.size / 2] + 0.5f)
            }
            val home = middle("IR"); val to = exit?.uppercase()?.let(::middle)
            val aspect = size.width / size.height
            var left = 8f; var wide = cols - 16f; var top = (rows - wide / aspect) / 2f - 4f
            if (home != null && to != null) {
                val x0 = min(home.x, to.x); val x1 = max(home.x, to.x); val y0 = min(home.y, to.y); val y1 = max(home.y, to.y)
                wide = max(max((x1 - x0) * 1.5f, (y1 - y0) * 2.1f * aspect), 84f).coerceAtMost(cols.toFloat())
                left = ((x0 + x1 - wide) / 2f).coerceIn(0f, cols - wide)
                // The words stand at the bottom, so the way lies above the middle.
                top = (y0 + y1) / 2f - wide / aspect * 0.4f
            }
            val cell = size.width / wide
            val paint = if (to != null) FlagPaint(dots.of(exit!!.uppercase()), cols, flags?.of(exit), flags?.cols ?: 24, flags?.rows ?: 15, to.x.toInt()) else null
            val step = if (cell < 4.2f * density / 2f) 2 else 1
            for (row in top.toInt() - 1..(top + size.height / cell).toInt() + 1 step step) for (col in left.toInt() - 1..(left + wide).toInt() + 1 step step) {
                val code = dots.codeAt(col, row) ?: continue
                val here = to != null && code == exit!!.uppercase()
                val color = if (here) paint?.at(col, row) ?: look.accent else if (code == "IR" && to != null) look.ink else look.dim
                drawCircle(color, cell * step * 0.38f, Offset((col - left + step / 2f) * cell, (row - top + step / 2f) * cell))
            }
            if (home != null && to != null) {
                val a = Offset((home.x - left) * cell, (home.y - top) * cell); val b = Offset((to.x - left) * cell, (to.y - top) * cell)
                val lift = hypot(b.x - a.x, b.y - a.y) * 0.28f
                drawPath(Path().apply { moveTo(a.x, a.y); quadraticTo((a.x + b.x) / 2f, min(a.y, b.y) - lift, b.x, b.y) }, look.accent, style = Stroke(2f * density, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                drawCircle(look.ground, 5f * density, a); drawCircle(look.ink, 3.2f * density, a)
                drawCircle(look.accent.copy(alpha = 0.3f), 10f * density, b); drawCircle(look.ground, 5.6f * density, b); drawCircle(look.accent, 4f * density, b)
            }
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, look.ground.copy(alpha = 0.96f)), size.height * 0.42f, size.height * 0.86f))
        }
    }

    /** The exit country's flag in dots, as on Noir's home; a C in the same dots while nothing is connected. */
    suspend fun flag(exit: String?, w: Int, h: Int, corner: Float, density: Float, look: Look): ImageBitmap? {
        val flags = NoirFlagData.load() ?: return null
        return picture(w, h, corner, density) {
            drawRect(look.ground)
            val grid = flags.of(exit)
            val cell = 7.4f * density
            val cols = (size.width / cell).toInt() + 1; val rows = (size.height / cell).toInt() + 1
            for (y in 0 until rows) for (x in 0 until cols) {
                val u = (x + 0.5f) / cols; val v = (y + 0.5f) / rows
                val color = if (grid != null) {
                    // Cover the square: the flag keeps its shape and loses its sides.
                    val shape = flags.cols.toFloat() / flags.rows; val here = size.width / size.height
                    val fu = if (here < shape) 0.5f + (u - 0.5f) * here / shape else u
                    val fv = if (here > shape) 0.5f + (v - 0.5f) * shape / here else v
                    val i = ((fv * flags.rows).toInt().coerceIn(0, flags.rows - 1) * flags.cols + (fu * flags.cols).toInt().coerceIn(0, flags.cols - 1)) * 3
                    Color(grid[i].toInt() and 255, grid[i + 1].toInt() and 255, grid[i + 2].toInt() and 255)
                } else {
                    val m = min(size.width, size.height)
                    val px = ((x + 0.5f) * cell - size.width / 2f) / m * 1.25f; val py = ((y + 0.5f) * cell - size.height * 0.34f) / m * 1.25f
                    val frame = px in -0.22f..0.24f && py in -0.26f..0.26f && (px < -0.1f || py < -0.15f || py > 0.15f)
                    if (frame && !(px > 0.13f && kotlin.math.abs(py) > 0.26f - (px - 0.13f))) look.ink else look.dim.copy(alpha = 0.35f)
                }
                drawCircle(color, cell * 0.4f, Offset((x + 0.5f) * cell, (y + 0.5f) * cell))
            }
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, look.ground.copy(alpha = 0.95f)), size.height * 0.45f, size.height * 0.9f))
        }
    }

    /** The 8-bit design's own Home picture; null for the rest, which show the flag. */
    suspend fun scene(design: AppDesign, prefs: NoirPrefs, exit: String?, on: Boolean, busy: Boolean, w: Int, h: Int, corner: Float, density: Float): ImageBitmap? {
        if (design != AppDesign.Arcade) return null
        val flags = NoirFlagData.load()
        val c = noirColors(design, prefs) ?: return null
        val level = if (on) 1f else if (busy) 0.5f else 0f
        return picture(w, h, corner, density) {
            com.carbonvpn.app.ui.noir.pixelStage(prefs.world, size).draw(this, 4, level, on, busy, com.carbonvpn.app.ui.noir.PARTY_OVER, flags?.of(exit), flags?.cols ?: 24, flags?.rows ?: 15, c.accent, c.onAccent)
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, c.ground.copy(alpha = 0.95f)), size.height * 0.5f, size.height * 0.92f))
        }
    }

    /** Download over upload as two rows of dotted columns that meet in the middle. */
    fun graph(down: List<Long>, up: List<Long>, w: Int, h: Int, corner: Float, density: Float, look: Look, second: Color): ImageBitmap = picture(w, h, corner, density) {
        drawRect(look.ground)
        val cell = 6.6f * density
        val cols = (size.width / cell).toInt(); val x0 = (size.width - cols * cell) / 2f
        val top = size.height * 0.36f; val rows = ((size.height - top - 6f * density) / cell).toInt().coerceAtLeast(4)
        val upRows = max(1, rows / 3); val downRows = rows - upRows
        fun level(bps: Long, of: Int): Int = if (bps < 200) 0 else kotlin.math.ceil((ln(bps / 200.0) / ln(20_000_000 / 200.0)).pow(2.2) * of).toInt().coerceIn(1, of)
        for (i in 0 until cols) {
            val k = cols - 1 - i
            val d = level(down.getOrElse(down.size - 1 - k) { 0 }, downRows); val u = level(up.getOrElse(up.size - 1 - k) { 0 }, upRows)
            val age = 0.4f + 0.6f * i / cols
            for (row in 0 until rows) {
                val lit = if (row < downRows) downRows - row <= d else row - downRows < u
                val color = if (!lit) look.dim.copy(alpha = 0.3f) else (if (row < downRows) look.accent else second).copy(alpha = age)
                drawCircle(color, cell * if (lit) 0.4f else 0.26f, Offset(x0 + (i + 0.5f) * cell, top + (row + 0.5f) * cell))
            }
        }
    }
}
