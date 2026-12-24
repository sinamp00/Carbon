@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.carbonvpn.app.ui.update

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.carbonvpn.app.data.update.UpdateChecker
import com.carbonvpn.app.data.update.UpdateInfo
import com.carbonvpn.app.domain.model.AppDesign
import com.carbonvpn.app.platform.AppInfo
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.update_action_later
import com.carbonvpn.app.shared.resources.update_action_update
import com.carbonvpn.app.shared.resources.update_available_title
import com.carbonvpn.app.shared.resources.update_downloading
import com.carbonvpn.app.shared.resources.update_failed
import com.carbonvpn.app.shared.resources.update_open_page
import com.carbonvpn.app.shared.resources.update_verifying
import com.carbonvpn.app.shared.resources.update_whats_new
import com.carbonvpn.app.ui.bento.Bento
import com.carbonvpn.app.ui.bento.BentoType
import com.carbonvpn.app.ui.format.ltrIsolate
import com.carbonvpn.app.ui.glass.Glass
import com.carbonvpn.app.ui.glass.GlassIcons
import com.carbonvpn.app.ui.glass.GlassType
import com.carbonvpn.app.ui.glass.glassHighlight
import com.carbonvpn.app.ui.glass.glassPress
import com.carbonvpn.app.ui.noir.ArcadePalette
import com.carbonvpn.app.ui.noir.Noir
import com.carbonvpn.app.ui.noir.NoirButton
import com.carbonvpn.app.ui.noir.NoirButtonKind
import com.carbonvpn.app.ui.noir.NoirShapes
import com.carbonvpn.app.ui.noir.NoirType
import com.carbonvpn.app.ui.noir.noirHair
import com.carbonvpn.app.ui.platform.LocalPlatform
import com.carbonvpn.app.ui.platform.Platform
import com.carbonvpn.app.ui.platform.appVerticalScroll
import com.carbonvpn.app.ui.theme.CarbonGradients
import com.carbonvpn.app.ui.theme.LocalAppDesign
import com.carbonvpn.app.ui.theme.PixelMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** What every design's update message shares: the words, and what its two buttons do. */
@Stable
internal class UpdateOffer(val info: UpdateInfo, private val platform: Platform, private val scope: CoroutineScope, private val dismiss: () -> Unit) {
    var progress by mutableStateOf<Float?>(null)
        private set
    var failed by mutableStateOf(false)
        private set
    val busy get() = progress != null
    private val installable = platform.canInstallUpdate(info)

    fun later() { if (!busy) dismiss() }

    fun take() {
        if (busy) return
        if (installable && !failed) {
            progress = 0f
            scope.launch { platform.installUpdate(info) { done -> progress = done }.onFailure { progress = null; failed = true } }
        } else {
            val url = info.downloadUrl
            if (url != null) platform.openUri(url) else platform.openStorePage()
            dismiss()
        }
    }
}

@Composable
fun UpdateDialog(info: UpdateInfo, onDismiss: () -> Unit) {
    val platform = LocalPlatform.current
    val scope = rememberCoroutineScope()
    val offer = remember(info) { UpdateOffer(info, platform, scope, onDismiss) }
    Dialog(onDismissRequest = offer::later, properties = DialogProperties(usePlatformDefaultWidth = false)) { UpdateCard(offer) }
}

@Composable
internal fun UpdateCard(offer: UpdateOffer) {
    val still = !Noir.motion.animate
    val pop = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(0.72f, 420f)) }
    Box(
        Modifier.padding(horizontal = 22.dp, vertical = 28.dp).widthIn(max = 420.dp).graphicsLayer {
            val p = pop.value
            scaleX = 0.92f + 0.08f * p; scaleY = scaleX; alpha = p.coerceIn(0f, 1f)
        },
    ) {
        when (LocalAppDesign.current) {
            AppDesign.Noir, AppDesign.Ascii, AppDesign.Xp -> NoirUpdate(offer)
            AppDesign.Arcade -> ArcadeUpdate(offer)
            AppDesign.Glass -> GlassUpdate(offer)
            AppDesign.Bento -> BentoUpdate(offer)
            AppDesign.Pixel -> PixelUpdate(offer)
            AppDesign.Old -> OldUpdate(offer)
        }
    }
}

