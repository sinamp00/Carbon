package com.carbonvpn.app.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.ktx.animateColorScheme
import com.carbonvpn.app.domain.model.AppDesign
import com.carbonvpn.app.domain.model.BentoPrefs
import com.carbonvpn.app.domain.model.GlassPrefs
import com.carbonvpn.app.ui.glass.GlassLook
import com.carbonvpn.app.ui.glass.GlassPalette
import com.carbonvpn.app.ui.glass.LocalGlassLook
import com.carbonvpn.app.ui.glass.glassColorScheme
import com.carbonvpn.app.ui.bento.BentoPalettes
import com.carbonvpn.app.ui.bento.BentoStyle
import com.carbonvpn.app.ui.bento.LocalBentoStyle
import com.carbonvpn.app.ui.bento.bentoColorScheme
import com.carbonvpn.app.domain.model.ColorContrast
import com.carbonvpn.app.domain.model.ColorStyle

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CarbonTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,

    accentColor: Int = 0,
    amoledBlack: Boolean = false,

    colorStyle: ColorStyle = ColorStyle.ZedSecure,
    colorContrast: ColorContrast = ColorContrast.Standard,
    animateColors: Boolean = true,

    design: AppDesign = AppDesign.Bento,

    bento: BentoPrefs = BentoPrefs(),

    glass: GlassPrefs = GlassPrefs(),

    noir: com.carbonvpn.app.domain.model.NoirPrefs = com.carbonvpn.app.domain.model.NoirPrefs(),

    reduceMotion: Boolean = false,

    languageTag: String = "en",

    fontScale: Float = 1f,

    font: com.carbonvpn.app.domain.model.UiFont = com.carbonvpn.app.domain.model.UiFont.Auto,

    uiScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    com.carbonvpn.app.ui.format.isolateForRightToLeft(languageTag == "fa")
    val system = if (dynamicColor) dynamicColorSchemeOrNull(darkTheme) else null
    val bentoSeed = system?.primary ?: accentSeed(accentColor)
    val bentoColors = remember(bento.palette, darkTheme, bentoSeed, amoledBlack) {
        BentoPalettes.of(bento.palette, darkTheme, bentoSeed, amoledBlack)
    }
    val glassColors = remember(glass, darkTheme) { GlassPalette.of(darkTheme, glass) }
    val arcade = design == AppDesign.Arcade
    // Every shape and icon asks PixelMode, so it is set before any of them is drawn.
    val pixel = with(LocalDensity.current) { kotlin.math.max(1f, kotlin.math.round(PIXEL_DP.dp.toPx())) }
    if (PixelMode.on != arcade) PixelMode.on = arcade
    if (PixelMode.unit != pixel) PixelMode.unit = pixel
    val craft = arcade && noir.world == com.carbonvpn.app.domain.model.ArcadeWorld.Blocks
    if (PixelMode.craft != craft) PixelMode.craft = craft
    val xp = design == AppDesign.Xp
    if (SkinShape.xp != xp) SkinShape.xp = xp
    val square = design == AppDesign.Ascii
    if (SkinShape.square != square) SkinShape.square = square
    val noirPrefs = remember(noir, design) { if (arcade) com.carbonvpn.app.ui.noir.ArcadePalette.prefs(noir) else com.carbonvpn.app.ui.noir.NoirSkins.prefs(design, noir) }
    val noirColors = remember(noir, design, darkTheme) {
        if (arcade) com.carbonvpn.app.ui.noir.ArcadePalette.of(noir) else com.carbonvpn.app.ui.noir.NoirSkins.colors(design, noir) ?: com.carbonvpn.app.ui.noir.NoirPalette.of(noir, darkTheme)
    }
    val scheme = when (design) {
        AppDesign.Bento -> remember(bentoColors) { bentoColorScheme(bentoColors) }
        AppDesign.Glass -> remember(glassColors) { glassColorScheme(glassColors) }
        AppDesign.Noir, AppDesign.Arcade, AppDesign.Ascii, AppDesign.Xp -> remember(noirColors) { com.carbonvpn.app.ui.noir.noirColorScheme(noirColors) }
        else -> (system ?: rememberZedColorScheme(darkTheme, accentColor, colorStyle, colorContrast))
            .let { if (amoledBlack) it.amoled(darkTheme) else it }
    }
    val bentoStyle = remember(bentoColors, bento, languageTag) { BentoStyle(bentoColors, bento, latin = languageTag != "fa") }
    val glassLook = remember(glassColors, glass, languageTag) { GlassLook(glassColors, glass, latin = languageTag != "fa") }
    val noirFonts = if (arcade) {
        com.carbonvpn.app.ui.noir.rememberArcadeFonts()
    } else if (design.skin) {
        com.carbonvpn.app.ui.noir.rememberSkinFonts(design, languageTag)
    } else if (design.noirLayout) {
        com.carbonvpn.app.ui.noir.rememberNoirFonts(noir.font, noir.numbers, languageTag)
    } else {
        com.carbonvpn.app.ui.noir.NoirFonts.Fallback
    }
    val noirLook = remember(noirColors, noirPrefs, languageTag, noirFonts, reduceMotion) {
        com.carbonvpn.app.ui.noir.NoirLook(
            colors = noirColors,
            prefs = noirPrefs,
            latin = languageTag != "fa",
            fonts = noirFonts,
            motion = com.carbonvpn.app.ui.noir.NoirMotion(noir.speed, reduceMotion),
        )
    }
    val colorScheme = if (animateColors) {
        animateColorScheme(scheme, animationSpec = { spring(stiffness = Spring.StiffnessMediumLow) })
    } else {
        scheme
    }

    val density = LocalDensity.current
    val scale = com.carbonvpn.app.domain.model.UiScale.clamp(uiScale)
    val scaled = remember(density, fontScale, scale) {
        if (fontScale == 1f && scale == 1f) density else Density(density.density * scale, density.fontScale * fontScale)
    }
    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        shapes = CarbonShapes,
        typography = typographyFor(languageTag, design, font, noir.font),
    ) {
        CompositionLocalProvider(
            LocalDensity provides scaled,
            LocalAppDesign provides design,
            LocalBentoStyle provides bentoStyle,
            LocalGlassLook provides glassLook,
            com.carbonvpn.app.ui.noir.LocalNoirLook provides noirLook,
            content = content,
        )
    }
}

