package com.carbonvpn.app.ui.noir

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.data.update.Distribution
import com.carbonvpn.app.domain.model.AppSettings
import com.carbonvpn.app.domain.model.RoutingMode
import com.carbonvpn.app.domain.model.RunMode
import com.carbonvpn.app.platform.AppInfo
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.*
import com.carbonvpn.app.ui.glass.GlassZMark
import com.carbonvpn.app.ui.onboarding.TourTargets
import com.carbonvpn.app.ui.onboarding.tourTargetInPage
import com.carbonvpn.app.ui.platform.LocalPlatform
import com.carbonvpn.app.ui.platform.appVerticalScroll
import com.carbonvpn.app.ui.settings.SettingsArt
import com.carbonvpn.app.ui.settings.SettingsArts
import com.carbonvpn.app.ui.settings.SettingsPage
import com.carbonvpn.app.ui.settings.navTabsSummary
import com.carbonvpn.app.ui.update.ManualUpdateCheckHost
import org.jetbrains.compose.resources.stringResource

private class NoirSettingsEntry(
    val title: String,
    val value: String?,
    val art: SettingsArt,
    val words: List<String>,
    val key: String = art.key,
    val busy: Boolean = false,
    val onClick: () -> Unit,
)

private class NoirSettingsSection(
    val title: String,
    val tour: String,
    val entries: List<NoirSettingsEntry>,
)

