package com.carbonvpn.app.ui.settings

import com.carbonvpn.app.shared.resources.widget_preview_servers
import com.carbonvpn.app.shared.resources.widget_preview_graph
import com.carbonvpn.app.shared.resources.widget_preview_flag
import com.carbonvpn.app.shared.resources.widget_preview_map
import com.carbonvpn.app.shared.resources.Res
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.ui.glass.GlassIcons
import com.carbonvpn.app.ui.platform.LocalPlatform
import com.carbonvpn.app.ui.theme.CircleShape
import com.carbonvpn.app.ui.theme.RoundedCornerShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource

/** The words of the icon page and of the rows that lead to it. */
class AppIconText(private val fa: Boolean) {
    val title = if (fa) "آیکن و ویجت" else "Icon and widgets"
    val summary = if (fa) "لوگو و ویجت برای صفحهٔ گوشی" else "The logo and widgets of your home screen"
    val widgets = if (fa) "ویجت‌ها" else "Widgets"
    val widgetsWhy = if (fa) "رنگ و تصویرشان با طراحی برنامه عوض می‌شود. روی هر کدام بزنید تا به صفحهٔ گوشی اضافه شود." else "Their colours and pictures follow the app's design. Tap one to add it to your home screen."
    val byHand = if (fa) "گوشی شما این کار را از داخل برنامه اجازه نداد. روی جای خالی صفحهٔ گوشی انگشت را نگه دارید و از «ویجت‌ها»، کربن را بردارید." else "Your phone did not allow this from inside the app. Hold an empty spot on the home screen and take Carbon from Widgets."
    fun widget(kind: String) = when (kind) {
        "map" -> if (fa) "نقشه" else "Map"
        "flag" -> if (fa) "پرچم" else "Flag"
        "graph" -> if (fa) "نمودار سرعت" else "Speed graph"
        else -> if (fa) "سرورها" else "Servers"
    }
    val now = if (fa) "آیکن فعلی" else "In use"
    val autoWhy = if (fa) "با تم روشن گوشی سفید و با تم تیره سیاه می‌شود" else "White with the phone's light theme, black with the dark one"
    val hiddenWhy = if (fa) "نام برنامه هم روی صفحهٔ گوشی عوض می‌شود؛ مثلاً «ماشین حساب». در تنظیمات گوشی و نوتیفیکیشن همان کربن می‌ماند." else "The app's name on the home screen changes too, to \"Calculator\" for one. The phone's settings and the notification still say Carbon."
    val note = if (fa)
        "عوض شدن آیکن چند ثانیه طول می‌کشد. بعضی گوشی‌ها آیکن قبلی را از صفحهٔ اصلی برمی‌دارند؛ در این صورت از فهرست برنامه‌ها دوباره آن را به صفحه بیاورید. اگر در تنظیمات گوشی «آیکن‌های هم‌رنگ» روشن باشد، گوشی همهٔ آیکن‌ها را خودش یک‌رنگ می‌کند."
    else "The change takes a few seconds. Some phones take the old icon off the home screen; if so, drag the new one there from the app list. With themed icons on, the phone paints every icon in its own colour."
    val done = if (fa) "آیکن عوض شد" else "Icon changed"
    val failed = if (fa) "این گوشی اجازه نداد آیکن عوض شود" else "This phone did not let the icon change"
    fun group(g: AppIconGroup) = if (fa) g.fa else g.en
    fun name(i: AppIcon) = if (fa) i.fa else i.en

    companion object { @Composable fun current() = AppIconText(Locale.current.language == "fa") }
}

