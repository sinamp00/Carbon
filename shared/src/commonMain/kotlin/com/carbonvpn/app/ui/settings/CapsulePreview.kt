package com.carbonvpn.app.ui.settings

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.domain.model.NotifChip
import com.carbonvpn.app.ui.glass.GlassZMark

/** What the capsule at the top of the screen looks like with [chip], before leaving the page to see it. */
@Composable
internal fun CapsulePreview(chip: NotifChip) {
    // Noir and Glass draw one card around the group; the others give each row a card of its own.
    if (com.carbonvpn.app.ui.noir.Noir.active || com.carbonvpn.app.ui.glass.Glass.active) Capsule(chip) else SettingsSegment { Capsule(chip) }
}

@Composable
private fun Capsule(chip: NotifChip) {
    val text = when (chip) {
        NotifChip.Speed -> "↓ 1.2 MB/s"
        NotifChip.BothSpeeds -> "↓1M ↑80K"
        NotifChip.ConfigName -> "France"
        NotifChip.Duration -> "1h 24m"
        NotifChip.Total -> "348 MB"
        NotifChip.None -> null
    }
    // The status bar runs left to right in this sample, as its numbers do.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
            Row(
                Modifier.height(38.dp).clip(CircleShape).background(Color.Black).border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .animateContentSize().padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp),
            ) {
                GlassZMark(Color.White, Modifier.size(18.dp))
                if (text != null) Text(text, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = Color.White, maxLines = 1)
            }
        }
    }
}
