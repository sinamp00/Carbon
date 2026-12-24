package com.carbonvpn.app.ui.noir

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.domain.model.NoirAccent
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.action_back
import com.carbonvpn.app.shared.resources.app_name
import com.carbonvpn.app.shared.resources.state_connecting
import com.carbonvpn.app.shared.resources.action_connect
import com.carbonvpn.app.shared.resources.action_disconnect
import com.carbonvpn.app.shared.resources.home_ping
import com.carbonvpn.app.shared.resources.info_isp
import com.carbonvpn.app.shared.resources.info_location
import com.carbonvpn.app.shared.resources.logs_title
import com.carbonvpn.app.shared.resources.map_ip
import com.carbonvpn.app.ui.glass.GlassIcons
import com.carbonvpn.app.ui.glass.glassTabIcon
import com.carbonvpn.app.ui.navigation.TopDestination
import com.carbonvpn.app.ui.onboarding.TourTargets
import com.carbonvpn.app.ui.onboarding.tourTarget
import com.carbonvpn.app.ui.platform.appVerticalScroll
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Popup
import com.carbonvpn.app.shared.resources.xp_hill
import org.jetbrains.compose.resources.painterResource

/** A desktop of the early 2000s, down to its title bars and buttons. All of it is drawn here; nothing is copied from it. */
object XpPalette {
    /** Its three schemes: blue, olive and silver. */
    val skin = NoirSkin(
        ground = Color(0xFF7A9FE4), raised = Color(0xFFFFFFFF), raised2 = Color(0xFFF1F5FF), raised3 = Color(0xFFDDE6FA),
        line = Color(0xFFC3CBDD), line2 = Color(0xFF7F9DB9),
        text = Color(0xFF000000), text2 = Color(0xFF26303F), text3 = Color(0xFF5B6473),
        good = Color(0xFF1F8A1A), warn = Color(0xFFA85A00), bad = Color(0xFFC4220C), corner = 6,
        accents = linkedMapOf(
            NoirAccent.Chalk to BLUE, NoirAccent.Lime to Color(0xFF76893F), NoirAccent.Ice to Color(0xFF6C6F8C),
        ),
        dark = false, go = Color(0xFF2F8A2C),
    )

    val face = Color(0xFFECE9D8)
    val link = Color(0xFF0046D5)
    val ButtonEdge = Color(0xFF003C74)

    /** The bar of a window: a bright lip, a deep blue, and light gathering again at the foot. */
    fun title(accent: Color): Brush = if (accent == BLUE) Brush.verticalGradient(
        0f to Color(0xFF0A95FF), 0.05f to Color(0xFF1C7BF5), 0.10f to Color(0xFF0355E8), 0.40f to Color(0xFF0050EE), 0.86f to Color(0xFF0066FF),
        0.93f to Color(0xFF0063FC), 0.96f to Color(0xFF0046DB), 1f to Color(0xFF003DD7),
    ) else Brush.verticalGradient(
        0f to lerp(accent, Color.White, 0.55f), 0.10f to lerp(accent, Color.White, 0.10f), 0.40f to accent, 0.88f to lerp(accent, Color.White, 0.22f), 1f to lerp(accent, Color.Black, 0.22f),
    )

    fun frame(accent: Color): Color = if (accent == BLUE) Color(0xFF0855DD) else lerp(accent, Color.Black, 0.08f)

    fun bar(accent: Color): Brush = if (accent == BLUE) Brush.verticalGradient(
        0f to Color(0xFF1F2F86), 0.03f to Color(0xFF3165C4), 0.08f to Color(0xFF4490E6), 0.14f to Color(0xFF2B71E0), 0.20f to Color(0xFF235BD6),
        0.40f to Color(0xFF2157D6), 0.86f to Color(0xFF2562DF), 0.95f to Color(0xFF1D4EC0), 1f to Color(0xFF1941A5),
    ) else Brush.verticalGradient(
        0f to lerp(accent, Color.Black, 0.4f), 0.08f to lerp(accent, Color.White, 0.45f), 0.2f to accent, 0.86f to lerp(accent, Color.White, 0.08f), 1f to lerp(accent, Color.Black, 0.3f),
    )

    fun Modifier.drawPane(accent: Color): Modifier = background(pane(accent))

    /** What lies behind folders and settings. */
    fun pane(accent: Color): Brush = if (accent == BLUE) Brush.verticalGradient(listOf(Color(0xFF7BA2E7), Color(0xFF6375D6)))
        else Brush.verticalGradient(listOf(lerp(accent, Color.White, 0.48f), lerp(accent, Color.White, 0.26f)))
}

private val BLUE = Color(0xFF0054E3)

@Composable
internal fun xpText(en: String, fa: String): String = if (Noir.latin) en else fa

private fun Shape(top: Dp, bottom: Dp = 0.dp): Shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)

private fun Modifier.edge(color: Color, r: Dp = 3.dp): Modifier = drawBehind { drawRoundRect(color, Offset(0.5f, 0.5f), Size(size.width - 1f, size.height - 1f), CornerRadius(r.toPx()), style = Stroke(1.dp.toPx())) }

/** The bulge of a coloured button: bright under the upper edge, deep at the lower. */
internal fun Modifier.xpGloss(): Modifier = drawBehind {
    drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.10f), 0.10f to Color.White.copy(alpha = 0.42f), 0.36f to Color.White.copy(alpha = 0.10f), 0.72f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.26f)))
    drawRoundRect(Color.Black.copy(alpha = 0.38f), cornerRadius = CornerRadius(3.dp.toPx()), style = Stroke(1.2.dp.toPx()))
}

/** The ivory face every plain button has. */
internal fun Modifier.xpFace(pressed: Boolean, ring: Boolean): Modifier = drawBehind {
    val r = 3.dp.toPx(); val e = 1.dp.toPx()
    drawRoundRect(
        if (pressed) Brush.verticalGradient(listOf(Color(0xFFCDCAC3), Color(0xFFE3E3DB), Color(0xFFE5E5DE), Color(0xFFF2F2F1)))
        else Brush.verticalGradient(0f to Color.White, 0.86f to Color(0xFFECEBE5), 1f to Color(0xFFD8D0C4)),
        cornerRadius = CornerRadius(r),
    )
    if (ring && !pressed) drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFCEE7FF), Color(0xFF98B8EA), Color(0xFF6982EE))), Offset(2 * e, 2 * e), Size(size.width - 4 * e, size.height - 4 * e), CornerRadius(r * 0.6f), style = Stroke(2 * e))
    drawRoundRect(XpPalette.ButtonEdge, Offset(e / 2, e / 2), Size(size.width - e, size.height - e), CornerRadius(r), style = Stroke(e))
}

/** A white field with the blue-grey edge of a list box. */
@Composable
internal fun Modifier.xpField(): Modifier = background(Color.White).border(1.dp, Noir.colors.line2, NoirShapes.row())

/** Under every page but Home. */
@Composable
internal fun Modifier.xpPane(): Modifier = background(XpPalette.pane(Noir.colors.accent))

@Composable
private fun Modifier.xpWallpaper(): Modifier = paint(painterResource(Res.drawable.xp_hill), contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter)

