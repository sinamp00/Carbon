package com.lumen.ui.screens

import dev.cluvex.zedsecure.ui.glass.menuOpaque
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import dev.cluvex.zedsecure.ui.glass.GlassIcons
import dev.cluvex.zedsecure.ui.glass.ZedMenuItem
import dev.cluvex.zedsecure.ui.glass.glassRowIndication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.cluvex.zedsecure.ui.glass.Glass
import dev.cluvex.zedsecure.ui.glass.GlassBadge
import dev.cluvex.zedsecure.ui.glass.GlassListRow
import dev.cluvex.zedsecure.ui.glass.GlassPageBar
import dev.cluvex.zedsecure.ui.glass.GlassSwitchRow
import dev.cluvex.zedsecure.ui.glass.GlassType
import dev.cluvex.zedsecure.ui.glass.IosColors
import dev.cluvex.zedsecure.ui.glass.glassCell

/*
 * Liquid Glass versions of the blocks Carbon's settings pages are built from. Each Carbon block
 * (PreferenceSwitchRow, LumenDropdown, SectionHeader, SettingsDetailHeader, SettingsPanel,
 * the text fields) switches to these while Glass is on, so every settings page follows
 * ZedSecure's design (AGPL-3.0, see LICENSE and NOTICE) without being rewritten.
 */

/**
 * Rows of one settings section share a single inset glass group with hairlines between them, as
 * in ZedSecure's settings. Each row registers its bounds; the group draws the separators.
 */
internal class GlassGroupRegistry {
    var group: androidx.compose.ui.layout.LayoutCoordinates? = null
    val rows = androidx.compose.runtime.mutableStateMapOf<Any, androidx.compose.ui.geometry.Rect>()
}

/** True inside a glass field row: the text field then draws no fill of its own. */
internal val LocalGlassPlainField = androidx.compose.runtime.staticCompositionLocalOf { false }

internal val LocalGlassGroup = androidx.compose.runtime.staticCompositionLocalOf<GlassGroupRegistry?> { null }

/** A glass group for a section's rows; nested sections reuse the surrounding group. */
@Composable
internal fun GlassStackGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    if (LocalGlassGroup.current != null) {
        Column(modifier.fillMaxWidth(), content = content)
        return
    }
    val c = Glass.colors
    val registry = remember { GlassGroupRegistry() }
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    Column(
        modifier.fillMaxWidth()
            .glassCell(c)
            .onPlaced { registry.group = it }
            .drawWithContent {
                drawContent()
                val stroke = maxOf(1f, 0.5.dp.toPx())
                val inset = 16.dp.toPx()
                val rows = registry.rows.values
                rows.forEach { r ->
                    // Only between rows: a spacer after the last row must not get a line.
                    if (rows.any { it !== r && it.top >= r.bottom - 2f }) {
                        val start = if (rtl) r.left else r.left + inset
                        val end = if (rtl) r.right - inset else r.right
                        drawRect(c.separator, topLeft = androidx.compose.ui.geometry.Offset(start, r.bottom - stroke),
                            size = androidx.compose.ui.geometry.Size(end - start, stroke))
                    }
                }
            }
    ) {
        androidx.compose.runtime.CompositionLocalProvider(LocalGlassGroup provides registry) { content() }
    }
}

/** A row inside a [GlassStackGroup]; on its own it keeps its own glass cell. */
@Composable
internal fun Modifier.glassGroupMember(): Modifier {
    val registry = LocalGlassGroup.current ?: return this.glassCell(Glass.colors)
    val key = remember { Any() }
    androidx.compose.runtime.DisposableEffect(registry) { onDispose { registry.rows.remove(key) } }
    return this.onGloballyPositioned { coords ->
        val group = registry.group ?: return@onGloballyPositioned
        if (!group.isAttached || !coords.isAttached) return@onGloballyPositioned
        val box = group.localBoundingBoxOf(coords, clipBounds = false)
        if (registry.rows[key] != box) registry.rows[key] = box
    }
}

/** Badge colours cycled per row title, like the coloured glyph squares of ZedSecure's lists. */
@Composable
internal fun glassBadgeColor(key: String): Color {
    val dark = Glass.colors.dark
    val palette = listOf(
        IosColors.blue(dark), IosColors.green(dark), IosColors.orange(dark), IosColors.indigo(dark),
        IosColors.pink(dark), IosColors.teal(dark), IosColors.purple(dark), IosColors.red(dark),
    )
    return palette[Math.floorMod(key.hashCode(), palette.size)]
}

/** A switch row in its own glass cell. */
@Composable
internal fun GlassPreferenceSwitchCell(
    title: String, description: String, icon: ImageVector,
    checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit,
) {
    val c = Glass.colors
    GlassSwitchRow(
        title = title,
        checked = checked,
        onCheckedChange = onChange,
        subtitle = description.ifBlank { null },
        enabled = enabled,
        leading = { GlassBadge(glassBadgeColor(title), icon = icon) },
        modifier = Modifier.glassGroupMember(),
    )
}

