@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.carbonvpn.app.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.platform.AppInfo
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.*
import com.carbonvpn.app.ui.bento.Bento
import com.carbonvpn.app.ui.bento.BentoCard
import com.carbonvpn.app.ui.bento.BentoToneKind
import com.carbonvpn.app.ui.bento.BentoType
import com.carbonvpn.app.ui.glass.Glass
import com.carbonvpn.app.ui.glass.GlassType
import com.carbonvpn.app.ui.glass.GlassZMark
import com.carbonvpn.app.ui.glass.glassCell
import com.carbonvpn.app.ui.glass.glassHighlight
import com.carbonvpn.app.ui.platform.LocalPlatform
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private const val TELEGRAM_URL = "https://t.me/Carbon_git"
private const val GITHUB_URL = "https://github.com/sinamp00/Carbon"
private const val APP_SOURCE_URL = "https://github.com/sinamp00/Carbon"
private const val XRAY_SOURCE_URL = "https://github.com/sinamp00/Carbon"
private const val LIB_SOURCE_URL = "https://github.com/sinamp00/Carbon/releases"
private const val LICENSE_URL = "https://github.com/sinamp00/Carbon/blob/main/LICENSE"

@Composable
internal fun AboutPage(contentPadding: PaddingValues, modifier: Modifier) {
    val platform = LocalPlatform.current
    SettingsPageScaffold(
        title = stringResource(Res.string.settings_about),
        art = SettingsArts.About,
        contentPadding = contentPadding,
        modifier = modifier,
    ) {
        AboutHero()
        SettingsGroup(stringResource(Res.string.about_community)) {
            SettingsMenuRow(
                title = stringResource(Res.string.about_telegram),
                subtitle = "t.me/Carbon_git",
                art = SettingsArts.Telegram,
            ) { platform.openUri(TELEGRAM_URL) }
            SettingsMenuRow(
                title = stringResource(Res.string.about_github),
                subtitle = "github.com/sinamp00/Carbon",
                art = SettingsArts.GitHub,
            ) { platform.openUri(GITHUB_URL) }
        }
        SettingsGroup(stringResource(Res.string.about_source_title)) {
            SettingsMenuRow(
                title = stringResource(Res.string.about_source_app),
                subtitle = "github.com/sinamp00/Carbon",
                art = SettingsArts.AppSource,
            ) { platform.openUri(APP_SOURCE_URL) }
            SettingsMenuRow(
                title = stringResource(Res.string.about_source_xray),
                subtitle = "github.com/sinamp00/Carbon",
                art = SettingsArts.Core,
            ) { platform.openUri(XRAY_SOURCE_URL) }
            SettingsMenuRow(
                title = stringResource(Res.string.about_source_lib),
                subtitle = "github.com/sinamp00/Carbon/releases",
                art = SettingsArts.SingBox,
            ) { platform.openUri(LIB_SOURCE_URL) }
            SettingsMenuRow(
                title = stringResource(Res.string.about_license),
                subtitle = "AGPL-3.0",
                art = SettingsArts.License,
            ) { platform.openUri(LICENSE_URL) }
        }
        AboutFootnote(stringResource(Res.string.about_source_body))
    }
}

@Composable
private fun AboutHero() {
    val name = stringResource(Res.string.app_name)
    val version = stringResource(Res.string.about_version, AppInfo.versionName)
    val builtOn = stringResource(Res.string.about_built_on)
    when {
        com.carbonvpn.app.ui.noir.Noir.active -> com.carbonvpn.app.ui.noir.NoirToolsAboutHero(name, version, builtOn)
        Glass.active -> GlassHero(name, version, builtOn)
        Bento.active -> BentoHero(name, version, builtOn)
        else -> PixelHero(name, version, builtOn)
    }
}

@Composable
private fun GlassHero(name: String, version: String, builtOn: String) {
    val c = Glass.colors
    val tile = RoundedCornerShape(26.dp)
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .glassCell(c, RoundedCornerShape(26.dp))
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(96.dp)
                .shadow(14.dp, tile, clip = false, ambientColor = com.carbonvpn.app.ui.carbon.CarbonMarkColors.tile().copy(alpha = 0.4f), spotColor = com.carbonvpn.app.ui.carbon.CarbonMarkColors.tile().copy(alpha = 0.4f))
                .clip(tile)
                .background(com.carbonvpn.app.ui.carbon.CarbonMarkColors.tile())
                .glassHighlight(tile, Color.White.copy(alpha = 0.7f)),
            contentAlignment = Alignment.Center,
        ) {
            GlassZMark(com.carbonvpn.app.ui.carbon.CarbonMarkColors.mark(), Modifier.size(62.dp))
        }
        Box(Modifier.size(6.dp))
        Text(name, style = GlassType.title2().copy(fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold), color = c.label)
        Text(version, style = GlassType.headline(), color = c.label2)
    }
}

@Composable
private fun BentoHero(name: String, version: String, builtOn: String) {
    val c = Bento.colors
    BentoCard(
        tone = c.tone(BentoToneKind.Stage),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
        motif = MaterialShapes.Cookie9Sided,
        motifSize = 220.dp,
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        com.carbonvpn.app.ui.carbon.CarbonMarkTile(72.dp)
        Text(name, style = BentoType.display(), color = c.tone(BentoToneKind.Stage).content)
        Text(version, style = BentoType.rowTitle(), color = c.tone(BentoToneKind.Stage).content.copy(alpha = 0.86f))
    }
}

@Composable
private fun PixelHero(name: String, version: String, builtOn: String) {
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 24.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        com.carbonvpn.app.ui.carbon.CarbonMarkTile(92.dp, shape = RoundedCornerShape(24.dp))
        Box(Modifier.size(6.dp))
        Text(
            name,
            style = MaterialTheme.typography.headlineMediumEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            version,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
internal fun AboutFootnote(text: String) {
    val color = when {
        com.carbonvpn.app.ui.noir.Noir.active -> com.carbonvpn.app.ui.noir.Noir.colors.text3
        Glass.active -> Glass.colors.label3
        Bento.active -> Bento.colors.muted
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val style = when {
        com.carbonvpn.app.ui.noir.Noir.active -> com.carbonvpn.app.ui.noir.NoirType.caption(12.5.sp)
        Glass.active -> GlassType.footnote()
        Bento.active -> BentoType.body()
        else -> MaterialTheme.typography.bodySmall
    }
    Text(
        text,
        style = style,
        color = color,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 10.dp),
    )
}