@Composable
internal fun XpButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, ring: Boolean = false, enabled: Boolean = true, height: Dp = 38.dp, icon: ImageVector? = null, size: Float = 14f, onLongClick: (() -> Unit)? = null) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier.height(height).xpFace(pressed, ring)
            .combinedClickable(interaction, null, enabled, role = Role.Button, onLongClick = onLongClick, onClick = onClick)
            .padding(horizontal = 14.dp).graphicsLayer { alpha = if (enabled) 1f else 0.45f; if (pressed) { translationX = density; translationY = density } },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(16.dp), Color(0xFF15428B))
        Text(text, style = NoirType.body(size.sp, if (ring) FontWeight.Bold else FontWeight.Normal), color = Color.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A box with a green tick; it stands for the switch, which that time did not have. */
@Composable
internal fun XpCheck(checked: Boolean, enabled: Boolean, modifier: Modifier) {
    Box(modifier.size(50.dp, 30.dp), contentAlignment = Alignment.CenterEnd) {
        Canvas(Modifier.size(22.dp).graphicsLayer { alpha = if (enabled) 1f else 0.4f }) {
            val e = 1.4.dp.toPx()
            drawRect(Brush.linearGradient(listOf(Color(0xFFDCDCD7), Color.White)))
            drawRect(Color(0xFF1D5281), Offset(e / 2, e / 2), Size(size.width - e, size.height - e), style = Stroke(e))
            if (checked) {
                val s = size.width
                val p = Path().apply { moveTo(s * 0.22f, s * 0.44f); lineTo(s * 0.42f, s * 0.64f); lineTo(s * 0.78f, s * 0.24f); lineTo(s * 0.78f, s * 0.46f); lineTo(s * 0.42f, s * 0.84f); lineTo(s * 0.22f, s * 0.66f); close() }
                drawPath(p, Color(0xFF21A121))
            }
        }
    }
}

private enum class XpGlyph { Min, Max, Close, Back }

@Composable
private fun XpBarButton(glyph: XpGlyph, label: String? = null, big: Dp = 24.dp, onClick: (() -> Unit)? = null) {
    val accent = Noir.colors.accent
    val base = if (glyph == XpGlyph.Close) Color(0xFFE0512F) else lerp(accent, Color(0xFF3C8CFF), 0.45f)
    Canvas(
        Modifier.size(big)
            .then(if (onClick != null) Modifier.clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick).semantics { if (label != null) contentDescription = label } else Modifier),
    ) {
        val r = CornerRadius(3.dp.toPx())
        drawRoundRect(Brush.radialGradient(0f to lerp(base, Color.White, 0.55f), 0.42f to lerp(base, Color.White, 0.14f), 1f to lerp(base, Color.Black, 0.20f), center = Offset(size.width * 0.22f, size.height * 0.16f), radius = size.width * 1.15f), cornerRadius = r)
        drawRoundRect(Color.White, cornerRadius = r, style = Stroke(1.1.dp.toPx()))
        val s = size.width; val t = s * 0.12f
        when (glyph) {
            XpGlyph.Min -> drawRect(Color.White, Offset(s * 0.22f, s * 0.64f), Size(s * 0.34f, t))
            XpGlyph.Max -> { drawRect(Color.White, Offset(s * 0.24f, s * 0.26f), Size(s * 0.52f, s * 0.48f), style = Stroke(t * 0.6f)); drawRect(Color.White, Offset(s * 0.22f, s * 0.22f), Size(s * 0.56f, t * 1.15f)) }
            XpGlyph.Close -> { drawLine(Color.White, Offset(s * 0.28f, s * 0.28f), Offset(s * 0.72f, s * 0.72f), t * 1.05f); drawLine(Color.White, Offset(s * 0.72f, s * 0.28f), Offset(s * 0.28f, s * 0.72f), t * 1.05f) }
            XpGlyph.Back -> {
                val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
                fun x(v: Float) = if (rtl) s - v else v
                drawLine(Color.White, Offset(x(s * 0.62f), s * 0.24f), Offset(x(s * 0.34f), s * 0.5f), t); drawLine(Color.White, Offset(x(s * 0.34f), s * 0.5f), Offset(x(s * 0.62f), s * 0.76f), t)
            }
        }
    }
}

@Composable
private fun xpTitleStyle(size: Float) = NoirType.label(size.sp, FontWeight.Bold).copy(shadow = Shadow(Color(0xFF0F1089), Offset(2.4f, 2.4f), 0.5f))

/** Carbon's C on a small white tile. */
@Composable
private fun XpMark(dp: Float) {
    Canvas(Modifier.size(dp.dp)) {
        val s = size.width
        drawRoundRect(Brush.linearGradient(listOf(Color.White, Color(0xFFC9D8F5))), cornerRadius = CornerRadius(s * 0.2f))
        drawArc(Color(0xFF16337F), 45f, 270f, false, Offset(s * 0.27f, s * 0.27f), Size(s * 0.46f, s * 0.46f), style = Stroke(s * 0.15f))
    }
}

/** A window: the bar, a blue frame three pixels wide, and an ivory inside. */
@Composable
internal fun XpWindow(title: String, modifier: Modifier = Modifier, icon: XpIcon? = null, onClose: (() -> Unit)? = null, fill: Color = XpPalette.face, content: @Composable ColumnScope.() -> Unit) {
    val accent = Noir.colors.accent
    var open by rememberSaveable { mutableStateOf(true) }
    Column(modifier.fillMaxWidth().clip(Shape(8.dp)).background(XpPalette.frame(accent)).drawBehind {
        val e = 1.dp.toPx()
        drawRect(Color.White.copy(alpha = 0.22f), Offset(e, 8.dp.toPx()), Size(e, size.height)); drawRect(Color(0xFF00138C).copy(alpha = 0.75f), Offset(size.width - e, 8.dp.toPx()), Size(e, size.height)); drawRect(Color(0xFF00138C).copy(alpha = 0.75f), Offset(0f, size.height - e), Size(size.width, e))
    }) {
        Row(
            Modifier.fillMaxWidth().height(34.dp).background(XpPalette.title(accent)).padding(start = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (icon != null) { XpIconView(icon, 18.dp); Spacer(Modifier.width(3.dp)) }
            Text(title, style = xpTitleStyle(15f), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            XpBarButton(XpGlyph.Min, xpText("Minimize", "جمع کردن")) { open = false }
            XpBarButton(XpGlyph.Max, xpText("Maximize", "باز کردن")) { open = true }
            XpBarButton(XpGlyph.Close, xpText("Close", "بستن")) { if (onClose != null) onClose() else open = !open }
        }
        AnimatedVisibility(open) { Column(Modifier.fillMaxWidth().padding(start = 3.dp, end = 3.dp, bottom = 3.dp).background(fill), content = content) }
    }
}

/** A thin line round things that belong together, with their name in it. */
@Composable
internal fun XpGroupBox(label: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(top = 9.dp).edge(Color(0xFFD0D0BF), 4.dp).padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(7.dp), content = content)
        Text(label, style = NoirType.body(13.sp), color = XpPalette.link, modifier = Modifier.padding(start = 9.dp).background(Color(0xFFF9F9FA)).padding(horizontal = 4.dp))
    }
}

/** One page's title, as the bar of its window. */
@Composable
internal fun XpTitleBar(title: String, subtitle: String?, back: (() -> Unit)?, modifier: Modifier, actions: @Composable RowScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
        XpBar(title, Modifier, back, actions)
        if (subtitle != null) Text(subtitle, style = NoirType.body(14.sp), color = Color.White, modifier = Modifier.padding(start = 6.dp, top = 8.dp, end = 6.dp))
    }
}

