package com.carbonvpn.app.ui.noir

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.domain.model.NoirAccent
import com.carbonvpn.app.domain.model.NoirBoard
import com.carbonvpn.app.domain.model.NoirConnect
import com.carbonvpn.app.domain.model.NoirHero
import com.carbonvpn.app.domain.model.NoirPrefs
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.carbonpixel_bold
import com.carbonvpn.app.shared.resources.carbonpixel_regular
import com.carbonvpn.app.ui.theme.PixelMode
import com.carbonvpn.app.ui.theme.RoundedCornerShape
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.Font
import kotlin.math.max
import kotlin.math.min

/**
 * The pixel-art design. It is Noir's layout (so every page of the app has it) in another skin: a
 * sixteen-colour palette, stepped corners, 12 by 12 icons, a pixel typeface, and on Home a wall with
 * a tunnel under it instead of the flag.
 */
object ArcadePalette {
    val night = Color(0xFF0D1020)
    val navy = Color(0xFF1D2B53)
    val plum = Color(0xFF7E2553)
    val forest = Color(0xFF008751)
    val brick = Color(0xFFAB5236)
    val slate = Color(0xFF5F574F)
    val silver = Color(0xFFC2C3C7)
    val cream = Color(0xFFFFF1E8)
    val red = Color(0xFFFF004D)
    val orange = Color(0xFFFFA300)
    val yellow = Color(0xFFFFEC27)
    val green = Color(0xFF00E436)
    val blue = Color(0xFF29ADFF)
    val haze = Color(0xFF83769C)
    val pink = Color(0xFFFF77A8)
    val peach = Color(0xFFFFCCAA)

    /** Noir's accent names in this palette; its white becomes the yellow of a coin. */
    val accents: Map<NoirAccent, Color> = linkedMapOf(
        NoirAccent.Chalk to yellow,
        NoirAccent.Ember to orange,
        NoirAccent.Rose to pink,
        NoirAccent.Ice to blue,
        NoirAccent.Lime to green,
        NoirAccent.Gold to peach,
        NoirAccent.Violet to Color(0xFFB4A0FF),
    )

    fun accentOf(p: NoirPrefs): Color = if (p.world == com.carbonvpn.app.domain.model.ArcadeWorld.Blocks) CraftPalette.accents[p.accent] ?: CraftPalette.grass else when (p.accent) {
        NoirAccent.Custom -> Color(p.customAccent).copy(alpha = 1f)
        NoirAccent.Mint -> green
        else -> accents[p.accent] ?: yellow
    }

    fun of(p: NoirPrefs): NoirColors {
        val accent = accentOf(p)
        if (p.world == com.carbonvpn.app.domain.model.ArcadeWorld.Blocks) return CraftPalette.of(accent)
        return NoirColors(
            ground = night,
            raised = Color(0xFF171C36),
            raised2 = Color(0xFF212848),
            raised3 = Color(0xFF2E3760),
            line = Color(0xFF2E3760),
            line2 = Color(0xFF47527F),
            text = cream,
            text2 = Color(0xFFB9BACB),
            text3 = Color(0xFF8A80A8),
            accent = accent,
            onAccent = NoirPalette.onColor(accent),
            chalk = cream,
            onChalk = night,
            amber = orange,
            idle = haze,
            good = green,
            warn = orange,
            bad = Color(0xFFFF4D7A),
            sheet = Color(0xFF131730),
            menu = Color(0xFF212848),
            scrim = Color.Black.copy(alpha = 0.66f),
        )
    }

    /** Noir's choices that make sense on a pixel grid; the soft ones (glow, blur, tilt) go. */
    fun prefs(p: NoirPrefs): NoirPrefs = p.copy(
        corners = if (p.world == com.carbonvpn.app.domain.model.ArcadeWorld.Blocks) 6 else 14,
        glow = false,
        flagGlow = false,
        tilt = false,
        blur = false,
        hero = NoirHero.Flag,
        board = NoirBoard.Flap,
        connect = if (p.connect == NoirConnect.Ring) NoirConnect.Pill else p.connect,
    )
}

@Composable
fun rememberArcadeFonts(): NoirFonts {
    val family = pixelFamily()
    return remember(family) { NoirFonts(display = family, wide = family, body = family, mono = family, trueMono = true) }
}

