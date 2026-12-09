package com.lumen.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.ui.components.*
import com.lumen.ui.theme.IosEmoji
import com.lumen.ui.theme.expressivePalette

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CompactServerCard(node: NodeUiModel, checked: Boolean, pinging: Boolean,
    onClick: () -> Unit, onLongClick: () -> Unit, onEdit: () -> Unit, onPing: () -> Unit,
    onCopy: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier,
    onExportLumen: () -> Unit = {}) {
    val s = LocalStrings.current
    val art = expressivePalette()
    var menu by remember(node.id) { mutableStateOf(false) }
    val bg = if (checked) art.blue else if (node.isSelected) art.stage else MaterialTheme.colorScheme.surfaceContainerLow
    val ink = if (checked) art.onBlue else if (node.isSelected) art.onStage else MaterialTheme.colorScheme.onSurface
    val shape = selectionShape(checked || node.isSelected, 12.dp, 22.dp)
    Column(modifier.aspectRatio(1f).clip(shape).background(bg)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(CountryFlagHelper.getProtocolOrNodeEmoji(node.name, node.displayProtocol, node.countryCode), Modifier.weight(1f), fontSize = 18.sp, fontFamily = IosEmoji)
            if (node.isPinned) Icon(Icons.Default.PushPin, null, Modifier.size(15.dp), tint = ink.copy(alpha = 0.75f))
            if (checked) Icon(Icons.Default.CheckBox, s.selected, Modifier.size(18.dp), tint = ink)
            Box {
                IconButton({ menu = true }, Modifier.size(26.dp)) { Icon(Icons.Default.MoreVert, node.localizedName(s), Modifier.size(18.dp), tint = ink) }
                LumenMenu(menu, { menu = false }) {
                    val pins = LocalServerPins.current
                    val pinItem = pinMenuLabel(node.isPinned, s.localeCode) to { pins.toggle(node.id) }
                    (if (node.isProtected) listOf(pinItem, s.ping to onPing, s.delete to onDelete) else listOf(pinItem, s.edit to onEdit, s.ping to onPing,
                        LumenProfileText.EXPORT.inLanguage(s.localeCode) to onExportLumen, s.copyLink to onCopy, s.delete to onDelete)).forEach { (label, action) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; action() })
                    }
                }
            }
        }
        Text(node.localizedName(s), style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 16.sp),
            fontWeight = FontWeight.SemiBold, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f))
        val ping = node.pingMs
        val isDirect = DirectBypassProtocolGuide.isDirectMode(node)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val isLightCard = bg.luminance() > 0.5f
            val amberInk = if (isLightCard) androidx.compose.ui.graphics.Color(0xFF9A6700) else androidx.compose.ui.graphics.Color(0xFFFFB800)
            Text(
                text = if (pinging) "…" else if (ping == null) "—" else if (ping > 0) "$ping ms" else s.pingUnreachable,
                modifier = Modifier.weight(1f, fill = false),
                style = androidx.compose.ui.text.TextStyle(
                    fontFamily = com.lumen.ui.theme.LumenMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = (-0.5).sp,
                    textDirection = TextDirection.Ltr
                ),
                color = if (pinging || ping == null) ink.copy(alpha = .72f) else pingColor(ping, bg),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isDirect) {
                Spacer(Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(5.dp))
                        .background(amberInk.copy(alpha = 0.16f))
                        .border(0.75.dp, amberInk.copy(alpha = 0.42f), androidx.compose.foundation.shape.RoundedCornerShape(5.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = if (s.localeCode == "fa") "بدون IP" else "No IP",
                        fontSize = 8.5.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = amberInk,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
