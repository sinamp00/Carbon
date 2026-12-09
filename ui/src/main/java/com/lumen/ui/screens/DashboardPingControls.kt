package com.lumen.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.lumen.ui.theme.LumenMono
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import com.lumen.ui.components.tourTarget

@Composable
internal fun DashboardConnectionLatencyTile(
    node: NodeUiModel?, checking: Boolean, result: String?, onCheck: () -> Unit,
    visible: Boolean
) {
    val s = LocalStrings.current
    if (node == null) return
    val colors = MaterialTheme.colorScheme
    val label = LumenProfileText.PING.inLanguage(s.localeCode)
    val displayedPing = result ?: node.pingMs?.takeIf { it > 0 }?.let { "$it ms" } ?: "—"
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(spring(dampingRatio = .86f, stiffness = 280f), expandFrom = Alignment.Top) +
            fadeIn(tween(220, delayMillis = 70)),
        exit = shrinkVertically(spring(dampingRatio = 1f, stiffness = 380f), shrinkTowards = Alignment.Top) +
            fadeOut(tween(150))
    ) {
    Surface(shape = RoundedCornerShape(topStart = 12.dp, topEnd = 28.dp, bottomStart = 28.dp, bottomEnd = 12.dp),
        color = lerp(colors.surfaceContainerLow, colors.primaryContainer, .18f), contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = .45f)),
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
            .tourTarget(com.lumen.ui.components.CarbonTourTargets.PING_TILE)
            .testTag("dashboard_connected_ping").semantics {
                contentDescription = "$label: ${node.name}"
                stateDescription = if (checking) LumenProfileText.MEASURING.inLanguage(s.localeCode) else displayedPing
            }) {
        Row(Modifier.heightIn(min = 100.dp).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium)
                Text(displayedPing, fontFamily = LumenMono, fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFamily = LumenMono, fontWeight = FontWeight.Bold, fontSize = 30.sp, letterSpacing = (-1.2).sp, textDirection = TextDirection.Ltr),
                    modifier = Modifier.padding(top = 4.dp), maxLines = 1)
                Text(if (checking) LumenProfileText.MEASURING.inLanguage(s.localeCode) else node.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledIconButton(onClick = onCheck, modifier = Modifier.size(52.dp),
                shape = com.lumen.ui.components.selectionShape(checking, 26.dp, 16.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer)) {
                Icon(if (checking) Icons.Default.Stop else Icons.Default.Speed,
                    if (checking) s.cancel else LumenProfileText.CHECK.inLanguage(s.localeCode), Modifier.size(24.dp))
            }
        }
    }
    }
}

@Composable
internal fun DashboardPingAllButton(
    pinging: Boolean,
    enabled: Boolean,
    onPing: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    progressText: String? = null
) {
    val s = LocalStrings.current
    val art = com.lumen.ui.theme.expressivePalette()
    val actionLabel = when {
        pinging && !progressText.isNullOrBlank() -> "${s.cancel} ($progressText)"
        pinging -> s.cancel
        s.localeCode == "fa" -> "تست پینگ"
        s.localeCode == "ru" -> "Тест пинга"
        s.localeCode == "zh" -> "测试延迟"
        else -> "Test ping"
    }
    FilledTonalButton(
        onClick = if (pinging) onStop else onPing,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = if (pinging) MaterialTheme.colorScheme.errorContainer else art.lime,
            contentColor = if (pinging) MaterialTheme.colorScheme.onErrorContainer else art.onLime
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = modifier.heightIn(min = 40.dp)
    ) {
        if (pinging) {
            CircularProgressIndicator(
                modifier = Modifier.size(15.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Default.Stop, null, Modifier.size(16.dp))
        } else {
            Icon(Icons.Default.Speed, null, Modifier.size(18.dp))
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = actionLabel,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            maxLines = 1
        )
    }
}

@Composable
internal fun DashboardNodePing(node: NodeUiModel, pinging: Boolean, onPing: () -> Unit) {
    val s = LocalStrings.current
    TextButton(onPing, enabled = !pinging,
        modifier = Modifier.semantics { contentDescription = "${s.ping}: ${node.localizedName(s)}" },
        contentPadding = PaddingValues(horizontal = 6.dp)) {
        Box(Modifier.widthIn(min = 44.dp).height(24.dp), contentAlignment = Alignment.Center) {
            if (pinging) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else {
                val positivePing = node.pingMs?.takeIf { it > 0 }
                Text(positivePing?.let { "$it ms" } ?: "—",
                    color = positivePing?.let(::pingColor) ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    style = TextStyle(
                        fontFamily = LumenMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        letterSpacing = (-0.5).sp,
                        textDirection = TextDirection.Ltr
                    ))
            }
        }
    }
}