@Composable
fun pixelFamily(): androidx.compose.ui.text.font.FontFamily = androidx.compose.ui.text.font.FontFamily(
    Font(Res.font.carbonpixel_regular, FontWeight.Normal),
    Font(Res.font.carbonpixel_regular, FontWeight.Medium),
    Font(Res.font.carbonpixel_bold, FontWeight.SemiBold),
    Font(Res.font.carbonpixel_bold, FontWeight.Bold),
    Font(Res.font.carbonpixel_bold, FontWeight.ExtraBold),
)

/** Noir's thinnest line: a hair, or a whole pixel in the pixel-art design. */
internal val noirHair: Dp get() = if (PixelMode.on) 2.dp else 1.dp

/** A rounded bar or knob, with stepped corners in the pixel-art design. */
internal fun DrawScope.drawCorners(
    color: Color,
    topLeft: Offset = Offset.Zero,
    size: Size = Size(this.size.width - topLeft.x, this.size.height - topLeft.y),
    cornerRadius: CornerRadius = CornerRadius.Zero,
    style: DrawStyle = Fill,
) {
    if (!PixelMode.on || PixelMode.craft || size.width <= 0f || size.height <= 0f) {
        val most = 6.dp.toPx()
        drawRoundRect(color, topLeft, size, if (com.carbonvpn.app.ui.theme.SkinShape.square || PixelMode.craft) CornerRadius.Zero else if (com.carbonvpn.app.ui.theme.SkinShape.xp && cornerRadius.x > most) CornerRadius(most) else cornerRadius, style)
        return
    }
    val outline = com.carbonvpn.app.ui.theme.PixelCornerShape(
        androidx.compose.foundation.shape.CornerSize(cornerRadius.x),
        androidx.compose.foundation.shape.CornerSize(cornerRadius.x),
        androidx.compose.foundation.shape.CornerSize(cornerRadius.x),
        androidx.compose.foundation.shape.CornerSize(cornerRadius.x),
        PixelMode.unit,
    ).createOutline(size, layoutDirection, this)
    translate(topLeft.x, topLeft.y) { drawOutline(outline, color, style = style) }
}

/** The raised edge of an old game's button: light on top, dark below. Nothing in the other designs. */
internal fun Modifier.pixelBevel(): Modifier = if (com.carbonvpn.app.ui.theme.SkinShape.xp) xpGloss() else if (PixelMode.craft) craftFace() else if (!PixelMode.on) this else drawWithContent {
    drawContent()
    val u = PixelMode.unit
    drawRect(Color.White.copy(alpha = 0.34f), size = Size(size.width, u))
    drawRect(Color.Black.copy(alpha = 0.3f), topLeft = Offset(0f, size.height - u * 1.5f), size = Size(size.width, u * 1.5f))
}

/** Fireworks belong to a connection that was just made, not to one found open. */
private fun connectingBefore(dug: Float) = dug < 0.95f

/** Home's picture: a wall in the way, and a tunnel dug under it while the VPN connects. */
@Composable
internal fun ArcadeHero(
    on: Boolean,
    connecting: Boolean,
    exitCode: String?,
    animate: Boolean,
    height: Dp,
    clickLabel: String,
    onClick: () -> Unit,
    modifier: Modifier,
    overlay: @Composable BoxScope.() -> Unit,
) {
    val look = LocalNoirLook.current
    val c = look.colors
    val running = animate && !look.motion.reduced
    var visible by remember { mutableStateOf(true) }
    var tick by remember { mutableIntStateOf(0) }
    var dug by remember { mutableStateOf(if (on) 1f else 0f) }
    // Ticks since the tunnel opened, for the fireworks; none for one that was open already.
    var party by remember { mutableIntStateOf(PARTY_OVER) }
    var before by remember { mutableStateOf(on) }
    if (before != on) { before = on; party = if (on && connectingBefore(dug)) 0 else PARTY_OVER }
    LaunchedEffect(on, connecting, running, visible) {
        if (!running) {
            dug = if (on) 1f else if (connecting) 0.5f else 0f
            return@LaunchedEffect
        }
        if (!visible) return@LaunchedEffect
        while (true) {
            tick++
            if (on && dug >= 1f && party < PARTY_OVER) party++
            dug = when {
                on -> min(1f, dug + 0.07f)
                // Nobody knows how long connecting takes, so the last stretch waits for the real thing.
                connecting -> dug + (0.82f - dug).coerceAtLeast(0f) * 0.038f
                else -> max(0f, dug - 0.12f)
            }
            delay(if (on || connecting || dug > 0f) 70L else 110L)
        }
    }
    val flags = rememberNoirFlagGrids()
    val world = look.prefs.world
    val shape = NoirShapes.card()
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .onGloballyPositioned { val b = it.boundsInWindow(); visible = b.width > 1f && b.height > 1f }
            .clip(shape)
            .background(ArcadePalette.navy)
            .clickable(remember { MutableInteractionSource() }, noirHighlight(), role = Role.Button, onClickLabel = clickLabel, onClick = onClick)
            .border(noirHair, c.line2, shape),
    ) {
        var area by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
        val stage by androidx.compose.runtime.produceState(PixelStages.peek(world, area), world, area) { value = PixelStages.of(world, area) }
        Spacer(
            Modifier.fillMaxSize().onSizeChanged { area = it }.drawWithCache {
                onDrawBehind { stage?.draw(this, tick, dug, on, connecting, party, flags?.of(exitCode), flags?.cols ?: 24, flags?.rows ?: 15, c.accent, c.onAccent) }
            },
        )
        overlay()
    }
}

