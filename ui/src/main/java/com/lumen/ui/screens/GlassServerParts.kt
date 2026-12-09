package com.lumen.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import dev.cluvex.zedsecure.ui.glass.menuOpaque
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lumen.ui.components.CountryFlagHelper
import com.lumen.ui.components.tourTarget
import dev.cluvex.zedsecure.domain.config.Subscription
import dev.cluvex.zedsecure.shared.resources.Res
import dev.cluvex.zedsecure.shared.resources.servers_actions
import org.jetbrains.compose.resources.stringResource
import dev.cluvex.zedsecure.ui.glass.Glass
import dev.cluvex.zedsecure.ui.glass.GlassBadge
import dev.cluvex.zedsecure.ui.glass.GlassGroup
import dev.cluvex.zedsecure.ui.glass.GlassIcons
import dev.cluvex.zedsecure.ui.glass.GlassLargeTitle
import dev.cluvex.zedsecure.ui.glass.GlassProviderCard
import dev.cluvex.zedsecure.ui.glass.GlassRow
import dev.cluvex.zedsecure.ui.glass.GlassServerRow
import dev.cluvex.zedsecure.ui.glass.GlassShapes
import dev.cluvex.zedsecure.ui.glass.GlassToolIcon
import dev.cluvex.zedsecure.ui.glass.IosColors
import dev.cluvex.zedsecure.ui.glass.ZedMenuDivider
import dev.cluvex.zedsecure.ui.glass.ZedMenuItem
import dev.cluvex.zedsecure.ui.glass.glassChrome

/*
 * Carbon's Servers tab in ZedSecure's Liquid Glass design. The layout follows the Glass branch of
 * ZedSecure's ServersScreen (AGPL-3.0, see LICENSE and NOTICE): a glass toolbar capsule, a large
 * title, glass group chips, the provider card and grouped glass server rows.
 */