@Composable private fun fa() = Locale.current.language == "fa"

/** "You have 4.1.0", under the new version's number. */
@Composable private fun haveText() = if (fa()) "نسخهٔ شما ${ltrIsolate(AppInfo.versionName)}" else "You have ${AppInfo.versionName}"

@Composable private fun title() = stringResource(Res.string.update_available_title)
@Composable private fun takeText(o: UpdateOffer) = stringResource(if (o.failed) Res.string.update_open_page else Res.string.update_action_update)
@Composable private fun laterText() = stringResource(Res.string.update_action_later)
@Composable private fun workText(done: Float) =
    if (done >= 1f) stringResource(Res.string.update_verifying) else stringResource(Res.string.update_downloading, ltrIsolate("${(done * 100).toInt()}%"))

/** The news, in the app's own language, a line for each with the design's mark before it. */
@Composable
private fun News(o: UpdateOffer, style: TextStyle, ink: Color, max: androidx.compose.ui.unit.Dp = 210.dp, mark: @Composable () -> Unit) {
    val persian = fa()
    val lines = remember(o.info, persian) { UpdateChecker.notesIn(o.info.releaseNotes, persian) }
    if (lines.isEmpty()) return
    Column(Modifier.fillMaxWidth().heightIn(max = max).appVerticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        lines.forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Box(Modifier.height(with(androidx.compose.ui.platform.LocalDensity.current) { style.lineHeight.takeIf { it.isSp }?.toDp() ?: 21.dp }), contentAlignment = Alignment.Center) { mark() }
                Text(line, style = style, color = ink, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Failure(o: UpdateOffer, style: TextStyle, color: Color) { if (o.failed) Text(stringResource(Res.string.update_failed), style = style, color = color) }

/** The letters a version is written with, five dots by seven. */
private val Digits = mapOf(
    '0' to intArrayOf(14, 17, 17, 17, 17, 17, 14), '1' to intArrayOf(4, 12, 4, 4, 4, 4, 14), '2' to intArrayOf(14, 17, 1, 2, 4, 8, 31),
    '3' to intArrayOf(31, 2, 4, 2, 1, 17, 14), '4' to intArrayOf(2, 6, 10, 18, 31, 2, 2), '5' to intArrayOf(31, 16, 30, 1, 1, 17, 14),
    '6' to intArrayOf(6, 8, 16, 30, 17, 17, 14), '7' to intArrayOf(31, 1, 2, 4, 8, 8, 8), '8' to intArrayOf(14, 17, 17, 14, 17, 17, 14),
    '9' to intArrayOf(14, 17, 17, 15, 1, 2, 12), '.' to intArrayOf(0, 0, 0, 0, 0, 1, 1),
)

/** Which dots spell [version], as column and row, and how many columns it takes. */
private fun spell(version: String): Pair<List<Pair<Int, Int>>, Int> {
    val dots = ArrayList<Pair<Int, Int>>()
    var x = 0
    for (ch in version) {
        val rows = Digits[ch] ?: continue
        val wide = if (ch == '.') 1 else 5
        rows.forEachIndexed { j, bits -> for (i in 0 until wide) if (bits shr (wide - 1 - i) and 1 == 1) dots += (x + i) to j }
        x += wide + 1
    }
    return dots to (x - 1).coerceAtLeast(1)
}

@Composable
private fun rememberSeconds(): () -> Float {
    if (!Noir.motion.animate) return { 1.2f }
    val t = rememberInfiniteTransition(label = "update").animateFloat(0f, 60f, infiniteRepeatable(tween(60_000, easing = LinearEasing), RepeatMode.Restart), label = "s")
    return { t.value }
}

// ---- Noir: the home screen's dots spell the new version, and fill as it comes down. ----

@Composable
private fun NoirUpdate(o: UpdateOffer) {
    val c = Noir.colors
    val shape = NoirShapes.card()
    val time = rememberSeconds()
    val done by animateFloatAsState(o.progress ?: 0f, tween(300), label = "done")
    Column(Modifier.fillMaxWidth().clip(shape).background(c.sheet).border(noirHair, c.line2, shape)) {
        Canvas(Modifier.fillMaxWidth().height(168.dp).background(c.ground)) {
            val (dots, wide) = spell(o.info.versionName)
            val cols = maxOf(29, wide + 6)
            val step = size.width / (cols + 1)
            val rows = (size.height / step).toInt()
            val left = (cols - wide) / 2
            val top = (rows - 7) / 2
            val lit = dots.toHashSet()
            val t = time()
            for (j in 0 until rows) for (i in 0 until cols) {
                val on = (i - left to j - top) in lit
                val wave = (sin(t * 2.2f - i * 0.34f - j * 0.22f) + 1f) / 2f
                val at = Offset((i + 1) * step, (size.height - (rows - 1) * step) / 2f + j * step)
                val reached = !o.busy || i / cols.toFloat() <= done
                val color = when {
                    on && reached -> lerp(c.accent, c.text, 0.25f * wave)
                    on -> c.accent.copy(alpha = 0.28f)
                    o.busy && reached -> c.accent.copy(alpha = 0.20f)
                    else -> c.text.copy(alpha = 0.05f + 0.05f * wave)
                }
                drawCircle(color, step * (if (on) 0.36f + 0.05f * wave else 0.24f), at)
            }
        }
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title(), style = NoirType.title(23.sp), color = c.text)
                Text(haveText(), style = NoirType.body(14.sp), color = c.text2)
            }
            News(o, NoirType.body(14.5.sp).copy(lineHeight = 22.sp), c.text2) { Box(Modifier.size(5.dp).clip(NoirShapes.pill).background(c.accent)) }
            Failure(o, NoirType.body(13.5.sp), c.bad)
            val p = o.progress
            if (p != null) Text(workText(p), style = NoirType.label(15.sp), color = c.text, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp), textAlign = TextAlign.Center)
            else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NoirButton(laterText(), o::later, Modifier.weight(0.8f), kind = NoirButtonKind.Secondary)
                NoirButton(takeText(o), o::take, Modifier.weight(1.2f), kind = NoirButtonKind.Accent)
            }
        }
    }
}

