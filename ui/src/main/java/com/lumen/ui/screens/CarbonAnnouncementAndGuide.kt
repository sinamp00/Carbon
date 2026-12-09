package com.lumen.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lumen.ui.components.Motif
import com.lumen.ui.components.expressiveButtonSemantics
import com.lumen.ui.components.expressiveShape
import com.lumen.ui.theme.expressivePalette
import java.util.Locale

enum class CarbonAnnouncementLevel {
    INFO,
    WARNING,
    CRITICAL
}

@Immutable
data class CarbonAnnouncement(
    val id: String,
    val level: CarbonAnnouncementLevel = CarbonAnnouncementLevel.WARNING,
    val titleFa: String,
    val messageFa: String,
    val titleEn: String,
    val messageEn: String,
    val actionLabelFa: String = "",
    val actionLabelEn: String = "",
    val actionUrl: String = ""
) {
    fun localizedTitle(isFa: Boolean): String =
        if (isFa) titleFa.ifBlank { titleEn } else titleEn.ifBlank { titleFa }

    fun localizedMessage(isFa: Boolean): String =
        if (isFa) messageFa.ifBlank { messageEn } else messageEn.ifBlank { messageFa }

    fun localizedActionLabel(isFa: Boolean): String =
        if (isFa) actionLabelFa.ifBlank { actionLabelEn } else actionLabelEn.ifBlank { actionLabelFa }
}

@Composable
fun CarbonAnnouncementButton(
    announcement: CarbonAnnouncement,
    hasUnread: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val art = expressivePalette()
    val strings = LocalStrings.current
    val isFa = strings.localeCode == "fa"
    val label = announcement.localizedTitle(isFa)

    val containerColor = when (announcement.level) {
        CarbonAnnouncementLevel.CRITICAL -> Color(0xFFFF4D67)
        CarbonAnnouncementLevel.WARNING -> Color(0xFFFFB800)
        CarbonAnnouncementLevel.INFO -> art.lime
    }
    val contentColor = when (announcement.level) {
        CarbonAnnouncementLevel.CRITICAL -> Color.White
        CarbonAnnouncementLevel.WARNING -> Color(0xFF1A1200)
        CarbonAnnouncementLevel.INFO -> art.onLime
    }

    val pulseState = if (hasUnread) {
        rememberInfiniteTransition(label = "announcement_pulse").animateFloat(
            initialValue = 1f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = tween(850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "announcement_scale"
        )
    } else null

    Box(modifier = modifier, contentAlignment = Alignment.TopEnd) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val sVal = pulseState?.value ?: 1f
                    scaleX = sVal
                    scaleY = sVal
                }
                .expressiveButtonSemantics(label, onClick)
                .size(52.dp)
                .clip(expressiveShape(Motif.Clover))
                .background(containerColor)
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (hasUnread) Icons.Rounded.NotificationsActive else Icons.Rounded.Campaign,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(25.dp)
            )
        }
        if (hasUnread) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp, end = 2.dp)
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF1744))
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
            )
        }
    }
}

