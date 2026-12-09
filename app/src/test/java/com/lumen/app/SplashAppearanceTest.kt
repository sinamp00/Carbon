package com.lumen.app

import com.lumen.ui.screens.SettingsUiState
import com.lumen.ui.screens.ThemePreset
import net.kramb.lumen.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SplashAppearanceTest {
    @Test
    fun accentColorOverridesDefaultPurpleSplashTheme() {
        val defaultDark = splashThemeFor(SettingsUiState(themePreset = ThemePreset.DARK), light = false)
        assertEquals(R.style.Theme_Lumen_Starting_DARK_Dark, defaultDark)

        val greenDark = splashThemeFor(
            SettingsUiState(themePreset = ThemePreset.DARK, accentColor = "#22C55E"),
            light = false
        )
        assertEquals(R.style.Theme_Lumen_Starting_Accent_Sw22C55E_Dark, greenDark)
        assertNotEquals(defaultDark, greenDark)

        val orangeLight = splashThemeFor(
            SettingsUiState(themePreset = ThemePreset.LIGHT, accentColor = "#F97316"),
            light = true
        )
        assertEquals(R.style.Theme_Lumen_Starting_Accent_SwF97316_Light, orangeLight)

        val customTealAmoled = splashThemeFor(
            SettingsUiState(themePreset = ThemePreset.DARK, useAmoledBlack = true, accentColor = "#12BAAC"),
            light = false
        )
        assertEquals(R.style.Theme_Lumen_Starting_Accent_HueTeal_Amoled, customTealAmoled)
    }

    @Test
    fun materialYouSyncsSplashInkFromResolvedPrimary() {
        val defaultDark = splashThemeFor(SettingsUiState(themePreset = ThemePreset.DARK), light = false)
        val materialYouBlue = splashThemeFor(
            SettingsUiState(themePreset = ThemePreset.DARK, useMaterialYou = true),
            light = false,
            resolvedPrimaryArgb = 0xFF9ECAFF.toInt()
        )
        assertEquals(R.style.Theme_Lumen_Starting_Accent_PastelBlue_Dark, materialYouBlue)
        assertNotEquals(defaultDark, materialYouBlue)
    }

    @Test
    fun barcelonaAndGtaViSplashStylesMapForAllVariants() {
        assertEquals(
            R.style.Theme_Lumen_Starting_BARCELONA_Dark,
            splashThemeFor(SettingsUiState(themePreset = ThemePreset.BARCELONA), light = false)
        )
        assertEquals(
            R.style.Theme_Lumen_Starting_BARCELONA_Amoled,
            splashThemeFor(SettingsUiState(themePreset = ThemePreset.BARCELONA, useAmoledBlack = true), light = false)
        )
        assertEquals(
            R.style.Theme_Lumen_Starting_BARCELONA_Light,
            splashThemeFor(SettingsUiState(themePreset = ThemePreset.BARCELONA), light = true)
        )
        assertEquals(
            R.style.Theme_Lumen_Starting_GTA_VI_Dark,
            splashThemeFor(SettingsUiState(themePreset = ThemePreset.GTA_VI), light = false)
        )
        assertEquals(
            R.style.Theme_Lumen_Starting_GTA_VI_Amoled,
            splashThemeFor(SettingsUiState(themePreset = ThemePreset.GTA_VI, useAmoledBlack = true), light = false)
        )
        assertEquals(
            R.style.Theme_Lumen_Starting_GTA_VI_Light,
            splashThemeFor(SettingsUiState(themePreset = ThemePreset.GTA_VI), light = true)
        )
    }
}
