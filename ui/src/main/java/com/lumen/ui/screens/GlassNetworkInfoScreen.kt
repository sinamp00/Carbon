package com.lumen.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.ui.components.CarbonTourTargets
import com.lumen.ui.components.tourTarget
import com.lumen.ui.theme.LumenMono
import dev.cluvex.zedsecure.ui.bento.BentoFlag
import dev.cluvex.zedsecure.ui.glass.Glass
import dev.cluvex.zedsecure.ui.glass.GlassBadge
import dev.cluvex.zedsecure.ui.glass.GlassCircleButton
import dev.cluvex.zedsecure.ui.glass.GlassGroup
import dev.cluvex.zedsecure.ui.glass.GlassIcons
import dev.cluvex.zedsecure.ui.glass.GlassLargeTitle
import dev.cluvex.zedsecure.ui.glass.GlassRow
import dev.cluvex.zedsecure.ui.glass.GlassSectionHeader
import dev.cluvex.zedsecure.ui.glass.GlassShapes
import dev.cluvex.zedsecure.ui.glass.GlassSpinner
import dev.cluvex.zedsecure.ui.glass.GlassType
import dev.cluvex.zedsecure.ui.glass.IosColors
import dev.cluvex.zedsecure.ui.glass.glassModule
import java.util.Locale

/**
 * Carbon's Network tab in ZedSecure's Liquid Glass design (AGPL-3.0, see LICENSE and NOTICE):
 * a large title with a round refresh button, the public address on a glass module, then
 * grouped inset rows for location, provider and details. Same data and actions as
 * [NetworkInfoScreen].
 */
@Composable
internal fun GlassNetworkInfoScreen(
    state: NetworkInfoUiState, serverName: String?, onRefresh: () -> Unit,
    onCopy: (String) -> Unit, onOpenLink: (String) -> Unit, modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val language = strings.localeCode
    fun t(value: NetworkInfoText) = value.inLanguage(language)
    val c = Glass.colors
    val dark = c.dark
    val data = state.data

    Column(modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassLargeTitle(t(NetworkInfoText.TITLE), Modifier.weight(1f))
            if (state.loading) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { GlassSpinner(c.label2, Modifier.size(20.dp)) }
            } else {
                GlassCircleButton(GlassIcons.Refresh, strings.refresh, onRefresh)
            }
        }
        // Carbon: one screen, no scrolling; the details list was dropped to make it fit.
        Column(Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp)) {
            run {
                Column(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .tourTarget(CarbonTourTargets.NETWORK_CARD)
                        .glassModule(c, GlassShapes.cell)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(t(NetworkInfoText.PUBLIC_IP).uppercase(), Modifier.weight(1f), style = GlassType.footnote(), color = c.label2)
                        Text(
                            t(if (state.throughVpn) NetworkInfoText.EXIT else NetworkInfoText.CURRENT),
                            style = GlassType.footnote().copy(fontWeight = FontWeight.SemiBold),
                            color = if (state.throughVpn) c.green else c.tint,
                            modifier = Modifier
                                .clip(GlassShapes.capsule)
                                .background((if (state.throughVpn) c.green else c.tint).copy(alpha = 0.16f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    SelectionContainer {
                        Text(
                            data?.ip ?: "—",
                            color = c.label,
                            fontFamily = LumenMono,
                            style = GlassType.largeTitle().copy(
                                textDirection = TextDirection.Ltr,
                                fontSize = if (data?.ip?.contains(':') == true) 22.sp else 32.sp,
                                lineHeight = 36.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(GlassIcons.Globe, null, tint = c.label2, modifier = Modifier.size(18.dp))
                        Text(
                            when {
                                state.waiting -> t(NetworkInfoText.WAITING)
                                state.loading && data == null -> t(NetworkInfoText.LOOKING)
                                state.failed -> t(NetworkInfoText.FAILED)
                                state.throughVpn -> serverName ?: t(NetworkInfoText.EXIT)
                                else -> t(NetworkInfoText.CURRENT)
                            },
                            Modifier.weight(1f).padding(start = 8.dp),
                            style = GlassType.subhead(),
                            color = if (state.failed && !state.loading) c.red else c.label2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (data != null) {
                            GlassCircleButton(GlassIcons.Copy, t(NetworkInfoText.COPY), { onCopy(data.ip) }, size = 36.dp, iconSize = 17.dp)
                        }
                    }
                }
            }
            run {
                GlassSectionHeader(t(NetworkInfoText.LOCATION))
                GlassGroup {
                    GlassRow(
                        title = t(NetworkInfoText.COUNTRY),
                        value = data?.country ?: "—",
                        leading = { BentoFlag(data?.countryCode, size = 30.dp, corner = 8.dp, container = c.fill2, content = c.label) },
                    )
                    GlassRow(
                        title = t(NetworkInfoText.CITY),
                        value = listOfNotNull(data?.city, data?.region).distinct().joinToString(" · ").ifBlank { "—" },
                        leading = { GlassBadge(IosColors.green(dark), icon = GlassIcons.Pin) },
                    )
                    GlassRow(
                        title = t(NetworkInfoText.TIMEZONE),
                        value = data?.timezone?.substringAfterLast('/')?.replace('_', ' ') ?: "—",
                        leading = { GlassBadge(IosColors.indigo(dark), icon = GlassIcons.Timer) },
                    )
                    val lat = data?.latitude
                    val lon = data?.longitude
                    if (lat != null && lon != null) {
                        GlassRow(
                            title = t(NetworkInfoText.MAP),
                            value = String.format(Locale.US, "%.2f, %.2f", lat, lon),
                            leading = { GlassBadge(IosColors.teal(dark), icon = GlassIcons.MapFill) },
                            chevron = true,
                            onClick = { onOpenLink("geo:$lat,$lon?q=$lat,$lon") },
                        )
                    }
                }
            }
            run {
                GlassSectionHeader(t(NetworkInfoText.PROVIDER))
                GlassGroup {
                    GlassRow(
                        title = data?.isp ?: data?.organization ?: "—",
                        subtitle = data?.organization?.takeIf { it != data.isp },
                        leading = { GlassBadge(IosColors.orange(dark), icon = GlassIcons.Antenna) },
                    )
                    GlassRow(
                        title = "ASN",
                        value = data?.asn ?: "—",
                        leading = { GlassBadge(IosColors.gray(dark), icon = GlassIcons.Code) },
                    )
                }
            }
        }
    }
}
