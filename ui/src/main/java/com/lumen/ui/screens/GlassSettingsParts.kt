package com.lumen.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.lumen.ui.components.tourTarget
import dev.cluvex.zedsecure.ui.glass.Glass
import dev.cluvex.zedsecure.ui.glass.GlassArtBadge
import dev.cluvex.zedsecure.ui.glass.GlassBadge
import dev.cluvex.zedsecure.ui.glass.GlassBanner
import dev.cluvex.zedsecure.ui.glass.GlassIcons
import dev.cluvex.zedsecure.ui.glass.GlassRow
import dev.cluvex.zedsecure.ui.glass.GlassSettingsGroup
import dev.cluvex.zedsecure.ui.glass.GlassSettingsPage
import dev.cluvex.zedsecure.ui.glass.IosColors
import dev.cluvex.zedsecure.ui.settings.SettingsArt

/*
 * Carbon's settings hub in ZedSecure's Liquid Glass design: a large title, a banner row and
 * grouped inset rows with coloured glyph badges, built from ZedSecure's Glass settings kit
 * (AGPL-3.0, see LICENSE and NOTICE).
 */
/** Bottom room a glass page leaves so its last row scrolls clear of the floating dock. */
internal val GlassDockClearance: androidx.compose.ui.unit.Dp
    @Composable get() = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
        dev.cluvex.zedsecure.ui.glass.GlassTabBarHeight + dev.cluvex.zedsecure.ui.glass.GlassTabBarMargin + 10.dp

@Composable
internal fun GlassSettingsHub(
    state: SettingsUiState,
    onOpen: (SettingsTileId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalStrings.current
    val dark = Glass.colors.dark
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    @Composable
    fun Item(id: SettingsTileId, color: Color, icon: ImageVector, value: String? = null) {
        GlassRow(
            modifier = if (id == SettingsTileId.APPEARANCE)
                Modifier.tourTarget(com.lumen.ui.components.CarbonTourTargets.APPEARANCE_CARD) else Modifier,
            title = settingsTileTitle(id, s),
            value = value,
            leading = { GlassBadge(color, icon = icon) },
            chevron = true,
            onClick = { onOpen(id) },
        )
    }

    GlassSettingsPage(
        title = s.settings,
        // GlassSettingsPage adds its own 28dp after the last group.
        contentPadding = PaddingValues(top = top, bottom = GlassDockClearance - 28.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        GlassSettingsGroup(title = null) {
            GlassBanner(
                title = settingsTileTitle(SettingsTileId.MOZILLA, s),
                subtitle = s.foxyAdvancedSettings,
                art = SettingsArt("vpn"),
                onClick = { onOpen(SettingsTileId.MOZILLA) },
            )
        }
        GlassSettingsGroup(title = s.appearance) {
            // Liquid Glass replaces the theme preset, so the row names the active design.
            Item(SettingsTileId.APPEARANCE, IosColors.cyan(dark), GlassIcons.Palette, "Liquid Glass")
            Item(SettingsTileId.APP, IosColors.gray(dark), GlassIcons.Sliders)
        }
        GlassSettingsGroup(title = s.routing) {
            Item(SettingsTileId.ROUTING, IosColors.orange(dark), GlassIcons.Routing)
            Item(SettingsTileId.DNS, IosColors.blue(dark), GlassIcons.Globe)
            Item(SettingsTileId.PING, IosColors.pink(dark), GlassIcons.Gauge)
            Item(SettingsTileId.SUBSCRIPTIONS, IosColors.indigo(dark), GlassIcons.Cloud)
            Item(SettingsTileId.TRAFFIC, IosColors.red(dark), GlassIcons.Waveform)
            Item(SettingsTileId.SHARE, IosColors.green(dark), GlassIcons.Antenna)
        }
        GlassSettingsGroup(title = s.settingsJournal) {
            Item(SettingsTileId.LOGS, IosColors.brown(dark), GlassIcons.Logs)
            Item(SettingsTileId.UPDATES, IosColors.green(dark), GlassIcons.Sync)
        }
        GlassSettingsGroup(title = s.community) {
            GlassRow(
                title = settingsTileTitle(SettingsTileId.COMMUNITY, s),
                leading = { GlassArtBadge(SettingsArt("telegram")) },
                chevron = true,
                onClick = { onOpen(SettingsTileId.COMMUNITY) },
            )
            GlassRow(
                title = settingsTileTitle(SettingsTileId.TOUR, s),
                leading = { GlassArtBadge(SettingsArt("tour")) },
                chevron = true,
                onClick = { onOpen(SettingsTileId.TOUR) },
            )
        }
    }
}
