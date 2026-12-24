package com.carbonvpn.app.ui.noir

import androidx.compose.ui.text.font.FontWeight
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.carbonluna_bold
import com.carbonvpn.app.shared.resources.carbonluna_regular
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.carbonvpn.app.domain.model.AppDesign
import com.carbonvpn.app.domain.model.NoirAccent
import com.carbonvpn.app.domain.model.NoirBoard
import com.carbonvpn.app.domain.model.NoirHero
import com.carbonvpn.app.domain.model.NoirPrefs
import com.carbonvpn.app.ui.theme.LocalMotionBudget
import com.carbonvpn.app.ui.theme.MotionBudget
import com.carbonvpn.app.ui.theme.geistMonoFamily
import com.carbonvpn.app.ui.theme.carbonTermFamily
import kotlinx.coroutines.isActive
import kotlin.math.exp
import kotlin.math.min

/**
 * Designs that keep Noir's pages and dress them anew: their own colours, corners, letters and a living
 * picture on Home. Adding one means a [NoirSkin] here, a scene, and a name.
 */
@Immutable
class NoirSkin(
    val ground: Color, val raised: Color, val raised2: Color, val raised3: Color, val line: Color, val line2: Color,
    val text: Color, val text2: Color, val text3: Color,
    val good: Color, val warn: Color, val bad: Color,
    val corner: Int,
    /** The first is the skin's own colour; the person can choose another. */
    val accents: Map<NoirAccent, Color>,
    val dark: Boolean = true,
    /** The colour of the main button, where it is not the accent. */
    val go: Color? = null,
)

object NoirSkins {
    private val ascii = NoirSkin(
        ground = Color(0xFF050805), raised = Color(0xFF0A100B), raised2 = Color(0xFF111A12), raised3 = Color(0xFF1B2A1D),
        line = Color(0xFF1E3022), line2 = Color(0xFF32513A),
        text = Color(0xFFDDF5E0), text2 = Color(0xFF8DB596), text3 = Color(0xFF557A5E),
        good = Color(0xFF5CF27E), warn = Color(0xFFFFC857), bad = Color(0xFFFF6B5E), corner = 0,
        accents = linkedMapOf(
            NoirAccent.Chalk to Color(0xFF5CF27E), NoirAccent.Gold to Color(0xFFFFB627), NoirAccent.Ice to Color(0xFF6FD6FF),
            NoirAccent.Rose to Color(0xFFFF8AC6), NoirAccent.Ember to Color(0xFFFF7A45), NoirAccent.Lime to Color(0xFFF1F5EE),
        ),
    )
    fun of(design: AppDesign): NoirSkin? = when (design) {
        AppDesign.Ascii -> ascii
        AppDesign.Xp -> XpPalette.skin
        else -> null
    }

    fun accentsOf(design: AppDesign, p: NoirPrefs): Map<NoirAccent, Color> = of(design)?.accents ?: if (p.world == com.carbonvpn.app.domain.model.ArcadeWorld.Blocks) CraftPalette.accents else ArcadePalette.accents

    fun chosen(design: AppDesign, p: NoirPrefs): NoirAccent = p.accent.takeIf { it in accentsOf(design, p) } ?: NoirAccent.Chalk

    fun colors(design: AppDesign, p: NoirPrefs): NoirColors? {
        val s = of(design) ?: return null
        val accent = s.accents.getValue(chosen(design, p))
        return NoirColors(
            ground = s.ground, raised = s.raised, raised2 = s.raised2, raised3 = s.raised3, line = s.line, line2 = s.line2,
            text = s.text, text2 = s.text2, text3 = s.text3,
            accent = accent, onAccent = if (s.dark) NoirPalette.onColor(accent) else Color.White, chalk = s.go ?: accent, onChalk = if (s.go != null) Color.White else NoirPalette.onColor(accent),
            amber = s.warn, idle = s.text3, good = s.good, warn = s.warn, bad = s.bad,
            sheet = lerp(s.ground, s.raised, 0.75f), menu = s.raised2, scrim = Color.Black.copy(alpha = if (s.dark) 0.66f else 0.4f), dark = s.dark,
        )
    }

