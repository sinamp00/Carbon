package com.lumen.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** The slider owns real viewport space; the dock floats on other dashboards. */
@Composable
fun BottomConnectionControls(
    showSlider: Boolean, dockVisible: Boolean, connectionState: ConnectionState,
    items: List<DockItem>, activeId: String, onSelect: (String) -> Unit, onToggleConnection: () -> Unit,
    dockConnection: Boolean = false, dockScalePercent: Int = 100,
    onDockHeightChanged: (androidx.compose.ui.unit.Dp) -> Unit = {},
    navBarStyle: com.lumen.ui.screens.NavBarStyle = com.lumen.ui.screens.NavBarStyle.EXPRESSIVE
) {
    // One clock keeps the slot, gap and dock layer in phase through reversals.
    val progress = animateFloatAsState(if (dockVisible) 1f else 0f,
        spring(dampingRatio = 1f, stiffness = 550f), label = "bottom_controls")
    val density = LocalDensity.current
    val baseHeight = when (navBarStyle) {
        com.lumen.ui.screens.NavBarStyle.FULL_SIZE -> 80.dp
        com.lumen.ui.screens.NavBarStyle.MINIMAL -> 58.dp
        com.lumen.ui.screens.NavBarStyle.EXPRESSIVE -> DockSize.fromPercent(dockScalePercent).height.dp
    }
    var measuredHeight by remember(navBarStyle, dockScalePercent) { mutableStateOf(baseHeight) }
    val dockSpace = measuredHeight * progress.value
    val gap = 12.dp * progress.value
    // The full-size bar is docked flush to the screen edge and pads the gesture inset itself;
    // the other styles float above it with a margin.
    val docked = navBarStyle == com.lumen.ui.screens.NavBarStyle.FULL_SIZE
    val navigationInset = if (docked) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val reserved = if (showSlider) 76.dp + gap + dockSpace + navigationInset + (if (docked) 0.dp else 8.dp)
        else (dockSpace - 54.dp).coerceAtLeast(0.dp)
    Box(Modifier.fillMaxWidth().height(reserved), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().wrapContentHeight(unbounded = true, align = Alignment.Bottom)
            .then(if (docked) Modifier else Modifier.navigationBarsPadding().padding(bottom = 8.dp, start = 16.dp, end = 16.dp)),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (showSlider) ConnectionSliderBar(
                connectionState, onToggleConnection,
                Modifier.tourTarget(CarbonTourTargets.CONNECT_BUTTON).fillMaxWidth()
                    .then(if (docked) Modifier.padding(horizontal = 16.dp) else Modifier).padding(bottom = gap)
            )
            Box(Modifier.fillMaxWidth().height(dockSpace), contentAlignment = Alignment.TopCenter) {
                CarbonBottomNavigation(
                    navBarStyle = navBarStyle,
                    items = items,
                    activeId = activeId,
                    visible = dockVisible,
                    onSelect = onSelect,
                    modifier = Modifier.wrapContentHeight(unbounded = true).onSizeChanged { size ->
                        val height = with(density) { size.height.toDp() }
                        if (height != measuredHeight) { measuredHeight = height; onDockHeightChanged(height) }
                    },
                    visibilityProgress = { progress.value },
                    trailingAction = if (dockConnection) {
                        {
                            DockConnectionButton(
                                state = connectionState,
                                onToggle = onToggleConnection,
                                modifier = Modifier.tourTarget(CarbonTourTargets.CONNECT_BUTTON)
                            )
                        }
                    } else null,
                    scalePercent = dockScalePercent
                )
            }
        }
    }
}
