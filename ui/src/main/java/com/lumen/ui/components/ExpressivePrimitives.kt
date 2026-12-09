package com.lumen.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import androidx.graphics.shapes.transformed
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class Motif { Flower, Clover, Sun, Fan, Pebble, Arch }

fun Modifier.expressiveControlLabel(label: String): Modifier = semantics(mergeDescendants = true) {
    contentDescription = label
}

/** One accessible action for a control whose graphics and text span multiple layers. */
fun Modifier.expressiveButtonSemantics(label: String, action: () -> Unit, enabled: Boolean = true): Modifier =
    clearAndSetSemantics {
        contentDescription = label
        role = Role.Button
        if (enabled) onClick(label = label) { action(); true } else disabled()
    }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun symmetricFlowerPolygon(): RoundedPolygon = RoundedPolygon.star(
    numVerticesPerRadius = 8,
    radius = 1f,
    innerRadius = 0.72f,
    rounding = CornerRounding(0.42f, 0.45f),
    innerRounding = CornerRounding(0.18f, 0.30f)
)

internal fun symmetricCloverPolygon(): RoundedPolygon = RoundedPolygon.star(
    numVerticesPerRadius = 4,
    radius = 1f,
    innerRadius = 0.68f,
    rounding = CornerRounding(0.58f, 0.42f),
    innerRounding = CornerRounding(0.24f, 0.30f)
).transformed(android.graphics.Matrix().apply { postRotate(45f) })

internal fun symmetricSunPolygon(): RoundedPolygon = RoundedPolygon.star(
    numVerticesPerRadius = 12,
    radius = 1f,
    innerRadius = 0.80f,
    rounding = CornerRounding(0.32f, 0.45f),
    innerRounding = CornerRounding(0.16f, 0.28f)
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun motifPolygon(motif: Motif): RoundedPolygon = when (motif) {
    Motif.Flower -> symmetricFlowerPolygon()
    Motif.Clover -> symmetricCloverPolygon()
    Motif.Sun -> symmetricSunPolygon()
    Motif.Fan -> MaterialShapes.Fan
    Motif.Pebble -> MaterialShapes.PuffyDiamond
    Motif.Arch -> MaterialShapes.Arch
}

/**
 * Fits a compose [Path] into [targetSize] using uniform aspect-preserving scaling
 * centered around `(targetSize.width / 2, targetSize.height / 2)` so symmetric petals
 * never stretch or tilt off-center.
 */
internal fun fitPathCentered(path: Path, targetSize: Size) {
    val bounds = path.getBounds()
    val bw = bounds.width
    val bh = bounds.height
    if (bw <= 0f || bh <= 0f) return
    val span = maxOf(bw, bh)
    val targetSpan = minOf(targetSize.width, targetSize.height)
    val scale = targetSpan / span
    path.translate(Offset(-bounds.center.x, -bounds.center.y))
    val matrix = Matrix().apply { scale(scale, scale) }
    path.transform(matrix)
    path.translate(Offset(targetSize.width / 2f, targetSize.height / 2f))
}

internal fun RoundedPolygon.toCenteredShape(): Shape = object : Shape {
    private val sourceAndroidPath = toPath()

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = android.graphics.Path(sourceAndroidPath).asComposePath()
        fitPathCentered(path, size)
        return Outline.Generic(path)
    }
}

private val cachedFlowerShape by lazy { symmetricFlowerPolygon().toCenteredShape() }
private val cachedCloverShape by lazy { symmetricCloverPolygon().toCenteredShape() }
private val cachedSunShape by lazy { symmetricSunPolygon().toCenteredShape() }
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val cachedFanShape by lazy { MaterialShapes.Fan.toCenteredShape() }
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val cachedPebbleShape by lazy { MaterialShapes.PuffyDiamond.toCenteredShape() }
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val cachedArchShape by lazy { MaterialShapes.Arch.toCenteredShape() }

@Composable
fun expressiveShape(motif: Motif): Shape = when (motif) {
    Motif.Flower -> cachedFlowerShape
    Motif.Clover -> cachedCloverShape
    Motif.Sun -> cachedSunShape
    Motif.Fan -> cachedFanShape
    Motif.Pebble -> cachedPebbleShape
    Motif.Arch -> cachedArchShape
}

@Composable
fun ExpressiveMotif(motif: Motif, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.clip(expressiveShape(motif)).background(color))
}

/** The pressed motif actually morphs into a circle; progress is read only while drawing. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MorphingExpressiveMotif(motif: Motif, color: Color, progress: () -> Float, modifier: Modifier = Modifier) {
    val morph = remember(motif) {
        Morph(motifPolygon(motif), MaterialShapes.Circle)
    }
    Box(modifier.drawWithCache {
        var cachedProgress = Float.NaN
        var cachedPath: Path? = null
        val scratchAndroidPath = android.graphics.Path()
        onDrawBehind {
            val current = progress().coerceIn(0f, 1f)
            if (current != cachedProgress) {
                morph.toPath(current, scratchAndroidPath)
                val path = android.graphics.Path(scratchAndroidPath).asComposePath()
                fitPathCentered(path, size)
                cachedPath = path
                cachedProgress = current
            }
            cachedPath?.let { drawPath(it, color) }
        }
    })
}

/** Labeled actions retain platform ripple, a 56dp target and a springy silhouette. */
@Composable
fun ExpressiveAction(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    container: Color = MaterialTheme.colorScheme.primary,
    content: Color = MaterialTheme.colorScheme.onPrimary,
    enabled: Boolean = true
) {
    val ink = com.lumen.ui.theme.readableForeground(container, content)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val round = animateFloatAsState(if (pressed) 18f else 32f,
        spring(dampingRatio = .6f, stiffness = 500f), label = "action_shape")
    Row(modifier.expressiveButtonSemantics(label, onClick, enabled).heightIn(min = 56.dp)
        .graphicsLayer { shape = RoundedCornerShape(round.value.dp); clip = true }
        .background(container.copy(alpha = if (enabled) 1f else .38f))
        .clickable(interactionSource = source, indication = androidx.compose.foundation.LocalIndication.current,
            enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, null, tint = ink, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.weight(1f, fill = false))
    }
}
