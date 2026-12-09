package com.lumen.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.ui.screens.LocalStrings
import com.lumen.ui.theme.expressivePalette
import kotlin.math.roundToInt

object CarbonTourTargets {
    const val CONNECT_BUTTON = "carbon_tour_connect_button"
    const val SERVER_CARD = "carbon_tour_server_card"
    const val PING_TILE = "carbon_tour_ping_tile"
    const val PING_BADGE = PING_TILE
    const val NAV_SERVERS = "carbon_tour_nav_servers"
    const val FOXY_CARD = "carbon_tour_foxy_card"
    const val FOXY_BANNER = FOXY_CARD
    const val NETWORK_CARD = "carbon_tour_network_card"
    const val APPEARANCE_CARD = "carbon_tour_appearance_card"
    const val NAV_NETWORK = "carbon_tour_nav_network"
    const val NAV_SETTINGS = "carbon_tour_nav_settings"
    const val SETTINGS_REPLAY_TOUR = "carbon_tour_replay"

    fun navTabKey(routeId: String): String = when (routeId) {
        "servers" -> NAV_SERVERS
        "routing", "network" -> NAV_NETWORK
        "settings" -> NAV_SETTINGS
        else -> "carbon_tour_nav_$routeId"
    }
}

data class CarbonTourStep(
    val id: String,
    val targetKey: String,
    val route: String,
    val title: String,
    val description: String,
    val cornerRadius: Dp = 20.dp
)

@Stable
class CarbonTourCoordinator {
    val targetBounds = mutableStateMapOf<String, Rect>()
    private val boundOwners = mutableMapOf<String, Any>()
    var isVisible by mutableStateOf(false)
        private set
    var currentIndex by mutableIntStateOf(0)
        private set
    var steps by mutableStateOf<List<CarbonTourStep>>(emptyList())
        private set

    fun registerBound(key: String, rect: Rect, owner: Any = Unit) {
        if (!rect.isEmpty && rect.width > 0f && rect.height > 0f) {
            boundOwners[key] = owner
            targetBounds[key] = rect
        }
    }

    fun unregisterBound(key: String, owner: Any? = null) {
        if (owner == null || boundOwners[key] === owner) {
            boundOwners.remove(key)
            targetBounds.remove(key)
        }
    }

    fun start(newSteps: List<CarbonTourStep>) {
        if (newSteps.isEmpty()) return
        steps = newSteps
        currentIndex = 0
        isVisible = true
    }

    fun previous() {
        if (currentIndex > 0) {
            currentIndex -= 1
        }
    }

    fun jumpTo(index: Int) {
        if (index in steps.indices) {
            currentIndex = index
        }
    }

    fun next(onFinish: () -> Unit) {
        if (currentIndex + 1 < steps.size) {
            currentIndex += 1
        } else {
            dismiss(onFinish)
        }
    }

    fun dismiss(onFinish: () -> Unit) {
        isVisible = false
        currentIndex = 0
        onFinish()
    }
}

val LocalCarbonTourCoordinator = compositionLocalOf<CarbonTourCoordinator?> { null }

fun Modifier.tourTarget(
    key: String,
    enabled: Boolean = true
): Modifier = composed {
    val coordinator = LocalCarbonTourCoordinator.current
    val ownerToken = remember { Any() }
    DisposableEffect(coordinator, key, enabled) {
        if (!enabled) coordinator?.unregisterBound(key, ownerToken)
        onDispose { coordinator?.unregisterBound(key, ownerToken) }
    }
    if (coordinator == null || !enabled) {
        this
    } else {
        onGloballyPositioned { coords ->
            if (coords.isAttached) {
                coordinator.registerBound(key, coords.boundsInWindow(), ownerToken)
            }
        }
    }
}