// ---- 8-bit: a chest with the new version in it. ----

@Composable
private fun ArcadeUpdate(o: UpdateOffer) {
    val c = Noir.colors
    val shape = NoirShapes.card()
    var tick by remember { mutableIntStateOf(0) }
    val moving = Noir.motion.animate
    LaunchedEffect(moving) { while (moving) { delay(80); tick++ } }
    Column(Modifier.fillMaxWidth().clip(shape).background(c.sheet).border(4.dp, c.accent, shape).padding(4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(178.dp)) { chest(if (moving) tick else 40, o.info.versionName, o.progress, c.accent, c.onAccent) }
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (fa()) "یک نسخهٔ تازه پیدا کردید!" else "You found a new version!", style = NoirType.title(18.sp), color = c.accent, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(haveText(), style = NoirType.body(13.sp), color = c.text2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            News(o, NoirType.body(13.5.sp).copy(lineHeight = 22.sp), c.text, 190.dp) {
                Canvas(Modifier.size(9.dp)) { val u = size.width / 3f; drawRect(c.accent, Offset(u, 0f), Size(u, u * 3)); drawRect(c.accent, Offset(0f, u), Size(u * 3, u)) }
            }
            Failure(o, NoirType.body(13.sp), c.bad)
            val p = o.progress
            if (p != null) {
                Canvas(Modifier.fillMaxWidth().height(26.dp)) {
                    val u = PixelMode.unit
                    drawRect(c.text, size = size); drawRect(c.ground, Offset(u, u), Size(size.width - u * 2, size.height - u * 2))
                    val n = 16
                    val w = (size.width - u * 3) / n
                    for (i in 0 until n) if (i < p * n) {
                        drawRect(c.accent, Offset(u * 2 + i * w, u * 2), Size(w - u, size.height - u * 4))
                        drawRect(Color.White.copy(alpha = 0.4f), Offset(u * 2 + i * w, u * 2), Size(w - u, u))
                    }
                }
                Text(workText(p), style = NoirType.body(13.sp), color = c.text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NoirButton(laterText(), o::later, Modifier.weight(0.8f), kind = NoirButtonKind.Secondary)
                NoirButton(takeText(o), o::take, Modifier.weight(1.2f), kind = NoirButtonKind.Accent)
            }
        }
    }
}

private fun DrawScope.chest(tick: Int, version: String, progress: Float?, accent: Color, onAccent: Color) {
    val cols = 104
    val u = size.width / cols
    val rows = (size.height / u).toInt() + 1
    fun px(x: Int, y: Int, w: Int, h: Int, color: Color) {
        val l = (x * u).roundToInt().toFloat()
        val t = (y * u).roundToInt().toFloat()
        drawRect(color, Offset(l, t), Size(((x + w) * u).roundToInt() - l, ((y + h) * u).roundToInt() - t))
    }
    val ground = rows - 9
    px(0, 0, cols, rows, Color(0xFF10152C)); px(0, ground - 22, cols, 24, Color(0xFF1A2347)); px(0, ground - 9, cols, 10, Color(0xFF24305C))
    for (i in 0 until 26) { val h = i * 7919 % 9973; if ((tick / 5 + i) % 11 != 0) px(h % cols, h / 7 % (ground - 14), 1, 1, ArcadePalette.haze) }
    val cx = cols / 2
    val open = tick > 12
    // Light out of the chest, turning.
    if (open) for (k in 0 until 9) {
        val a = PI.toFloat() * (1.06f + k * 0.11f) + sin(tick * 0.04f) * 0.05f
        for (r in 6 until 64 step 1) if ((r + k) % 2 == 0) px((cx + cos(a) * r).roundToInt(), (ground - 12 + sin(a) * r).roundToInt(), 2, 1, accent.copy(alpha = (0.34f - r * 0.005f).coerceAtLeast(0.03f)))
    }
    px(0, ground, cols, 9, Color(0xFF3B2033)); px(0, ground, cols, 2, Color(0xFF00A35C)); px(0, ground + 2, cols, 1, ArcadePalette.forest)
    for (x in 0 until cols step 4) px(x + x * 31 % 3, ground + 3, 1, 1 + x * 17 % 3, ArcadePalette.forest)
    // The chest: it shakes, then the lid flies up.
    val shake = if (!open && tick / 2 % 2 == 0) 1 else 0
    val x = cx - 14 + shake
    val gold = ArcadePalette.yellow
    val wood = ArcadePalette.brick
    val dark = Color(0xFF6B2F2A)
    px(x, ground - 11, 28, 11, wood); px(x, ground - 1, 28, 1, dark); for (k in 1..3) px(x, ground - 1 - k * 3, 28, 1, dark)
    px(x, ground - 11, 2, 11, gold); px(x + 26, ground - 11, 2, 11, gold); px(x + 12, ground - 11, 4, 5, gold); px(x + 13, ground - 9, 2, 2, Color(0xFF1A1230))
    if (open) {
        px(x + 1, ground - 13, 26, 2, Color(0xFFFFF6B0)); px(x + 2, ground - 21, 24, 6, wood); px(x + 3, ground - 22, 22, 1, dark); px(x + 2, ground - 21, 2, 6, gold); px(x + 24, ground - 21, 2, 6, gold); px(x + 2, ground - 16, 24, 1, dark)
        for (k in 0..4) px(x + 4 + k * 5, ground - 13 - (k + tick / 6) % 2, 3, 2, gold)
    } else { px(x, ground - 17, 28, 6, wood); px(x + 1, ground - 18, 26, 1, dark); px(x, ground - 17, 2, 6, gold); px(x + 26, ground - 17, 2, 6, gold); px(x + 12, ground - 13, 4, 2, gold) }
    // The number rises out of it, and coins jump.
    if (open) {
        val (dots, wide) = spell(version)
        val s = 2
        val rise = min(1f, (tick - 12) / 9f)
        val top = ground - 13 - ((ground - 18) * rise).roundToInt() + if (rise >= 1f) (sin(tick * 0.16f) * 1.2f).roundToInt() else 0
        for ((i, j) in dots) { px(cx - wide * s / 2 + i * s + 1, top + j * s + 1, s, s, Color(0xFF1A1230)) }
        for ((i, j) in dots) px(cx - wide * s / 2 + i * s, top + j * s, s, s, if ((i * 2 + j + tick / 2) % 26 < 2) Color.White else lerp(gold, ArcadePalette.orange, j / 8f))
        for (k in 0 until 7) {
            val f = ((tick + k * 6) % 34) / 34f
            val dir = if (k % 2 == 0) 1 else -1
            val px0 = cx + (dir * (8 + k * 4) * f).roundToInt()
            val py0 = ground - 12 - (abs(sin(f * PI.toFloat())) * (12 + k * 3)).roundToInt() + (f * 11).roundToInt()
            val face = (tick + k) / 2 % 4
            px(px0 - (if (face == 1) 0 else 1), py0, if (face == 1) 1 else 3, 3, gold); if (face != 1) px(px0, py0 + 1, 1, 1, ArcadePalette.orange)
        }
    }
    // The courier cheers on one side, and pushes while it downloads.
    val hop = if (open && tick / 3 % 2 == 0) 2 else 0
    val body = arrayOf(".########.", "##########", "##wo##wo##", "##oo##oo##", "##########", "##o####o##", "###oooo###", "##########", ".########.", ".##....##.")
    val bx = if (progress != null) 6 + ((cx - 34) * progress).roundToInt() else 14
    body.forEachIndexed { j, line -> line.forEachIndexed { i, ch -> when (ch) { '#' -> accent; 'o' -> onAccent; 'w' -> Color.White; else -> null }?.let { px(bx + i, ground - 10 - hop + j, 1, 1, it) } } }
}

// ---- Liquid Glass: a card like the system's own, with the app's icon and a ring that fills. ----

@Composable
private fun GlassUpdate(o: UpdateOffer) {
    val c = Glass.colors
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(38.dp)
    val capsule = androidx.compose.foundation.shape.RoundedCornerShape(50)
    val done by animateFloatAsState(o.progress ?: 0f, tween(300), label = "done")
    Column(
        Modifier.fillMaxWidth().clip(shape).background(c.sheet)
            .background(Brush.radialGradient(listOf(c.tint.copy(alpha = 0.28f), Color.Transparent), center = Offset(540f, -60f), radius = 820f))
            .glassHighlight(shape, Color.White.copy(alpha = if (c.dark) 0.28f else 0.8f)).border(0.7.dp, c.separator, shape).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
            if (o.busy) Canvas(Modifier.fillMaxSize()) {
                val w = 4.dp.toPx()
                drawArc(c.fill2, 0f, 360f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w))
                drawArc(c.tint, -90f, 360f * done, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
            }
            val icon = androidx.compose.foundation.shape.RoundedCornerShape(19.dp)
            val size by animateFloatAsState(if (o.busy) 60f else 78f, spring(0.7f, 300f), label = "icon")
            Box(
                Modifier.size(size.dp).clip(icon).background(Brush.linearGradient(listOf(lerp(c.tint, Color.White, 0.35f), c.tint, lerp(c.tint, Color(0xFF5E2BD9), 0.5f))))
                    .glassHighlight(icon, Color.White.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center,
            ) { CarbonC(Color.White, Modifier.fillMaxSize(0.56f)) }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(if (fa()) "کربن ${ltrIsolate(o.info.versionName)}" else "Carbon ${o.info.versionName}", style = GlassType.title2().copy(fontSize = 25.sp, lineHeight = 34.sp), color = c.label)
            Text(haveText(), style = GlassType.footnote(), color = c.label2)
        }
        val cell = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
        Box(Modifier.fillMaxWidth().clip(cell).background(c.fill2).padding(16.dp)) {
            News(o, GlassType.body().copy(fontSize = 15.sp, lineHeight = 22.sp), c.label) { Icon(GlassIcons.CheckCircle, null, tint = c.tint, modifier = Modifier.size(17.dp)) }
        }
        Failure(o, GlassType.footnote(), c.red)
        val p = o.progress
        if (p != null) Text(workText(p), style = GlassType.headline(), color = c.label, modifier = Modifier.padding(vertical = 14.dp))
        else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Box(
                Modifier.glassPress(source, 1.03f).fillMaxWidth().height(54.dp).clip(capsule).background(c.tint)
                    .background(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.24f), 0.52f to Color.Transparent)).glassHighlight(capsule, Color.White.copy(alpha = 0.55f))
                    .clickable(source, null, role = Role.Button, onClick = o::take),
                contentAlignment = Alignment.Center,
            ) { Text(takeText(o), style = GlassType.headline(), color = Color.White) }
            Box(Modifier.padding(top = 6.dp).clip(capsule).clickable(role = Role.Button, onClick = o::later).padding(horizontal = 26.dp, vertical = 12.dp)) {
                Text(laterText(), style = GlassType.body(), color = c.tint)
            }
        }
    }
}