/** A picker row (title, current value, up-down glyph) opening ZedSecure's glass menu. */
@Composable
internal fun GlassDropdownCell(
    label: String, options: List<String>, selected: String,
    onSelected: (String) -> Unit, optionLabel: (String) -> String, modifier: Modifier = Modifier,
) {
    val c = Glass.colors
    BoxWithConstraints(modifier.fillMaxWidth().glassGroupMember()) {
        if (maxWidth >= 260.dp || label.isBlank()) {
            GlassListRow(
                title = label,
                options = options.map { it to optionLabel(it) },
                selected = selected,
                enabled = true,
                onSelected = onSelected,
            )
        } else {
            // Half-width cell: caption on top, value below, so neither wraps mid-word.
            var open by remember { mutableStateOf(false) }
            Column(
                Modifier.fillMaxWidth()
                    .clickable(remember { MutableInteractionSource() }, glassRowIndication(), role = Role.Button) { open = true }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(label, style = GlassType.footnote(), color = c.label2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(optionLabel(selected), style = GlassType.body(), color = c.label, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Icon(GlassIcons.UpDown, contentDescription = null, tint = c.label2, modifier = Modifier.size(width = 13.dp, height = 16.dp))
                }
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = RoundedCornerShape(24.dp), containerColor = c.menuOpaque) {
                options.forEach { option ->
                    ZedMenuItem(optionLabel(option), null, null, onClick = { open = false; onSelected(option) }, checked = option == selected)
                }
            }
        }
    }
}

/** Uppercase footnote caption above a group, as in ZedSecure's settings. */
@Composable
internal fun GlassSectionCaption(title: String, modifier: Modifier = Modifier) {
    Text(
        title.uppercase(),
        style = GlassType.footnote(),
        color = Glass.colors.label2,
        modifier = modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 7.dp),
    )
}

/** Navigation bar with back, then the large title and an optional footnote. */
@Composable
internal fun GlassDetailHeader(
    title: String, description: String, onBack: (() -> Unit)?,
    actions: (@Composable () -> Unit)?,
) {
    val c = Glass.colors
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)) {
        GlassPageBar(
            title = "",
            onBack = onBack,
            backLabel = LocalStrings.current.back,
            modifier = Modifier.padding(horizontal = 0.dp),
        )
        Text(
            title,
            style = GlassType.largeTitle(),
            color = c.label,
            modifier = Modifier.padding(start = 4.dp, top = 6.dp),
        )
        if (description.isNotBlank()) {
            Text(description, style = GlassType.footnote(), color = c.label2, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        }
        if (actions != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { actions() }
    }
}

/** A titled group: caption above, its fields spaced below without a coloured container. */
@Composable
internal fun GlassPanel(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        if (title.isNotBlank()) GlassSectionCaption(title, Modifier.padding(top = 0.dp))
        GlassStackGroup(content = content)
    }
}

/** Glass row around a text field; inside a group the field drops its own fill. */
@Composable
internal fun GlassFieldCell(content: @Composable ColumnScope.() -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalGlassPlainField provides true) {
        Column(Modifier.fillMaxWidth().glassGroupMember().padding(horizontal = 4.dp, vertical = 2.dp), content = content)
    }
}

/** A centred tinted action inside a glass group, like iOS settings buttons. */
@Composable
internal fun GlassActionRow(
    text: String, onClick: () -> Unit, enabled: Boolean = true,
    color: Color = Glass.colors.tint, icon: ImageVector? = null,
) {
    Row(
        Modifier.fillMaxWidth().glassGroupMember()
            .clickable(remember { MutableInteractionSource() }, glassRowIndication(), enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(19.dp))
            androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
        }
        Text(text, style = GlassType.body().copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = color,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Footnote under a glass group. */
@Composable
internal fun GlassGroupFootnote(text: String, color: Color = Glass.colors.label2) {
    Text(text, style = GlassType.footnote(), color = color,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp))
}

/** A selectable row with a trailing check, for one-of-many choices. */
@Composable
internal fun GlassChoiceRow(title: String, selected: Boolean, onClick: () -> Unit, subtitle: String? = null) {
    val c = Glass.colors
    dev.cluvex.zedsecure.ui.glass.GlassRow(
        title = title, subtitle = subtitle,
        trailing = {
            if (selected) Icon(GlassIcons.CheckBold, contentDescription = null, tint = c.tint, modifier = Modifier.size(17.dp))
        },
        onClick = onClick,
        modifier = Modifier.glassGroupMember(),
    )
}
