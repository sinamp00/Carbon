package com.lumen.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import com.lumen.ui.screens.ThemePreset

/**
 * Original "signature" themes in the spirit of the Barcelona and GTA VI presets: a full dark
 * palette, a vivid expressive palette for the hero surfaces, and a hand-drawn emblem shown next
 * to the wordmark. No third-party marks are used.
 */
data class SignatureTheme(
    val preset: ThemePreset,
    val scheme: ColorScheme,
    val expressive: ExpressivePalette,
    /** Theme picker card: background gradient, "Aa" colour and swatch dots. */
    val cardGradient: List<Color>,
    val cardInk: Color,
    val dots: List<Color>,
    val emblem: DrawScope.(Float) -> Unit
)

object SignatureThemes {

    val AURORA = SignatureTheme(
        preset = ThemePreset.AURORA,
        scheme = darkColorScheme(
            primary = Color(0xFF3DDC97), onPrimary = Color(0xFF032016),
            secondary = Color(0xFF8B7CFF), onSecondary = Color(0xFF120B3D),
            tertiary = Color(0xFF22D3EE), onTertiary = Color(0xFF02262E),
            background = Color(0xFF07121A), onBackground = Color(0xFFE6FFF6),
            surface = Color(0xFF0E1D27), onSurface = Color(0xFFE6FFF6),
            surfaceVariant = Color(0xFF16303A), onSurfaceVariant = Color(0xFFA7C8C0),
            outline = Color(0xFF2E5560), error = Color(0xFFFF5C7A)
        ),
        expressive = ExpressivePalette(
            stage = Color(0xFF0E4D45), onStage = Color(0xFFE9FFF7),
            lime = Color(0xFF3DDC97), onLime = Color(0xFF032016),
            coral = Color(0xFF4B36C4), onCoral = Color(0xFFF1EDFF),
            lavender = Color(0xFF22264F), onLavender = Color(0xFFE5E3FF),
            blue = Color(0xFF0B3550), onBlue = Color(0xFFDDF4FF)
        ),
        cardGradient = listOf(Color(0xFF07121A), Color(0xFF0E4D45), Color(0xFF4B36C4)),
        cardInk = Color(0xFF3DDC97),
        dots = listOf(Color(0xFF07121A), Color(0xFF8B7CFF), Color(0xFF22D3EE), Color(0xFF3DDC97)),
        emblem = { s -> drawAuroraEmblem(s) }
    )

    val SAKURA = SignatureTheme(
        preset = ThemePreset.SAKURA,
        scheme = darkColorScheme(
            primary = Color(0xFFFF8FB8), onPrimary = Color(0xFF3A0820),
            secondary = Color(0xFFFFD1E1), onSecondary = Color(0xFF3A1424),
            tertiary = Color(0xFF9AD0A0), onTertiary = Color(0xFF0E2A12),
            background = Color(0xFF170C14), onBackground = Color(0xFFFFEFF5),
            surface = Color(0xFF241420), onSurface = Color(0xFFFFEFF5),
            surfaceVariant = Color(0xFF33202E), onSurfaceVariant = Color(0xFFE3C2D1),
            outline = Color(0xFF5E3A4E), error = Color(0xFFFF6B6B)
        ),
        expressive = ExpressivePalette(
            stage = Color(0xFF7A2350), onStage = Color(0xFFFFF0F6),
            lime = Color(0xFFFFB3CE), onLime = Color(0xFF3A0820),
            coral = Color(0xFF2F4A33), onCoral = Color(0xFFE3F5E1),
            lavender = Color(0xFF3E1F35), onLavender = Color(0xFFFFE3EF),
            blue = Color(0xFF2A2140), onBlue = Color(0xFFEDE4FF)
        ),
        cardGradient = listOf(Color(0xFF170C14), Color(0xFF7A2350), Color(0xFFFF8FB8)),
        cardInk = Color(0xFFFFD1E1),
        dots = listOf(Color(0xFF170C14), Color(0xFF7A2350), Color(0xFF9AD0A0), Color(0xFFFF8FB8)),
        emblem = { s -> drawSakuraEmblem(s) }
    )

    val OCEAN = SignatureTheme(
        preset = ThemePreset.OCEAN,
        scheme = darkColorScheme(
            primary = Color(0xFF2EB6FF), onPrimary = Color(0xFF00213A),
            secondary = Color(0xFFFF8A65), onSecondary = Color(0xFF3A1206),
            tertiary = Color(0xFF4DD0C8), onTertiary = Color(0xFF00302D),
            background = Color(0xFF04121F), onBackground = Color(0xFFE4F3FF),
            surface = Color(0xFF0A1F33), onSurface = Color(0xFFE4F3FF),
            surfaceVariant = Color(0xFF12304A), onSurfaceVariant = Color(0xFFA9C4DB),
            outline = Color(0xFF2A4C6B), error = Color(0xFFFF5C7A)
        ),
        expressive = ExpressivePalette(
            stage = Color(0xFF0A4F8C), onStage = Color(0xFFEAF6FF),
            lime = Color(0xFFFF8A65), onLime = Color(0xFF3A1206),
            coral = Color(0xFF0E5E63), onCoral = Color(0xFFDFFBF8),
            lavender = Color(0xFF13304F), onLavender = Color(0xFFDCEBFF),
            blue = Color(0xFF073A66), onBlue = Color(0xFFE2F1FF)
        ),
        cardGradient = listOf(Color(0xFF00C6FB), Color(0xFF0A4F8C), Color(0xFF04121F)),
        cardInk = Color(0xFFFF8A65),
        dots = listOf(Color(0xFF04121F), Color(0xFF0A4F8C), Color(0xFF4DD0C8), Color(0xFFFF8A65)),
        emblem = { s -> drawOceanEmblem(s) }
    )