/** Toolbar capsule (ping, add, more) and the large title, as at the top of ZedSecure's Glass servers. */
@Composable
internal fun GlassServersHeader(
    title: String,
    pinging: Boolean,
    canPing: Boolean,
    onPing: () -> Unit,
    onStopPing: () -> Unit,
    onAdd: () -> Unit,
    sortOptions: List<Pair<String, String>>,
    currentSort: String,
    onSort: (String) -> Unit,
    onNewGroup: () -> Unit,
    onDeleteAll: (() -> Unit)?,
) {
    val strings = LocalStrings.current
    val c = Glass.colors
    var moreOpen by remember { mutableStateOf(false) }
    Spacer(Modifier.height(8.dp))
    // Carbon: the large title shares the row with the toolbar capsule instead of sitting below it.
    Row(Modifier.fillMaxWidth().padding(end = 16.dp, top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassLargeTitle(title, Modifier.weight(1f))
        Row(
            Modifier.height(44.dp).glassChrome(c, GlassShapes.capsule).padding(horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassToolIcon(
                icon = if (pinging) GlassIcons.Stop else GlassIcons.Bolt,
                label = strings.ping,
                enabled = pinging || canPing,
                onClick = { if (pinging) onStopPing() else onPing() },
                modifier = Modifier.tourTarget(com.lumen.ui.components.CarbonTourTargets.PING_TILE),
            )
            GlassToolIcon(icon = GlassIcons.Plus, label = strings.add, onClick = onAdd)
            Box {
                GlassToolIcon(icon = GlassIcons.More, label = stringResource(Res.string.servers_actions), onClick = { moreOpen = true })
                DropdownMenu(
                    expanded = moreOpen,
                    onDismissRequest = { moreOpen = false },
                    shape = RoundedCornerShape(24.dp),
                    containerColor = c.menuOpaque,
                ) {
                    sortOptions.forEach { (key, label) ->
                        ZedMenuItem(
                            text = label,
                            icon = null,
                            glassIcon = GlassIcons.Sort,
                            checked = key == currentSort,
                            onClick = { moreOpen = false; onSort(key) },
                        )
                    }
                    ZedMenuDivider()
                    ZedMenuItem(strings.newGroup, null, GlassIcons.Folder, onClick = { moreOpen = false; onNewGroup() })
                    if (onDeleteAll != null) {
                        ZedMenuItem(
                            strings.deleteAllServers, null, GlassIcons.Trash,
                            onClick = { moreOpen = false; onDeleteAll() },
                            destructive = true,
                        )
                    }
                }
            }
        }
    }
}

/** The Firefox / Mozilla sign-in prompt as a glass banner row. */
@Composable
internal fun GlassFoxyBanner(title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassGroup(modifier, horizontalPadding = 0.dp) {
        GlassRow(
            title = title,
            subtitle = subtitle,
            leading = { GlassBadge(IosColors.orange(Glass.colors.dark), icon = GlassIcons.Globe, size = 42.dp) },
            chevron = true,
            onClick = onClick,
            modifier = Modifier.padding(vertical = 4.dp),
        )
    }
}

/** ZedSecure's provider card for the subscription the list is showing, with Carbon's actions. */
@Composable
internal fun GlassSubscriptionCard(
    sub: SubscriptionUiModel,
    updating: Boolean,
    onUpdate: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onDetails: () -> Unit,
    onEdit: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val c = Glass.colors
    var manageOpen by remember { mutableStateOf(false) }
    val glassSub = remember(sub) {
        Subscription(
            id = sub.id,
            name = sub.name,
            expireAt = sub.expiryDaysLeft?.let { System.currentTimeMillis() + it * 86_400_000L + 3_600_000L },
            supportUrl = sub.supportUrl ?: sub.telegramUrl,
            webPageUrl = sub.websiteUrl,
            usageRatio = sub.trafficRatio,
            usageText = sub.trafficSummary,
        )
    }
    Box(modifier) {
        GlassProviderCard(
            sub = glassSub,
            serverCount = sub.nodeCount,
            updatedAgo = null,
            updating = updating,
            animate = true,
            onUpdate = onUpdate,
            onManage = { manageOpen = true },
            onOpenUrl = onOpenUrl,
        )
        Box(Modifier.align(Alignment.BottomStart).padding(start = 16.dp)) {
            DropdownMenu(
                expanded = manageOpen,
                onDismissRequest = { manageOpen = false },
                shape = RoundedCornerShape(24.dp),
                containerColor = c.menuOpaque,
            ) {
                ZedMenuItem(strings.subscriptionProperties, null, GlassIcons.Info, onClick = { manageOpen = false; onDetails() })
                ZedMenuItem(strings.edit, null, GlassIcons.Pencil, onClick = { manageOpen = false; onEdit() })
                ZedMenuItem(strings.exportAll, null, GlassIcons.Share, onClick = { manageOpen = false; onExport() })
                ZedMenuDivider()
                ZedMenuItem(strings.delete, null, GlassIcons.Trash, onClick = { manageOpen = false; onDelete() }, destructive = true)
            }
        }
    }
}

/** One server as ZedSecure's grouped glass row, with Carbon's per-server actions in its menu. */
@Composable
internal fun GlassNodeRow(
    node: NodeUiModel,
    position: Int,
    count: Int,
    twoColumns: Boolean,
    pinging: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onPing: () -> Unit,
    onCopyLink: () -> Unit,
    onExportLumen: () -> Unit,
    onExportQr: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    GlassServerRow(
        name = node.localizedName(strings),
        detail = (if (node.isPinned) "📌 " else "") + node.localizedProtocol(strings),
        country = remember(node.name, node.displayProtocol, node.countryCode) {
            CountryFlagHelper.getProtocolOrNodeEmoji(node.name, node.displayProtocol, node.countryCode)
        },
        pingMs = if (pinging) null else node.pingMs,
        active = node.isSelected,
        selecting = selecting,
        selected = selected,
        position = position,
        count = count,
        twoColumns = twoColumns,
        onClick = onClick,
        modifier = modifier,
    ) { close ->
        val pins = LocalServerPins.current
        ZedMenuItem(pinMenuLabel(node.isPinned, strings.localeCode), null,
            androidx.compose.material.icons.Icons.Default.PushPin, onClick = { close(); pins.toggle(node.id) })
        if (!node.isProtected) ZedMenuItem(strings.edit, null, GlassIcons.Pencil, onClick = { close(); onEdit() })
        ZedMenuItem(strings.ping, null, GlassIcons.Bolt, onClick = { close(); onPing() })
        if (!node.isProtected) {
            ZedMenuItem(strings.copyLink, null, GlassIcons.Copy, onClick = { close(); onCopyLink() })
            ZedMenuItem(LumenProfileText.EXPORT.inLanguage(strings.localeCode), null, GlassIcons.Share, onClick = { close(); onExportLumen() })
            ZedMenuItem(strings.exportQrCode, null, GlassIcons.Qr, onClick = { close(); onExportQr() })
        }
        ZedMenuItem(strings.moveToGroup, null, GlassIcons.Folder, onClick = { close(); onMove() })
        ZedMenuDivider()
        ZedMenuItem(strings.delete, null, GlassIcons.Trash, onClick = { close(); onDelete() }, destructive = true)
    }
}

/** Glass empty state for the server list. */
@Composable
internal fun GlassEmptyServers(message: String, action: String, onAction: () -> Unit) {
    GlassGroup(horizontalPadding = 0.dp) {
        GlassRow(
            title = message,
            leading = { GlassBadge(IosColors.gray(Glass.colors.dark), icon = GlassIcons.Search, size = 30.dp) },
            trailing = null,
        )
        GlassRow(title = action, titleColor = Glass.colors.tint, onClick = onAction)
    }
}