@Composable
fun rememberZedColorScheme(
    dark: Boolean,
    accent: Int,
    style: ColorStyle,
    contrast: ColorContrast,
): ColorScheme = remember(dark, accent, style, contrast) { carbonColorScheme(dark, accent, style, contrast) }

fun carbonColorScheme(dark: Boolean, accent: Int, style: ColorStyle, contrast: ColorContrast): ColorScheme {
    val seed = accentSeed(accent)
    return if (style == ColorStyle.ZedSecure) {
        dynamicColorScheme(
            seedColor = seed,
            isDark = dark,
            primary = seed,
            secondary = BrandTeal,
            tertiary = BrandRose,
            style = PaletteStyle.TonalSpot,
            contrastLevel = contrast.level,
            specVersion = ColorSpec.SpecVersion.SPEC_2025,
        )
    } else {
        dynamicColorScheme(
            seedColor = seed,
            isDark = dark,
            style = style.palette,
            contrastLevel = contrast.level,
            specVersion = ColorSpec.SpecVersion.SPEC_2025,
        )
    }
}

fun accentSeed(index: Int): Color = AccentPresets.getOrNull(index)?.light ?: BrandIris

val ColorStyle.palette: PaletteStyle
    get() = when (this) {
        ColorStyle.ZedSecure, ColorStyle.TonalSpot -> PaletteStyle.TonalSpot
        ColorStyle.Vibrant -> PaletteStyle.Vibrant
        ColorStyle.Expressive -> PaletteStyle.Expressive
        ColorStyle.Rainbow -> PaletteStyle.Rainbow
        ColorStyle.FruitSalad -> PaletteStyle.FruitSalad
        ColorStyle.Fidelity -> PaletteStyle.Fidelity
        ColorStyle.Neutral -> PaletteStyle.Neutral
        ColorStyle.Monochrome -> PaletteStyle.Monochrome
    }

/** The size of one art pixel. */
private const val PIXEL_DP = 2.6f

val LocalAppDesign = staticCompositionLocalOf { AppDesign.Bento }

@Composable
expect fun dynamicColorSchemeOrNull(darkTheme: Boolean): ColorScheme?
