package com.carbonvpn.app.ui.update

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.carbonvpn.app.data.update.UpdateInfo
import com.carbonvpn.app.platform.AppInfo
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.update_action_later
import com.carbonvpn.app.shared.resources.update_action_update
import com.carbonvpn.app.shared.resources.update_available_title
import com.carbonvpn.app.shared.resources.update_downloading
import com.carbonvpn.app.shared.resources.update_failed
import com.carbonvpn.app.shared.resources.update_open_page
import com.carbonvpn.app.shared.resources.update_verifying
import com.carbonvpn.app.shared.resources.update_whats_new
import com.carbonvpn.app.ui.glass.GlassIcons
import com.carbonvpn.app.ui.platform.LocalPlatform
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private data class DialogLook(
    val sheet: Color, val edge: Color, val ink: Color, val soft: Color,
    val accent: Color, val onAccent: Color, val chip: Color, val shape: Shape, val mono: Boolean,
)

@Composable
private fun lookForDesign(): DialogLook = when {
    com.carbonvpn.app.ui.noir.Noir.active -> com.carbonvpn.app.ui.noir.Noir.colors.let {
        DialogLook(it.raised, it.line, it.text, it.text2, it.accent, it.onAccent, it.raised3,
            RoundedCornerShape(com.carbonvpn.app.ui.noir.Noir.corner), mono = true)
    }
    com.carbonvpn.app.ui.glass.Glass.active -> com.carbonvpn.app.ui.glass.Glass.colors.let {
        DialogLook(it.chromeSolid, it.separator, it.label, it.label2, it.tint, Color.White, it.fill2,
            RoundedCornerShape(30.dp), mono = false)
    }
    else -> com.carbonvpn.app.ui.bento.Bento.colors.let {
        DialogLook(it.surface, Color.Transparent, it.ink, it.muted, it.lime, it.onLime, it.surface2,
            RoundedCornerShape(32.dp), mono = false)
    }
}

/** The update dialog drawn in the design in use (Noir, Liquid Glass or Bento). */
@Composable
internal fun StyledUpdateDialog(info: UpdateInfo, onDismiss: () -> Unit) {
    val l = lookForDesign()
    val platform = LocalPlatform.current
    val scope = rememberCoroutineScope()
    val installable = remember(info) { platform.canInstallUpdate(info) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var failed by remember { mutableStateOf(false) }
    val mono = if (l.mono) FontFamily.Monospace else null
    Dialog(onDismissRequest = { if (progress == null) onDismiss() }) {
        Column(
            Modifier.fillMaxWidth().clip(l.shape).background(l.sheet).border(1.dp, l.edge, l.shape).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(48.dp).clip(if (l.mono) RoundedCornerShape(10.dp) else RoundedCornerShape(16.dp)).background(l.accent),
                contentAlignment = Alignment.Center) {
                Icon(GlassIcons.Download, contentDescription = null, tint = l.onAccent, modifier = Modifier.size(24.dp))
            }
            val title = stringResource(Res.string.update_available_title)
            Text(if (l.mono) title.uppercase() else title, color = l.ink, fontSize = if (l.mono) 18.sp else 22.sp,
                fontWeight = FontWeight.Bold, fontFamily = mono, letterSpacing = if (l.mono) 1.sp else 0.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(AppInfo.versionName, l.chip, l.soft, mono)
                Text("  →  ", color = l.soft, fontSize = 16.sp)
                Pill(info.versionName, l.accent, l.onAccent, mono)
            }
            if (info.releaseNotes.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(Res.string.update_whats_new), color = l.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = mono)
                    Box(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                        Text(info.releaseNotes, color = l.soft, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }
            }
            progress?.let { done ->
                LinearProgressIndicator(progress = { done }, modifier = Modifier.fillMaxWidth(), color = l.accent, trackColor = l.chip)
                Text(
                    if (done >= 1f) stringResource(Res.string.update_verifying)
                    else stringResource(Res.string.update_downloading, "${(done * 100).toInt()}%"),
                    color = l.soft, fontSize = 12.sp,
                )
            }
            if (failed) Text(stringResource(Res.string.update_failed), color = Color(0xFFFF8A80), fontSize = 13.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.weight(1f).height(50.dp).clip(CircleShape).background(l.chip)
                        .clickable(enabled = progress == null, onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) { Text(stringResource(Res.string.update_action_later), color = l.ink, fontWeight = FontWeight.SemiBold, fontFamily = mono) }
                Box(
                    Modifier.weight(1f).height(50.dp).clip(CircleShape).background(l.accent)
                        .clickable(enabled = progress == null) {
                            if (installable && !failed) {
                                progress = 0f
                                scope.launch {
                                    platform.installUpdate(info) { done -> progress = done }.onFailure { progress = null; failed = true }
                                }
                            } else {
                                val url = info.downloadUrl
                                if (url != null) platform.openUri(url) else platform.openStorePage()
                                onDismiss()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(if (failed) Res.string.update_open_page else Res.string.update_action_update),
                        color = l.onAccent, fontWeight = FontWeight.Bold, fontFamily = mono)
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color, font: FontFamily?) {
    Box(Modifier.clip(CircleShape).background(bg).padding(horizontal = 12.dp, vertical = 5.dp)) {
        Text(text, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = font)
    }
}
