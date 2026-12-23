package com.carbonvpn.app.ui.settings

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.data.update.GitHubReleases
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.ic_github
import com.carbonvpn.app.shared.resources.ic_ios_share
import com.carbonvpn.app.shared.resources.ic_telegram
import com.carbonvpn.app.shared.resources.rate_action_later
import com.carbonvpn.app.shared.resources.star_ask_body
import com.carbonvpn.app.shared.resources.star_ask_title
import com.carbonvpn.app.shared.resources.support_intro
import com.carbonvpn.app.shared.resources.support_issue
import com.carbonvpn.app.shared.resources.support_issue_sub
import com.carbonvpn.app.shared.resources.support_promise
import com.carbonvpn.app.shared.resources.support_qr
import com.carbonvpn.app.shared.resources.support_qr_sub
import com.carbonvpn.app.shared.resources.support_share
import com.carbonvpn.app.shared.resources.support_share_sub
import com.carbonvpn.app.shared.resources.support_share_text
import com.carbonvpn.app.shared.resources.support_star
import com.carbonvpn.app.shared.resources.support_subtitle
import com.carbonvpn.app.shared.resources.support_telegram
import com.carbonvpn.app.shared.resources.support_telegram_sub
import com.carbonvpn.app.shared.resources.support_title
import com.carbonvpn.app.shared.resources.support_ways
import com.carbonvpn.app.ui.components.QrCode
import com.carbonvpn.app.ui.platform.LocalPlatform
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private const val TELEGRAM = "https://t.me/Carbon_git"

/** Carbon takes no money: what helps is a star, a friend, and a word about what broke. */
@Composable
fun SupportPage(contentPadding: PaddingValues, modifier: Modifier, reduceMotion: Boolean = false) {
    val platform = LocalPlatform.current
    val look = AiLook.current()
    val shareText = stringResource(Res.string.support_share_text) + "\n" + GitHubReleases.LATEST_URL

    SettingsPageScaffold(
        title = stringResource(Res.string.support_title),
        subtitle = stringResource(Res.string.support_subtitle),
        contentPadding = contentPadding,
        modifier = modifier,
        art = SettingsArts.Support,
    ) {
        val card = RoundedCornerShape(28.dp)
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(card).background(look.fill).border(1.dp, look.line, card).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DotHeart(look.text, still = reduceMotion, Modifier.fillMaxWidth().padding(horizontal = 12.dp))
            Text(
                stringResource(Res.string.support_intro), style = look.body, color = look.soft, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 20.dp, bottom = 20.dp),
            )
            AiButton(stringResource(Res.string.support_star), primary = true, enabled = true, modifier = Modifier.fillMaxWidth()) {
                platform.openUri(GitHubReleases.PROJECT_URL)
            }
        }

        SettingsGroup(stringResource(Res.string.support_ways)) {
            SettingsMenuRow(stringResource(Res.string.support_share), stringResource(Res.string.support_share_sub), leadingIcon = Res.drawable.ic_ios_share) { platform.shareText(shareText) }
            SettingsMenuRow(stringResource(Res.string.support_telegram), stringResource(Res.string.support_telegram_sub), leadingIcon = Res.drawable.ic_telegram) { platform.openUri(TELEGRAM) }
            SettingsMenuRow(stringResource(Res.string.support_issue), stringResource(Res.string.support_issue_sub), leadingIcon = Res.drawable.ic_github) { platform.openUri(GitHubReleases.PROJECT_URL + "/issues") }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).clip(card).background(look.fill).border(1.dp, look.line, card)
                .clickable(role = Role.Button) { platform.shareText(shareText) }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            QrCode(GitHubReleases.LATEST_URL, Modifier.size(116.dp).clip(RoundedCornerShape(16.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(Res.string.support_qr), style = look.body.copy(fontWeight = FontWeight.SemiBold), color = look.text)
                Text(stringResource(Res.string.support_qr_sub), style = look.body.copy(fontSize = 13.5.sp, lineHeight = 20.sp), color = look.soft)
            }
        }
        AboutFootnote(stringResource(Res.string.support_promise))
    }
}

private const val COLS = 25
private const val ROWS = 15
private val HEART = listOf(
    "..###...###..",
    ".#####.#####.",
    "#############",
    "#############",
    "#############",
    ".###########.",
    "..#########..",
    "...#######...",
    "....#####....",
    ".....###.....",
    "......#......",
)
private val Rose = Color(0xFFFF6F9F)

/** The one request for a star, after a few connections that worked. */
@Composable
internal fun StarRequest(onDismiss: () -> Unit) {
    val platform = LocalPlatform.current
    val look = AiLook.current()
    AiSheet(stringResource(Res.string.star_ask_title), onDismiss) {
        Text(stringResource(Res.string.star_ask_body), style = look.body, color = look.soft, modifier = Modifier.padding(horizontal = 22.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AiButton(stringResource(Res.string.support_star), primary = true, enabled = true, modifier = Modifier.fillMaxWidth()) { onDismiss(); platform.openUri(GitHubReleases.PROJECT_URL) }
            AiButton(stringResource(Res.string.rate_action_later), primary = false, enabled = true, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
        }
    }
}

/** A heart in the home screen's dots, with a beat that runs outwards from its middle. */
@Composable
private fun DotHeart(dot: Color, still: Boolean, modifier: Modifier) {
    val beat: State<Float> = if (still) remember { mutableFloatStateOf(0f) }
        else rememberInfiniteTransition(label = "heart").animateFloat(0f, 1f, infiniteRepeatable(tween(2_400, easing = LinearEasing)), label = "beat")
    Canvas(modifier.aspectRatio(COLS / ROWS.toFloat())) {
        val step = min(size.width / COLS, size.height / ROWS)
        for (row in 0 until ROWS) for (col in 0 until COLS) {
            val inside = HEART.getOrNull(row - (ROWS - HEART.size) / 2)?.getOrNull(col - (COLS - HEART[0].length) / 2) == '#'
            val center = Offset((col + 0.5f) * size.width / COLS, (row + 0.5f) * size.height / ROWS)
            if (!inside) { drawCircle(dot.copy(alpha = 0.09f), step * 0.30f, center); continue }
            val wave = if (still) 0.6f else (sin((beat.value * 2 - hypot(col - (COLS - 1) / 2f, row - (ROWS - 1) / 2f) / 8f) * PI.toFloat()) + 1f) / 2f
            drawCircle(Rose.copy(alpha = 0.45f + 0.55f * wave), step * (0.31f + 0.09f * wave), center)
        }
    }
}