@Composable
private fun XpBar(title: String, modifier: Modifier, back: (() -> Unit)?, actions: @Composable RowScope.() -> Unit) {
    val accent = Noir.colors.accent
    Row(
        modifier.fillMaxWidth().heightIn(min = 40.dp).clip(Shape(8.dp, 2.dp)).background(XpPalette.title(accent)).edge(XpPalette.frame(accent), 2.dp).padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (back != null) XpBarButton(XpGlyph.Back, stringResource(Res.string.action_back), 32.dp, back) else XpMark(20f)
        Text(title, style = xpTitleStyle(16.5f), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        actions()
        if (back != null) XpBarButton(XpGlyph.Close, stringResource(Res.string.action_back), 24.dp, back)
    }
}

/** A tab's big title. */
@Composable
internal fun XpTitle(text: String, modifier: Modifier) = XpBar(text, modifier, null) {}

/** A group of settings, as in the blue pane beside a folder: a white bar that folds, and pale blue under it. */
@Composable
internal fun XpPaneGroup(title: String?, modifier: Modifier, content: @Composable () -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(true) }
    val ink = if (Noir.colors.accent == BLUE) Color(0xFF215DC6) else lerp(Noir.colors.accent, Color.Black, 0.35f)
    Column(modifier) {
        if (title != null) Row(
            Modifier.fillMaxWidth().height(36.dp).clip(Shape(5.dp)).background(Brush.horizontalGradient(if (Noir.latin) listOf(Color.White, Color(0xFFC6D3F7)) else listOf(Color(0xFFC6D3F7), Color.White)))
                .clickable(role = Role.Button) { open = !open }.padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = NoirType.label(14.sp, FontWeight.Bold), color = ink, maxLines = 1, modifier = Modifier.weight(1f))
            Canvas(Modifier.size(20.dp)) {
                val s = size.width
                drawCircle(Color.White); drawCircle(Color(0xFFB4C3E8), style = Stroke(s * 0.05f))
                for (k in 0..1) { val y = s * (0.34f + k * 0.2f); val d = if (open) -1 else 1; val m = if (open) y + s * 0.1f else y; drawLine(ink, Offset(s * 0.32f, m), Offset(s * 0.5f, m + d * s * 0.15f), s * 0.08f); drawLine(ink, Offset(s * 0.5f, m + d * s * 0.15f), Offset(s * 0.68f, m), s * 0.08f) }
            }
        }
        AnimatedVisibility(open) { content() }
    }
}

// ───────────────────────────── icons ─────────────────────────────

internal enum class XpIcon { Net, Globe, Control, Notepad, Clock, Folder, Computer, Heart }

/** Small glossy things, drawn as that time drew them: soft light, a blue glass, a thin dark edge. */
@Composable
internal fun XpIconView(icon: XpIcon, size: Dp, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) { xpIcon(icon) }

internal fun DrawScope.xpIcon(icon: XpIcon) {
    val s = size.width
    fun screen(x: Float, y: Float, w: Float, lit: Color) {
        val h = w * 0.78f
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF4F4F0), Color(0xFFB9B7AC)), Offset(x, y), Offset(x + w, y + h)), Offset(x, y), Size(w, h), CornerRadius(w * 0.09f))
        drawRoundRect(Color(0xFF5E6470), Offset(x, y), Size(w, h), CornerRadius(w * 0.09f), style = Stroke(s * 0.022f))
        drawRect(Brush.linearGradient(listOf(lerp(lit, Color.White, 0.65f), lit), Offset(x, y), Offset(x + w, y + h)), Offset(x + w * 0.12f, y + h * 0.13f), Size(w * 0.76f, h * 0.66f))
        drawRect(Color(0xFFB9B7AC), Offset(x + w * 0.38f, y + h), Size(w * 0.24f, h * 0.16f)); drawRoundRect(Color(0xFFDCDACF), Offset(x + w * 0.22f, y + h * 1.13f), Size(w * 0.56f, h * 0.12f), CornerRadius(h * 0.05f))
    }
    when (icon) {
        XpIcon.Net, XpIcon.Computer -> {
            if (icon == XpIcon.Net) screen(s * 0.40f, s * 0.05f, s * 0.54f, Color(0xFF2E7DE8))
            screen(if (icon == XpIcon.Net) s * 0.06f else s * 0.12f, if (icon == XpIcon.Net) s * 0.34f else s * 0.14f, if (icon == XpIcon.Net) s * 0.56f else s * 0.76f, Color(0xFF2E7DE8))
        }
        XpIcon.Globe -> {
            val c = Offset(s * 0.5f, s * 0.5f); val r = s * 0.44f
            drawCircle(Brush.radialGradient(listOf(Color(0xFFD4F0FF), Color(0xFF4AA3EE), Color(0xFF0C4FA8)), Offset(s * 0.36f, s * 0.28f), s * 0.8f), r, c)
            val ball = Path().apply { addOval(Rect(c, r)) }
            clipPath(ball) {
                val land = Brush.linearGradient(listOf(Color(0xFFB9E37A), Color(0xFF3F9A2A)))
                drawPath(Path().apply { moveTo(s * 0.10f, s * 0.30f); cubicTo(s * 0.25f, s * 0.08f, s * 0.48f, s * 0.10f, s * 0.46f, s * 0.24f); cubicTo(s * 0.44f, s * 0.36f, s * 0.30f, s * 0.34f, s * 0.34f, s * 0.48f); cubicTo(s * 0.46f, s * 0.60f, s * 0.36f, s * 0.80f, s * 0.30f, s * 0.86f); cubicTo(s * 0.20f, s * 0.66f, s * 0.10f, s * 0.52f, s * 0.10f, s * 0.30f); close() }, land)
                drawPath(Path().apply { moveTo(s * 0.60f, s * 0.18f); cubicTo(s * 0.80f, s * 0.12f, s * 1.0f, s * 0.36f, s * 0.92f, s * 0.62f); cubicTo(s * 0.80f, s * 0.86f, s * 0.68f, s * 0.80f, s * 0.70f, s * 0.60f); cubicTo(s * 0.62f, s * 0.52f, s * 0.54f, s * 0.36f, s * 0.60f, s * 0.18f); close() }, land)
                drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.75f), Color.Transparent), s * 0.06f, s * 0.42f), Offset(s * 0.18f, s * 0.07f), Size(s * 0.56f, s * 0.36f))
            }
            drawCircle(Color(0xFF0A3B80), r, c, style = Stroke(s * 0.03f))
        }
        XpIcon.Folder, XpIcon.Control -> {
            val back = Path().apply { moveTo(s * 0.06f, s * 0.22f); lineTo(s * 0.36f, s * 0.22f); lineTo(s * 0.44f, s * 0.30f); lineTo(s * 0.92f, s * 0.30f); lineTo(s * 0.92f, s * 0.84f); lineTo(s * 0.06f, s * 0.84f); close() }
            drawPath(back, Brush.verticalGradient(listOf(Color(0xFFFFE9A6), Color(0xFFE3AE3C)))); drawPath(back, Color(0xFF946616), style = Stroke(s * 0.025f))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFF7CF), Color(0xFFF5CB62))), Offset(s * 0.06f, s * 0.38f), Size(s * 0.86f, s * 0.46f), CornerRadius(s * 0.03f)); drawRoundRect(Color(0xFF946616), Offset(s * 0.06f, s * 0.38f), Size(s * 0.86f, s * 0.46f), CornerRadius(s * 0.03f), style = Stroke(s * 0.025f))
            if (icon == XpIcon.Control) {
                drawRoundRect(Color.White, Offset(s * 0.40f, s * 0.42f), Size(s * 0.54f, s * 0.50f), CornerRadius(s * 0.05f)); drawRoundRect(Color(0xFF2C5AA8), Offset(s * 0.40f, s * 0.42f), Size(s * 0.54f, s * 0.50f), CornerRadius(s * 0.05f), style = Stroke(s * 0.03f))
                for (k in 0..2) { val y = s * (0.53f + k * 0.14f); drawRect(Color(0xFFB9C8E6), Offset(s * 0.46f, y), Size(s * 0.42f, s * 0.03f)); drawRoundRect(listOf(Color(0xFFE4552F), Color(0xFF3AA538), Color(0xFF2E7DE8))[k], Offset(s * (0.52f + (k * 2 % 3) * 0.11f), y - s * 0.045f), Size(s * 0.09f, s * 0.12f), CornerRadius(s * 0.02f)) }
            }
        }
        XpIcon.Notepad -> {
            drawRoundRect(Color(0xFF3E78C6), Offset(s * 0.18f, s * 0.10f), Size(s * 0.66f, s * 0.82f), CornerRadius(s * 0.04f)); drawRect(Brush.linearGradient(listOf(Color.White, Color(0xFFD9E6F7))), Offset(s * 0.22f, s * 0.18f), Size(s * 0.58f, s * 0.70f))
            for (k in 0..4) drawRect(Color(0xFF8FA9CF), Offset(s * 0.29f, s * (0.30f + k * 0.11f)), Size(s * (if (k == 4) 0.26f else 0.44f), s * 0.03f))
            for (k in 0..5) { drawRect(Color(0xFFE9EDF4), Offset(s * (0.26f + k * 0.09f), s * 0.05f), Size(s * 0.035f, s * 0.12f)); drawRect(Color(0xFF55657F), Offset(s * (0.295f + k * 0.09f), s * 0.05f), Size(s * 0.012f, s * 0.12f)) }
        }
        XpIcon.Clock -> {
            val c = Offset(s * 0.5f, s * 0.5f)
            drawCircle(Brush.linearGradient(listOf(Color(0xFFF4F4F0), Color(0xFF8E939E))), s * 0.45f, c); drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFCFE0F8)), c, s * 0.4f), s * 0.36f, c); drawCircle(Color(0xFF46566F), s * 0.45f, c, style = Stroke(s * 0.025f))
            for (k in 0..11) rotate(k * 30f, c) { drawRect(Color(0xFF35507F), Offset(s * 0.488f, s * 0.17f), Size(s * 0.024f, s * (if (k % 3 == 0) 0.07f else 0.035f))) }
            drawLine(Color(0xFFD8321A), c, Offset(s * 0.70f, s * 0.34f), s * 0.045f); drawLine(Color(0xFF1C2D4E), c, Offset(s * 0.42f, s * 0.26f), s * 0.035f); drawCircle(Color(0xFF1C2D4E), s * 0.04f, c)
        }
        XpIcon.Heart -> {
            val h = Path().apply { moveTo(s * 0.5f, s * 0.88f); cubicTo(s * -0.12f, s * 0.48f, s * 0.2f, s * 0.02f, s * 0.5f, s * 0.3f); cubicTo(s * 0.8f, s * 0.02f, s * 1.12f, s * 0.48f, s * 0.5f, s * 0.88f); close() }
            drawPath(h, Brush.radialGradient(listOf(Color(0xFFFFA090), Color(0xFFDE2416), Color(0xFF9E0F0A)), Offset(s * 0.34f, s * 0.3f), s * 0.8f)); drawPath(h, Color(0xFF7A0B07), style = Stroke(s * 0.025f))
        }
    }
}

