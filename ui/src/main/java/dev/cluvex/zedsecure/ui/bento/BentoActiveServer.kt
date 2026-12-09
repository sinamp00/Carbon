// Carbon adapter for ZedSecure's Glass design (AGPL-3.0, see LICENSE and NOTICE).
package dev.cluvex.zedsecure.ui.bento

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class BentoActiveServer(
    val name: String,
    val detail: String?,
    val country: String?,
    val engine: String = "",
    val locked: Boolean = false,
    /** Carbon: latency for the home server card (live ping while connected); null = unknown. */
    val pingMs: Int? = null,
    val pinging: Boolean = false,
)

/** Country flag badge; Carbon draws the emoji flag instead of ZedSecure's bundled SVG set. */
@Composable
fun BentoFlag(
    countryCode: String?,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    corner: Dp = 13.dp,
    fallback: String? = null,
    container: Color = Color.Transparent,
    content: Color = Color.White,
) {
    val code = countryCode?.trim()?.uppercase()?.takeIf { it.length == 2 && it.all { ch -> ch in 'A'..'Z' } }
    val shape = RoundedCornerShape(corner)
    Box(
        modifier.size(size).clip(shape).background(container).border(1.dp, content.copy(alpha = 0.12f), shape),
        contentAlignment = Alignment.Center,
    ) {
        val flag = code?.map { Character.toChars(0x1F1E6 + (it - 'A')).concatToString() }?.joinToString("")
        // Carbon: anything that is not a country code is already an emoji (Carbon's per-server
        // glyph), and all of them use Carbon's iOS-style emoji face.
        val glyph = flag ?: countryCode?.takeIf { it.isNotBlank() } ?: fallback ?: "🌐"
        Text(glyph, fontSize = (size.value * 0.55f).sp, fontFamily = com.lumen.ui.theme.IosEmoji)
    }
}
