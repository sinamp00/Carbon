package com.carbonvpn.app.ui.noir

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ArtCanvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.carbonvpn.app.domain.model.ArcadeWorld
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val pictures = HashMap<Any, ImageBitmap>()

/**
 * A picture that never moves, painted once away from the main thread and kept: opening a page full of
 * them must not make the page wait. [key] names it; what changes the picture belongs in it.
 */
@Composable
internal fun StillArt(key: Any, modifier: Modifier = Modifier, draw: DrawScope.() -> Unit) {
    val density = LocalDensity.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    val name = Triple(key, size, density.density)
    val picture by produceState(pictures[name], name) {
        value = pictures[name]
        if (value != null || size.width <= 0 || size.height <= 0) return@produceState
        value = withContext(Dispatchers.Default) {
            runCatching {
                ImageBitmap(size.width, size.height).also { image ->
                    CanvasDrawScope().draw(density, LayoutDirection.Ltr, ArtCanvas(image), Size(size.width.toFloat(), size.height.toFloat()), draw)
                    image.prepareToDraw()
                }
            }.getOrNull()
        }?.also { if (pictures.size > 24) pictures.clear(); pictures[name] = it }
    }
    Canvas(modifier.fillMaxSize().onSizeChanged { size = it }) { picture?.let { drawImage(it) } }
}

/** The pixel scenes already built, so that coming back to Home costs nothing. */
internal object PixelStages {
    private val built = LinkedHashMap<Pair<ArcadeWorld, IntSize>, PixelStage>()

    fun peek(world: ArcadeWorld, size: IntSize): PixelStage? = built[world to size]

    suspend fun of(world: ArcadeWorld, size: IntSize): PixelStage? {
        if (size.width <= 0 || size.height <= 0) return null
        peek(world, size)?.let { return it }
        val stage = withContext(Dispatchers.Default) { pixelStage(world, Size(size.width.toFloat(), size.height.toFloat())).also { it.prepare() } }
        if (built.size >= 3) built.remove(built.keys.first())
        built[world to size] = stage
        return stage
    }
}
