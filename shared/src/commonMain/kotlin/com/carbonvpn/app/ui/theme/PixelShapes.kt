package com.carbonvpn.app.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Whether the pixel-art design is on. The theme sets it. It is app-wide on purpose: every corner and
 * icon of the app asks here, so one switch turns the whole interface into pixels.
 */
object PixelMode {
    var on by mutableStateOf(false)
        internal set

    /** The world of blocks: square, with a stone face on every button. */
    var craft by mutableStateOf(false)
        internal set

    /** One art pixel, in screen pixels. */
    var unit by mutableFloatStateOf(6f)
        internal set
}

/** Whether the design has no round corner at all, as on a terminal. Set by the theme, like [PixelMode]. */
object SkinShape {
    var square by mutableStateOf(false)
        internal set

    /** The early-2000s desktop: corners are never rounder than a window's. */
    var xp by mutableStateOf(false)
        internal set
}

/** Corners cut in steps, as on a pixel grid. A square box becomes a pixel circle when asked for one. */
class PixelCornerShape(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
    private val unit: Float,
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {
    override fun copy(topStart: CornerSize, topEnd: CornerSize, bottomEnd: CornerSize, bottomStart: CornerSize): PixelCornerShape =
        PixelCornerShape(topStart, topEnd, bottomEnd, bottomStart, unit)

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        val ltr = layoutDirection == LayoutDirection.Ltr
        val round = min(size.width, size.height)
        val circle = topStart >= round * 0.49f && abs(size.width - size.height) < 1f
        // A small circle gets smaller steps, or it would be a plus sign.
        val u = if (circle) min(unit, max(1f, round / 12f)) else min(unit, max(1f, round / 6f))
        fun cells(r: Float): Int = if (circle) (round / 2f / u).roundToInt() else min((r / u).roundToInt(), MAX_STEPS)
        val tl = cells(if (ltr) topStart else topEnd)
        val tr = cells(if (ltr) topEnd else topStart)
        val br = cells(if (ltr) bottomEnd else bottomStart)
        val bl = cells(if (ltr) bottomStart else bottomEnd)
        if (tl + tr + br + bl == 0) return Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
        val w = size.width
        val h = size.height
        val p = Path()
        p.moveTo(0f, tl * u)
        // Each corner is a stair: row j of k starts this many cells in.
        for (j in tl - 1 downTo 0) { val x = inset(tl, j) * u; p.lineTo(x, (j + 1) * u); p.lineTo(x, j * u) }
        p.lineTo(w - inset(tr, 0) * u, 0f)
        for (j in 0 until tr) { val x = w - inset(tr, j) * u; p.lineTo(x, j * u); p.lineTo(x, (j + 1) * u) }
        p.lineTo(w, h - br * u)
        for (j in br - 1 downTo 0) { val x = w - inset(br, j) * u; p.lineTo(x, h - (j + 1) * u); p.lineTo(x, h - j * u) }
        p.lineTo(inset(bl, 0) * u, h)
        for (j in 0 until bl) { val x = inset(bl, j) * u; p.lineTo(x, h - j * u); p.lineTo(x, h - (j + 1) * u) }
        p.close()
        return Outline.Generic(p)
    }

    override fun equals(other: Any?): Boolean = other is PixelCornerShape && other.unit == unit &&
        other.topStart == topStart && other.topEnd == topEnd && other.bottomEnd == bottomEnd && other.bottomStart == bottomStart

    override fun hashCode(): Int = ((topStart.hashCode() * 31 + topEnd.hashCode()) * 31 + bottomEnd.hashCode()) * 31 + bottomStart.hashCode()

    internal companion object {
        const val MAX_STEPS = 3

        /** How many cells in row [j] of a corner [k] cells deep starts. */
        fun inset(k: Int, j: Int): Int {
            if (k == 0) return 0
            val dy = k - j - 0.5f
            return (k - sqrt(max(0f, k * k - dy * dy))).roundToInt()
        }
    }
}

/** No rounder than [cap]. */
private data class Capped(val corner: CornerSize, val cap: Dp) : CornerSize {
    override fun toPx(shapeSize: Size, density: androidx.compose.ui.unit.Density): Float = min(corner.toPx(shapeSize, density), with(density) { cap.toPx() })
}

private val WindowCorner = 4.dp

private fun real(size: CornerSize) = androidx.compose.foundation.shape.RoundedCornerShape(size)

/** Compose's rounded corners, or their pixel version while the pixel-art design is on. */
fun RoundedCornerShape(size: Dp): CornerBasedShape = RoundedCornerShape(CornerSize(size))

fun RoundedCornerShape(percent: Int): CornerBasedShape = RoundedCornerShape(CornerSize(percent))

fun RoundedCornerShape(corner: CornerSize): CornerBasedShape =
    if (PixelMode.craft) real(CornerSize(0.dp)) else if (PixelMode.on) PixelCornerShape(corner, corner, corner, corner, PixelMode.unit) else if (SkinShape.xp) real(Capped(corner, WindowCorner)) else if (SkinShape.square) real(CornerSize(0.dp)) else real(corner)

fun RoundedCornerShape(topStart: Dp = 0.dp, topEnd: Dp = 0.dp, bottomEnd: Dp = 0.dp, bottomStart: Dp = 0.dp): CornerBasedShape =
    if (PixelMode.craft) {
        real(CornerSize(0.dp))
    } else if (PixelMode.on) {
        PixelCornerShape(CornerSize(topStart), CornerSize(topEnd), CornerSize(bottomEnd), CornerSize(bottomStart), PixelMode.unit)
    } else if (SkinShape.square) {
        real(CornerSize(0.dp))
    } else {
        androidx.compose.foundation.shape.RoundedCornerShape(topStart, topEnd, bottomEnd, bottomStart)
    }

val CircleShape: CornerBasedShape get() = RoundedCornerShape(50)
