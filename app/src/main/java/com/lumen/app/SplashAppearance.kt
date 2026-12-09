package com.lumen.app

import com.lumen.ui.screens.*
import net.kramb.lumen.R

private data class AccentSplashEntry(
    val rgb: Int,
    val lightStyle: Int,
    val darkStyle: Int,
    val amoledStyle: Int
)

private val ACCENT_SPLASH_PALETTE: List<AccentSplashEntry> = listOf(
    AccentSplashEntry(0x6937D4, R.style.Theme_Lumen_Starting_Accent_Sw6937D4_Light, R.style.Theme_Lumen_Starting_Accent_Sw6937D4_Dark, R.style.Theme_Lumen_Starting_Accent_Sw6937D4_Amoled),
    AccentSplashEntry(0x3174BF, R.style.Theme_Lumen_Starting_Accent_Sw3174BF_Light, R.style.Theme_Lumen_Starting_Accent_Sw3174BF_Dark, R.style.Theme_Lumen_Starting_Accent_Sw3174BF_Amoled),
    AccentSplashEntry(0x237D70, R.style.Theme_Lumen_Starting_Accent_Sw237D70_Light, R.style.Theme_Lumen_Starting_Accent_Sw237D70_Dark, R.style.Theme_Lumen_Starting_Accent_Sw237D70_Amoled),
    AccentSplashEntry(0x22C55E, R.style.Theme_Lumen_Starting_Accent_Sw22C55E_Light, R.style.Theme_Lumen_Starting_Accent_Sw22C55E_Dark, R.style.Theme_Lumen_Starting_Accent_Sw22C55E_Amoled),
    AccentSplashEntry(0xF97316, R.style.Theme_Lumen_Starting_Accent_SwF97316_Light, R.style.Theme_Lumen_Starting_Accent_SwF97316_Dark, R.style.Theme_Lumen_Starting_Accent_SwF97316_Amoled),
    AccentSplashEntry(0xDB2777, R.style.Theme_Lumen_Starting_Accent_SwDB2777_Light, R.style.Theme_Lumen_Starting_Accent_SwDB2777_Dark, R.style.Theme_Lumen_Starting_Accent_SwDB2777_Amoled),
    AccentSplashEntry(0xEF4444, R.style.Theme_Lumen_Starting_Accent_HueRed_Light, R.style.Theme_Lumen_Starting_Accent_HueRed_Dark, R.style.Theme_Lumen_Starting_Accent_HueRed_Amoled),
    AccentSplashEntry(0xFB923C, R.style.Theme_Lumen_Starting_Accent_HueOrange_Light, R.style.Theme_Lumen_Starting_Accent_HueOrange_Dark, R.style.Theme_Lumen_Starting_Accent_HueOrange_Amoled),
    AccentSplashEntry(0xF59E0B, R.style.Theme_Lumen_Starting_Accent_HueAmber_Light, R.style.Theme_Lumen_Starting_Accent_HueAmber_Dark, R.style.Theme_Lumen_Starting_Accent_HueAmber_Amoled),
    AccentSplashEntry(0xEAB308, R.style.Theme_Lumen_Starting_Accent_HueYellow_Light, R.style.Theme_Lumen_Starting_Accent_HueYellow_Dark, R.style.Theme_Lumen_Starting_Accent_HueYellow_Amoled),
    AccentSplashEntry(0x84CC16, R.style.Theme_Lumen_Starting_Accent_HueLime_Light, R.style.Theme_Lumen_Starting_Accent_HueLime_Dark, R.style.Theme_Lumen_Starting_Accent_HueLime_Amoled),
    AccentSplashEntry(0x10B981, R.style.Theme_Lumen_Starting_Accent_HueGreen_Light, R.style.Theme_Lumen_Starting_Accent_HueGreen_Dark, R.style.Theme_Lumen_Starting_Accent_HueGreen_Amoled),
    AccentSplashEntry(0x14B8A6, R.style.Theme_Lumen_Starting_Accent_HueTeal_Light, R.style.Theme_Lumen_Starting_Accent_HueTeal_Dark, R.style.Theme_Lumen_Starting_Accent_HueTeal_Amoled),
    AccentSplashEntry(0x06B6D4, R.style.Theme_Lumen_Starting_Accent_HueCyan_Light, R.style.Theme_Lumen_Starting_Accent_HueCyan_Dark, R.style.Theme_Lumen_Starting_Accent_HueCyan_Amoled),
    AccentSplashEntry(0x0EA5E9, R.style.Theme_Lumen_Starting_Accent_HueSky_Light, R.style.Theme_Lumen_Starting_Accent_HueSky_Dark, R.style.Theme_Lumen_Starting_Accent_HueSky_Amoled),
    AccentSplashEntry(0x3B82F6, R.style.Theme_Lumen_Starting_Accent_HueBlue_Light, R.style.Theme_Lumen_Starting_Accent_HueBlue_Dark, R.style.Theme_Lumen_Starting_Accent_HueBlue_Amoled),
    AccentSplashEntry(0x6366F1, R.style.Theme_Lumen_Starting_Accent_HueIndigo_Light, R.style.Theme_Lumen_Starting_Accent_HueIndigo_Dark, R.style.Theme_Lumen_Starting_Accent_HueIndigo_Amoled),
    AccentSplashEntry(0x8B5CF6, R.style.Theme_Lumen_Starting_Accent_HueViolet_Light, R.style.Theme_Lumen_Starting_Accent_HueViolet_Dark, R.style.Theme_Lumen_Starting_Accent_HueViolet_Amoled),
    AccentSplashEntry(0xA855F7, R.style.Theme_Lumen_Starting_Accent_HuePurple_Light, R.style.Theme_Lumen_Starting_Accent_HuePurple_Dark, R.style.Theme_Lumen_Starting_Accent_HuePurple_Amoled),
    AccentSplashEntry(0xD946EF, R.style.Theme_Lumen_Starting_Accent_HueFuchsia_Light, R.style.Theme_Lumen_Starting_Accent_HueFuchsia_Dark, R.style.Theme_Lumen_Starting_Accent_HueFuchsia_Amoled),
    AccentSplashEntry(0xEC4899, R.style.Theme_Lumen_Starting_Accent_HuePink_Light, R.style.Theme_Lumen_Starting_Accent_HuePink_Dark, R.style.Theme_Lumen_Starting_Accent_HuePink_Amoled),
    AccentSplashEntry(0xF43F5E, R.style.Theme_Lumen_Starting_Accent_HueRose_Light, R.style.Theme_Lumen_Starting_Accent_HueRose_Dark, R.style.Theme_Lumen_Starting_Accent_HueRose_Amoled),
    AccentSplashEntry(0xFFB4AB, R.style.Theme_Lumen_Starting_Accent_PastelRose_Light, R.style.Theme_Lumen_Starting_Accent_PastelRose_Dark, R.style.Theme_Lumen_Starting_Accent_PastelRose_Amoled),
    AccentSplashEntry(0xFFB77C, R.style.Theme_Lumen_Starting_Accent_PastelOrange_Light, R.style.Theme_Lumen_Starting_Accent_PastelOrange_Dark, R.style.Theme_Lumen_Starting_Accent_PastelOrange_Amoled),
    AccentSplashEntry(0xE9C349, R.style.Theme_Lumen_Starting_Accent_PastelGold_Light, R.style.Theme_Lumen_Starting_Accent_PastelGold_Dark, R.style.Theme_Lumen_Starting_Accent_PastelGold_Amoled),
    AccentSplashEntry(0x8CD899, R.style.Theme_Lumen_Starting_Accent_PastelGreen_Light, R.style.Theme_Lumen_Starting_Accent_PastelGreen_Dark, R.style.Theme_Lumen_Starting_Accent_PastelGreen_Amoled),
    AccentSplashEntry(0x7AD8CB, R.style.Theme_Lumen_Starting_Accent_PastelTeal_Light, R.style.Theme_Lumen_Starting_Accent_PastelTeal_Dark, R.style.Theme_Lumen_Starting_Accent_PastelTeal_Amoled),
    AccentSplashEntry(0x9ECAFF, R.style.Theme_Lumen_Starting_Accent_PastelBlue_Light, R.style.Theme_Lumen_Starting_Accent_PastelBlue_Dark, R.style.Theme_Lumen_Starting_Accent_PastelBlue_Amoled),
    AccentSplashEntry(0xD5B8FF, R.style.Theme_Lumen_Starting_Accent_PastelViolet_Light, R.style.Theme_Lumen_Starting_Accent_PastelViolet_Dark, R.style.Theme_Lumen_Starting_Accent_PastelViolet_Amoled),
    AccentSplashEntry(0xFFB0C8, R.style.Theme_Lumen_Starting_Accent_PastelPink_Light, R.style.Theme_Lumen_Starting_Accent_PastelPink_Dark, R.style.Theme_Lumen_Starting_Accent_PastelPink_Amoled),
    AccentSplashEntry(0xB3261E, R.style.Theme_Lumen_Starting_Accent_DeepRed_Light, R.style.Theme_Lumen_Starting_Accent_DeepRed_Dark, R.style.Theme_Lumen_Starting_Accent_DeepRed_Amoled),
    AccentSplashEntry(0x9A4500, R.style.Theme_Lumen_Starting_Accent_DeepOrange_Light, R.style.Theme_Lumen_Starting_Accent_DeepOrange_Dark, R.style.Theme_Lumen_Starting_Accent_DeepOrange_Amoled),
    AccentSplashEntry(0x146C2E, R.style.Theme_Lumen_Starting_Accent_DeepGreen_Light, R.style.Theme_Lumen_Starting_Accent_DeepGreen_Dark, R.style.Theme_Lumen_Starting_Accent_DeepGreen_Amoled),
    AccentSplashEntry(0x006A60, R.style.Theme_Lumen_Starting_Accent_DeepTeal_Light, R.style.Theme_Lumen_Starting_Accent_DeepTeal_Dark, R.style.Theme_Lumen_Starting_Accent_DeepTeal_Amoled),
    AccentSplashEntry(0x0B57D0, R.style.Theme_Lumen_Starting_Accent_DeepBlue_Light, R.style.Theme_Lumen_Starting_Accent_DeepBlue_Dark, R.style.Theme_Lumen_Starting_Accent_DeepBlue_Amoled),
    AccentSplashEntry(0x984061, R.style.Theme_Lumen_Starting_Accent_DeepPink_Light, R.style.Theme_Lumen_Starting_Accent_DeepPink_Dark, R.style.Theme_Lumen_Starting_Accent_DeepPink_Amoled),
    AccentSplashEntry(0xE2E8F0, R.style.Theme_Lumen_Starting_Accent_NeutralLight_Light, R.style.Theme_Lumen_Starting_Accent_NeutralLight_Dark, R.style.Theme_Lumen_Starting_Accent_NeutralLight_Amoled),
    AccentSplashEntry(0x94A3B8, R.style.Theme_Lumen_Starting_Accent_NeutralMid_Light, R.style.Theme_Lumen_Starting_Accent_NeutralMid_Dark, R.style.Theme_Lumen_Starting_Accent_NeutralMid_Amoled),
    AccentSplashEntry(0x475569, R.style.Theme_Lumen_Starting_Accent_NeutralDark_Light, R.style.Theme_Lumen_Starting_Accent_NeutralDark_Dark, R.style.Theme_Lumen_Starting_Accent_NeutralDark_Amoled)
)

