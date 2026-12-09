package com.lumen.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lumen.ui.components.ExpressiveAction

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommunitySheet(onDismiss: () -> Unit, onOpenLink: (String) -> Unit) {
    val s = LocalStrings.current
    val isFa = s.localeCode == "fa"
    if (dev.cluvex.zedsecure.ui.glass.Glass.active) {
        val dark = dev.cluvex.zedsecure.ui.glass.Glass.colors.dark
        val ios = dev.cluvex.zedsecure.ui.glass.IosColors
        val icons = dev.cluvex.zedsecure.ui.glass.GlassIcons
        dev.cluvex.zedsecure.ui.glass.GlassSheet(title = s.community,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), onDismiss = onDismiss) {
            dev.cluvex.zedsecure.ui.glass.GlassSheetGroup(null) {
                dev.cluvex.zedsecure.ui.glass.GlassSheetRow(InterfaceText.OFFICIAL_WEBSITE.inLanguage(s.localeCode),
                    ios.blue(dark), icons.Globe, { onOpenLink("https://sinamp00.github.io/Carbon/") })
                dev.cluvex.zedsecure.ui.glass.GlassSheetRow(if (isFa) "گیت‌هاب · ستاره دادن به کربن" else "GitHub · Star Carbon",
                    ios.yellow(dark), icons.Star, { onOpenLink("https://github.com/sinamp00/Carbon") })
                dev.cluvex.zedsecure.ui.glass.GlassSheetRow(if (isFa) "کانال تلگرام · @Carbon_git" else "Telegram Channel · @Carbon_git",
                    ios.cyan(dark), Icons.AutoMirrored.Filled.Send, { onOpenLink("https://t.me/Carbon_git") })
            }
        }
        return
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(s.community, style = MaterialTheme.typography.headlineLarge)
            ExpressiveAction(
                InterfaceText.OFFICIAL_WEBSITE.inLanguage(s.localeCode),
                { onOpenLink("https://sinamp00.github.io/Carbon/") },
                Modifier.fillMaxWidth(),
                Icons.Default.Language
            )
            ExpressiveAction(
                if (isFa) "گیت‌هاب · ستاره دادن به کربن" else "GitHub · Star Carbon",
                { onOpenLink("https://github.com/sinamp00/Carbon") },
                Modifier.fillMaxWidth(),
                Icons.Default.Star
            )
            ExpressiveAction(
                if (isFa) "کانال تلگرام · @Carbon_git" else "Telegram Channel · @Carbon_git",
                { onOpenLink("https://t.me/Carbon_git") },
                Modifier.fillMaxWidth(),
                Icons.AutoMirrored.Filled.Send
            )
        }
    }
}