@Composable
fun buildDefaultCarbonTourSteps(@Suppress("UNUSED_PARAMETER") foxySignedIn: Boolean = false): List<CarbonTourStep> {
    val s = LocalStrings.current
    return remember(s) {
        listOf(
            CarbonTourStep(
                id = "connect",
                targetKey = CarbonTourTargets.CONNECT_BUTTON,
                route = "dashboard",
                title = s.tourConnectTitle,
                description = s.tourConnectDesc,
                cornerRadius = 42.dp
            ),
            CarbonTourStep(
                id = "server",
                targetKey = CarbonTourTargets.SERVER_CARD,
                route = "dashboard",
                title = s.tourServerTitle,
                description = s.tourServerDesc,
                cornerRadius = 24.dp
            ),
            CarbonTourStep(
                id = "nav_servers",
                targetKey = CarbonTourTargets.NAV_SERVERS,
                route = "dashboard",
                title = s.tourNavServersTitle,
                description = s.tourNavServersDesc,
                cornerRadius = 24.dp
            ),
            CarbonTourStep(
                id = "ping",
                targetKey = CarbonTourTargets.PING_TILE,
                route = "servers",
                title = s.tourPingTitle,
                description = s.tourPingDesc,
                cornerRadius = 22.dp
            ),
            CarbonTourStep(
                id = "nav_network",
                targetKey = CarbonTourTargets.NETWORK_CARD,
                route = "network",
                title = s.tourNavNetworkTitle,
                description = s.tourNavNetworkDesc,
                cornerRadius = 28.dp
            ),
            CarbonTourStep(
                id = "nav_settings",
                targetKey = CarbonTourTargets.APPEARANCE_CARD,
                route = "settings",
                title = s.tourNavSettingsTitle,
                description = s.tourNavSettingsDesc,
                cornerRadius = 26.dp
            )
        )
    }
}

private fun stepIconFor(stepId: String): ImageVector = when (stepId) {
    "connect" -> Icons.Default.PowerSettingsNew
    "server" -> Icons.Default.Dns
    "ping" -> Icons.Default.Speed
    "nav_servers" -> Icons.Default.Public
    "foxy" -> Icons.Default.Shield
    "nav_network" -> Icons.Default.AltRoute
    "nav_settings" -> Icons.Default.Palette
    else -> Icons.Default.Explore
}

