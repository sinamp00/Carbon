package com.lumen.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lumen.ui.screens.LocalStrings
import com.lumen.ui.screens.NavBarStyle

@Composable
fun CarbonBottomNavigation(
    navBarStyle: NavBarStyle,
    items: List<DockItem>,
    activeId: String,
    visible: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    visibilityProgress: (() -> Float)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    scalePercent: Int = 100
) {
    when (navBarStyle) {
        NavBarStyle.EXPRESSIVE -> {
            FloatingNavigationDock(
                items = items,
                activeId = activeId,
                visible = visible,
                onSelect = onSelect,
                modifier = modifier,
                visibilityProgress = visibilityProgress,
                trailingAction = trailingAction,
                scalePercent = scalePercent
            )
        }
        NavBarStyle.FULL_SIZE -> {
            FullSizeNavigationBar(
                items = items,
                activeId = activeId,
                visible = visible,
                onSelect = onSelect,
                trailingAction = trailingAction,
                modifier = modifier
                    .graphicsLayer {
                        val p = visibilityProgress?.invoke() ?: if (visible) 1f else 0f
                        alpha = p
                        translationY = (1f - p) * 28.dp.toPx()
                    }
                    .then(if (!visible) Modifier.clearAndSetSemantics {} else Modifier)
            )
        }
        NavBarStyle.MINIMAL -> {
            MinimalNavigationBar(
                items = items,
                activeId = activeId,
                visible = visible,
                onSelect = onSelect,
                trailingAction = trailingAction,
                modifier = modifier
                    .graphicsLayer {
                        val p = visibilityProgress?.invoke() ?: if (visible) 1f else 0f
                        alpha = p
                        translationY = (1f - p) * 24.dp.toPx()
                    }
                    .then(if (!visible) Modifier.clearAndSetSemantics {} else Modifier)
            )
        }
    }
}

@Composable
private fun FullSizeNavigationBar(
    items: List<DockItem>,
    activeId: String,
    visible: Boolean,
    onSelect: (String) -> Unit,
    trailingAction: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    // Docked edge to edge: the surface runs under the gesture area and only the items are
    // inset, so the bar sits flush on the bottom of the screen.
    Surface(
        modifier = modifier.fillMaxWidth().wrapContentHeight(unbounded = true),
        shape = androidx.compose.ui.graphics.RectangleShape,
        color = scheme.surfaceContainer,
        tonalElevation = 4.dp
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant.copy(alpha = 0.45f)))
        Row(
            modifier = Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavigationBar(
                modifier = Modifier.weight(1f),
                containerColor = scheme.surfaceContainer,
                tonalElevation = 0.dp,
                windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
            ) {
                items.forEach { item ->
                    val selected = activeId == item.id
                    NavigationBarItem(
                        modifier = Modifier.tourTarget(CarbonTourTargets.navTabKey(item.id)),
                        selected = selected,
                        enabled = visible,
                        onClick = { if (visible) onSelect(item.id) },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = {
                            Text(
                                text = item.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = scheme.onPrimaryContainer,
                            selectedTextColor = scheme.primary,
                            indicatorColor = scheme.primaryContainer,
                            unselectedIconColor = scheme.onSurfaceVariant,
                            unselectedTextColor = scheme.onSurfaceVariant
                        )
                    )
                }
            }
            if (trailingAction != null) {
                Box(modifier = Modifier.padding(end = 8.dp)) {
                    trailingAction()
                }
            }
        }
    }
}

@Composable
private fun MinimalNavigationBar(
    items: List<DockItem>,
    activeId: String,
    visible: Boolean,
    onSelect: (String) -> Unit,
    trailingAction: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    // Background-free: only the icons and the active indicator are drawn.
    Surface(
        modifier = modifier
            .widthIn(max = 420.dp)
            .wrapContentHeight(unbounded = true),
        shape = RoundedCornerShape(28.dp),
        color = androidx.compose.ui.graphics.Color.Transparent,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = activeId == item.id
                val iconTint by animateColorAsState(
                    targetValue = if (selected) scheme.primary else scheme.onSurfaceVariant,
                    label = "minimal_tint"
                )
                val dotWidth by animateDpAsState(
                    targetValue = if (selected) 18.dp else 0.dp,
                    animationSpec = spring(stiffness = 480f),
                    label = "minimal_dot"
                )
                Column(
                    modifier = Modifier
                        .tourTarget(CarbonTourTargets.navTabKey(item.id))
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(enabled = visible, role = Role.Tab, onClick = { if (visible) onSelect(item.id) })
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                    Box(
                        modifier = Modifier
                            .width(dotWidth)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(if (selected) scheme.primary else androidx.compose.ui.graphics.Color.Transparent)
                    )
                }
            }
            if (trailingAction != null) {
                Spacer(Modifier.width(4.dp))
                trailingAction()
            }
        }
    }
}

@Composable
fun NavBarStylePickerRow(
    selected: NavBarStyle,
    onSelect: (NavBarStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = s.navBarStyleTitle,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NavBarStyle.entries.forEach { style ->
                val isSelected = selected == style
                val title = when (style) {
                    NavBarStyle.EXPRESSIVE -> s.navBarStyleExpressive
                    NavBarStyle.FULL_SIZE -> s.navBarStyleFullSize
                    NavBarStyle.MINIMAL -> s.navBarStyleMinimal
                }
                NavBarStylePreviewCard(
                    title = title,
                    style = style,
                    isSelected = isSelected,
                    onClick = { onSelect(style) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun NavBarStylePreviewCard(
    title: String,
    style: NavBarStyle,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) scheme.primaryContainer.copy(alpha = 0.55f) else scheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) scheme.primary else scheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) scheme.onSurface else scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.surface),
                contentAlignment = Alignment.BottomCenter
            ) {
                when (style) {
                    NavBarStyle.EXPRESSIVE -> {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .fillMaxWidth()
                                .height(14.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(scheme.surfaceContainerHighest),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(width = 16.dp, height = 7.dp).clip(CircleShape).background(scheme.primary))
                            Box(Modifier.size(5.dp).clip(CircleShape).background(scheme.onSurfaceVariant.copy(alpha = 0.5f)))
                            Box(Modifier.size(5.dp).clip(CircleShape).background(scheme.onSurfaceVariant.copy(alpha = 0.5f)))
                        }
                    }
                    NavBarStyle.FULL_SIZE -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(16.dp)
                                .background(scheme.surfaceContainerHigh),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(width = 14.dp, height = 7.dp).clip(RoundedCornerShape(4.dp)).background(scheme.primary))
                            Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.onSurfaceVariant.copy(alpha = 0.5f)))
                            Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.onSurfaceVariant.copy(alpha = 0.5f)))
                        }
                    }
                    NavBarStyle.MINIMAL -> {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .fillMaxWidth()
                                .height(13.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(scheme.surfaceContainerHighest),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(4.dp).clip(CircleShape).background(scheme.primary))
                                Spacer(Modifier.height(1.dp))
                                Box(Modifier.size(width = 6.dp, height = 1.5.dp).background(scheme.primary))
                            }
                            Box(Modifier.size(4.dp).clip(CircleShape).background(scheme.onSurfaceVariant.copy(alpha = 0.45f)))
                            Box(Modifier.size(4.dp).clip(CircleShape).background(scheme.onSurfaceVariant.copy(alpha = 0.45f)))
                        }
                    }
                }
            }
        }
    }
}