/** Carbon's C, drawn to fill its box. */
@Composable
private fun CarbonC(color: Color, modifier: Modifier) = Canvas(modifier) {
    val k = min(size.width / 240f, size.height / 290.14f)
    val x = (size.width - 240f * k) / 2f
    val y = (size.height - 290.14f * k) / 2f
    fun at(px: Float, py: Float) = Offset(x + (px - 136.04f) * k, y + (py - 110.93f) * k)
    val points = listOf(at(188.03f, 110.93f), at(332.02f, 110.93f), at(375.96f, 164.35f), at(188.03f, 164.35f), at(188.03f, 346.58f), at(375.96f, 346.58f), at(332.02f, 401.07f), at(136.04f, 401.07f), at(136.04f, 164.35f))
    drawPath(Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }, color)
}

// ---- Bento: tiles of its own, the first one filling as it comes down. ----

@Composable
private fun BentoUpdate(o: UpdateOffer) {
    val c = Bento.colors
    val tile = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
    val done by animateFloatAsState(o.progress ?: 0f, tween(300), label = "done")
    Column(Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().height(158.dp).clip(tile).background(c.lime)) {
            if (o.busy) Box(Modifier.fillMaxHeight().fillMaxWidth(done.coerceIn(0.001f, 1f)).background(c.onLime.copy(alpha = 0.14f)))
            Box(Modifier.align(Alignment.BottomEnd).padding(10.dp).size(84.dp).rotate(12f).clip(MaterialShapes.Clover8Leaf.toShape()).background(c.onLime.copy(alpha = 0.10f)))
            Icon(GlassIcons.Download, null, tint = c.onLime, modifier = Modifier.align(Alignment.BottomEnd).padding(37.dp).size(30.dp))
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Text(title(), style = BentoType.title(17.sp), color = c.onLime)
                Text(ltrIsolate(o.info.versionName), style = BentoType.display().copy(fontSize = 52.sp, lineHeight = 56.sp), color = c.onLime, maxLines = 1)
            }
        }
        Column(Modifier.fillMaxWidth().clip(tile).background(c.surface).padding(20.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.update_whats_new), style = BentoType.title(17.sp), color = c.ink, modifier = Modifier.weight(1f))
                Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(c.surface2).padding(horizontal = 11.dp, vertical = 5.dp)) { Text(haveText(), style = BentoType.caption().copy(letterSpacing = 0.sp), color = c.muted) }
            }
            val shapes = listOf(c.blue, c.coral, c.violet, c.cyan)
            var n = 0
            News(o, BentoType.body().copy(fontSize = 14.5.sp, lineHeight = 22.sp), c.ink) { val tone = shapes[n++ % 4]; Box(Modifier.size(10.dp).clip(MaterialShapes.Cookie4Sided.toShape()).background(tone.content)) }
            Failure(o, BentoType.body(), c.bad)
        }
        val p = o.progress
        if (p != null) Box(Modifier.fillMaxWidth().height(60.dp).clip(tile).background(c.surface), contentAlignment = Alignment.Center) { Text(workText(p), style = BentoType.title(15.sp), color = c.ink) }
        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(0.8f).height(60.dp).clip(tile).background(c.surface).clickable(role = Role.Button, onClick = o::later), contentAlignment = Alignment.Center) { Text(laterText(), style = BentoType.title(16.sp), color = c.ink) }
            Box(Modifier.weight(1.2f).height(60.dp).clip(tile).background(c.lime).clickable(role = Role.Button, onClick = o::take), contentAlignment = Alignment.Center) { Text(takeText(o), style = BentoType.title(16.sp), color = c.onLime, textAlign = TextAlign.Center) }
        }
    }
}