/** The design picker's thumbnail. */
@Composable
internal fun ArcadeDesignPreview() {
    val flags = rememberNoirFlagGrids()
    StillArt("arcade" to (flags != null), Modifier.background(ArcadePalette.night)) {
        val scene = size.height * 0.56f
        val wide = size.width * 1.5f
        // The middle of the scene, a little enlarged: the wall and the flag.
        clipRect(0f, 0f, size.width, scene) {
            translate(size.width - wide, 0f) {
                inset(0f, 0f, size.width - wide, size.height - scene) {
                    ArcadeStage(size).draw(this, 4, 1f, on = true, connecting = false, party = PARTY_OVER, flag = flags?.of("NL"), flagCols = flags?.cols ?: 24, flagRows = flags?.rows ?: 15, accent = ArcadePalette.yellow, onAccent = ArcadePalette.night)
                }
            }
        }
        val u = size.width / 30f
        fun bar(x: Int, y: Float, w: Int, h: Int, color: Color) {
            drawRect(color, Offset(x * u + u, y), Size((w - 2) * u, h * u)); drawRect(color, Offset(x * u, y + u), Size(w * u, (h - 2) * u))
        }
        bar(3, scene + 3 * u, 24, 5, ArcadePalette.yellow)
        bar(3, scene + 10 * u, 24, 4, Color(0xFF212848))
        bar(3, size.height - 7 * u, 24, 5, Color(0xFF2E3760)); bar(4, size.height - 6 * u, 6, 3, ArcadePalette.cream)
    }
}

/** The pixel-art design's one choice: its bright colour. */
@Composable
internal fun ArcadeColorRow(s: com.carbonvpn.app.domain.model.AppSettings, onUpdate: ((com.carbonvpn.app.domain.model.AppSettings) -> com.carbonvpn.app.domain.model.AppSettings) -> Unit) {
    val fa = androidx.compose.ui.text.intl.Locale.current.language == "fa"
    val design = s.appDesign
    val accents = NoirSkins.accentsOf(design, s.noir)
    val chosen = NoirSkins.chosen(design, s.noir)
    com.carbonvpn.app.ui.settings.SettingsSegment {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (design == com.carbonvpn.app.domain.model.AppDesign.Arcade) ArcadeWorldRow(s.noir.world, fa) { world -> onUpdate { it.copy(noir = it.noir.copy(world = world)) } }
            Text(if (fa) "رنگ" else "Colour", style = NoirType.body(16.sp, FontWeight.Medium), color = Noir.colors.text)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                accents.forEach { (accent, color) ->
                    val on = accent == chosen
                    val shape = RoundedCornerShape(8.dp)
                    Box(
                        Modifier.size(38.dp).border(if (on) 3.dp else 0.dp, if (on) Noir.colors.text else Color.Transparent, shape)
                            .padding(6.dp).background(color, shape)
                            .selectable(on, role = Role.RadioButton) { onUpdate { it.copy(noir = it.noir.copy(accent = accent)) } },
                    )
                }
            }
        }
    }
}
