package com.lumen.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.ui.components.ThemeBrandLogos.drawBarcelonaCrest
import com.lumen.ui.components.ThemeBrandLogos.drawGtaViEmblem
import com.lumen.ui.screens.LocalStrings
import com.lumen.ui.theme.LocalExpressivePreset
import com.lumen.ui.theme.expressivePalette
import com.lumen.ui.theme.isBarcelonaVibeActive
import com.lumen.ui.theme.isGtaViVibeActive

@Composable
fun BrandTopBar(
    onAddClick: (() -> Unit)? = null, modifier: Modifier = Modifier,
    title: String = "Carbon", horizontalPadding: Dp = 16.dp,
    showTrailingMotif: Boolean = true,
    actions: (@Composable () -> Unit)? = null
) {
    val art = expressivePalette()
    val scheme = MaterialTheme.colorScheme
    val preset = LocalExpressivePreset.current
    val isDark = scheme.background.luminance() < 0.5f
    val isBarca = isBarcelonaVibeActive(preset, scheme.primary, isDark)
    val isGtaVi = isGtaViVibeActive(preset, scheme.primary, isDark)
    val signature = com.lumen.ui.theme.SignatureThemes.vibeActive(preset, scheme.primary, isDark)
    val isBrandWordmark = title == "Carbon" || title == "کربن"

    Row(modifier.fillMaxWidth().padding(horizontal = horizontalPadding, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // The theme logo lives in the connect button; the corner stays a plain wordmark.
            Text(title,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = if (isBrandWordmark) 42.sp else 36.sp,
                    letterSpacing = if (isBrandWordmark && title == "Carbon") (-1.6).sp else 0.sp,
                    lineHeight = 46.sp),
                fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        if (actions != null) {
            actions()
        } else if (onAddClick != null) {
            Box(Modifier.expressiveButtonSemantics(LocalStrings.current.add, onAddClick).size(54.dp)
                .clip(expressiveShape(Motif.Clover)).background(art.lime)
                .clickable(role = Role.Button, onClick = onAddClick), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Add, null, tint = art.onLime, modifier = Modifier.size(28.dp))
            }
        } else if (showTrailingMotif) {
            ExpressiveMotif(Motif.Sun, art.stage, Modifier.size(34.dp))
        }
    }
}
