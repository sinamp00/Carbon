package com.carbonvpn.app.ui.carbon

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.carbonvpn.app.ui.theme.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.ui.settings.AiButton
import com.carbonvpn.app.ui.settings.AiLook
import com.carbonvpn.app.ui.settings.SettingsSegment

/** One step of a guide: what to do, whether it is done already, and a button that does it when there is one. */
class GuideStep(
    val title: String,
    val body: String,
    val done: Boolean = false,
    val action: String? = null,
    val primary: Boolean = false,
    val enabled: Boolean = true,
    val onAction: () -> Unit = {},
)

/** Numbered steps in the current design's own colours; put them inside a settings group. */
@Composable
internal fun GuideSteps(steps: List<GuideStep>) {
    val look = AiLook.current()
    steps.forEachIndexed { i, step ->
        SettingsSegment {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier.size(28.dp).clip(CircleShape)
                        .then(if (step.done) Modifier.background(look.accent) else Modifier.border(1.dp, look.soft.copy(alpha = 0.55f), CircleShape)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (step.done) "✓" else "${i + 1}", color = if (step.done) look.onAccent else look.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(step.title, style = look.body.copy(fontWeight = FontWeight.SemiBold), color = look.text)
                    Text(step.body, style = look.body.copy(fontSize = 13.5.sp, lineHeight = 21.sp), color = look.soft)
                    step.action?.let { AiButton(it, step.primary, step.enabled, Modifier.fillMaxWidth().padding(top = 8.dp), step.onAction) }
                }
            }
        }
    }
}

/** Tells a new user, once the VPN has worked, what the free Mozilla account adds. */
@Composable
internal fun MozillaOffer(abroad: Boolean, onDismiss: () -> Unit) {
    val t = CarbonGlobalText.current()
    val look = AiLook.current()
    com.carbonvpn.app.ui.settings.AiSheet(if (abroad) t.fasterTitle else t.offerTitle, onDismiss) {
        Text(if (abroad) t.fasterBody else t.offerBody, style = look.body, color = look.soft, modifier = Modifier.padding(horizontal = 22.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!abroad) AiButton(t.offerFree, primary = true, enabled = true, modifier = Modifier.fillMaxWidth()) { onDismiss(); CarbonGlobal.useFree() }
            AiButton(t.offerYes, primary = abroad, enabled = true, modifier = Modifier.fillMaxWidth()) { onDismiss(); CarbonGlobal.openPage() }
            AiButton(t.offerLater, primary = false, enabled = true, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
        }
    }
}
