package com.lumen.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import com.lumen.ui.components.ThemeBrandLogos.drawBarcelonaCrest
import com.lumen.ui.components.ThemeBrandLogos.drawGtaViEmblem
import com.lumen.ui.screens.LocalStrings
import com.lumen.ui.screens.ThemePreset
import com.lumen.ui.theme.LocalExpressivePreset
import com.lumen.ui.theme.expressivePalette
import com.lumen.ui.theme.isBarcelonaVibeActive
import com.lumen.ui.theme.isGtaViVibeActive

/**
 * Exact Carbon geometric "C" vector polygon normalized to a [0..1] box (aspect 0.82697),
 * matching the launcher & splash mark in ThemeSettingsScreen / ic_launcher_foreground.xml.
 */
private val CARBON_C_MARK: List<Pair<Float, Float>> = listOf(
    0.21668f to 0.00000f,
    0.81683f to 0.00000f,
    1.00000f to 0.18411f,
    0.21668f to 0.18411f,
    0.21668f to 0.81219f,
    1.00000f to 0.81219f,
    0.81683f to 1.00000f,
    0.00000f to 1.00000f,
    0.00000f to 0.18411f
)
private const val CARBON_C_ASPECT = 0.82697f

private fun DrawScope.drawCarbonGeometricC(
    color: Color,
    centerOffset: Offset = center,
    markHeightPx: Float,
    scratchPath: Path = Path()
) {
    val markWidth = markHeightPx * CARBON_C_ASPECT
    val left = centerOffset.x - markWidth / 2f
    val top = centerOffset.y - markHeightPx / 2f
    scratchPath.rewind()
    CARBON_C_MARK.forEachIndexed { index, point ->
        val x = left + point.first * markWidth
        val y = top + point.second * markHeightPx
        if (index == 0) scratchPath.moveTo(x, y) else scratchPath.lineTo(x, y)
    }
    scratchPath.close()
    drawPath(path = scratchPath, color = color)
}

/**
 * Builds a mathematically dihedral-symmetric, smooth Hermite cubic flower rosette
 * centered at `(cx, cy)` with [petalCount] identical lobes (always choose multiples of 4
 * so top/bottom/left/right and diagonal axes stay mirror-symmetric at rest).
 */
private fun buildSymmetricFlowerPath(
    path: Path,
    petalCount: Int,
    outerRadiusPx: Float,
    petalDepth: Float,
    lobeRoundness: Float,
    rotationDeg: Float,
    cx: Float,
    cy: Float
): Path {
    path.rewind()
    val segments = petalCount * 4
    val norm = 1f + lobeRoundness
    val mean = outerRadiusPx * (1f - petalDepth) / norm
    val a1 = outerRadiusPx * petalDepth / norm
    val a2 = outerRadiusPx * lobeRoundness / norm
    val stepRad = (2.0 * PI / segments).toFloat()
    val handleScale = stepRad / 3f
    val rotRad = (rotationDeg * PI / 180.0).toFloat()
    val n = petalCount.toFloat()

    var prevX = 0f
    var prevY = 0f
    var prevDx = 0f
    var prevDy = 0f
    for (i in 0..segments) {
        val localTheta = i * stepRad
        val theta = rotRad + localTheta
        val c1 = cos(n * localTheta)
        val s1 = sin(n * localTheta)
        val c2 = cos(2f * n * localTheta)
        val s2 = sin(2f * n * localTheta)
        val r = mean + a1 * c1 + a2 * c2
        val dr = -n * a1 * s1 - 2f * n * a2 * s2
        val ct = cos(theta)
        val st = sin(theta)
        val x = cx + r * ct
        val y = cy + r * st
        val dx = dr * ct - r * st
        val dy = dr * st + r * ct
        if (i == 0) {
            path.moveTo(x, y)
        } else {
            path.cubicTo(
                prevX + handleScale * prevDx,
                prevY + handleScale * prevDy,
                x - handleScale * dx,
                y - handleScale * dy,
                x,
                y
            )
        }
        prevX = x
        prevY = y
        prevDx = dx
        prevDy = dy
    }
    path.close()
    return path
}

private fun nearestPetalResidualDeg(angleDeg: Float, petalCount: Int): Float {
    val period = 360f / petalCount.coerceAtLeast(1)
    val mod = ((angleDeg % period) + period) % period
    return if (mod > period / 2f) mod - period else mod
}