@Composable
fun CarbonAnnouncementDialog(
    announcement: CarbonAnnouncement,
    onDismiss: () -> Unit,
    onChangeServer: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val strings = LocalStrings.current
    val isFa = strings.localeCode == "fa"
    val accent = when (announcement.level) {
        CarbonAnnouncementLevel.CRITICAL -> Color(0xFFFF4D67)
        CarbonAnnouncementLevel.WARNING -> Color(0xFFFFB800)
        CarbonAnnouncementLevel.INFO -> MaterialTheme.colorScheme.primary
    }
    val actionLabel = announcement.localizedActionLabel(isFa)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (announcement.level == CarbonAnnouncementLevel.INFO) {
                                Icons.Rounded.Campaign
                            } else {
                                Icons.Rounded.WarningAmber
                            },
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = announcement.localizedTitle(isFa),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isFa) "پیام وضعیت شبکه کربن" else "Carbon Network Broadcast",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = announcement.localizedMessage(isFa),
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onChangeServer()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = if (isFa) "تغییر سرور" else "Switch Server",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (announcement.actionUrl.isNotBlank() && actionLabel.isNotBlank()) {
                        Button(
                            onClick = {
                                onOpenUrl(announcement.actionUrl)
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                text = actionLabel,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                text = if (isFa) "متوجه شدم" else "Got it",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Identifies non-IP-changing helper modes (Smart DNS, SNI Split, Serverless TLS)
 * and provides human-friendly explanations so users know why their ping is ultra-low
 * and what each mode actually unlocks.
 */
enum class DirectProtocolKind {
    SMART_DNS,
    SNI_SPLIT,
    SERVERLESS_TLS
}

object DirectBypassProtocolGuide {

    fun classify(node: NodeUiModel?): DirectProtocolKind? {
        if (node == null) return null
        val proto = node.protocol.trim().lowercase(Locale.US)
        val badge = node.displayProtocol.trim().lowercase(Locale.US)
        val name = node.name.trim().lowercase(Locale.US)
        val isBuiltInDrNet = node.id.startsWith("drnet:") || proto.startsWith("drnet-")
        return when {
            proto == "drnet-dns" || proto == "dns" ||
                (isBuiltInDrNet && (badge == "dns" || badge == "دی‌ان‌اس" || name.contains("smart dns"))) ->
                DirectProtocolKind.SMART_DNS

            proto == "drnet-serverless-split" || proto == "sni-spoof" ||
                (isBuiltInDrNet && (badge.contains("sni") || badge.contains("شکاف") || name.contains("sni split"))) ->
                DirectProtocolKind.SNI_SPLIT

            proto == "drnet-serverless-lead" ||
                (isBuiltInDrNet && (badge.contains("serverless") || badge.contains("tls lead") || badge.contains("سرورلس"))) ->
                DirectProtocolKind.SERVERLESS_TLS

            else -> null
        }
    }

    fun isDirectMode(node: NodeUiModel?): Boolean = classify(node) != null

    fun compactBadge(isFa: Boolean): String =
        if (isFa) "بدون تغییر IP" else "No IP Change"

    fun homeBannerSummary(kind: DirectProtocolKind, isFa: Boolean): String = when (kind) {
        DirectProtocolKind.SMART_DNS ->
            if (isFa) "این گزینه وی‌پی‌ان نیست (فقط دی‌ان‌اس ضدتحریم بازی و سایت‌های تحریمی) · راهنما"
            else "Not a full VPN — Anti-sanction DNS only (keeps your local IP) · Learn more"

        DirectProtocolKind.SNI_SPLIT, DirectProtocolKind.SERVERLESS_TLS ->
            if (isFa) "این گزینه آی‌پی را عوض نمی‌کند (عبور مستقیم بدون سرور واسطه) · راهنما"
            else "Direct DPI bypass without changing your IP address · Learn more"
    }

    fun dialogTitle(kind: DirectProtocolKind, isFa: Boolean): String = when (kind) {
        DirectProtocolKind.SMART_DNS ->
            if (isFa) "دی‌ان‌اس ضدتحریم (وی‌پی‌ان نیست)" else "Smart DNS (Not a Full VPN)"

        DirectProtocolKind.SNI_SPLIT ->
            if (isFa) "شکاف دامنه SNI (بدون تغییر آی‌پی)" else "SNI Split (No IP Change)"

        DirectProtocolKind.SERVERLESS_TLS ->
            if (isFa) "سرورلس مستقیم (بدون تغییر آی‌پی)" else "Serverless TLS (No IP Change)"
    }

    fun dialogBody(kind: DirectProtocolKind, isFa: Boolean): String = when (kind) {
        DirectProtocolKind.SMART_DNS ->
            if (isFa) {
                "این حالت به سرور خارجی وصل نمی‌شود و آی‌پی شما را تغییر نمی‌دهد؛ به همین دلیل پایین‌ترین پینگ را نشان می‌دهد.\n\n" +
                    "• کاربرد اصلی: دور زدن تحریم خارجی در بازی‌های آنلاین، اسپاتیفای، ابزارهای برنامه‌نویسی و سایت‌هایی که آی‌پی ایران را تحریم کرده‌اند (با سرعت مستقیم اینترنت خودتان).\n" +
                    "• محدودیت: برای باز کردن تلگرام، یوتیوب یا اینستاگرام مناسب نیست. برای فیلترینگ کامل از «مسک توربو»، «فالکن»، «رادیانس» یا سرور کشورها استفاده کنید."
            } else {
                "This mode does not route your traffic through a foreign VPN server and keeps your real IP address — that is why its ping is so low.\n\n" +
                    "• Best for: Bypassing geo-sanctions in online games, developer tools, and region-locked sites with zero speed loss.\n" +
                    "• Limitation: It will NOT unblock IP-filtered apps like Telegram or YouTube. For full VPN tunneling, choose MASQUE Turbo, Carbon Falcon, Radiance, or a country server."
            }

        DirectProtocolKind.SNI_SPLIT, DirectProtocolKind.SERVERLESS_TLS ->
            if (isFa) {
                "این حالت وی‌پی‌ان تغییر آی‌پی نیست و بدون سرور واسطه کار می‌کند؛ به همین دلیل پینگ آن از همه سرورها پایین‌تر است.\n\n" +
                    "• کاربرد اصلی: خرد کردن بسته‌های TLS برای باز کردن مستقیم برخی وب‌سایت‌ها و سرویس‌های فیلترشده با سرعت کامل اینترنت خودتان.\n" +
                    "• محدودیت: چون آی‌پی شما ایران می‌ماند، سرویس‌های تحریمی (مثل هوش مصنوعی‌ها) یا اپلیکیشن‌هایی که فیلترینگ آی‌پی دارند (مثل تلگرام) با آن باز نمی‌شوند. برای وی‌پی‌ان کامل از «مسک توربو»، «فالکن» یا سرور کشورها استفاده کنید."
            } else {
                "This mode is a direct DPI-bypass shaper, not an IP-changing VPN — that is why it shows the lowest ping in the list.\n\n" +
                    "• Best for: Opening SNI-throttled websites directly at your native carrier speed by splitting TLS ClientHello packets.\n" +
                    "• Limitation: Your IP address remains unchanged, so geo-blocked services and IP-blocked apps (like Telegram) require a full VPN server such as MASQUE Turbo, Carbon Falcon, or a country node."
            }
    }
}

@Composable
private fun adaptiveAmberInk(): Color =
    if (MaterialTheme.colorScheme.background.luminance() > 0.5f) Color(0xFF9A6700) else Color(0xFFFFB800)

@Composable
fun DirectProtocolTagPill(
    isFa: Boolean,
    modifier: Modifier = Modifier
) {
    val amber = adaptiveAmberInk()
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(amber.copy(alpha = 0.16f))
            .border(0.75.dp, amber.copy(alpha = 0.42f), RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp, vertical = 1.5.dp)
    ) {
        Text(
            text = DirectBypassProtocolGuide.compactBadge(isFa),
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Bold,
            color = amber,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun DirectProtocolHomeHintCard(
    kind: DirectProtocolKind,
    isFa: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val amber = adaptiveAmberInk()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(amber.copy(alpha = 0.12f))
            .border(1.dp, amber.copy(alpha = 0.34f), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = null,
            tint = amber,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = DirectBypassProtocolGuide.homeBannerSummary(kind, isFa),
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun DirectProtocolGuideDialog(
    node: NodeUiModel,
    kind: DirectProtocolKind,
    confirmSelectionMode: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onSwitchToFullVpn: (() -> Unit)? = null
) {
    val strings = LocalStrings.current
    val isFa = strings.localeCode == "fa"
    val amber = adaptiveAmberInk()

    if (dev.cluvex.zedsecure.ui.glass.Glass.active) {
        // Liquid Glass: the same text in the glass alert used by every other dialog.
        val title = DirectBypassProtocolGuide.dialogTitle(kind, isFa)
        val body = DirectBypassProtocolGuide.dialogBody(kind, isFa)
        if (confirmSelectionMode) {
            com.lumen.ui.components.LumenDialog(
                title = title, onDismissRequest = onDismiss, message = body,
                confirmText = if (isFa) "متوجه شدم، انتخاب کن" else "Got it, select", onConfirm = onConfirm,
                dismissText = if (isFa) "انصراف" else "Cancel", onDismiss = onDismiss,
            )
        } else {
            com.lumen.ui.components.LumenDialog(
                title = title, onDismissRequest = onDismiss, message = body,
                confirmText = if (isFa) "متوجه شدم" else "Got it", onConfirm = onDismiss,
                dismissText = if (onSwitchToFullVpn != null) (if (isFa) "وی‌پی‌ان کامل" else "Full VPN") else null,
                onDismiss = onSwitchToFullVpn?.let { switch -> { onDismiss(); switch() } },
            )
        }
        return
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, amber.copy(alpha = 0.38f)),
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(amber.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (kind == DirectProtocolKind.SMART_DNS) {
                                Icons.Rounded.Dns
                            } else {
                                Icons.Rounded.PublicOff
                            },
                            contentDescription = null,
                            tint = amber,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = DirectBypassProtocolGuide.dialogTitle(kind, isFa),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = node.localizedName(strings),
                            style = MaterialTheme.typography.labelMedium,
                            color = amber,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Text(
                    text = DirectBypassProtocolGuide.dialogBody(kind, isFa),
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (confirmSelectionMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                text = if (isFa) "انصراف" else "Cancel",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Button(
                            onClick = onConfirm,
                            modifier = Modifier.weight(1.35f),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = amber,
                                contentColor = Color(0xFF1A1200)
                            )
                        ) {
                            Text(
                                text = if (isFa) "متوجه شدم، انتخاب کن" else "Got it, select",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (onSwitchToFullVpn != null) {
                            FilledTonalButton(
                                onClick = {
                                    onDismiss()
                                    onSwitchToFullVpn()
                                },
                                modifier = Modifier.weight(1.2f),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text(
                                    text = if (isFa) "انتخاب وی‌پی‌ان کامل" else "Pick Full VPN",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                text = if (isFa) "متوجه شدم" else "Got it",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