private val ACCENT_HEX_REGEX = Regex("#[0-9a-fA-F]{6}")

private fun parseAccentRgbOrNull(hex: String): Int? =
    hex.trim().takeIf { ACCENT_HEX_REGEX.matches(it) }?.drop(1)?.toIntOrNull(16)

private fun redmeanDistanceSq(rgb1: Int, rgb2: Int): Long {
    val r1 = (rgb1 shr 16) and 0xFF
    val g1 = (rgb1 shr 8) and 0xFF
    val b1 = rgb1 and 0xFF
    val r2 = (rgb2 shr 16) and 0xFF
    val g2 = (rgb2 shr 8) and 0xFF
    val b2 = rgb2 and 0xFF
    val rMean = (r1 + r2) / 2L
    val dr = (r1 - r2).toLong()
    val dg = (g1 - g2).toLong()
    val db = (b1 - b2).toLong()
    return ((512L + rMean) * dr * dr shr 8) + 4L * dg * dg + ((767L - rMean) * db * db shr 8)
}

/** Stable resource themes are persisted by Android for the next cold launch. */
internal fun splashThemeFor(
    state: SettingsUiState,
    light: Boolean,
    resolvedPrimaryArgb: Int? = null
): Int {
    // Liquid Glass replaces the theme, accent and AMOLED choices, so its splash does too.
    if (state.liquidGlass) return if (light) R.style.Theme_Lumen_Starting_GLASS_Light else R.style.Theme_Lumen_Starting_GLASS_Dark
    val variant = if (light) 0 else if (state.useAmoledBlack) 2 else 1
    val explicitAccentRgb = parseAccentRgbOrNull(state.accentColor)
    val customInkRgb = when {
        explicitAccentRgb != null -> explicitAccentRgb
        state.useMaterialYou && resolvedPrimaryArgb != null -> resolvedPrimaryArgb and 0xFFFFFF
        else -> null
    }
    if (customInkRgb != null) {
        val closest = ACCENT_SPLASH_PALETTE.minByOrNull { redmeanDistanceSq(it.rgb, customInkRgb) }
        if (closest != null) {
            return when (variant) {
                0 -> closest.lightStyle
                2 -> closest.amoledStyle
                else -> closest.darkStyle
            }
        }
    }
    return when (state.themePreset) {
        ThemePreset.LIGHT -> intArrayOf(R.style.Theme_Lumen_Starting_LIGHT_Light, R.style.Theme_Lumen_Starting_LIGHT_Dark, R.style.Theme_Lumen_Starting_LIGHT_Amoled)[variant]
        ThemePreset.DARK -> intArrayOf(R.style.Theme_Lumen_Starting_DARK_Light, R.style.Theme_Lumen_Starting_DARK_Dark, R.style.Theme_Lumen_Starting_DARK_Amoled)[variant]
        ThemePreset.DRACULA -> intArrayOf(R.style.Theme_Lumen_Starting_DRACULA_Light, R.style.Theme_Lumen_Starting_DRACULA_Dark, R.style.Theme_Lumen_Starting_DRACULA_Amoled)[variant]
        ThemePreset.CATPPUCCIN -> intArrayOf(R.style.Theme_Lumen_Starting_CATPPUCCIN_Light, R.style.Theme_Lumen_Starting_CATPPUCCIN_Dark, R.style.Theme_Lumen_Starting_CATPPUCCIN_Amoled)[variant]
        ThemePreset.NORD -> intArrayOf(R.style.Theme_Lumen_Starting_NORD_Light, R.style.Theme_Lumen_Starting_NORD_Dark, R.style.Theme_Lumen_Starting_NORD_Amoled)[variant]
        ThemePreset.GITHUB -> intArrayOf(R.style.Theme_Lumen_Starting_GITHUB_Light, R.style.Theme_Lumen_Starting_GITHUB_Dark, R.style.Theme_Lumen_Starting_GITHUB_Amoled)[variant]
        ThemePreset.GRUVBOX -> intArrayOf(R.style.Theme_Lumen_Starting_GRUVBOX_Light, R.style.Theme_Lumen_Starting_GRUVBOX_Dark, R.style.Theme_Lumen_Starting_GRUVBOX_Amoled)[variant]
        ThemePreset.TOKYO_NIGHT -> intArrayOf(R.style.Theme_Lumen_Starting_TOKYO_NIGHT_Light, R.style.Theme_Lumen_Starting_TOKYO_NIGHT_Dark, R.style.Theme_Lumen_Starting_TOKYO_NIGHT_Amoled)[variant]
        ThemePreset.MONOKAI -> intArrayOf(R.style.Theme_Lumen_Starting_MONOKAI_Light, R.style.Theme_Lumen_Starting_MONOKAI_Dark, R.style.Theme_Lumen_Starting_MONOKAI_Amoled)[variant]
        ThemePreset.MATERIAL -> intArrayOf(R.style.Theme_Lumen_Starting_MATERIAL_Light, R.style.Theme_Lumen_Starting_MATERIAL_Dark, R.style.Theme_Lumen_Starting_MATERIAL_Amoled)[variant]
        ThemePreset.SOLARIZED -> intArrayOf(R.style.Theme_Lumen_Starting_SOLARIZED_Light, R.style.Theme_Lumen_Starting_SOLARIZED_Dark, R.style.Theme_Lumen_Starting_SOLARIZED_Amoled)[variant]
        ThemePreset.ROSE_PINE -> intArrayOf(R.style.Theme_Lumen_Starting_ROSE_PINE_Light, R.style.Theme_Lumen_Starting_ROSE_PINE_Dark, R.style.Theme_Lumen_Starting_ROSE_PINE_Amoled)[variant]
        ThemePreset.BARCELONA -> intArrayOf(R.style.Theme_Lumen_Starting_BARCELONA_Light, R.style.Theme_Lumen_Starting_BARCELONA_Dark, R.style.Theme_Lumen_Starting_BARCELONA_Amoled)[variant]
        ThemePreset.GTA_VI -> intArrayOf(R.style.Theme_Lumen_Starting_GTA_VI_Light, R.style.Theme_Lumen_Starting_GTA_VI_Dark, R.style.Theme_Lumen_Starting_GTA_VI_Amoled)[variant]
        ThemePreset.AURORA -> intArrayOf(R.style.Theme_Lumen_Starting_AURORA_Light, R.style.Theme_Lumen_Starting_AURORA_Dark, R.style.Theme_Lumen_Starting_AURORA_Amoled)[variant]
        ThemePreset.SAKURA -> intArrayOf(R.style.Theme_Lumen_Starting_SAKURA_Light, R.style.Theme_Lumen_Starting_SAKURA_Dark, R.style.Theme_Lumen_Starting_SAKURA_Amoled)[variant]
        ThemePreset.OCEAN -> intArrayOf(R.style.Theme_Lumen_Starting_OCEAN_Light, R.style.Theme_Lumen_Starting_OCEAN_Dark, R.style.Theme_Lumen_Starting_OCEAN_Amoled)[variant]
        ThemePreset.PERSIAN -> intArrayOf(R.style.Theme_Lumen_Starting_PERSIAN_Light, R.style.Theme_Lumen_Starting_PERSIAN_Dark, R.style.Theme_Lumen_Starting_PERSIAN_Amoled)[variant]
    }
}