/**
 * Legacy ZedSecure-inspired "old" hero layout adapted to Carbon's visual identity:
 * Large sculptural Carbon expressive keycap centered inside clean concentric symmetric
 * 8-petal and 12-petal flower crowns (draw-phase animation, zero crooked odd-lobe morphing)
 * with a compact live status pill and no duration counter.
 */
@Composable
fun OldDashboardLayout(
    state: ConnectionState,
    @Suppress("UNUSED_PARAMETER") activeNodeLabel: String? = null,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    crestSize: Dp = 264.dp
) {
    val s = LocalStrings.current
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val art = expressivePalette()
    val preset = LocalExpressivePreset.current
    val isDarkSurface = scheme.background.luminance() < 0.5f
    val isBarcaVibe = isBarcelonaVibeActive(preset, scheme.primary, isDarkSurface)
    val isGtaViVibe = isGtaViVibeActive(preset, scheme.primary, isDarkSurface)
    val signature = com.lumen.ui.theme.SignatureThemes.vibeActive(preset, scheme.primary, isDarkSurface)
    // A real logo image (Barcelona, GTA VI) stands on its own: no keycap plate behind it.
    val themePhoto = themeLogoPainter(preset, isBarcaVibe, isGtaViVibe)
    val photoMode = themePhoto != null

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val morphTarget = when {
        pressed -> 0.52f
        state == ConnectionState.Connecting -> 0.44f
        state == ConnectionState.Connected -> 0.24f
        else -> 0.0f
    }
    val morphProgressState = animateFloatAsState(
        targetValue = morphTarget,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 260f),
        label = "old_hero_morph"
    )
    val outerMorphProgressState = animateFloatAsState(
        targetValue = when {
            pressed -> 0.42f
            state == ConnectionState.Connecting -> 0.34f
            state == ConnectionState.Connected -> 0.14f
            else -> 0.0f
        },
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 220f),
        label = "old_outer_morph"
    )

    val activeMotion = state == ConnectionState.Connected || state == ConnectionState.Connecting
    val settleFactorState = animateFloatAsState(
        targetValue = if (activeMotion) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 240f),
        label = "old_hero_petal_settle"
    )
    val outerAngleState = rememberForegroundAngle(enabled = activeMotion) {
        when (state) {
            ConnectionState.Connecting -> 360f / 8.5f
            ConnectionState.Connected -> 360f / 26f
            else -> 0f
        }
    }
    val innerAngleState = rememberForegroundAngle(enabled = activeMotion) {
        when (state) {
            ConnectionState.Connecting -> -360f / 5.2f
            ConnectionState.Connected -> -360f / 16f
            else -> 0f
        }
    }
    val ambientTransition = if (activeMotion) rememberInfiniteTransition(label = "old_hero_ambient") else null
    val breatheScaleState = ambientTransition?.animateFloat(
        initialValue = 0.975f,
        targetValue = 1.028f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "old_hero_breathe"
    )
    val glowPulseState = ambientTransition?.animateFloat(
        initialValue = 0.80f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "old_hero_pulse"
    )

    var pulseTrigger by remember { mutableIntStateOf(0) }
    var tapPunch by remember { mutableIntStateOf(0) }
    var handledPunch by remember { mutableIntStateOf(0) }
    var lastStateForRipple by remember { mutableStateOf(state) }
    val rippleProgress = remember { Animatable(1f) }
    val sinkProgress = remember { Animatable(0f) }

    LaunchedEffect(pressed, tapPunch) {
        if (pressed) {
            sinkProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 85, easing = FastOutSlowInEasing)
            )
        } else {
            if (handledPunch != tapPunch) {
                handledPunch = tapPunch
                if (sinkProgress.value < 0.85f) {
                    sinkProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 70, easing = LinearOutSlowInEasing)
                    )
                }
            }
            sinkProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.56f, stiffness = 480f)
            )
        }
    }

    var lastRippleMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(pulseTrigger, state) {
        val stateChanged = state != lastStateForRipple
        lastStateForRipple = state
        if (pulseTrigger == 0 && !stateChanged) return@LaunchedEffect
        val now = android.os.SystemClock.uptimeMillis()
        if (stateChanged && now - lastRippleMs < 240L) return@LaunchedEffect
        lastRippleMs = now
        rippleProgress.snapTo(0f)
        rippleProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing)
        )
    }

    val haloColorState = animateColorAsState(
        targetValue = when {
            isGtaViVibe && state == ConnectionState.Connected -> Color(0xFFFFE059)
            isGtaViVibe && state == ConnectionState.Connecting -> Color(0xFF00E5FF)
            isGtaViVibe && state == ConnectionState.Disconnected -> Color(0xFFFF4D94)
            isBarcaVibe && state == ConnectionState.Connected -> Color(0xFFEDBB00)
            isBarcaVibe && state == ConnectionState.Connecting -> Color(0xFFDB1D53)
            isBarcaVibe && state == ConnectionState.Disconnected -> Color(0xFFEDBB00)
            else -> when (state) {
                ConnectionState.Connected -> art.lime
                ConnectionState.Connecting -> scheme.tertiary
                ConnectionState.Error -> scheme.error
                ConnectionState.Disconnected -> scheme.primary
            }
        },
        animationSpec = tween(380),
        label = "old_halo_color"
    )
    val petalTintColorState = animateColorAsState(
        targetValue = when {
            isGtaViVibe && state == ConnectionState.Connected -> Color(0xFFFF4D94)
            isGtaViVibe && state == ConnectionState.Disconnected -> Color(0xFF6B1E9C)
            isBarcaVibe && state == ConnectionState.Connected -> Color(0xFFA50044)
            isBarcaVibe && state == ConnectionState.Disconnected -> Color(0xFF004D98)
            else -> when (state) {
                ConnectionState.Connected -> art.lime
                ConnectionState.Connecting -> scheme.tertiaryContainer
                ConnectionState.Error -> scheme.error
                ConnectionState.Disconnected -> art.lavender
            }
        },
        animationSpec = tween(380),
        label = "old_petal_color"
    )
    val frameBgColorState = animateColorAsState(
        targetValue = when {
            isGtaViVibe && state == ConnectionState.Connected -> Color(0xFF280C38)
            isGtaViVibe && state == ConnectionState.Connecting -> Color(0xFF1E0B30)
            isGtaViVibe && state == ConnectionState.Disconnected -> Color(0xFF170826)
            isBarcaVibe && state == ConnectionState.Connected -> Color(0xFF003D7A)
            isBarcaVibe && state == ConnectionState.Connecting -> Color(0xFF1A0D28)
            isBarcaVibe && state == ConnectionState.Disconnected -> Color(0xFF0C1D47)
            else -> when (state) {
                ConnectionState.Connected -> art.lime
                ConnectionState.Connecting -> scheme.tertiaryContainer
                ConnectionState.Error -> scheme.errorContainer
                ConnectionState.Disconnected -> art.stage
            }
        },
        animationSpec = tween(380),
        label = "old_frame_bg"
    )
    val frameBgEndColorState = animateColorAsState(
        targetValue = when {
            isGtaViVibe && state == ConnectionState.Connected -> Color(0xFF5A124A)
            isGtaViVibe && state == ConnectionState.Connecting -> Color(0xFF0E296B)
            isGtaViVibe && state == ConnectionState.Disconnected -> Color(0xFF341046)
            isBarcaVibe && state == ConnectionState.Connected -> Color(0xFF8C0038)
            isBarcaVibe && state == ConnectionState.Connecting -> Color(0xFF540A24)
            isBarcaVibe && state == ConnectionState.Disconnected -> Color(0xFF4F0924)
            else -> when (state) {
                ConnectionState.Connected -> art.lime.copy(alpha = 0.90f)
                ConnectionState.Connecting -> scheme.tertiaryContainer.copy(alpha = 0.90f)
                ConnectionState.Error -> scheme.errorContainer.copy(alpha = 0.90f)
                ConnectionState.Disconnected -> art.stage.copy(alpha = 0.90f)
            }
        },
        animationSpec = tween(380),
        label = "old_frame_bg_end"
    )
    val frameBorderColorState = animateColorAsState(
        targetValue = when {
            isGtaViVibe && state == ConnectionState.Connected -> Color(0xFFFFE059).copy(alpha = 0.80f)
            isGtaViVibe && state == ConnectionState.Disconnected -> Color(0xFFFF4D94).copy(alpha = 0.68f)
            isBarcaVibe && state == ConnectionState.Connected -> Color(0xFFEDBB00).copy(alpha = 0.85f)
            isBarcaVibe && state == ConnectionState.Disconnected -> Color(0xFFEDBB00).copy(alpha = 0.58f)
            else -> when (state) {
                ConnectionState.Connected -> art.onLime.copy(alpha = 0.28f)
                ConnectionState.Connecting -> scheme.tertiary.copy(alpha = 0.72f)
                ConnectionState.Error -> scheme.error.copy(alpha = 0.80f)
                ConnectionState.Disconnected -> scheme.primary.copy(alpha = 0.54f)
            }
        },
        animationSpec = tween(300),
        label = "old_frame_border"
    )
    val onCoreColorState = animateColorAsState(
        targetValue = when {
            isGtaViVibe && state == ConnectionState.Connected -> Color(0xFFFFE059)
            isGtaViVibe && state == ConnectionState.Connecting -> Color(0xFFFF4D94)
            isGtaViVibe && state == ConnectionState.Disconnected -> Color(0xFFFFEEF7)
            isBarcaVibe && state == ConnectionState.Connected -> Color(0xFFEDBB00)
            isBarcaVibe && state == ConnectionState.Connecting -> Color(0xFFEDBB00)
            isBarcaVibe && state == ConnectionState.Disconnected -> Color(0xFFF5F8FF)
            else -> when (state) {
                ConnectionState.Connected -> art.onLime
                ConnectionState.Connecting -> scheme.onTertiaryContainer
                ConnectionState.Error -> scheme.onErrorContainer
                ConnectionState.Disconnected -> art.onStage
            }
        },
        animationSpec = tween(300),
        label = "old_on_core"
    )

    val outerFlowerPath = remember { Path() }
    val innerFlowerPath = remember { Path() }

    val stateRestScaleState = animateFloatAsState(
        targetValue = if (state == ConnectionState.Connected) 1.02f else 1f,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = 360f),
        label = "old_core_rest_scale"
    )
    val currentState by rememberUpdatedState(state)
    val actionLabel = when (state) {
        ConnectionState.Connected -> s.centerDisconnect
        ConnectionState.Connecting -> s.cancel
        else -> s.centerConnect
    }
    val statusLabel = when (state) {
        ConnectionState.Connected -> s.centerConnected
        ConnectionState.Connecting -> s.centerConnecting
        ConnectionState.Error -> s.centerError
        ConnectionState.Disconnected -> s.centerConnect
    }
    val onHeroClick = {
        tapPunch += 1
        pulseTrigger += 1
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onToggle()
    }

    val verticalPad = if (crestSize < 220.dp) 4.dp else 6.dp
    // Prominent tactile center keycap: ~55% of crest diameter instead of a cramped inner square.
    val plateSize = (crestSize * 0.55f).coerceIn(112.dp, 164.dp)
    val plateScaleRatio = (plateSize / 150.dp).coerceIn(0.75f, 1.1f)
    val spinnerSize = (plateSize * 0.66f).coerceIn(68.dp, 108.dp)
    val connectingMarkSize = (plateSize * 0.34f).coerceIn(36.dp, 56.dp)
    val mainMarkSize = (plateSize * 0.48f).coerceIn(52.dp, 80.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = verticalPad),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .tourTarget(CarbonTourTargets.CONNECT_BUTTON)
                .expressiveButtonSemantics(actionLabel, onHeroClick)
                .size(crestSize)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onHeroClick
                ),
            contentAlignment = Alignment.Center
        ) {
            // Draw-phase layered halo: soft radial aura + outer Flower + snug Cookie9Sided crown + keycap glow.
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val breathe = breatheScaleState?.value ?: 1f
                        val combinedScale = (1f + 0.042f * sinkProgress.value) * breathe
                        scaleX = combinedScale
                        scaleY = combinedScale
                    }
            ) {
                val r = size.minDimension / 2f
                val sink = sinkProgress.value
                val haloColor = haloColorState.value
                val petalTintColor = petalTintColorState.value
                val glowPulse = glowPulseState?.value ?: 0.88f
                val curState = currentState

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            haloColor.copy(
                                alpha = (if (curState == ConnectionState.Disconnected) 0.16f else 0.30f) * glowPulse
                            ),
                            petalTintColor.copy(alpha = 0.08f * glowPulse),
                            haloColor.copy(alpha = 0f)
                        ),
                        // Fade out exactly at the circle's edge, or a hard rim shows when the
                        // glow brightens on connect.
                        radius = r
                    ),
                    radius = r
                )

                // No ripple ring on tap: it read as a stray circle behind the logo.

                // Layer 1: sleek, sculptural 6-petal outer halo (fewer, wider architectural waves)
                val outerBlend = outerMorphProgressState.value.coerceIn(0f, 1f)
                val settle = settleFactorState.value.coerceIn(0f, 1f)
                val outerPath = buildSymmetricFlowerPath(
                    path = outerFlowerPath,
                    petalCount = 12,
                    outerRadiusPx = (size.minDimension * 0.96f) / 2f,
                    petalDepth = 0.085f + 0.02f * outerBlend,
                    lobeRoundness = 0.008f - 0.003f * outerBlend,
                    rotationDeg = 15f + nearestPetalResidualDeg(outerAngleState.value, 12) * settle,
                    cx = center.x,
                    cy = center.y
                )
                drawPath(
                    path = outerPath,
                    color = petalTintColor.copy(
                        alpha = when (curState) {
                            ConnectionState.Connected -> 0.40f + 0.08f * sink
                            ConnectionState.Disconnected -> 0.34f + 0.08f * sink
                            else -> 0.42f + 0.08f * sink
                        }
                    )
                )
                drawPath(
                    path = outerPath,
                    color = haloColor.copy(
                        alpha = when (curState) {
                            ConnectionState.Disconnected -> 0.24f + 0.14f * sink
                            else -> 0.36f + 0.12f * sink
                        }
                    ),
                    style = Stroke(width = 1.25.dp.toPx())
                )

                // Layer 2: refined 4-lobe corner-cradling inner cushion hugging the center keycap
                val innerBlend = morphProgressState.value.coerceIn(0f, 1f)
                val crestPath = buildSymmetricFlowerPath(
                    path = innerFlowerPath,
                    petalCount = 10,
                    outerRadiusPx = (size.minDimension * 0.84f) / 2f,
                    petalDepth = 0.08f + 0.02f * innerBlend,
                    lobeRoundness = 0.006f - 0.002f * innerBlend,
                    rotationDeg = nearestPetalResidualDeg(innerAngleState.value, 10) * settle,
                    cx = center.x,
                    cy = center.y
                )
                drawPath(
                    path = crestPath,
                    brush = Brush.radialGradient(
                        colors = listOf(
                            haloColor.copy(
                                alpha = when (curState) {
                                    ConnectionState.Connected -> 0.55f + 0.10f * sink
                                    ConnectionState.Disconnected -> 0.42f + 0.12f * sink
                                    else -> 0.50f + 0.12f * sink
                                }
                            ),
                            petalTintColor.copy(alpha = 0.38f + 0.07f * sink)
                        ),
                        center = center,
                        radius = size.minDimension * 0.41f
                    )
                )
                drawPath(
                    path = crestPath,
                    color = haloColor.copy(
                        alpha = when (curState) {
                            ConnectionState.Disconnected -> 0.70f + 0.20f * sink
                            else -> 0.95f
                        }
                    ),
                    style = Stroke(width = 2.4.dp.toPx())
                )

                if (photoMode) {
                    // A soft dark pool behind the logo so its colours read over the crowns.
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0f)),
                            center = center,
                            radius = r * 0.62f
                        ),
                        radius = r * 0.62f
                    )
                    return@Canvas
                }
                // Soft feathered separation rim shaped to the plate itself (replaces the mismatched 128dp box)
                val platePx = plateSize.toPx()
                val shadowPadPx = 5.dp.toPx() * (1f - 0.35f * sink)
                val shadowSize = platePx + shadowPadPx * 2f
                val shadowCorner = (platePx * 0.31f + shadowPadPx)
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.28f + 0.14f * sink),
                    topLeft = Offset((size.width - shadowSize) / 2f, (size.height - shadowSize) / 2f + 2.dp.toPx()),
                    size = Size(shadowSize, shadowSize),
                    cornerRadius = CornerRadius(shadowCorner, shadowCorner)
                )
            }

            // Large sculptural Carbon keycap plate with beveled highlight & theme emblem
            Box(
                modifier = Modifier
                    .size(if (photoMode) crestSize * 0.54f else plateSize)
                    .graphicsLayer {
                        val sink = sinkProgress.value
                        val combined = stateRestScaleState.value * (1f - 0.09f * sink)
                        scaleX = combined
                        scaleY = combined
                        translationY = 2.5.dp.toPx() * sink
                    },
                contentAlignment = Alignment.Center
            ) {
                val plateClipPath = remember { Path() }
                val facetPath = remember { Path() }
                if (!photoMode) Canvas(modifier = Modifier.matchParentSize()) {
                    val sink = sinkProgress.value
                    val frameBgColor = frameBgColorState.value
                    val frameBgEndColor = frameBgEndColorState.value
                    val frameBorderColor = frameBorderColorState.value
                    val onCoreColor = onCoreColorState.value
                    val cornerPx = (size.minDimension * (0.305f + 0.035f * sink))
                    val corner = CornerRadius(cornerPx, cornerPx)

                    plateClipPath.rewind()
                    plateClipPath.addRoundRect(RoundRect(0f, 0f, size.width, size.height, corner))

                    clipPath(plateClipPath) {
                        drawRect(
                            brush = if (isGtaViVibe || isBarcaVibe) {
                                Brush.linearGradient(
                                    colors = listOf(frameBgColor, frameBgEndColor),
                                    start = Offset.Zero,
                                    end = Offset(size.width, size.height)
                                )
                            } else {
                                Brush.verticalGradient(
                                    colors = listOf(frameBgColor, frameBgEndColor)
                                )
                            }
                        )

                        if (sink > 0.01f) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.26f * sink),
                                        Color.Black.copy(alpha = 0.06f * sink)
                                    )
                                )
                            )
                        } else {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        onCoreColor.copy(alpha = 0.12f),
                                        Color.Transparent
                                    )
                                ),
                                size = Size(size.width, size.height * 0.42f)
                            )
                        }

                        facetPath.rewind()
                        facetPath.moveTo(size.width * 0.74f, 0f)
                        facetPath.lineTo(size.width, 0f)
                        facetPath.lineTo(size.width, size.height)
                        facetPath.lineTo(size.width * 0.30f, size.height)
                        facetPath.close()
                        drawPath(
                            path = facetPath,
                            color = onCoreColor.copy(alpha = 0.065f + 0.035f * sink)
                        )
                    }

                    val strokePx = (1.75f * plateScaleRatio).coerceIn(1.5f, 2.2f).dp.toPx()
                    drawRoundRect(
                        color = frameBorderColor,
                        topLeft = Offset(strokePx / 2f, strokePx / 2f),
                        size = Size(size.width - strokePx, size.height - strokePx),
                        cornerRadius = CornerRadius(
                            (cornerPx - strokePx / 2f).coerceAtLeast(0f),
                            (cornerPx - strokePx / 2f).coerceAtLeast(0f)
                        ),
                        style = Stroke(width = strokePx)
                    )
                }

                val markPath = remember { Path() }
                val onCore = onCoreColorState.value
                val hasThemeArt = isBarcaVibe || isGtaViVibe || signature != null
                // The mark alone, centred and large; the button's state reads from its colour.
                val themeEmblemSize = (plateSize * 0.66f).coerceIn(72.dp, 112.dp)
                val markSize = when {
                    photoMode -> crestSize * 0.54f
                    hasThemeArt -> themeEmblemSize
                    else -> (plateSize * 0.60f).coerceIn(64.dp, 100.dp)
                }
                Box(contentAlignment = Alignment.Center) {
                    Box(Modifier.size(markSize), contentAlignment = Alignment.Center) {
                        val dim = if (state == ConnectionState.Connecting) 0.45f else 1f
                        val photo = themePhoto
                        if (photo != null) {
                            androidx.compose.foundation.Image(photo, null,
                                Modifier.matchParentSize().graphicsLayer { alpha = dim },
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                        } else {
                            Canvas(modifier = Modifier.matchParentSize()) {
                                when {
                                    isBarcaVibe -> drawBarcelonaCrest(size.minDimension, alpha = dim)
                                    isGtaViVibe -> drawGtaViEmblem(size.minDimension, alpha = dim)
                                    signature != null -> signature.emblem(this, size.minDimension)
                                    else -> drawCarbonGeometricC(
                                        color = onCore.copy(alpha = if (dim < 1f) 0.40f else 1f),
                                        markHeightPx = size.height * 0.88f,
                                        scratchPath = markPath
                                    )
                                }
                            }
                        }
                        // Connecting shows through the dimmed mark, the spinning crowns and the
                        // status pill; no spinner ring over the logo.
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        HeroStatusPill(statusLabel, haloColorState.value, state)
    }
}

/** One quiet line under the hero that names the state; its dot carries the state colour. */
@Composable
private fun HeroStatusPill(label: String, accent: Color, state: ConnectionState) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.13f))
            .border(1.dp, accent.copy(alpha = 0.28f), CircleShape)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (state == ConnectionState.Disconnected) onSurface.copy(alpha = 0.45f) else accent)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = onSurface.copy(alpha = 0.88f),
            maxLines = 1
        )
    }
}