// ───────────────────────────── taskbar ─────────────────────────────

/** What the Start menu can do besides opening pages; Home tells it while it is on the screen. */
internal object XpShell {
    var toggle: (() -> Unit)? by mutableStateOf(null)
    var connected by mutableStateOf(false)
    var logs: (() -> Unit)? by mutableStateOf(null)
}

private fun iconOf(dest: TopDestination): XpIcon = when (dest) {
    TopDestination.Home -> XpIcon.Computer
    TopDestination.Servers, TopDestination.Subscriptions -> XpIcon.Net
    TopDestination.Map -> XpIcon.Globe
    TopDestination.SpeedTest -> XpIcon.Clock
    TopDestination.Logs -> XpIcon.Notepad
    TopDestination.Settings, TopDestination.Routing -> XpIcon.Control
    else -> XpIcon.Folder
}

/** The bar along the foot of the screen: Start, the open windows, and the clock. */
@Composable
internal fun XpTaskbar(tabs: List<TopDestination>, current: TopDestination, menuOpen: Boolean = false, onSelect: (TopDestination) -> Unit) {
    val accent = Noir.colors.accent
    var menu by remember { mutableStateOf(menuOpen) }
    val clock by produceState("") {
        while (true) {
            value = java.time.LocalTime.now().let { "%02d:%02d".format(java.util.Locale.US, it.hour, it.minute) }
            delay(5_000)
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        if (menu) Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) { menu = false })
        Column {
            AnimatedVisibility(menu) { XpStartMenu(tabs) { dest -> menu = false; if (dest != null) onSelect(dest) } }
            Box(Modifier.fillMaxWidth().background(XpPalette.bar(accent)).clickable(interactionSource = null, indication = null) {}) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.fillMaxHeight().clip(androidx.compose.foundation.shape.RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp))
                            .drawBehind {
                                val g = if (menu) Color(0xFF2C6E2C) else Color(0xFF3C9A3A)
                                drawRect(Brush.verticalGradient(0f to lerp(g, Color.Black, 0.30f), 0.05f to lerp(g, Color.White, 0.42f), 0.16f to lerp(g, Color.White, 0.10f), 0.5f to g, 0.86f to lerp(g, Color.White, 0.06f), 1f to lerp(g, Color.Black, 0.32f)))
                                val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
                                drawRect(Brush.horizontalGradient(if (rtl) listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent) else listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f)), if (rtl) 0f else size.width - 12.dp.toPx(), if (rtl) 12.dp.toPx() else size.width))
                            }
                            .clickable(role = Role.Button) { menu = !menu }.padding(start = 9.dp, end = 17.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        XpMark(21f)
                        Text(xpText("start", "شروع"), style = NoirType.label(19.sp, FontWeight.Bold).copy(fontStyle = if (Noir.latin) FontStyle.Italic else FontStyle.Normal, shadow = Shadow(Color(0xFF1B4B1B), Offset(2.5f, 2.5f), 2f)), color = Color.White, maxLines = 1)
                    }
                    Spacer(Modifier.width(4.dp))
                    tabs.forEach { dest ->
                        val on = dest == current
                        val label = stringResource(dest.labelRes)
                        Box(
                            Modifier.weight(1f).padding(horizontal = 1.5.dp, vertical = 5.dp).fillMaxHeight().tourTarget(TourTargets.nav(dest.name)).clip(Shape(3.dp, 3.dp))
                                .background(
                                    if (on) Brush.verticalGradient(listOf(lerp(accent, Color.Black, 0.45f), lerp(accent, Color.Black, 0.25f)))
                                    else Brush.verticalGradient(0f to lerp(accent, Color.White, 0.48f), 0.16f to lerp(accent, Color.White, 0.22f), 1f to lerp(accent, Color.White, 0.12f)),
                                )
                                .selectable(on, remember { MutableInteractionSource() }, noirHighlight(Color.White.copy(alpha = 0.16f)), role = Role.Tab) { menu = false; onSelect(dest) }
                                .semantics { contentDescription = label },
                            contentAlignment = Alignment.Center,
                        ) { XpIconView(iconOf(dest), 24.dp) }
                    }
                    Spacer(Modifier.width(4.dp))
                    Row(
                        Modifier.fillMaxHeight().background(Brush.verticalGradient(0f to Color(0xFF0C59B9), 0.06f to Color(0xFF139EE9), 0.10f to Color(0xFF18B5F2), 0.19f to Color(0xFF1290E8), 0.63f to Color(0xFF0D8DEA), 0.88f to Color(0xFF0F9EED), 1f to Color(0xFF095BC9)))
                            .drawBehind { drawRect(Color(0xFF1042AF), size = Size(1.dp.toPx(), size.height)); drawRect(Color(0xFF18BBFF), Offset(1.dp.toPx(), 0f), Size(1.dp.toPx(), size.height)) }.padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { Text(clock, style = NoirType.body(13.sp), color = Color.White, maxLines = 1) }
                }
            }
        }
    }
}