@Composable
fun CarbonTourOverlay(
    coordinator: CarbonTourCoordinator,
    currentRoute: String,
    onNavigateToRoute: (String) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val haptic = LocalHapticFeedback.current
    val art = expressivePalette()
    val scheme = MaterialTheme.colorScheme
    val currentStep = coordinator.steps.getOrNull(coordinator.currentIndex)

    androidx.activity.compose.BackHandler(enabled = coordinator.isVisible) {
        if (coordinator.currentIndex > 0) {
            coordinator.previous()
        } else {
            coordinator.dismiss(onFinished)
        }
    }

    LaunchedEffect(coordinator.isVisible, coordinator.currentIndex, currentStep?.route) {
        if (coordinator.isVisible && currentStep != null && currentStep.route != currentRoute) {
            onNavigateToRoute(currentStep.route)
        }
    }

    AnimatedVisibility(
        visible = coordinator.isVisible && currentStep != null,
        enter = fadeIn(tween(260)),
        exit = fadeOut(tween(200)),
        modifier = modifier
    ) {
        val step = currentStep ?: return@AnimatedVisibility
        val density = LocalDensity.current
        val padPx = with(density) { 8.dp.toPx() }
        val cornerPx = with(density) { step.cornerRadius.toPx() }
        var overlayWindowOffset by remember { mutableStateOf(Offset.Zero) }
        val routeReady = currentRoute == step.route
        val windowRect = if (routeReady) coordinator.targetBounds[step.targetKey] else null

        val pulseTransition = rememberInfiniteTransition(label = "tour_pulse")
        val pulse by pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1350, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_ring"
        )

        val accentColor = art.lime
        var cardHeightPx by remember { mutableIntStateOf(with(density) { 236.dp.roundToPx() }) }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        overlayWindowOffset = coords.positionInWindow()
                    }
                }
                .pointerInput(step.id) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            val maxW = with(density) { maxWidth.toPx() }
            val maxH = with(density) { maxHeight.toPx() }

            val targetRect = windowRect?.let {
                val localLeft = it.left - overlayWindowOffset.x
                val localTop = it.top - overlayWindowOffset.y
                val localRight = it.right - overlayWindowOffset.x
                val localBottom = it.bottom - overlayWindowOffset.y
                // Reject off-screen bounds so a scrolled/hidden target never produces a bogus cutout
                if (localBottom <= 16f || localTop >= maxH - 16f || localRight <= 16f || localLeft >= maxW - 16f) {
                    null
                } else {
                    Rect(
                        left = (localLeft - padPx).coerceAtLeast(8f),
                        top = (localTop - padPx).coerceAtLeast(8f),
                        right = (localRight + padPx).coerceAtMost(maxW - 8f),
                        bottom = (localBottom + padPx).coerceAtMost(maxH - 8f)
                    )
                }
            }

            var lastValidRect by remember { mutableStateOf<Rect?>(null) }
            SideEffect {
                if (targetRect != null) {
                    lastValidRect = targetRect
                }
            }
            val seedRect = targetRect ?: lastValidRect

            val animLeft by animateFloatAsState(
                targetValue = seedRect?.left ?: (maxW * 0.2f),
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
                label = "tour_l"
            )
            val animTop by animateFloatAsState(
                targetValue = seedRect?.top ?: (maxH * 0.38f),
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
                label = "tour_t"
            )
            val animRight by animateFloatAsState(
                targetValue = seedRect?.right ?: (maxW * 0.8f),
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
                label = "tour_r"
            )
            val animBottom by animateFloatAsState(
                targetValue = seedRect?.bottom ?: (maxH * 0.52f),
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
                label = "tour_b"
            )

            val activeRect = if (targetRect != null) {
                Rect(
                    animLeft,
                    animTop,
                    animRight.coerceAtLeast(animLeft + 32f),
                    animBottom.coerceAtLeast(animTop + 32f)
                )
            } else {
                null
            }

            val spaceAbove = activeRect?.top ?: 0f
            val spaceBelow = maxH - (activeRect?.bottom ?: maxH)
            val placeCardAbove = activeRect != null && spaceAbove > spaceBelow

            val gapPx = with(density) { 20.dp.toPx() }
            val topInsetPx = androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(density).toFloat()
            val bottomInsetPx = androidx.compose.foundation.layout.WindowInsets.navigationBars.getBottom(density).toFloat()
            val safeTopMargin = topInsetPx + with(density) { 16.dp.toPx() }
            val safeBottomMargin = bottomInsetPx + with(density) { 16.dp.toPx() }

            val targetCardY = if (activeRect != null) {
                if (placeCardAbove) {
                    (activeRect.top - cardHeightPx - gapPx)
                        .coerceIn(safeTopMargin, (maxH - cardHeightPx - safeBottomMargin).coerceAtLeast(safeTopMargin))
                } else {
                    (activeRect.bottom + gapPx)
                        .coerceIn(safeTopMargin, (maxH - cardHeightPx - safeBottomMargin).coerceAtLeast(safeTopMargin))
                }
            } else {
                ((maxH - cardHeightPx) / 2f).coerceAtLeast(safeTopMargin)
            }

            val animatedCardY by animateFloatAsState(
                targetValue = targetCardY,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f),
                label = "tour_card_y"
            )

            // Spotlight Scrim + Soft Carbon Halo + Connector Stem
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            ) {
                drawRect(Color.Black.copy(alpha = 0.74f))

                if (activeRect != null) {
                    // 1. Soft outer breathing halo
                    val auraExpand = (4.dp.toPx() + 6.dp.toPx() * pulse)
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.20f * (1f - pulse * 0.35f)),
                        topLeft = Offset(activeRect.left - auraExpand, activeRect.top - auraExpand),
                        size = Size(activeRect.width + auraExpand * 2f, activeRect.height + auraExpand * 2f),
                        cornerRadius = CornerRadius(cornerPx + auraExpand, cornerPx + auraExpand),
                        style = Stroke(width = 2.5.dp.toPx())
                    )

                    // 2. Cutout clear window
                    drawRoundRect(
                        color = Color.Transparent,
                        topLeft = activeRect.topLeft,
                        size = Size(activeRect.width, activeRect.height),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        blendMode = BlendMode.Clear
                    )

                    // 3. Clean Carbon accent highlight frame
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.78f + 0.22f * pulse),
                        topLeft = Offset(activeRect.left - 1.5f, activeRect.top - 1.5f),
                        size = Size(activeRect.width + 3f, activeRect.height + 3f),
                        cornerRadius = CornerRadius(cornerPx + 2f, cornerPx + 2f),
                        style = Stroke(width = 2.dp.toPx())
                    )

                    // 4. Connector stem between spotlight and card
                    val anchorX = activeRect.center.x.coerceIn(64.dp.toPx(), size.width - 64.dp.toPx())
                    val targetEdgeY = if (placeCardAbove) activeRect.top - 4.dp.toPx() else activeRect.bottom + 4.dp.toPx()
                    val cardEdgeY = if (placeCardAbove) animatedCardY + cardHeightPx else animatedCardY
                    if ((placeCardAbove && cardEdgeY < targetEdgeY - 6f) ||
                        (!placeCardAbove && cardEdgeY > targetEdgeY + 6f)
                    ) {
                        drawLine(
                            color = accentColor.copy(alpha = 0.65f),
                            start = Offset(anchorX, cardEdgeY),
                            end = Offset(anchorX, targetEdgeY),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                        drawCircle(
                            color = accentColor.copy(alpha = 0.28f),
                            radius = 6.dp.toPx(),
                            center = Offset(anchorX, targetEdgeY)
                        )
                        drawCircle(
                            color = accentColor,
                            radius = 3.5.dp.toPx(),
                            center = Offset(anchorX, targetEdgeY)
                        )
                    }
                }
            }

            // Interactive Carbon M3 Expressive Tour Card
            val totalSteps = coordinator.steps.size.coerceAtLeast(1)
            val currentIdx = coordinator.currentIndex.coerceIn(0, totalSteps - 1)
            val isLast = currentIdx + 1 >= totalSteps
            val stepBadgeText = com.lumen.ui.screens.InterfaceText.TOUR_STEP
                .inLanguage(s.localeCode)
                .format(currentIdx + 1, totalSteps)
            val tourCardShape = RoundedCornerShape(
                topStart = 32.dp,
                topEnd = 32.dp,
                bottomEnd = 12.dp,
                bottomStart = 32.dp
            )

            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, animatedCardY.roundToInt()) }
                    .widthIn(max = 430.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .onSizeChanged { size ->
                        if (size.height > 0) cardHeightPx = size.height
                    },
                shape = tourCardShape,
                color = art.stage,
                contentColor = art.onStage,
                tonalElevation = 4.dp,
                shadowElevation = 10.dp
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    ExpressiveMotif(
                        motif = Motif.Flower,
                        color = art.onStage.copy(alpha = 0.06f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(96.dp)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp)
                    ) {
                        // Header: Organic Motif Icon + Step Counter Pill + Skip Pill
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(expressiveShape(Motif.Clover))
                                        .background(accentColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = stepIconFor(step.id),
                                        contentDescription = null,
                                        tint = art.onLime,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(art.lavender)
                                        .padding(horizontal = 11.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = stepBadgeText,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = art.onLavender
                                    )
                                }
                            }

                            // Dismiss / Skip pill
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .background(art.onStage.copy(alpha = 0.12f))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        coordinator.dismiss(onFinished)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = s.tourSkip,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = art.onStage.copy(alpha = 0.88f)
                                )
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = s.tourSkip,
                                    tint = art.onStage.copy(alpha = 0.88f),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // Animated Title & Description (mirrored slide axis in RTL layouts)
                        val rtlSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
                        AnimatedContent(
                            targetState = step,
                            transitionSpec = {
                                (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { rtlSign * (it / 6) })
                                    .togetherWith(fadeOut(tween(150)) + slideOutHorizontally(tween(150)) { -rtlSign * (it / 6) })
                            },
                            label = "tour_step_text"
                        ) { targetStep ->
                            Column {
                                Text(
                                    text = targetStep.title,
                                    fontSize = 19.sp,
                                    lineHeight = 25.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = art.onStage
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = targetStep.description,
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp,
                                    color = art.onStage.copy(alpha = 0.82f)
                                )
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        // Footer: Interactive Step Dots + Back / Next Pills (responsive wrap for narrow screens)
                        val renderDots: @Composable () -> Unit = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                coordinator.steps.forEachIndexed { idx, _ ->
                                    val isCurrent = idx == currentIdx
                                    val isCompleted = idx < currentIdx
                                    val dotWidth by animateDpAsState(
                                        targetValue = if (isCurrent) 24.dp else 8.dp,
                                        animationSpec = spring(dampingRatio = 0.75f, stiffness = 420f),
                                        label = "tour_dot_w"
                                    )
                                    val stepDesc = com.lumen.ui.screens.InterfaceText.TOUR_STEP
                                        .inLanguage(s.localeCode)
                                        .format(idx + 1, totalSteps)
                                    Box(
                                        modifier = Modifier
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                coordinator.jumpTo(idx)
                                            }
                                            .padding(vertical = 10.dp)
                                            .height(8.dp)
                                            .width(dotWidth)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isCurrent -> accentColor
                                                    isCompleted -> art.lavender
                                                    else -> art.onStage.copy(alpha = 0.25f)
                                                }
                                            )
                                            .semantics { contentDescription = stepDesc }
                                    )
                                }
                            }
                        }
                        val renderActions: @Composable () -> Unit = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (currentIdx > 0) {
                                    androidx.compose.material3.TextButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            coordinator.previous()
                                        },
                                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                                        colors = ButtonDefaults.textButtonColors(contentColor = art.onStage),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = s.tourBack,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = s.tourBack,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        coordinator.next(onFinished)
                                    },
                                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accentColor,
                                        contentColor = art.onLime
                                    ),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = if (isLast) s.tourFinish else s.tourNext,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = if (isLast) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            if (maxWidth < 330.dp) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    renderDots()
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        renderActions()
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    renderDots()
                                    renderActions()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
