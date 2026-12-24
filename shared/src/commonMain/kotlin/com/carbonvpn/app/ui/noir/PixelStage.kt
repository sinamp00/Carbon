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
import androidx.compose.ui.unit.IntSize
import com.carbonvpn.app.domain.model.ArcadeWorld
import kotlin.math.max
import kotlin.math.roundToInt

/** Art pixels across a pixel scene. */
internal const val Cols = 144

internal typealias Px = (Int, Int, Int, Int, Color) -> Unit

/** The pixel-art home's picture in the world the person chose. */
internal fun pixelStage(world: ArcadeWorld, size: Size): PixelStage = if (world == ArcadeWorld.Blocks) CraftStage(size) else ArcadeStage(size)

/**
 * A pixel scene. What never moves is painted once, a pixel to a block, and stretched; the rest is laid
 * on it, also small, so a thousand little squares cost next to nothing on the screen.
 */
internal abstract class PixelStage(size: Size, protected val cols: Int = Cols) {
    private val u = size.width / cols
    protected val rows = max(70, (size.height / u).toInt() + 1)

    private val brush = Paint().apply { isAntiAlias = false }

    private fun px(canvas: Canvas): Px = { x, y, w, h, color ->
        brush.color = color
        canvas.drawRect(Rect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat()), brush)
        brush.color = Color.Black
    }

    private val back: ImageBitmap by lazy {
        ImageBitmap(cols, rows).also { paintStill(px(Canvas(it))); it.prepareToDraw() }
    }

    /** Paints what stands still; slow, so not for the main thread. */
    fun prepare() { back }

    protected abstract fun paintStill(px: Px)

    /** A sky that changes, under what stands still. */
    protected open fun paintSky(px: Px, tick: Int, dug: Float, on: Boolean) = Unit

    protected abstract fun paintMoving(
        px: Px, tick: Int, dug: Float, on: Boolean, connecting: Boolean, party: Int,
        flag: ByteArray?, flagCols: Int, flagRows: Int, accent: Color, onAccent: Color,
    )

    fun draw(
        scope: DrawScope, tick: Int, dug: Float, on: Boolean, connecting: Boolean, party: Int,
        flag: ByteArray?, flagCols: Int, flagRows: Int, accent: Color, onAccent: Color,
    ) {
        val key = listOf(tick, dug, on, connecting, party, flag, accent)
        if (key != painted) {
            painted = key
            // Three take turns, as the last ones may still be on their way to the screen.
            turn = (turn + 1) % frames.size
            val canvas = canvases[turn]
            paintSky(px(canvas), tick, dug, on)
            canvas.drawImage(back, Offset.Zero, brush)
            paintMoving(px(canvas), tick, dug, on, connecting, party, flag, flagCols, flagRows, accent, onAccent)
        }
        scope.drawImage(frames[turn], dstSize = IntSize((cols * u).roundToInt(), (rows * u).roundToInt()), filterQuality = FilterQuality.None)
    }

    private var painted: List<Any?>? = null
    private var turn = 0
    private val frames = List(3) { ImageBitmap(cols, rows) }
    private val canvases = frames.map { Canvas(it) }
}
