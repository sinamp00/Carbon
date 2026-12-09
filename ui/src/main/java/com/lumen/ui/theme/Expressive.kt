package com.lumen.ui.theme

import dev.cluvex.zedsecure.ui.glass.sheetOpaque
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.lumen.ui.screens.ThemePreset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver

/** Art direction tokens. Text and decorative accents always travel as contrast pairs. */
data class ExpressivePalette(
    val stage: Color, val onStage: Color,
    val lime: Color, val onLime: Color,
    val coral: Color, val onCoral: Color,
    val lavender: Color, val onLavender: Color,
    val blue: Color, val onBlue: Color
)

private val LightExpressive = ExpressivePalette(
    stage = Color(0xFF2B1744), onStage = Color(0xFFF2DEFF),
    lime = Color(0xFFE1F59A), onLime = Color(0xFF29350D),
    coral = Color(0xFFFFC5B5), onCoral = Color(0xFF5C281E),
    lavender = Color(0xFFE3CEFF), onLavender = Color(0xFF402365),
    blue = Color(0xFFCEDFFF), onBlue = Color(0xFF20385C)
)
private val DarkExpressive = ExpressivePalette(
    stage = Color(0xFF3D2057), onStage = Color(0xFFF3E4FF),
    lime = Color(0xFFC7ED64), onLime = Color(0xFF29350D),
    coral = Color(0xFF512724), onCoral = Color(0xFFFFDBCF),
    lavender = Color(0xFF321B49), onLavender = Color(0xFFF1DBFF),
    blue = Color(0xFF182C47), onBlue = Color(0xFFD8E6FF)
)

private val BarcelonaExpressiveDark = ExpressivePalette(
    stage = Color(0xFF004D98), onStage = Color(0xFFF6F9FF),
    lime = Color(0xFFEDBB00), onLime = Color(0xFF1A1100),
    coral = Color(0xFFA50044), onCoral = Color(0xFFFFEEF3),
    lavender = Color(0xFF6B082B), onLavender = Color(0xFFFFEBF1),
    blue = Color(0xFF003B78), onBlue = Color(0xFFEAF3FF)
)

private val GtaViExpressiveDark = ExpressivePalette(
    stage = Color(0xFF2B1136), onStage = Color(0xFFFFECF6),
    lime = Color(0xFFFFDF5D), onLime = Color(0xFF220A29),
    coral = Color(0xFF6E1648), onCoral = Color(0xFFFFDCF0),
    lavender = Color(0xFF3B1445), onLavender = Color(0xFFFFE8F7),
    blue = Color(0xFF0A2E82), onBlue = Color(0xFFE5F4FF)
)

internal val LocalExpressivePreset = staticCompositionLocalOf { ThemePreset.DARK }

fun isBarcelonaVibeActive(preset: ThemePreset, primary: Color, isDark: Boolean): Boolean =
    isDark && preset == ThemePreset.BARCELONA && (primary == Color(0xFF2660EB) || primary == Color(0xFF0055AC))

fun isGtaViVibeActive(preset: ThemePreset, primary: Color, isDark: Boolean): Boolean =
    isDark && preset == ThemePreset.GTA_VI && (primary == Color(0xFFF46B88) || primary == Color(0xFFFF4D94))

@Composable
fun expressivePalette(): ExpressivePalette {
    val scheme = MaterialTheme.colorScheme
    if (dev.cluvex.zedsecure.ui.glass.Glass.active) {
        // Liquid Glass: Carbon's coloured cards (tour, sign-in, routing, logs, editors...) take
        // neutral glass surfaces with the Glass tint as the one accent, like ZedSecure.
        val c = dev.cluvex.zedsecure.ui.glass.Glass.colors
        return ExpressivePalette(
            stage = c.sheetOpaque, onStage = c.label,
            lime = c.tint, onLime = Color.White,
            coral = scheme.surfaceContainerHigh, onCoral = c.label,
            lavender = scheme.surfaceContainerHigh, onLavender = c.label,
            blue = scheme.primaryContainer, onBlue = scheme.onPrimaryContainer,
        )
    }
    val preset = LocalExpressivePreset.current
    val isLight = scheme.background.luminance() > .5f
    val brand = if (isLight) LightExpressive else DarkExpressive
    if (preset in setOf(ThemePreset.LIGHT, ThemePreset.DARK)) {
        return (if (scheme.primary == LumenLightAccent || scheme.primary == LumenDarkAccent) brand
        else brand.copy(stage = scheme.primary, onStage = scheme.onPrimary,
            lavender = scheme.primaryContainer, onLavender = scheme.onPrimaryContainer,
            blue = scheme.secondaryContainer, onBlue = scheme.onSecondaryContainer,
            coral = scheme.tertiaryContainer, onCoral = scheme.onTertiaryContainer)).readable()
    }
    SignatureThemes.vibeActive(preset, scheme.primary, !isLight)?.let { return it.expressive.readable() }
    if (isBarcelonaVibeActive(preset, scheme.primary, !isLight)) {
        return BarcelonaExpressiveDark.readable()
    }
    if (isGtaViVibeActive(preset, scheme.primary, !isLight)) {
        return GtaViExpressiveDark.readable()
    }
    return (if (scheme.primary == LumenLightAccent || scheme.primary == LumenDarkAccent) brand
    else brand.copy(stage = scheme.primary.copy(alpha = .28f).compositeOver(scheme.background), onStage = scheme.onSurface,
        lime = scheme.secondary, onLime = scheme.onSecondary,
        lavender = scheme.primaryContainer, onLavender = scheme.onPrimaryContainer,
        blue = scheme.secondaryContainer, onBlue = scheme.onSecondaryContainer,
        coral = scheme.tertiaryContainer, onCoral = scheme.onTertiaryContainer)).readable()
}

private fun ExpressivePalette.readable() = copy(
    onStage = readableForeground(stage, onStage),
    onLime = readableForeground(lime, onLime),
    onCoral = readableForeground(coral, onCoral),
    onLavender = readableForeground(lavender, onLavender),
    onBlue = readableForeground(blue, onBlue)
)