@Composable
private fun XpStartMenu(tabs: List<TopDestination>, onPick: (TopDestination?) -> Unit) {
    val accent = Noir.colors.accent
    val main = tabs.filter { it != TopDestination.Settings }
    Column(Modifier.widthIn(max = 340.dp).fillMaxWidth(0.88f).clip(Shape(8.dp)).background(XpPalette.frame(accent)).padding(horizontal = 2.dp)) {
        Row(
            Modifier.fillMaxWidth().height(62.dp).background(Brush.verticalGradient(0f to lerp(accent, Color.White, 0.42f), 0.08f to lerp(accent, Color.White, 0.10f), 0.7f to lerp(accent, Color.White, 0.16f), 1f to lerp(accent, Color.White, 0.05f))).padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(46.dp).clip(Shape(4.dp, 4.dp)).background(Color.White).padding(2.dp)) { XpMark(42f) }
            Text(stringResource(Res.string.app_name), style = xpTitleStyle(18f), color = Color.White)
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFF08A2C), Color.Transparent))))
        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            Column(Modifier.weight(1.15f).fillMaxHeight().background(Color.White).padding(vertical = 6.dp)) {
                main.forEach { dest -> XpMenuRow(iconOf(dest), stringResource(dest.labelRes), 32.dp, true) { onPick(dest) } }
            }
            Column(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFCBE3FF)).drawBehind { drawRect(Color(0xFF95BDEE), size = Size(1.dp.toPx(), size.height)) }.padding(vertical = 6.dp)) {
                if (TopDestination.Settings in tabs) XpMenuRow(XpIcon.Control, stringResource(TopDestination.Settings.labelRes), 24.dp, true) { onPick(TopDestination.Settings) }
                XpShell.logs?.let { logs -> XpMenuRow(XpIcon.Notepad, stringResource(Res.string.logs_title), 24.dp, false) { onPick(null); logs() } }
                XpMenuRow(XpIcon.Computer, xpText("Desktop", "دسکتاپ"), 24.dp, false) { onPick(TopDestination.Home) }
            }
        }
        Row(
            Modifier.fillMaxWidth().height(46.dp).background(Brush.verticalGradient(0f to lerp(accent, Color.White, 0.36f), 0.1f to lerp(accent, Color.White, 0.18f), 1f to lerp(accent, Color.White, 0.06f))).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End,
        ) {
            val toggle = XpShell.toggle
            if (toggle != null) Row(Modifier.clickable(role = Role.Button) { onPick(null); toggle() }.padding(6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Canvas(Modifier.size(24.dp)) {
                    val s = size.width; val tone = if (XpShell.connected) Color(0xFFDD4A28) else Color(0xFF3AA538)
                    drawRoundRect(Brush.linearGradient(listOf(lerp(tone, Color.White, 0.5f), tone)), cornerRadius = CornerRadius(s * 0.16f)); drawRoundRect(Color.White, cornerRadius = CornerRadius(s * 0.16f), style = Stroke(s * 0.05f))
                    drawArc(Color.White, -60f, 300f, false, Offset(s * 0.27f, s * 0.29f), Size(s * 0.46f, s * 0.46f), style = Stroke(s * 0.09f)); drawRect(Color.White, Offset(s * 0.455f, s * 0.18f), Size(s * 0.09f, s * 0.32f))
                }
                Text(stringResource(if (XpShell.connected) Res.string.action_disconnect else Res.string.action_connect), style = NoirType.body(13.sp), color = Color.White)
            }
        }
    }
}