    /** What the person chose for Noir, less what would undo the skin. */
    fun prefs(design: AppDesign, p: NoirPrefs): NoirPrefs {
        val s = of(design) ?: return p
        return p.copy(corners = s.corner, glow = false, flagGlow = false, tilt = false, hero = NoirHero.Flag, board = NoirBoard.Flap, blur = p.blur && design != AppDesign.Xp, connect = if (design == AppDesign.Xp) com.carbonvpn.app.domain.model.NoirConnect.Pill else p.connect)
    }
}

@Composable
internal fun rememberSkinFonts(design: AppDesign, language: String): NoirFonts {
    val fa = language == "fa"
    val mono = geistMonoFamily()
    if (design == AppDesign.Xp) {
        val plain = lunaFamily()
        return remember(plain) { NoirFonts(display = plain, wide = plain, body = plain, mono = plain, trueMono = false) }
    }
    // Geist Mono has no Persian; Carbon Term is drawn to its line and has its Latin letters.
    val body = if (fa) carbonTermFamily() else mono
    return remember(body, mono) { NoirFonts(display = body, wide = body, body = body, mono = mono, trueMono = true) }
}

@Composable
internal fun skinTypography(design: AppDesign, language: String): FontFamily = rememberSkinFonts(design, language).body

/** The XP design's letters: close to what its windows were set in, Persian included. */
@Composable
internal fun lunaFamily(): FontFamily = FontFamily(
    org.jetbrains.compose.resources.Font(Res.font.carbonluna_regular, FontWeight.Normal),
    org.jetbrains.compose.resources.Font(Res.font.carbonluna_regular, FontWeight.Medium),
    org.jetbrains.compose.resources.Font(Res.font.carbonluna_bold, FontWeight.SemiBold),
    org.jetbrains.compose.resources.Font(Res.font.carbonluna_bold, FontWeight.Bold),
    org.jetbrains.compose.resources.Font(Res.font.carbonluna_bold, FontWeight.ExtraBold),
)

/** What a scene is told on every frame. */
internal class SkinFrame(
    /** Seconds; stands still when motion is off. */
    val t: Float,
    /** 0 off, up to 0.82 while connecting, 1 connected; it glides between them. */
    val level: Float,
    val on: Boolean,
    val connecting: Boolean,
    val exit: String?,
    val origin: String?,
    val flags: NoirFlagGrids?,
    val globe: NoirGlobeDots?,
    val colors: NoirColors,
)

internal interface SkinScene {
    fun draw(scope: DrawScope, f: SkinFrame)
}

@Composable
internal fun rememberSkinScene(design: AppDesign): SkinScene {
    if (design == AppDesign.Xp) return remember { XpScene() }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val mono = geistMonoFamily()
    return remember(mono) { AsciiScene(measurer, mono) }
}

