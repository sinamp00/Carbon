package com.lumen.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath

/**
 * Custom high-precision Canvas vector emblems for the FC Barcelona and GTA VI themes.
 * Drawn procedurally at any resolution with zero bitmap blur.
 */
object ThemeBrandLogos {

    /**
     * Blaugrana crest: symmetric gold-rimmed shield, St George's cross (top-left), the Senyera's
     * four red bars on gold (top-right), a gold sash with rounded "FCB" letters, five blau/grana
     * stripes and a gold ball.
     */
    fun DrawScope.drawBarcelonaCrest(
        boxSizePx: Float = size.minDimension,
        centerOffset: Offset = center,
        alpha: Float = 1f
    ) {
        val s = boxSizePx
        val left = centerOffset.x - s / 2f
        val top = centerOffset.y - s / 2f
        fun px(nx: Float) = left + nx * s
        fun py(ny: Float) = top + ny * s
        fun p(x: Float, y: Float) = Offset(px(x), py(y))

        val gold = Color(0xFFFDC52C).copy(alpha = alpha)
        val goldDeep = Color(0xFFD99A00).copy(alpha = alpha)
        val ink = Color(0xFF1B0A14).copy(alpha = alpha)
        val blau = Color(0xFF0B4DA2).copy(alpha = alpha)
        val grana = Color(0xFFA50044).copy(alpha = alpha)
        val red = Color(0xFFD6102F).copy(alpha = alpha)
        val white = Color(0xFFFFFBF4).copy(alpha = alpha)

        /** Symmetric amphora-like shield; [i] insets it uniformly. */
        fun shield(i: Float): Path = Path().apply {
            moveTo(px(0.50f), py(0.045f + i))
            // top edge dips slightly, then rises to the pointed upper corners
            cubicTo(px(0.62f), py(0.10f + i), px(0.76f), py(0.09f + i), px(0.89f - i), py(0.05f + i))
            // right flank swells out, then sweeps into the bottom point
            cubicTo(px(0.93f - i), py(0.22f), px(0.97f - i), py(0.40f), px(0.90f - i), py(0.60f))
            cubicTo(px(0.82f - i * .8f), py(0.80f), px(0.66f), py(0.90f - i), px(0.50f), py(0.965f - i * 1.1f))
            cubicTo(px(0.34f), py(0.90f - i), px(0.18f + i * .8f), py(0.80f), px(0.10f + i), py(0.60f))
            cubicTo(px(0.03f + i), py(0.40f), px(0.07f + i), py(0.22f), px(0.11f + i), py(0.05f + i))
            cubicTo(px(0.24f), py(0.09f + i), px(0.38f), py(0.10f + i), px(0.50f), py(0.045f + i))
            close()
        }

        val outer = shield(0f)
        val inner = shield(0.045f)
        val rim = (s * 0.018f).coerceAtLeast(1.2f)

        drawPath(outer, Brush.verticalGradient(listOf(gold, goldDeep, gold), startY = py(0.04f), endY = py(0.97f)))
        drawPath(outer, ink.copy(alpha = .75f * alpha), style = Stroke(rim, join = StrokeJoin.Round))

        val bandTop = py(0.40f)
        val bandBottom = py(0.54f)
        clipPath(inner) {
            // St George's cross, centred in its quadrant.
            drawRect(white, Offset(px(0f), py(0f)), Size(s * 0.5f, bandTop - py(0f)))
            val arm = s * 0.075f
            val crossCx = px(0.29f)
            val crossCy = py(0.245f)
            drawRect(red, Offset(crossCx - arm / 2f, py(0f)), Size(arm, bandTop - py(0f)))
            drawRect(red, Offset(px(0f), crossCy - arm / 2f), Size(s * 0.5f, arm))

            // Senyera: nine equal bars, gold first, across the whole right quadrant.
            val senyeraLeft = px(0.5f)
            val barW = (px(0.92f) - senyeraLeft) / 9f
            drawRect(gold, Offset(senyeraLeft, py(0f)), Size(s * 0.5f, bandTop - py(0f)))
            for (bar in 0 until 4) {
                drawRect(red, Offset(senyeraLeft + barW * (1 + bar * 2), py(0f)), Size(barW, bandTop - py(0f)))
            }
            drawLine(ink, Offset(px(0.5f), py(0f)), Offset(px(0.5f), bandTop), rim)

            // Five blau/grana stripes.
            val stripes = 5
            val stripeLeft = px(0.06f)
            val stripeW = (px(0.94f) - stripeLeft) / stripes
            for (idx in 0 until stripes) {
                drawRect(if (idx % 2 == 0) blau else grana, Offset(stripeLeft + idx * stripeW, bandBottom),
                    Size(stripeW + 1f, py(1f) - bandBottom))
            }

            // Ball.
            val ball = p(0.50f, 0.73f)
            val r = s * 0.10f
            drawCircle(Brush.radialGradient(listOf(gold, goldDeep), center = Offset(ball.x - r * .3f, ball.y - r * .3f),
                radius = r * 1.4f), r, ball)
            val seam = (s * 0.012f).coerceAtLeast(0.9f)
            drawCircle(ink, r, ball, style = Stroke(seam * 1.3f))
            drawLine(ink, Offset(ball.x - r, ball.y), Offset(ball.x + r, ball.y), seam)
            val seamArc = Path().apply {
                moveTo(ball.x, ball.y - r)
                cubicTo(ball.x - r * .55f, ball.y - r * .4f, ball.x - r * .55f, ball.y + r * .4f, ball.x, ball.y + r)
                moveTo(ball.x, ball.y - r)
                cubicTo(ball.x + r * .55f, ball.y - r * .4f, ball.x + r * .55f, ball.y + r * .4f, ball.x, ball.y + r)
            }
            drawPath(seamArc, ink, style = Stroke(seam))

            // Sash.
            drawRect(Brush.horizontalGradient(listOf(goldDeep, gold, goldDeep), startX = px(0f), endX = px(1f)),
                Offset(px(0f), bandTop), Size(s, bandBottom - bandTop))
            drawLine(ink, Offset(px(0f), bandTop), Offset(px(1f), bandTop), rim)
            drawLine(ink, Offset(px(0f), bandBottom), Offset(px(1f), bandBottom), rim)

            // Rounded "FCB" letters.
            val stroke = Stroke(width = (s * 0.026f).coerceAtLeast(1.4f), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val lt = py(0.430f)
            val lb = py(0.510f)
            val lm = (lt + lb) / 2f
            val h = lb - lt
            // F
            drawPath(Path().apply {
                moveTo(px(0.385f), lt); lineTo(px(0.315f), lt); lineTo(px(0.315f), lb)
                moveTo(px(0.315f), lm); lineTo(px(0.370f), lm)
            }, ink, style = stroke)
            // C
            drawPath(Path().apply {
                arcTo(androidx.compose.ui.geometry.Rect(px(0.445f), lt, px(0.445f) + h, lb), -60f, -240f, true)
            }, ink, style = stroke)
            // B
            val bx = px(0.585f)
            val bw = s * 0.06f
            drawPath(Path().apply {
                moveTo(bx, lb); lineTo(bx, lt); lineTo(bx + bw * .6f, lt)
                cubicTo(bx + bw * 1.1f, lt, bx + bw * 1.1f, lm, bx + bw * .6f, lm)
                lineTo(bx, lm)
                moveTo(bx + bw * .6f, lm)
                cubicTo(bx + bw * 1.2f, lm, bx + bw * 1.2f, lb, bx + bw * .6f, lb)
                lineTo(bx, lb)
            }, ink, style = stroke)
        }
        drawPath(inner, ink, style = Stroke(rim, join = StrokeJoin.Round))
    }

    /**
     * Vice-style "VI": two clean, separated letterforms filled with a sunset gradient
     * (violet, flamingo, coral, gold), a soft cyan glow and a cream rim.
     */
    fun DrawScope.drawGtaViEmblem(
        boxSizePx: Float = size.minDimension,
        centerOffset: Offset = center,
        alpha: Float = 1f
    ) {
        val s = boxSizePx
        val left = centerOffset.x - s / 2f
        val top = centerOffset.y - s / 2f
        fun px(nx: Float) = left + nx * s
        fun py(ny: Float) = top + ny * s

        val sunset = Brush.verticalGradient(
            0.00f to Color(0xFF8B2EFF).copy(alpha = alpha),
            0.38f to Color(0xFFFF3896).copy(alpha = alpha),
            0.72f to Color(0xFFFF7D3B).copy(alpha = alpha),
            1.00f to Color(0xFFFFE359).copy(alpha = alpha),
            startY = py(0.15f), endY = py(0.86f)
        )
        val rimColor = Color(0xFFFFF3FB).copy(alpha = .95f * alpha)
        val glow = Color(0xFF00E5FF).copy(alpha = .35f * alpha)
        val shadow = Color(0xFF190624).copy(alpha = .7f * alpha)

        // V symmetric about x = 0.36; I sits clear of it on the right.
        val v = Path().apply {
            moveTo(px(0.07f), py(0.15f)); lineTo(px(0.255f), py(0.15f)); lineTo(px(0.36f), py(0.60f))
            lineTo(px(0.465f), py(0.15f)); lineTo(px(0.65f), py(0.15f)); lineTo(px(0.45f), py(0.86f))
            lineTo(px(0.27f), py(0.86f)); close()
        }
        val i = Path().apply {
            moveTo(px(0.715f), py(0.15f)); lineTo(px(0.90f), py(0.15f)); lineTo(px(0.90f), py(0.86f))
            lineTo(px(0.715f), py(0.86f)); close()
        }
        val rim = (s * 0.022f).coerceAtLeast(1.3f)
        listOf(v, i).forEach { letter ->
            drawPath(Path().apply { addPath(letter, Offset(s * .025f, s * .025f)) }, shadow)
            drawPath(letter, sunset)
            drawPath(letter, glow, style = Stroke(rim * 2f, join = StrokeJoin.Round))
            drawPath(letter, rimColor, style = Stroke(rim, join = StrokeJoin.Miter))
        }
    }
}
