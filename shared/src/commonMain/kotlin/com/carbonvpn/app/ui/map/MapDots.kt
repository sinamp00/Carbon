package com.carbonvpn.app.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Paint
import com.carbonvpn.app.data.map.WorldMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * The world as a grid of dots, each knowing its country. It is worked out once, off the main thread,
 * and painted into two pictures (for far and near), so moving the map only moves a picture.
 */
internal class MapDots(private val codes: List<String>, private val cells: ShortArray) {
    /** The country's place in the list at a cell, or -1 for sea. */
    fun at(col: Int, row: Int): Int = if (col in 0 until COLS && row in 0 until ROWS) cells[row * COLS + col].toInt() else -1

    fun codeAt(col: Int, row: Int): String? = codes.getOrNull(at(col, row))

    private val shapes = HashMap<String, IntArray>()

    /** The cells of one country. */
    fun of(code: String): IntArray = shapes.getOrPut(code) {
        val k = codes.indexOf(code)
        if (k < 0) IntArray(0) else cells.indices.filter { cells[it].toInt() == k }.toIntArray()
    }

    val far: ImageBitmap = paint(FAR)
    val near: ImageBitmap = paint(NEAR)

    private fun paint(step: Int): ImageBitmap {
        val bitmap = ImageBitmap(COLS * step, ROWS * step, ImageBitmapConfig.Alpha8)
        val canvas = Canvas(bitmap)
        val paint = Paint().apply { color = Color.Black; isAntiAlias = true }
        for (row in 0 until ROWS) for (col in 0 until COLS) {
            if (cells[row * COLS + col] >= 0) canvas.drawCircle(Offset((col + 0.5f) * step, (row + 0.5f) * step), step * DOT, paint)
        }
        bitmap.prepareToDraw()
        return bitmap
    }

    companion object {
        const val COLS = 288
        /** Rows start under the Arctic and stop above Antarctica. */
        const val TOP = 5
        const val ROWS = 113
        const val CELL = WorldMap.WIDTH / COLS
        const val DOT = 0.36f
        const val FAR = 5
        const val NEAR = 14

        private val lock = Mutex()
        private var cached: MapDots? = null

        fun peek(): MapDots? = cached

        suspend fun load(countries: List<WorldMap.Country>): MapDots? {
            cached?.let { return it }
            if (countries.isEmpty()) return null
            return lock.withLock {
                cached ?: withContext(Dispatchers.Default) { runCatching { build(countries) }.getOrNull() }?.also { cached = it }
            }
        }

        internal fun build(countries: List<WorldMap.Country>): MapDots = MapDots(countries.map { it.code }, rasterWorld(countries, COLS, TOP, ROWS))
    }
}

/** Which country each cell of a grid [cols] wide lies in (its place in the list), or -1 for sea. */
internal fun rasterWorld(countries: List<WorldMap.Country>, cols: Int, topRow: Int, rows: Int): ShortArray {
    val size = WorldMap.WIDTH / cols
    val cells = ShortArray(cols * rows) { -1 }
    val cross = FloatArray(512)
    val tiny = ArrayList<Int>()
    countries.forEachIndexed { k, country ->
        var filled = 0
        val top = country.rings.minOfOrNull { r -> (1 until r.size step 2).minOf { r[it] } } ?: return@forEachIndexed
        val bottom = country.rings.maxOf { r -> (1 until r.size step 2).maxOf { r[it] } }
        for (row in max(0, floor(top / size).toInt() - topRow - 1)..min(rows - 1, ceil(bottom / size).toInt() - topRow + 1)) {
            val y = (row + topRow + 0.5f) * size
            var n = 0
            for (r in country.rings) {
                var j = r.size / 2 - 1
                for (i in 0 until r.size / 2) {
                    val yi = r[i * 2 + 1]
                    val yj = r[j * 2 + 1]
                    if ((yi > y) != (yj > y) && n < cross.size) cross[n++] = r[i * 2] + (r[j * 2] - r[i * 2]) * (y - yi) / (yj - yi)
                    j = i
                }
            }
            cross.sort(0, n)
            var i = 0
            while (i + 1 < n) {
                for (col in max(0, ceil(cross[i] / size - 0.5f).toInt())..min(cols - 1, floor(cross[i + 1] / size - 0.5f).toInt())) {
                    cells[row * cols + col] = k.toShort()
                    filled++
                }
                i += 2
            }
        }
        if (filled == 0) tiny += k
    }
    // A country smaller than the grid still gets its dot, on top of its neighbours.
    for (k in tiny) {
        val col = floor(countries[k].anchorX / size).toInt()
        val row = floor(countries[k].anchorY / size).toInt() - topRow
        if (col in 0 until cols && row in 0 until rows) cells[row * cols + col] = k.toShort()
    }
    return cells
}

/** A country painted with its own flag: the colour of each of its cells, from the flags' dot pictures. */
internal class FlagPaint(cells: IntArray, cols: Int, private val flag: ByteArray?, private val flagCols: Int, private val flagRows: Int, anchorCol: Int) {
    private val near = cells.map { it % cols }.filter { kotlin.math.abs(it - anchorCol) < cols / 8 }
    private val x0 = near.minOrNull() ?: 0
    private val x1 = near.maxOrNull() ?: 0
    private val y0 = cells.minOfOrNull { it / cols } ?: 0
    private val y1 = cells.maxOfOrNull { it / cols } ?: 0

    fun at(col: Int, row: Int): Color? {
        val f = flag ?: return null
        val i = ((col - x0 + 0.5f) / (x1 - x0 + 1) * flagCols).toInt().coerceIn(0, flagCols - 1)
        val j = ((row - y0 + 0.5f) / (y1 - y0 + 1) * flagRows).toInt().coerceIn(0, flagRows - 1)
        val o = (j * flagCols + i) * 3
        return Color(f[o].toInt() and 255, f[o + 1].toInt() and 255, f[o + 2].toInt() and 255)
    }
}

@Composable
internal fun rememberMapDots(countries: List<WorldMap.Country>): MapDots? {
    val dots by produceState(MapDots.peek(), countries) { if (value == null) value = MapDots.load(countries) }
    return dots
}