    val PERSIAN = SignatureTheme(
        preset = ThemePreset.PERSIAN,
        scheme = darkColorScheme(
            primary = Color(0xFF19C3C3), onPrimary = Color(0xFF002526),
            secondary = Color(0xFFE3B341), onSecondary = Color(0xFF2B1C00),
            tertiary = Color(0xFF4F7DF0), onTertiary = Color.White,
            background = Color(0xFF071416), onBackground = Color(0xFFEAFBFA),
            surface = Color(0xFF0D2226), onSurface = Color(0xFFEAFBFA),
            surfaceVariant = Color(0xFF143238), onSurfaceVariant = Color(0xFFA9CBC8),
            outline = Color(0xFF2C5458), error = Color(0xFFFF5C7A)
        ),
        expressive = ExpressivePalette(
            stage = Color(0xFF0F6E73), onStage = Color(0xFFEFFFFE),
            lime = Color(0xFFE3B341), onLime = Color(0xFF2B1C00),
            coral = Color(0xFF1E3F9A), onCoral = Color(0xFFE6EDFF),
            lavender = Color(0xFF12363A), onLavender = Color(0xFFDDF7F5),
            blue = Color(0xFF10285E), onBlue = Color(0xFFE4ECFF)
        ),
        cardGradient = listOf(Color(0xFF071416), Color(0xFF0F6E73), Color(0xFF1E3F9A)),
        cardInk = Color(0xFFE3B341),
        dots = listOf(Color(0xFF071416), Color(0xFF1E3F9A), Color(0xFF19C3C3), Color(0xFFE3B341)),
        emblem = { s -> drawPersianEmblem(s) }
    )

    val ALL: List<SignatureTheme> = listOf(AURORA, SAKURA, OCEAN, PERSIAN)

    fun of(preset: ThemePreset): SignatureTheme? = ALL.firstOrNull { it.preset == preset }

    /**
     * The emblem and the vivid hero palette only apply to the theme's own dark palette; a custom
     * accent or light mode falls back to the generic derived palette, like Barcelona and GTA VI.
     */
    fun vibeActive(preset: ThemePreset, primary: Color, isDark: Boolean): SignatureTheme? =
        of(preset)?.takeIf { isDark && it.scheme.primary == primary }
}

// ---------------------------------------------------------------------------
// Emblems. Each draws centred in the current DrawScope, fitted to [s] pixels.
// ---------------------------------------------------------------------------

private fun DrawScope.box(s: Float): Pair<Float, Float> = (center.x - s / 2f) to (center.y - s / 2f)

/** Three aurora ribbons over a night disc, with two stars. */
private fun DrawScope.drawAuroraEmblem(s: Float) {
    val (l, t) = box(s)
    fun p(x: Float, y: Float) = Offset(l + x * s, t + y * s)
    val disc = Path().apply { addOval(androidx.compose.ui.geometry.Rect(p(.02f, .02f), p(.98f, .98f))) }
    drawPath(disc, Brush.verticalGradient(listOf(Color(0xFF0B2A3A), Color(0xFF050D14)), startY = t, endY = t + s))
    clipPath(disc) {
        val ribbons = listOf(
            Triple(.46f, listOf(Color(0xFF3DDC97), Color(0xFF22D3EE)), .13f),
            Triple(.60f, listOf(Color(0xFF22D3EE), Color(0xFF8B7CFF)), .11f),
            Triple(.74f, listOf(Color(0xFF8B7CFF), Color(0xFFD86BFF)), .09f)
        )
        ribbons.forEach { (y, colors, w) ->
            val path = Path().apply {
                moveTo(p(-.05f, y).x, p(-.05f, y).y)
                cubicTo(p(.25f, y - .22f).x, p(.25f, y - .22f).y, p(.55f, y + .14f).x, p(.55f, y + .14f).y,
                    p(1.05f, y - .16f).x, p(1.05f, y - .16f).y)
            }
            drawPath(path, Brush.horizontalGradient(colors, startX = l, endX = l + s), alpha = .95f,
                style = Stroke(width = w * s, cap = StrokeCap.Round))
        }
    }
    drawCircle(Color(0xFFF2FFF9), radius = s * .028f, center = p(.30f, .22f))
    drawCircle(Color(0xFFF2FFF9).copy(alpha = .8f), radius = s * .018f, center = p(.70f, .17f))
    drawPath(disc, Color(0xFF3DDC97).copy(alpha = .55f), style = Stroke(width = s * .035f))
}