@Composable
private fun XpMenuRow(icon: XpIcon, text: String, size: Dp, bold: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 9.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        XpIconView(icon, size)
        Text(text, style = NoirType.body(13.5.sp, if (bold) FontWeight.Bold else FontWeight.Normal), color = Color(0xFF0B2A5E), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ───────────────────────────── the desktop ─────────────────────────────

@Composable
private fun XpFact(label: String, value: String, onClick: (() -> Unit)? = null, extra: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = NoirType.body(13.5.sp), color = Color.Black, maxLines = 1)
        Spacer(Modifier.width(12.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        if (extra != null) { extra(); Spacer(Modifier.width(7.dp)) }
        Text(value, style = NoirType.body(13.5.sp).copy(textDecoration = if (onClick != null) androidx.compose.ui.text.style.TextDecoration.Underline else null), color = if (onClick != null) XpPalette.link else Color.Black, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
        }
    }
}

@Composable
private fun XpDesktopIcon(icon: XpIcon, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        XpIconView(icon, 42.dp)
        Text(label, style = NoirType.body(12.sp).copy(shadow = Shadow(Color.Black, Offset(2f, 2f), 3f)), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Home: icons on the hill, the status window of the connection, and what came after it. */
@Composable
internal fun XpDesktop(
    ui: com.carbonvpn.app.ui.connection.ConnectionUiState, info: com.carbonvpn.app.data.net.NetworkInfo, showInfo: Boolean,
    active: com.carbonvpn.app.ui.bento.BentoActiveServer?, picks: List<com.carbonvpn.app.ui.bento.BentoServerPick>,
    place: String, status: String, exitCode: String?, originCode: String?, animate: Boolean, padding: androidx.compose.foundation.layout.PaddingValues,
    onToggle: () -> Unit, onBrowse: () -> Unit, onPick: (String) -> Unit, onDetails: () -> Unit, onPing: () -> Unit, onMap: (() -> Unit)?, onSpeed: (() -> Unit)?, onLogs: () -> Unit, onTitle: () -> Unit,
    alerts: @Composable ColumnScope.() -> Unit,
) {
    val live = ui.state == com.carbonvpn.app.domain.model.ConnectionState.Connected
    val busy = ui.state == com.carbonvpn.app.domain.model.ConnectionState.Connecting || ui.state == com.carbonvpn.app.domain.model.ConnectionState.Reconnecting
    val locked = ui.state == com.carbonvpn.app.domain.model.ConnectionState.Disconnecting
    androidx.compose.runtime.SideEffect { XpShell.toggle = onToggle; XpShell.connected = live; XpShell.logs = onLogs }
    var support by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().xpWallpaper(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize().appVerticalScroll(androidx.compose.foundation.rememberScrollState(), padding)
                .padding(top = padding.calculateTopPadding() + 6.dp, bottom = padding.calculateBottomPadding() + 14.dp).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth()) {
                XpDesktopIcon(XpIcon.Net, stringResource(TopDestination.Servers.labelRes), Modifier.weight(1f), onBrowse)
                if (onMap != null) XpDesktopIcon(XpIcon.Globe, stringResource(TopDestination.Map.labelRes), Modifier.weight(1f), onMap)
                if (onSpeed != null) XpDesktopIcon(XpIcon.Clock, stringResource(TopDestination.SpeedTest.labelRes), Modifier.weight(1f), onSpeed)
                XpDesktopIcon(XpIcon.Notepad, stringResource(Res.string.logs_title), Modifier.weight(1f), onLogs)
            }
            XpWindow(xpText("Carbon Status", "وضعیت کربن"), Modifier.clickable(interactionSource = null, indication = null, onClick = onTitle), XpIcon.Net) {
                Column(Modifier.fillMaxWidth().padding(10.dp)) {
                    Row(Modifier.fillMaxWidth().padding(start = 3.dp)) {
                        XpTab(xpText("General", "عمومی"), !support) { support = false }
                        XpTab(xpText("Support", "جزئیات"), support) { support = true }
                    }
                    Column(
                        Modifier.fillMaxWidth().offset(y = (-1).dp).background(Brush.verticalGradient(listOf(Color(0xFFFCFCFE), Color(0xFFF4F3EE)))).border(1.dp, Color(0xFF919B9C)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (support) {
                            XpGroupBox(xpText("Internet connection", "اتصال اینترنت")) {
                                XpFact(stringResource(Res.string.map_ip), if (showInfo) info.ipv4 ?: info.ipv6 ?: "—" else "—")
                                XpFact(stringResource(Res.string.info_location), if (showInfo) listOfNotNull(info.city, info.country).joinToString(", ").ifBlank { "—" } else "—")
                                XpFact(stringResource(Res.string.info_isp), if (showInfo) info.isp ?: "—" else "—")
                                XpFact(stringResource(Res.string.home_ping), info.pingMs?.takeIf { showInfo && it > 0 }?.let { NoirHomeFormat.ms(it) } ?: "—", onPing)
                            }
                            XpButton(xpText("Details…", "بیشتر…"), onDetails, Modifier.align(Alignment.End))
                        } else {
                            Text(xpText("Connection", "اتصال"), style = NoirType.body(13.sp), color = XpPalette.link)
                            XpFact(xpText("Status:", "وضعیت:"), status)
                            if (live) XpFact(xpText("Location:", "مکان:"), place, onDetails) { exitCode?.let { NoirFlag(it, size = 20.dp) } }
                            XpFact(xpText("Duration:", "مدت:"), NoirHomeFormat.elapsed(if (live) ui.elapsedSeconds else 0))
                            XpFact(xpText("Server:", "سرور:"), active?.name ?: "—", onBrowse)
                            if (showInfo && info.pingMs != null) XpFact(xpText("Signal:", "سیگنال:"), NoirHomeFormat.ms(info.pingMs), onPing) { NoirSignal(info.pingMs, height = 13.dp) }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFD0D0BF)))
                            Text(xpText("Activity", "فعالیت"), style = NoirType.body(13.sp), color = XpPalette.link)
                            XpActivity(live, busy, exitCode, originCode, animate, Modifier.fillMaxWidth().height(112.dp))
                            CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    XpBytes(xpText("Sent", "ارسال"), if (live) ui.uploadBps else 0, ui.totalUpload, Alignment.Start, Modifier.weight(1f))
                                    Box(Modifier.width(1.dp).height(40.dp).background(Color(0xFFB9B7A8)))
                                    XpBytes(xpText("Received", "دریافت"), if (live) ui.downloadBps else 0, ui.totalDownload, Alignment.End, Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        XpButton(xpText("Servers…", "سرورها…"), onBrowse, Modifier.weight(1f), height = 50.dp)
                        XpButton(
                            stringResource(if (live) Res.string.action_disconnect else if (busy) Res.string.state_connecting else Res.string.action_connect),
                            onToggle, Modifier.weight(1.6f).tourTarget(TourTargets.CORE), ring = true, enabled = !locked, height = 50.dp, size = 16f,
                        )
                    }
                }
            }
            alerts()
            XpBalloon(live, busy, if (live) place else null, status)
            if (picks.isNotEmpty()) XpWindow(xpText("My Servers", "سرورهای من"), icon = XpIcon.Folder, fill = Color.White) {
                picks.forEach { p ->
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(p.id) }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        XpIconView(XpIcon.Computer, 32.dp)
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = NoirType.body(14.sp), color = Color.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(p.detail, style = NoirType.body(12.sp), color = Color(0xFF6B6E76), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        p.pingMs?.takeIf { it > 0 }?.let { Text(NoirHomeFormat.ms(it), style = NoirType.body(12.5.sp), color = noirPingColor(it)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun XpTab(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(top = if (on) 0.dp else 3.dp).height(if (on) 33.dp else 30.dp).clip(Shape(4.dp))
            .background(if (on) androidx.compose.ui.graphics.SolidColor(Color(0xFFFCFCFE)) else Brush.verticalGradient(listOf(Color.White, Color(0xFFF0F0EA), Color(0xFFE3E1D6))))
            .drawBehind {
                val e = 1.dp.toPx()
                drawRoundRect(Color(0xFF919B9C), Offset(e / 2, e / 2), Size(size.width - e, size.height + 9 * e), CornerRadius(4 * e), style = Stroke(e))
                if (on) { drawRoundRect(Color(0xFFE5972D), size = Size(size.width, 4 * e), cornerRadius = CornerRadius(3 * e)); drawRect(Color(0xFFFFC73C), Offset(e, 1.6f * e), Size(size.width - 2 * e, 1.6f * e)) }
            }
            .selectable(on, interactionSource = null, indication = null, role = Role.Tab, onClick = onClick).padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = NoirType.body(13.sp), color = Color.Black) }
}

@Composable
private fun XpBytes(label: String, bps: Long, total: Long, side: Alignment.Horizontal, modifier: Modifier) {
    val (n, unit) = NoirHomeFormat.rate(bps)
    Column(modifier.padding(horizontal = 6.dp), horizontalAlignment = side) {
        Text(label, style = NoirType.body(12.sp), color = Color(0xFF3B3B3B))
        Text("$n $unit", style = NoirType.body(17.sp, FontWeight.Bold), color = Color.Black, maxLines = 1)
        Text(NoirHomeFormat.bytes(total), style = NoirType.body(11.5.sp), color = Color(0xFF6B6E76), maxLines = 1)
    }
}

/** The balloon from the tray: it says where the world now sees you. */
@Composable
private fun XpBalloon(live: Boolean, busy: Boolean, place: String?, status: String) {
    val head = if (live) xpText("Carbon is now connected", "کربن وصل است") else if (busy) status else xpText("You are not protected", "محافظت خاموش است")
    val rtl = !Noir.latin
    Row(
        Modifier.fillMaxWidth().drawBehind {
            val tail = 13.dp.toPx(); val r = 8.dp.toPx()
            val x = if (rtl) size.width * 0.10f else size.width * 0.90f
            val p = Path().apply {
                addRoundRect(RoundRect(Rect(0f, 0f, size.width, size.height - tail), CornerRadius(r)))
                op(this, Path().apply { moveTo(x - tail * 1.1f, size.height - tail - 2f); lineTo(x, size.height); lineTo(x + tail * 0.15f, size.height - tail - 2f); close() }, androidx.compose.ui.graphics.PathOperation.Union)
            }
            drawPath(p, Color(0xFFFFFFE1)); drawPath(p, Color.Black, style = Stroke(1.dp.toPx()))
        }.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 22.dp),
        verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Canvas(Modifier.padding(top = 2.dp).size(19.dp)) {
            val tone = if (live) Color(0xFF2F62D9) else if (busy) Color(0xFFE2A11A) else Color(0xFFD13A22)
            drawCircle(Brush.radialGradient(listOf(lerp(tone, Color.White, 0.7f), tone), Offset(size.width * 0.35f, size.height * 0.28f), size.width * 0.75f))
            val s = size.width; val t = s * 0.15f
            if (!live && !busy) { drawLine(Color.White, Offset(s * 0.33f, s * 0.33f), Offset(s * 0.67f, s * 0.67f), t); drawLine(Color.White, Offset(s * 0.67f, s * 0.33f), Offset(s * 0.33f, s * 0.67f), t) }
            else { drawCircle(Color.White, t * 0.6f, Offset(s / 2f, s * 0.28f)); drawRect(Color.White, Offset(s / 2f - t / 2f, s * 0.42f), Size(t, s * 0.36f)) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(head, style = NoirType.body(14.sp, FontWeight.Bold), color = Color.Black)
            Text(
                if (place != null) xpText("Sites now see you in $place.", "سایت‌ها شما را در $place می‌بینند.") else if (busy) xpText("Looking for a way through…", "در حال پیدا کردن راه…") else xpText("Press Connect to start.", "برای شروع، اتصال را بزنید."),
                style = NoirType.body(13.sp), color = Color.Black,
            )
        }
    }
}

/** Two computers; pages fly between them while the VPN works. */
@Composable
private fun XpActivity(on: Boolean, busy: Boolean, exit: String?, origin: String?, animate: Boolean, modifier: Modifier) {
    val scene = remember { XpScene() }
    val flags = rememberNoirFlagGrids()
    val c = Noir.colors
    val time by produceState(3.4f, animate, on, busy) {
        if (!animate) return@produceState
        var last = androidx.compose.runtime.withFrameNanos { it }
        while (true) { delay(34); androidx.compose.runtime.withFrameNanos { now -> value += (now - last).coerceAtMost(120_000_000L) / 1e9f; last = now } }
    }
    Canvas(modifier) { scene.draw(this, SkinFrame(time, if (on) 1f else if (busy) 0.8f else 0f, on, busy, exit, origin, flags, null, c)) }
}

/** The design picker's thumbnail: the hill, a window on it, and the bar with its green button. */
@Composable
internal fun XpDesignPreview() {
    val scene = remember { XpScene() }
    val flags = rememberNoirFlagGrids()
    val colors = remember { NoirSkins.colors(com.carbonvpn.app.domain.model.AppDesign.Xp, com.carbonvpn.app.domain.model.NoirPrefs())!! }
    StillArt("xp" to (flags != null), Modifier.paint(painterResource(Res.drawable.xp_hill), contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter)) {
        val w = size.width; val h = size.height; val u = w / 30f
        val l = 2 * u; val t = h * 0.16f; val ww = w - 4 * u; val hh = h * 0.52f; val bar = 3.4f * u
        drawRoundRect(Color(0xFF0855DD), Offset(l, t), Size(ww, hh), CornerRadius(u))
        drawRoundRect(XpPalette.title(BLUE).let { Brush.verticalGradient(listOf(Color(0xFF3A95FF), Color(0xFF0050EE), Color(0xFF0066FF)), t, t + bar) }, Offset(l, t), Size(ww, bar), CornerRadius(u))
        for (k in 0..2) drawRoundRect(if (k == 0) Color(0xFFE0512F) else Color(0xFF4B8FFF), Offset(l + ww - (k + 1) * 2.7f * u, t + 0.6f * u), Size(2.2f * u, 2.2f * u), CornerRadius(0.4f * u))
        drawRect(XpPalette.face, Offset(l + 0.5f * u, t + bar), Size(ww - u, hh - bar - 0.5f * u))
        clipRect(l + u, t + bar + u, l + ww - u, t + hh * 0.70f) {
            inset(l + u, t + bar + u, w - (l + ww - u), h - (t + hh * 0.70f)) { scene.draw(this, SkinFrame(3.4f, 1f, true, false, "NL", "IR", flags, null, colors)) }
        }
        drawRoundRect(Color.White, Offset(l + 2 * u, t + hh * 0.77f), Size(ww - 4 * u, hh * 0.16f), CornerRadius(0.5f * u)); drawRoundRect(XpPalette.ButtonEdge, Offset(l + 2 * u, t + hh * 0.77f), Size(ww - 4 * u, hh * 0.16f), CornerRadius(0.5f * u), style = Stroke(1f))
        val b = 4.6f * u
        drawRect(Brush.verticalGradient(listOf(Color(0xFF4490E6), Color(0xFF235BD6), Color(0xFF1D4EC0)), h - b, h), Offset(0f, h - b), Size(w, b))
        drawRoundRect(Color(0xFF3C9A3A), Offset(-u, h - b), Size(10 * u, b), CornerRadius(1.6f * u)); drawRect(Color(0xFF1290E8), Offset(w - 6 * u, h - b), Size(6 * u, b))
    }
}

internal class XpScene : SkinScene {
    override fun draw(scope: DrawScope, f: SkinFrame) = with(scope) {
        val w = size.width; val h = size.height
        val bar = min(16.dp.toPx(), h * 0.14f)
        val area = h - bar * 1.5f
        val pc = min(w * 0.24f, area * 0.86f)
        val cy = area * 0.54f
        val left = w * 0.17f; val right = w * 0.83f
        computer(left, cy, pc, null, f, home = true)
        computer(right, cy, pc, f.flags?.of(f.exit)?.takeIf { f.level > 0.9f }, f, home = false)
        val a = left + pc * 0.62f; val b = right - pc * 0.62f
        if (f.level > 0.02f) {
            // Pages leave one screen, turn over in the air and land in the other; some come back.
            for (k in 0..3) {
                val p = ((f.t * 0.42f + k / 4f) % 1f)
                val home = k == 2 && f.on
                if (!f.on && p > f.level) continue
                val x = if (home) b + (a - b) * p else a + (b - a) * p
                val y = cy - pc * 0.12f - sin(p * PI.toFloat()) * pc * (if (home) -0.10f else 0.34f)
                rotate((p - 0.5f) * (if (home) -46f else 46f), Offset(x, y)) { page(x, y, pc * 0.24f, min(1f, min(p, 1f - p) * 7f), home, f.colors.accent) }
            }
        } else {
            var x = a
            while (x < b) { drawRect(Color(0xFFA7A392), Offset(x, cy), Size(pc * 0.06f, pc * 0.025f)); x += pc * 0.11f }
            val m = Offset((a + b) / 2f, cy); val r = pc * 0.18f
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFF9A80), Color(0xFFC92A12)), Offset(m.x - r * 0.3f, m.y - r * 0.4f), r * 1.4f), r, m); drawCircle(Color.White, r * 0.94f, m, style = Stroke(r * 0.1f))
            drawLine(Color.White, Offset(m.x - r * 0.4f, m.y - r * 0.4f), Offset(m.x + r * 0.4f, m.y + r * 0.4f), r * 0.24f); drawLine(Color.White, Offset(m.x + r * 0.4f, m.y - r * 0.4f), Offset(m.x - r * 0.4f, m.y + r * 0.4f), r * 0.24f)
        }
        // The green blocks: they run while it works, and fill the box when it is done.
        val py = h - bar
        drawRoundRect(Color.White, Offset(0f, py), Size(w, bar), CornerRadius(bar * 0.22f)); drawRoundRect(Color(0xFF686868), Offset(0f, py), Size(w, bar), CornerRadius(bar * 0.22f), style = Stroke(1.dp.toPx()))
        val n = 30; val inset = bar * 0.18f; val cell = (w - 2 * inset) / n
        for (i in 0 until n) {
            val lit = if (f.on) i < f.level * n + 0.01f else f.connecting && abs(i - ((f.t * 13f) % (n + 8) - 4)) < 3f
            if (lit) drawRect(Brush.verticalGradient(0f to Color(0xFFB9F2B0), 0.35f to Color(0xFF3FCB35), 0.75f to Color(0xFF2FB027), 1f to Color(0xFF8BE083), startY = py + inset, endY = py + bar - inset), Offset(inset + i * cell, py + inset), Size(cell * 0.80f, bar - 2 * inset))
        }
    }

    private fun DrawScope.page(x: Float, y: Float, s: Float, alpha: Float, sealed: Boolean, accent: Color) {
        val w = s; val h = s * 1.25f; val l = x - w / 2f; val t = y - h / 2f; val fold = w * 0.3f
        drawRect(Color.Black.copy(alpha = 0.16f * alpha), Offset(l + w * 0.07f, t + w * 0.08f), Size(w, h))
        val p = Path().apply { moveTo(l, t); lineTo(l + w - fold, t); lineTo(l + w, t + fold); lineTo(l + w, t + h); lineTo(l, t + h); close() }
        drawPath(p, Color.White.copy(alpha = alpha)); drawPath(p, Color(0xFF6F8DB8).copy(alpha = alpha), style = Stroke(w * 0.05f))
        drawPath(Path().apply { moveTo(l + w - fold, t); lineTo(l + w - fold, t + fold); lineTo(l + w, t + fold); close() }, Color(0xFFBFD2EE).copy(alpha = alpha))
        for (k in 0..3) drawRect((if (sealed) Color(0xFF3FA437) else accent).copy(alpha = alpha * 0.75f), Offset(l + w * 0.18f, t + h * (0.38f + k * 0.14f)), Size(w * (if (k == 3) 0.4f else 0.64f), h * 0.05f))
    }

    /** A big beige monitor on its foot; [flag] fills the screen once someone answers from there. */
    private fun DrawScope.computer(cx: Float, cy: Float, s: Float, flag: ByteArray?, f: SkinFrame, home: Boolean) {
        val w = s; val h = s * 0.84f; val l = cx - w / 2f; val t = cy - h * 0.62f
        drawOval(Color.Black.copy(alpha = 0.14f), Offset(cx - w * 0.5f, t + h * 1.17f), Size(w, h * 0.14f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFD9D4BE), Color(0xFFAFA98F)), t + h, t + h * 1.25f), Offset(cx - w * 0.14f, t + h * 0.96f), Size(w * 0.28f, h * 0.2f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF7F4E6), Color(0xFFC9C3AA)), t + h * 1.1f, t + h * 1.25f), Offset(cx - w * 0.32f, t + h * 1.12f), Size(w * 0.64f, h * 0.12f), CornerRadius(h * 0.05f))
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFBF8EC), Color(0xFFD9D4BE), Color(0xFFBDB79D)), Offset(l, t), Offset(l + w, t + h)), Offset(l, t), Size(w, h), CornerRadius(s * 0.07f))
        drawRoundRect(Color(0xFF8E896F), Offset(l, t), Size(w, h), CornerRadius(s * 0.07f), style = Stroke(s * 0.014f))
        val m = s * 0.085f
        val sl = l + m; val st = t + m; val sw = w - 2 * m; val sh = h - 2.5f * m
        val glass = Path().apply { addRoundRect(RoundRect(Rect(sl, st, sl + sw, st + sh), CornerRadius(s * 0.04f))) }
        clipPath(glass) {
            if (home) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF3B78DB), Color(0xFFBBD9F8)), st, st + sh * 0.7f), Offset(sl, st), Size(sw, sh))
                drawOval(Color(0xFF6DB338), Offset(sl - sw * 0.2f, st + sh * 0.62f), Size(sw * 1.5f, sh * 0.8f))
                drawRect(Color(0xFF2458CF), Offset(sl, st + sh * 0.9f), Size(sw, sh * 0.1f)); drawRect(Color(0xFF3B9A34), Offset(sl, st + sh * 0.9f), Size(sw * 0.24f, sh * 0.1f))
            } else if (flag != null && f.flags != null) {
                val cols = f.flags.cols; val rows = f.flags.rows; val cw = sw / cols; val ch = sh / rows
                for (i in 0 until cols) {
                    val wave = sin(i * 0.5f - f.t * 3.4f)
                    for (j in 0 until rows) {
                        val c = flagCell(flag, cols, i, j)
                        drawRect(if (wave > 0) lerp(c, Color.White, wave * 0.16f) else lerp(c, Color.Black, -wave * 0.16f), Offset(sl + i * cw, st + j * ch), Size(cw + 1f, ch + 1f))
                    }
                }
            } else {
                drawRect(Color(0xFF10131A), Offset(sl, st), Size(sw, sh))
                // Waiting: three lights that run, as when such a machine starts.
                if (f.connecting) for (k in 0..2) { val p = ((f.t * 0.7f + k * 0.12f) % 1.3f); if (p < 1f) drawRect(Color(0xFF4F86F0), Offset(sl + sw * (0.18f + p * 0.56f), st + sh * 0.56f), Size(sw * 0.07f, sh * 0.09f)) }
            }
            drawPath(Path().apply { moveTo(sl, st); lineTo(sl + sw * 0.62f, st); lineTo(sl + sw * 0.28f, st + sh); lineTo(sl, st + sh); close() }, Color.White.copy(alpha = 0.10f))
        }
        drawPath(glass, Color(0xFF4B4838), style = Stroke(s * 0.016f))
        drawCircle(if (home || f.on) Color(0xFF39D02C) else if (f.connecting) Color(0xFFFFB52B) else Color(0xFF8E896F), s * 0.018f, Offset(l + w - m * 1.3f, t + h - m * 0.72f))
    }
}