/** Home's picture in a skin: the scene, a shade under the words, and a frame. */
@Composable
internal fun SkinHero(
    design: AppDesign,
    on: Boolean,
    connecting: Boolean,
    exitCode: String?,
    originCode: String?,
    animate: Boolean,
    height: Dp,
    clickLabel: String,
    onClick: () -> Unit,
    modifier: Modifier,
    overlay: @Composable BoxScope.() -> Unit,
) {
    val look = LocalNoirLook.current
    val c = look.colors
    val scene = rememberSkinScene(design)
    val flags = rememberNoirFlagGrids()
    val globe = rememberNoirGlobeDots()
    var visible by remember { mutableStateOf(true) }
    var frame by remember { mutableStateOf(SkinPulse(0f, if (on) 1f else 0f)) }
    val running = animate && !look.motion.reduced && visible
    val throttled = LocalMotionBudget.current == MotionBudget.Throttled
    val speed = look.motion.speed
    LaunchedEffect(on, connecting, running, throttled, speed) {
        if (!running) {
            frame = SkinPulse(frame.t, if (on) 1f else if (connecting) 0.5f else 0f)
            return@LaunchedEffect
        }
        // Quick enough to look alive, slow enough to leave the battery alone; a phone that is hot gets half.
        val busy = connecting || on != (frame.level > 0.98f)
        val gap = (if (busy) 33_000_000L else 50_000_000L) * (if (throttled) 2 else 1)
        var last = withFrameNanos { it }
        while (isActive) {
            // Sleep until it is time: asking for every frame would keep the whole page awake.
            kotlinx.coroutines.delay(gap / 1_000_000L - 6L)
            withFrameNanos { now ->
                val dt = min((now - last) / 1_000_000_000f, 0.12f)
                last = now
                val to = if (on) 1f else if (connecting) 0.82f else 0f
                // Nobody knows how long connecting takes, so the last stretch waits for the real thing.
                val rate = if (on) 3.2f else if (connecting) 0.55f else 3.6f
                val level = frame.level + (to - frame.level) * (1f - exp(-dt * rate))
                frame = SkinPulse(frame.t + dt * speed, if (kotlin.math.abs(to - level) < 0.004f) to else level)
            }
        }
    }
    val shape = NoirShapes.card()
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .onGloballyPositioned { val b = it.boundsInWindow(); visible = b.width > 1f && b.height > 1f }
            .clip(shape)
            .background(c.raised)
            .clickable(remember { MutableInteractionSource() }, noirHighlight(), role = Role.Button, onClickLabel = clickLabel, onClick = onClick)
            .border(noirHair, c.line2, shape),
    ) {
        // In a layer of its own: while the page scrolls the picture is moved, not painted again.
        Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
            val p = frame
            scene.draw(this, SkinFrame(p.t, p.level, on, connecting, exitCode, originCode, flags, globe, c))
            if (c.dark && design != AppDesign.Ascii) drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to c.ground.copy(alpha = 0.94f), startY = size.height * 0.56f, endY = size.height * 0.92f))
        }
        overlay()
    }
}

private class SkinPulse(val t: Float, val level: Float)

/** The design picker's thumbnail: the scene, connected, over a button and the dock. */
@Composable
internal fun SkinDesignPreview(design: AppDesign) {
    if (design == AppDesign.Xp) { XpDesignPreview(); return }
    val c = remember(design) { NoirSkins.colors(design, NoirPrefs())!! }
    val corner = NoirSkins.of(design)!!.corner
    val scene = rememberSkinScene(design)
    val flags = rememberNoirFlagGrids()
    val globe = rememberNoirGlobeDots()
    StillArt(Triple(design, flags != null, globe != null), Modifier.background(c.ground)) {
        val art = size.height * 0.58f
        clipRect(0f, 0f, size.width, art) {
            inset(0f, 0f, 0f, size.height - art) { scene.draw(this, SkinFrame(3.4f, 1f, true, false, "NL", "IR", flags, globe, c)) }
        }
        val u = size.width / 30f
        fun bar(x: Float, y: Float, w: Float, h: Float, color: Color) = drawRoundRect(
            color, Offset(x * u, y), Size(w * u, h * u),
            androidx.compose.ui.geometry.CornerRadius(min(corner / 26f, 1f) * h * u / 2f),
        )
        bar(3f, art + 3 * u, 24f, 5f, c.accent)
        bar(3f, art + 10 * u, 24f, 4f, c.raised2)
        bar(3f, size.height - 7 * u, 24f, 5f, c.raised3)
        bar(4f, size.height - 6 * u, 6f, 3f, c.accent)
    }
}

/** A cell of a flag's grid, or null outside it. */
internal fun flagCell(flag: ByteArray, cols: Int, col: Int, row: Int): Color {
    val i = (row * cols + col) * 3
    return Color(flag[i].toInt() and 0xFF, flag[i + 1].toInt() and 0xFF, flag[i + 2].toInt() and 0xFF)
}

/** The same scatter every time. */
internal fun scatter(i: Int, salt: Int): Float {
    var h = i * 374761393 + salt * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    return ((h xor (h ushr 16)) and 0x7FFFFFFF) / 2147483647f
}