/** Five notched cherry-blossom petals with a golden centre. */
private fun DrawScope.drawSakuraEmblem(s: Float) {
    val c = center
    val petal = Path().apply {
        // Petal pointing up from the centre, with the characteristic notch at the tip.
        moveTo(c.x, c.y)
        cubicTo(c.x - s * .26f, c.y - s * .10f, c.x - s * .20f, c.y - s * .40f, c.x - s * .055f, c.y - s * .46f)
        lineTo(c.x, c.y - s * .40f)
        lineTo(c.x + s * .055f, c.y - s * .46f)
        cubicTo(c.x + s * .20f, c.y - s * .40f, c.x + s * .26f, c.y - s * .10f, c.x, c.y)
        close()
    }
    val fill = Brush.radialGradient(listOf(Color(0xFFFF6FA3), Color(0xFFFFC2D8)), center = c, radius = s * .48f)
    repeat(5) { i ->
        rotate(i * 72f, pivot = c) {
            drawPath(petal, fill)
            drawPath(petal, Color(0xFFB8336A).copy(alpha = .45f), style = Stroke(width = s * .012f, join = StrokeJoin.Round))
        }
    }
    drawCircle(Color(0xFFFFE38A), radius = s * .085f, center = c)
    repeat(5) { i ->
        rotate(i * 72f + 36f, pivot = c) {
            drawLine(Color(0xFFC2185B), c, Offset(c.x, c.y - s * .16f), strokeWidth = s * .014f, cap = StrokeCap.Round)
            drawCircle(Color(0xFFFFE38A), radius = s * .022f, center = Offset(c.x, c.y - s * .17f))
        }
    }
}

/** A coral sun setting over two rolling waves inside a deep-sea disc. */
private fun DrawScope.drawOceanEmblem(s: Float) {
    val (l, t) = box(s)
    fun p(x: Float, y: Float) = Offset(l + x * s, t + y * s)
    val disc = Path().apply { addOval(androidx.compose.ui.geometry.Rect(p(.02f, .02f), p(.98f, .98f))) }
    drawPath(disc, Brush.verticalGradient(listOf(Color(0xFF00C6FB), Color(0xFF0A4F8C), Color(0xFF04121F)),
        startY = t, endY = t + s))
    clipPath(disc) {
        drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFC371), Color(0xFFFF6F61)), startY = t + s * .2f, endY = t + s * .62f),
            radius = s * .2f, center = p(.5f, .46f))
        listOf(.58f to Color(0xFFBFF3FF), .74f to Color(0xFF4DD0C8)).forEach { (y, color) ->
            val wave = Path().apply {
                moveTo(p(-.05f, y).x, p(-.05f, y).y)
                var x = -.05f
                while (x < 1.05f) {
                    quadraticTo(p(x + .1f, y - .07f).x, p(x + .1f, y - .07f).y, p(x + .2f, y).x, p(x + .2f, y).y)
                    x += .2f
                }
                lineTo(p(1.05f, 1.05f).x, p(1.05f, 1.05f).y)
                lineTo(p(-.05f, 1.05f).x, p(-.05f, 1.05f).y)
                close()
            }
            drawPath(wave, Brush.verticalGradient(listOf(color, Color(0xFF073A66)), startY = t + y * s, endY = t + s))
        }
    }
    drawPath(disc, Color(0xFFBFF3FF).copy(alpha = .6f), style = Stroke(width = s * .03f))
}

/** An eight-point girih star in turquoise and gold with a lapis centre. */
private fun DrawScope.drawPersianEmblem(s: Float) {
    val c = center
    fun star(r: Float): Path = Path().apply {
        // Two overlapping squares, one rotated 45 degrees, traced as a single 16-point outline.
        val inner = r * 0.7654f // cos(45°) / cos(22.5°): where the two squares' edges cross
        for (i in 0 until 16) {
            val angle = Math.toRadians((i * 22.5 - 90).toDouble())
            val radius = if (i % 2 == 0) r else inner
            val x = c.x + (radius * kotlin.math.cos(angle)).toFloat()
            val y = c.y + (radius * kotlin.math.sin(angle)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    val outer = star(s * .48f)
    drawPath(outer, Brush.linearGradient(listOf(Color(0xFF3FE0D8), Color(0xFF0F6E73)),
        start = Offset(c.x - s / 2f, c.y - s / 2f), end = Offset(c.x + s / 2f, c.y + s / 2f)))
    drawPath(outer, Color(0xFFE3B341), style = Stroke(width = s * .035f, join = StrokeJoin.Miter))
    drawPath(star(s * .30f), Color(0xFFE3B341), style = Stroke(width = s * .025f, join = StrokeJoin.Miter))
    drawCircle(Color(0xFF1E3F9A), radius = s * .14f, center = c)
    drawCircle(Color(0xFFE3B341), radius = s * .14f, center = c, style = Stroke(width = s * .02f))
    drawCircle(Color(0xFFE3B341), radius = s * .045f, center = c)
}