// ---- Pixel: Material's own expressive shapes and wave. ----

@Composable
private fun PixelUpdate(o: UpdateOffer) {
    val cs = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val time = rememberSeconds()
    Column(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(36.dp)).background(cs.surfaceContainerHigh).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = time() * 6f }.clip(MaterialShapes.Cookie12Sided.toShape()).background(cs.primary))
            Icon(GlassIcons.Download, null, tint = cs.onPrimary, modifier = Modifier.size(38.dp))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title(), style = type.headlineSmallEmphasized, color = cs.onSurface, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Tag(AppInfo.versionName, cs.surfaceContainerHighest, cs.onSurfaceVariant)
                Icon(GlassIcons.ChevronRight, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(12.dp))
                Tag(o.info.versionName, cs.primaryContainer, cs.onPrimaryContainer)
            }
        }
        Box(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).background(cs.surfaceContainerLow).padding(18.dp)) {
            News(o, type.bodyMedium, cs.onSurfaceVariant) { Box(Modifier.size(9.dp).clip(MaterialShapes.Cookie4Sided.toShape()).background(cs.tertiary)) }
        }
        Failure(o, type.bodySmall, cs.error)
        val p = o.progress
        if (p != null) {
            if (p >= 1f) LinearWavyProgressIndicator(Modifier.fillMaxWidth()) else LinearWavyProgressIndicator({ p }, Modifier.fillMaxWidth())
            Text(workText(p), style = type.labelLarge, color = cs.onSurfaceVariant)
        } else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilledTonalButton(o::later, Modifier.weight(0.8f).height(56.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp, topEnd = 10.dp, bottomEnd = 10.dp)) { Text(laterText(), maxLines = 1) }
            Button(o::take, Modifier.weight(1.2f).height(56.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp, topEnd = 28.dp, bottomEnd = 28.dp)) { Text(takeText(o), maxLines = 2, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun Tag(text: String, fill: Color, ink: Color) = Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(fill).padding(horizontal = 13.dp, vertical = 6.dp)) {
    Text(ltrIsolate(text), style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

// ---- Old: the first design's gradient on top, a plain card below. ----

@Composable
private fun OldUpdate(o: UpdateOffer) {
    val cs = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(cs.surfaceContainer)) {
        Row(
            Modifier.fillMaxWidth().clip(androidx.compose.ui.graphics.RectangleShape).background(CarbonGradients.connected).drawBehind {
                drawCircle(Color.White.copy(alpha = 0.10f), size.height * 0.9f, Offset(size.width * 0.92f, size.height * 0.1f))
                drawCircle(Color.White.copy(alpha = 0.08f), size.height * 0.6f, Offset(size.width * 0.7f, size.height * 1.2f))
            }.padding(22.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.size(58.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(Color.White.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) { CarbonC(Color.White, Modifier.size(30.dp)) }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title(), style = type.titleLargeEmphasized, color = Color.White)
                Text(ltrIsolate("${AppInfo.versionName}  →  ${o.info.versionName}"), style = type.titleMedium, color = Color.White.copy(alpha = 0.9f))
            }
        }
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.update_whats_new), style = type.titleMedium, color = cs.primary, fontWeight = FontWeight.SemiBold)
            News(o, type.bodyMedium, cs.onSurface) { Box(Modifier.size(6.dp).clip(androidx.compose.foundation.shape.CircleShape).background(cs.primary)) }
            Failure(o, type.bodySmall, cs.error)
            val p = o.progress
            if (p != null) {
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                Text(workText(p), style = type.bodySmall, color = cs.onSurfaceVariant)
            } else Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(o::later) { Text(laterText()) }
                Spacer(Modifier.size(8.dp))
                Button(o::take) { Text(takeText(o)) }
            }
        }
    }
}