/** Glossy and red, on the page of a dialog. */
@Composable
internal fun XpHeart(beat: State<Float>, modifier: Modifier) {
    val accent = Noir.colors.accent
    Canvas(modifier.height(190.dp)) {
        val w = min(size.width * 0.78f, 300.dp.toPx()); val h = size.height * 0.92f
        val l = (size.width - w) / 2f; val t = (size.height - h) / 2f; val bar = 30.dp.toPx()
        drawRoundRect(Color.Black.copy(alpha = 0.18f), Offset(l + 5.dp.toPx(), t + 6.dp.toPx()), Size(w, h), CornerRadius(7.dp.toPx()))
        drawRoundRect(accent, Offset(l, t), Size(w, h), CornerRadius(7.dp.toPx()))
        drawRoundRect(Brush.verticalGradient(0f to lerp(accent, Color.White, 0.42f), 0.12f to lerp(accent, Color.White, 0.14f), 0.5f to accent, 1f to lerp(accent, Color.Black, 0.2f), startY = t, endY = t + bar), Offset(l, t), Size(w, bar), CornerRadius(7.dp.toPx()))
        val e = 3.dp.toPx()
        drawRect(Color(0xFFECE9D8), Offset(l + e, t + bar), Size(w - 2 * e, h - bar - e))
        val s = bar * 0.64f; val bx = l + w - s - bar * 0.18f; val by = t + (bar - s) / 2f
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF0A08C), Color(0xFFD8472B)), Offset(bx, by), Offset(bx + s, by + s)), Offset(bx, by), Size(s, s), CornerRadius(s * 0.16f))
        drawRoundRect(Color.White, Offset(bx, by), Size(s, s), CornerRadius(s * 0.16f), style = Stroke(s * 0.06f))
        drawLine(Color.White, Offset(bx + s * 0.3f, by + s * 0.3f), Offset(bx + s * 0.7f, by + s * 0.7f), s * 0.12f); drawLine(Color.White, Offset(bx + s * 0.7f, by + s * 0.3f), Offset(bx + s * 0.3f, by + s * 0.7f), s * 0.12f)
        val q = beat.value; val pump = 1f + 0.07f * (sin(q * 4 * PI.toFloat()).coerceAtLeast(0f)) * (1f - q)
        val r = (h - bar) * 0.30f * pump; val c = Offset(size.width / 2f, t + bar + (h - bar) * 0.47f)
        val heart = Path().apply {
            moveTo(c.x, c.y + r * 1.05f)
            cubicTo(c.x - r * 1.75f, c.y - r * 0.05f, c.x - r * 1.05f, c.y - r * 1.35f, c.x, c.y - r * 0.45f)
            cubicTo(c.x + r * 1.05f, c.y - r * 1.35f, c.x + r * 1.75f, c.y - r * 0.05f, c.x, c.y + r * 1.05f); close()
        }
        drawOval(Color.Black.copy(alpha = 0.13f), Offset(c.x - r * 0.8f, c.y + r * 1.12f), Size(r * 1.6f, r * 0.22f))
        drawPath(heart, Brush.radialGradient(listOf(Color(0xFFFF8A78), Color(0xFFE2281C), Color(0xFF9E0F0A)), Offset(c.x - r * 0.4f, c.y - r * 0.5f), r * 1.9f))
        clipPath(heart) { drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.75f), Color.White.copy(alpha = 0.05f)), c.y - r, c.y - r * 0.05f), Offset(c.x - r * 1.05f, c.y - r * 0.98f), Size(r * 2.1f, r * 0.95f)) }
        drawPath(heart, Color(0xFF7A0B07), style = Stroke(1.2.dp.toPx()))
    }
}
