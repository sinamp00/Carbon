package com.carbonvpn.app.ui.carbon

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.ui.glass.GlassIcons
import com.carbonvpn.app.ui.settings.AiButton
import com.carbonvpn.app.ui.settings.AiLook
import com.carbonvpn.app.ui.settings.SettingsSegment
import com.carbonvpn.app.ui.theme.CircleShape
import com.carbonvpn.app.ui.theme.RoundedCornerShape
import kotlinx.coroutines.launch

/**
 * What activating Mozilla looks like, before it is started: the four screens one meets, drawn small, with
 * the thing to press ringed. The drawings are sketches of the steps, not copies of Mozilla's pages.
 */
@Composable
internal fun MozillaPreview(t: CarbonGlobalText, onStart: () -> Unit) {
    val look = AiLook.current()
    val scope = rememberCoroutineScope()
    val steps = listOf(t.step1 to t.step1Body, t.step2 to t.step2Body, t.step3 to t.step3Body, t.step4 to t.step4Body)
    val pager = rememberPagerState { steps.size }
    SettingsSegment {
        Column(Modifier.fillMaxWidth().padding(vertical = 18.dp)) {
            HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) { page ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Sketch(page, look)
                    Text(
                        "${t.number(page + 1)}. ${steps[page].first}",
                        style = look.body.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold), color = look.text,
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 6.dp),
                    )
                    Text(steps[page].second, style = look.body.copy(fontSize = 14.sp, lineHeight = 22.sp), color = look.soft, modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                steps.indices.forEach { i ->
                    val on = i == pager.currentPage
                    Box(Modifier.size(width = if (on) 22.dp else 8.dp, height = 8.dp).clip(CircleShape).background(if (on) look.accent else look.soft.copy(alpha = 0.35f)))
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val last = pager.currentPage == steps.lastIndex
                AiButton(if (last) t.previewAgain else t.previewNext, primary = false, enabled = true, modifier = Modifier.weight(0.8f)) {
                    scope.launch { pager.animateScrollToPage(if (last) 0 else pager.currentPage + 1) }
                }
                AiButton(t.step1Action, primary = true, enabled = true, modifier = Modifier.weight(1.2f), onClick = onStart)
            }
        }
    }
}

private val Paper = Color(0xFFF9F9FB)
private val Ink = Color(0xFF15141A)
private val Grey = Color(0xFF8F8F9D)
private val Field = Color(0xFFE0E0E6)
private val Press = Color(0xFF0060DF)

@Composable
private fun Sketch(page: Int, look: AiLook) {
    // Mozilla's page is in English and left to right whatever the app speaks.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            Modifier.fillMaxWidth().height(228.dp).clip(RoundedCornerShape(18.dp)).background(look.accent.copy(alpha = 0.10f)).clearAndSetSemantics { },
            contentAlignment = Alignment.BottomCenter,
        ) {
            val top = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            Column(
                Modifier.padding(top = 20.dp).width(232.dp).fillMaxSize().border(1.dp, look.line, top).clip(top)
                    .background(if (page == 3) Color(0xFF101014) else Paper).padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                when (page) {
                    0 -> {
                        Say("Enter your email", 15.sp, Ink, FontWeight.Bold)
                        Line("name@gmail.com", look, ringed = true)
                        Go("Sign up or sign in", look, ringed = true)
                        Say("or", 10.sp, Grey)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(2) { Off(if (it == 0) "Google" else "Apple") } }
                    }
                    1 -> {
                        Say("Create a password", 15.sp, Ink, FontWeight.Bold)
                        Say("name@gmail.com", 10.5.sp, Grey)
                        Line("••••••••••", look, ringed = true)
                        Line("••••••••••", look)
                        Go("Create account", look, ringed = true)
                    }
                    2 -> {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.White).border(1.dp, Field, RoundedCornerShape(10.dp)).padding(9.dp),
                            horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(26.dp).clip(CircleShape).background(Press), contentAlignment = Alignment.Center) { Say("M", 12.sp, Color.White, FontWeight.Bold) }
                            Column {
                                Say("Mozilla", 11.sp, Ink, FontWeight.Bold)
                                Row { Say("Your code: ", 11.sp, Grey); Say("482913", 11.sp, Ink, FontWeight.Bold) }
                            }
                        }
                        Icon(GlassIcons.Down, null, tint = Grey, modifier = Modifier.size(14.dp))
                        Say("Enter confirmation code", 13.sp, Ink, FontWeight.Bold)
                        Line("482913", look, ringed = true)
                        Go("Confirm", look)
                    }
                    else -> {
                        listOf("Mozilla Auto" to true, "Paris" to false, "Frankfurt" to false).forEach { (name, first) ->
                            Row(
                                Modifier.fillMaxWidth().ring(first, look).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1D1D24)).padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Say(name, 12.5.sp, Color(0xFFF2F2EF), FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                Icon(if (first) GlassIcons.Bolt else GlassIcons.Globe, null, tint = if (first) Color(0xFF8BDB7F) else Grey, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Say(text: String, size: TextUnit, color: Color, weight: FontWeight = FontWeight.Normal) =
    Text(text, style = TextStyle(fontSize = size, fontWeight = weight, textAlign = TextAlign.Center), color = color, maxLines = 1)

@Composable
private fun Modifier.ring(on: Boolean, look: AiLook): Modifier =
    if (!on) this else border(2.5.dp, if (look.accent.red > 0.9f && look.accent.green > 0.9f && look.accent.blue > 0.8f) Color(0xFFFF7139) else look.accent, RoundedCornerShape(12.dp)).padding(4.dp)

@Composable
private fun ColumnScope.Line(text: String, look: AiLook, ringed: Boolean = false) = Box(
    Modifier.fillMaxWidth().ring(ringed, look).clip(RoundedCornerShape(7.dp)).background(Color.White).border(1.dp, Field, RoundedCornerShape(7.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
) { Say(text, 11.5.sp, Ink) }

@Composable
private fun ColumnScope.Go(text: String, look: AiLook, ringed: Boolean = false) = Box(
    Modifier.fillMaxWidth().ring(ringed, look).clip(RoundedCornerShape(7.dp)).background(Press).padding(vertical = 7.dp), contentAlignment = Alignment.Center,
) { Say(text, 11.5.sp, Color.White, FontWeight.SemiBold) }

@Composable
private fun Off(text: String) = Box(
    Modifier.clip(RoundedCornerShape(7.dp)).background(Field.copy(alpha = 0.6f)).padding(horizontal = 14.dp, vertical = 5.dp),
) { Say(text, 10.sp, Grey) }
