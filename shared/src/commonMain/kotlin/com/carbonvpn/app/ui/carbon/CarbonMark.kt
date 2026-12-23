package com.carbonvpn.app.ui.carbon

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.carbonvpn.app.ui.glass.GlassZMark

/** Carbon's tile colours: white with a black C on a dark screen, black with a white C on a light one. */
object CarbonMarkColors {
    @Composable
    fun dark(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

    @Composable
    fun tile(): Color = if (dark()) Color.White else Color(0xFF0B0B0C)

    @Composable
    fun mark(): Color = if (dark()) Color(0xFF0B0B0C) else Color.White
}

/** The C on its tile, the app's mark wherever it shows inside the app. */
@Composable
fun CarbonMarkTile(size: Dp, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(size * 0.24f)) {
    Box(
        modifier.size(size).clip(shape).background(CarbonMarkColors.tile()),
        contentAlignment = Alignment.Center,
    ) {
        GlassZMark(CarbonMarkColors.mark(), Modifier.size(size * 0.64f))
    }
}