/** Settings › App icon: the whole collection, by kind, and what is on now. */
@Composable
fun AppIconPage(contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    val t = AppIconText.current()
    val look = AiLook.current()
    val platform = LocalPlatform.current
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf(platform.appIcon ?: "auto") }
    val icon = remember(chosen) { AppIconGroups.firstNotNullOf { g -> g.icons.firstOrNull { it.id == chosen } ?: if (g === AppIconGroups.last()) AppIconGroups[0].icons[0] else null } }

    // The pictures come a few at a time, once the page has slid in: opened all at once they would hold it up.
    var opened by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(260)
        val all = AppIconGroups.sumOf { it.icons.size }
        while (opened < all) { androidx.compose.runtime.withFrameNanos { }; opened += 2 }
    }

    fun wear(i: AppIcon) {
        if (i.id == chosen) return
        val before = chosen
        chosen = i.id
        scope.launch {
            val ok = withContext(Dispatchers.Default) { platform.setAppIcon(i.id) }
            if (!ok) chosen = before
            platform.toast(if (ok) t.done else t.failed)
        }
    }

    SettingsPageScaffold(title = t.title, subtitle = t.summary, art = SettingsArts.Icon, contentPadding = contentPadding, modifier = modifier) {
        val card = RoundedCornerShape(28.dp)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(card).background(look.fill).border(1.dp, look.line, card).padding(18.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Image(painterResource(icon.art), null, Modifier.size(88.dp).clip(RoundedCornerShape(24.dp)).border(1.dp, look.line, RoundedCornerShape(24.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(t.now, style = look.body.copy(fontSize = 13.sp), color = look.soft)
                Text(t.name(icon), style = look.body.copy(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold), color = look.text)
                if (icon.id == "auto") Text(t.autoWhy, style = look.body.copy(fontSize = 13.sp, lineHeight = 20.sp), color = look.soft)
            }
        }
        SettingsGroup(t.widgets) {
            SettingsSegment {
                Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(t.widgetsWhy, style = look.body.copy(fontSize = 13.5.sp, lineHeight = 21.sp), color = look.soft, modifier = Modifier.padding(horizontal = 18.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf("map" to Res.drawable.widget_preview_map, "flag" to Res.drawable.widget_preview_flag, "graph" to Res.drawable.widget_preview_graph, "servers" to Res.drawable.widget_preview_servers).forEach { (kind, art) ->
                            Column(
                                Modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { if (!platform.canPinWidgets || !platform.pinWidget(kind)) platform.toast(t.byHand) },
                                verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Image(painterResource(art), null, Modifier.height(118.dp).clip(RoundedCornerShape(20.dp)).border(1.dp, look.line, RoundedCornerShape(20.dp)), contentScale = ContentScale.FillHeight)
                                Text(t.widget(kind), style = look.body.copy(fontSize = 13.sp), color = look.text)
                            }
                        }
                    }
                }
            }
        }
        AppIconGroups.forEachIndexed { at, group ->
            val before = AppIconGroups.take(at).sumOf { it.icons.size }
            SettingsGroup(t.group(group)) {
                SettingsSegment {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (group.id == "hidden") Text(t.hiddenWhy, style = look.body.copy(fontSize = 13.5.sp, lineHeight = 21.sp), color = look.soft, modifier = Modifier.padding(horizontal = 6.dp))
                        group.icons.chunked(4).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { i -> Choice(before + group.icons.indexOf(i) < opened, i, t.name(i), i.id == chosen, look, Modifier.weight(1f)) { wear(i) } }
                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
        AboutFootnote(t.note)
    }
}

@Composable
private fun Choice(ready: Boolean, icon: AppIcon, name: String, on: Boolean, look: AiLook, modifier: Modifier, onClick: () -> Unit) {
    val lift by animateFloatAsState(if (on) 0.86f else 1f, spring(0.55f, 500f), label = "icon")
    Column(
        modifier.selectable(on, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.padding(horizontal = 5.dp).fillMaxWidth().aspectRatio(1f)) {
            if (on) Box(Modifier.fillMaxSize().border(2.5.dp, look.accent, RoundedCornerShape(21.dp)))
            if (!ready) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(look.line)) else Image(
                painterResource(icon.art), null,
                Modifier.fillMaxSize().graphicsLayer { scaleX = lift; scaleY = lift }.clip(RoundedCornerShape(18.dp)).border(1.dp, look.line, RoundedCornerShape(18.dp)),
            )
            if (on) Box(Modifier.align(Alignment.BottomEnd).size(22.dp).clip(CircleShape).background(look.accent), contentAlignment = Alignment.Center) {
                Icon(GlassIcons.CheckBold, null, tint = look.onAccent, modifier = Modifier.size(12.dp))
            }
        }
        Text(
            name, style = look.body.copy(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
            color = if (on) look.text else look.soft, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}
