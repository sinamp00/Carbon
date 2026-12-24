package com.carbonvpn.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.ui.bento.Bento
import com.carbonvpn.app.ui.glass.Glass
import com.carbonvpn.app.ui.noir.Noir
import com.carbonvpn.app.ui.noir.NoirButton
import com.carbonvpn.app.ui.noir.NoirButtonKind
import com.carbonvpn.app.ui.noir.NoirSheet
import com.carbonvpn.app.ui.noir.NoirType

/** The current design's colours, for the assistant's own parts. */
internal class AiLook(val text: Color, val soft: Color, val fill: Color, val line: Color, val accent: Color, val onAccent: Color, val bad: Color, val body: TextStyle) {
    companion object {
        @Composable
        fun current(): AiLook {
            val m = MaterialTheme.colorScheme
            val type = MaterialTheme.typography.bodyLarge
            return when {
                Noir.active -> Noir.colors.let { AiLook(it.text, it.text2, it.raised, it.line, it.accent, it.onAccent, it.bad, NoirType.body(15.5.sp).copy(lineHeight = 24.sp)) }
                Glass.active -> Glass.colors.let { AiLook(it.label, it.label2, it.module, it.rimMid, it.tint, Color.White, it.red, com.carbonvpn.app.ui.glass.GlassType.body()) }
                Bento.active -> Bento.colors.let { AiLook(it.ink, it.muted, it.surface, it.line, it.lime, it.onLime, it.bad, type) }
                else -> AiLook(m.onSurface, m.onSurfaceVariant, m.surfaceContainerHigh, m.outlineVariant, m.primary, m.onPrimary, m.error, type)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AiSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (Noir.active) {
        NoirSheet(onDismiss, title = title, scrollable = false, content = content)
        return
    }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 18.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 12.dp))
            content()
        }
    }
}

@Composable
internal fun AiButton(text: String, primary: Boolean, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    when {
        Noir.active -> NoirButton(text, onClick, modifier, kind = if (primary) NoirButtonKind.Primary else NoirButtonKind.Secondary, enabled = enabled)
        primary -> Button(onClick, modifier.height(52.dp), enabled = enabled) { Text(text, maxLines = 1) }
        else -> FilledTonalButton(onClick, modifier.height(52.dp), enabled = enabled) { Text(text, maxLines = 1) }
    }
}

/** The design's own switch, for a row that is itself the touch target. */
@Composable
internal fun SheetSwitch(on: Boolean) {
    when {
        Noir.active -> com.carbonvpn.app.ui.noir.NoirSwitch(on, null)
        Glass.active -> com.carbonvpn.app.ui.glass.GlassSwitch(on, null)
        else -> androidx.compose.material3.Switch(on, null)
    }
}