@Composable
internal fun NoirSettingsRoot(
    settings: AppSettings,
    contentPadding: PaddingValues,
    modifier: Modifier,
    onOpen: (SettingsPage) -> Unit,
    onAbout: () -> Unit,
    onCustomize: () -> Unit,
    onReplayTour: (() -> Unit)?,
    onReplaySetup: (() -> Unit)?,
    onOpenVault: (() -> Unit)?,
    hasAi: Boolean,
) {
    val c = Noir.colors
    val platform = LocalPlatform.current
    val fa = androidx.compose.ui.text.intl.Locale.current.language == "fa"
    // The dressed designs have one choice, their colour.
    val pixel = com.carbonvpn.app.ui.theme.PixelMode.on || com.carbonvpn.app.ui.theme.LocalAppDesign.current.skin
    val pixelColor = if (pixel) (if (fa) "انتخاب رنگ" else "Choose a colour") else null
    var checkTrigger by remember { mutableIntStateOf(0) }
    var checking by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val fromPlay = platform.distribution == Distribution.PlayStore
    val on = stringResource(Res.string.noir_settings_on)
    val off = stringResource(Res.string.noir_settings_off)
    val modeName = stringResource(
        when (settings.runMode) {
            RunMode.Vpn -> Res.string.bento_live_mode_vpn
            RunMode.ProxyOnly -> Res.string.bento_live_mode_proxy
            RunMode.SystemProxy -> Res.string.bento_live_mode_system
        },
    )
    val routingName = stringResource(
        when (settings.routingMode) {
            RoutingMode.Global -> Res.string.routing_mode_global
            RoutingMode.BypassLan -> Res.string.routing_mode_bypass_lan
            RoutingMode.BypassIran -> Res.string.routing_mode_bypass_mainland
            RoutingMode.BypassLanAndIran -> Res.string.routing_mode_bypass_lan_mainland
        },
    )
    val perAppValue = if (settings.perAppProxyEnabled) {
        stringResource(Res.string.per_app_selected, settings.perAppPackages.size)
    } else {
        stringResource(Res.string.per_app_mode_off)
    }
    val sections = listOf(
        NoirSettingsSection(
            title = stringResource(Res.string.settings_group_personal),
            tour = TourTargets.SETTINGS_LOOK,
            entries = buildList {
                add(
                    NoirSettingsEntry(
                        stringResource(Res.string.title_ui_settings),
                        stringResource(
                            com.carbonvpn.app.ui.settings.SkinNames.firstOrNull { it.first == settings.appDesign }?.second
                                ?: if (pixel) Res.string.arcade_design_name else Res.string.noir_settings_design_name,
                        ),
                        SettingsArts.Appearance,
                        listOf(stringResource(Res.string.summary_ui_settings), stringResource(Res.string.title_pref_live_notif), stringResource(Res.string.settings_group_notification), stringResource(Res.string.home_design_title)),
                    ) { onOpen(SettingsPage.Ui) },
                )
                if (platform.appIcon != null) add(
                    NoirSettingsEntry(
                        com.carbonvpn.app.ui.settings.AppIconText.current().title,
                        null,
                        SettingsArts.Icon,
                        listOf(com.carbonvpn.app.ui.settings.AppIconText.current().summary, "icon logo لوگو widget ویجت"),
                    ) { onOpen(SettingsPage.AppIcon) },
                )
                add(
                    NoirSettingsEntry(
                        stringResource(Res.string.nav_style_title),
                        null,
                        SettingsArts.Mode,
                        listOf(navTabsSummary(settings)),
                        key = "dock",
                    ) { onOpen(SettingsPage.NavBar) },
                )
                add(
                    NoirSettingsEntry(
                        stringResource(Res.string.title_mode_settings),
                        modeName,
                        SettingsArts.Mode,
                        listOf(stringResource(Res.string.summary_mode_settings)),
                    ) { onOpen(SettingsPage.Mode) },
                )
                add(
                    NoirSettingsEntry(
                        stringResource(Res.string.monitor_title),
                        null,
                        SettingsArts.Monitor,
                        listOf(stringResource(Res.string.monitor_subtitle)),
                    ) { onOpen(SettingsPage.Monitor) },
                )
                if (hasAi) {
                    add(
                        NoirSettingsEntry(
                            stringResource(Res.string.ai_title),
                            null,
                            SettingsArts.Ai,
                            listOf(stringResource(Res.string.ai_subtitle), "AI ChatGPT OpenAI Gemini Claude DeepSeek"),
                        ) { onOpen(SettingsPage.Ai) },
                    )
                }
                if (onReplayTour != null) {
                    add(
                        NoirSettingsEntry(
                            stringResource(Res.string.tour_replay_title),
                            null,
                            SettingsArts.Tour,
                            listOf(stringResource(Res.string.tour_replay_subtitle)),
                        ) { onReplayTour() },
                    )
                }
                if (onReplaySetup != null) {
                    add(
                        NoirSettingsEntry(
                            stringResource(Res.string.onb_replay_title),
                            null,
                            SettingsArts.Setup,
                            listOf(stringResource(Res.string.onb_replay_sub)),
                        ) { onReplaySetup() },
                    )
                }
            },
        ),
        NoirSettingsSection(
            title = stringResource(Res.string.routing_title),
            tour = TourTargets.SETTINGS_ROUTING,
            entries = listOf(
                NoirSettingsEntry(
                    stringResource(Res.string.routing_title),
                    routingName,
                    SettingsArts.Routing,
                    listOf(stringResource(Res.string.routing_subtitle)),
                ) { onOpen(SettingsPage.Routing) },
                NoirSettingsEntry(
                    stringResource(Res.string.per_app_title),
                    perAppValue,
                    SettingsArts.PerApp,
                    emptyList(),
                ) { onOpen(SettingsPage.PerApp) },
                NoirSettingsEntry(
                    stringResource(Res.string.assets_title),
                    null,
                    SettingsArts.Assets,
                    listOf(stringResource(Res.string.assets_subtitle)),
                ) { onOpen(SettingsPage.Assets) },
            ),
        ),
        NoirSettingsSection(
            title = stringResource(Res.string.title_tunnels_settings),
            tour = TourTargets.SETTINGS_TUNNELS,
            entries = listOf(
                NoirSettingsEntry(
                    stringResource(Res.string.title_dns_protocols),
                    null,
                    SettingsArts.Dns,
                    listOf(stringResource(Res.string.summary_dns_protocols), "DNS"),
                ) { onOpen(SettingsPage.DnsProtocols) },
                // Carbon: no Tor (ZedSecure's; its cores are not shipped).
                NoirSettingsEntry(
                    stringResource(Res.string.title_ssh_settings),
                    null,
                    SettingsArts.Ssh,
                    listOf(stringResource(Res.string.summary_ssh_settings)),
                ) { onOpen(SettingsPage.Ssh) },
            ),
        ),
        NoirSettingsSection(
            title = stringResource(Res.string.title_core_settings),
            tour = TourTargets.SETTINGS_CORE,
            entries = listOf(
                NoirSettingsEntry(
                    stringResource(Res.string.title_vpn_settings),
                    "MTU ${settings.vpnMtu}",
                    SettingsArts.Vpn,
                    listOf(stringResource(Res.string.summary_vpn_settings), "MTU", "IPv6", "TUN"),
                ) { onOpen(SettingsPage.Vpn) },
                NoirSettingsEntry(
                    stringResource(Res.string.title_core_settings),
                    null,
                    SettingsArts.Core,
                    listOf(stringResource(Res.string.summary_core_settings)),
                ) { onOpen(SettingsPage.Core) },
                NoirSettingsEntry(
                    stringResource(Res.string.title_mux_settings),
                    if (settings.muxEnabled) on else off,
                    SettingsArts.Mux,
                    listOf(stringResource(Res.string.summary_mux_settings)),
                ) { onOpen(SettingsPage.Mux) },
                NoirSettingsEntry(
                    stringResource(Res.string.title_fragment_settings),
                    if (settings.fragmentEnabled) on else off,
                    SettingsArts.Fragment,
                    listOf(stringResource(Res.string.summary_fragment_settings)),
                ) { onOpen(SettingsPage.Fragment) },
                NoirSettingsEntry(
                    stringResource(Res.string.title_singbox_settings),
                    null,
                    SettingsArts.SingBox,
                    listOf(stringResource(Res.string.summary_singbox_settings)),
                ) { onOpen(SettingsPage.SingBox) },
                NoirSettingsEntry(
                    com.carbonvpn.app.ui.carbon.CarbonGlobalText.current().title,
                    null,
                    SettingsArts.Global,
                    listOf(com.carbonvpn.app.ui.carbon.CarbonGlobalText.current().summary, "Mozilla", "Firefox", "Cloudflare", "Worker"),
                ) { onOpen(SettingsPage.Global) },
                NoirSettingsEntry(
                    stringResource(Res.string.title_observatory_settings),
                    null,
                    SettingsArts.Observatory,
                    listOf(stringResource(Res.string.summary_observatory_settings)),
                ) { onOpen(SettingsPage.Observatory) },
                NoirSettingsEntry(
                    stringResource(Res.string.title_advanced),
                    null,
                    SettingsArts.Advanced,
                    listOf(stringResource(Res.string.summary_advanced)),
                ) { onOpen(SettingsPage.Advanced) },
            ),
        ),
        NoirSettingsSection(
            title = stringResource(Res.string.settings_group_tools),
            tour = TourTargets.SETTINGS_TOOLS,
            entries = buildList {
                add(
                    NoirSettingsEntry(
                        stringResource(Res.string.title_speedtest),
                        null,
                        SettingsArts.SpeedTest,
                        listOf(stringResource(Res.string.summary_speedtest)),
                    ) { onOpen(SettingsPage.SpeedTest) },
                )
                add(
                    NoirSettingsEntry(
                        stringResource(Res.string.map_title),
                        null,
                        SettingsArts.Map,
                        listOf(stringResource(Res.string.map_settings_sub)),
                    ) { onOpen(SettingsPage.Map) },
                )
                add(
                    NoirSettingsEntry(
                        stringResource(Res.string.dnsscan_title),
                        null,
                        SettingsArts.Scanner,
                        listOf(stringResource(Res.string.dnsscan_subtitle), "DNS", "resolver"),
                    ) { onOpen(SettingsPage.DnsScanner) },
                )
                add(
                    NoirSettingsEntry(
                        com.carbonvpn.app.ui.carbon.CarbonShareText.current().title,
                        null,
                        SettingsArts.Share,
                        listOf(com.carbonvpn.app.ui.carbon.CarbonShareText.current().summary, "hotspot", "USB", "root"),
                    ) { onOpen(SettingsPage.Share) },
                )
                if (onOpenVault != null) {
                    add(
                        NoirSettingsEntry(
                            stringResource(Res.string.nav_locked),
                            null,
                            SettingsArts.Vault,
                            emptyList(),
                        ) { onOpenVault() },
                    )
                }
            },
        ),
        NoirSettingsSection(
            title = stringResource(Res.string.settings_about),
            tour = TourTargets.SETTINGS_ABOUT,
            entries = listOf(
                NoirSettingsEntry(
                    stringResource(Res.string.update_check_title),
                    if (checking) stringResource(Res.string.update_checking) else null,
                    SettingsArts.Update,
                    emptyList(),
                    busy = checking,
                ) {
                    if (!checking) {
                        checking = true
                        checkTrigger++
                    }
                },
                NoirSettingsEntry(
                    stringResource(if (fromPlay) Res.string.rate_title else Res.string.rate_title_github),
                    null,
                    SettingsArts.Rate,
                    emptyList(),
                ) { platform.openStorePage() },
                NoirSettingsEntry(
                    stringResource(Res.string.privacy_title),
                    null,
                    SettingsArts.Privacy,
                    listOf(stringResource(Res.string.privacy_settings_sub)),
                ) { onOpen(SettingsPage.Privacy) },
                NoirSettingsEntry(
                    stringResource(Res.string.settings_about),
                    AppInfo.versionName,
                    SettingsArts.About,
                    emptyList(),
                ) { onAbout() },
            ),
        ),
    )
    val extras = listOf(
        NoirSettingsEntry(
            pixelColor ?: stringResource(Res.string.noir_settings_customize_title),
            null,
            SettingsArts.Appearance,
            listOf(stringResource(Res.string.noir_settings_customize_sub)),
        ) { onCustomize() },
        NoirSettingsEntry(
            stringResource(Res.string.support_title),
            null,
            SettingsArts.Support,
            listOf(stringResource(Res.string.support_subtitle)),
        ) { onOpen(SettingsPage.Support) },
    )
    Column(
        modifier
            .fillMaxWidth()
            .appVerticalScroll(rememberScrollState(), contentPadding)
            .padding(contentPadding),
    ) {
        NoirFitTitle(
            stringResource(Res.string.settings_title), NoirType.hero(46.sp), c.text,
            Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
        )
        NoirSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(Res.string.noir_settings_search),
            modifier = Modifier.padding(horizontal = 16.dp),
            clearLabel = stringResource(Res.string.action_clear),
        )
        val q = query.trim()
        if (q.isEmpty()) {
            NoirSettingsAppCard(
                onClick = onAbout,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).noirSettingsRise(0),
            )
            NoirSettingsGroup(title = null, modifier = Modifier.noirSettingsRise(1)) {
                NoirSettingsBannerRow(
                    pixelColor ?: stringResource(Res.string.noir_settings_customize_title),
                    if (pixelColor != null) (if (fa) "رنگ روشن این طراحی" else "The bright colour of this design") else stringResource(Res.string.noir_settings_customize_sub),
                    SettingsArts.Appearance,
                ) { onCustomize() }
            }
            NoirSettingsGroup(
                title = null,
                modifier = Modifier.tourTargetInPage(TourTargets.SETTINGS_SUPPORT).noirSettingsRise(2),
            ) {
                NoirSettingsBannerRow(
                    stringResource(Res.string.support_title),
                    stringResource(Res.string.support_subtitle),
                    SettingsArts.Support,
                ) { onOpen(SettingsPage.Support) }
            }
            sections.forEachIndexed { i, section ->
                val rise = Modifier.tourTargetInPage(section.tour).noirSettingsRise(i + 3)
                NoirSettingsGroup(section.title, modifier = rise, lineStart = 68.dp) {
                    section.entries.forEach { NoirSettingsEntryRow(it) }
                }
            }
        } else {
            val matches = (extras + sections.flatMap { it.entries }).filter { entry ->
                entry.title.contains(q, ignoreCase = true) ||
                    entry.value?.contains(q, ignoreCase = true) == true ||
                    entry.words.any { it.contains(q, ignoreCase = true) }
            }
            if (matches.isEmpty()) {
                Text(
                    stringResource(Res.string.noir_settings_no_results, q),
                    style = NoirType.body(15.sp),
                    color = c.text2,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
                )
            } else {
                NoirSettingsGroup(title = null, lineStart = 68.dp) {
                    matches.forEach { NoirSettingsEntryRow(it) }
                }
            }
        }
        ManualUpdateCheckHost(
            settings = settings,
            trigger = checkTrigger,
            onFinished = { checking = false },
        )
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun NoirSettingsEntryRow(entry: NoirSettingsEntry) {
    val c = Noir.colors
    NoirSettingsLine(
        title = entry.title,
        description = null,
        enabled = true,
        modifier = Modifier.noirSettingsClick(enabled = !entry.busy, onClick = entry.onClick),
        leading = { NoirSettingsKeyBadge(entry.key, fallback = entry.art.icon) },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val value = entry.value
                if (value != null) {
                    Text(
                        value,
                        style = NoirType.mono(12.sp),
                        color = c.text2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 132.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                }
                if (entry.busy) {
                    NoirSpinner(size = 16.dp, color = c.text2)
                } else {
                    NoirSettingsChevron()
                }
            }
        },
        minHeight = 60.dp,
    )
}

@Composable
private fun NoirSettingsAppCard(onClick: () -> Unit, modifier: Modifier) {
    val c = Noir.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = NoirShapes.card()
    Row(
        modifier
            .fillMaxWidth()
            .noirPress(interaction, 0.98f)
            .clip(shape)
            .background(c.raised)
            .border(1.dp, c.line, shape)
            .clickable(interaction, noirHighlight(), onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(52.dp).clip(NoirShapes.small()).background(c.accent),
            contentAlignment = Alignment.Center,
        ) {
            GlassZMark(c.onAccent, Modifier.size(30.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.app_name),
                style = NoirType.title(20.sp),
                color = c.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(Res.string.glass_app_sub, AppInfo.versionName),
                style = NoirType.body(13.sp),
                color = c.text2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        NoirSettingsGo()
    }
}
