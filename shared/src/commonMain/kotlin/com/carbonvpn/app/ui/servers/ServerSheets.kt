package com.carbonvpn.app.ui.servers

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.shared.resources.*
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.ui.carbon.CarbonGlobal
import com.carbonvpn.app.ui.glass.GlassIcons
import com.carbonvpn.app.ui.platform.LocalPlatform
import com.carbonvpn.app.ui.platform.appVerticalScroll
import com.carbonvpn.app.ui.settings.AiLook
import com.carbonvpn.app.ui.settings.AiSheet
import com.carbonvpn.app.ui.theme.CircleShape
import com.carbonvpn.app.ui.theme.RoundedCornerShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** What the two sheets say beyond the app's shared strings, in English or Persian. */
private class SheetText(private val fa: Boolean) {
    val paste = if (fa) "چسباندن لینک" else "Paste a link"
    val pasteWhy = if (fa) "هر لینک، کانفیگ یا سابسکریپشنی که کپی کرده‌اید" else "Any link, config or subscription you copied"
    val scan = if (fa) "اسکن QR" else "Scan QR"
    val image = if (fa) "QR از عکس" else "QR in a photo"
    val file = if (fa) "از فایل" else "From a file"
    val free = if (fa) "رایگان، بدون سرور شخصی" else "Free, no server needed"
    val mozilla = if (fa) "موزیلا" else "Mozilla"
    val mozillaWhy = if (fa) "آی‌پی خارج در ده‌ها شهر؛ یک بار فعال‌سازی با حساب رایگان" else "An IP abroad in dozens of cities; activate once with a free account"
    val psiphon = if (fa) "سایفون" else "Psiphon"
    val psiphonWhy = if (fa) "آی‌پی خارج بدون هیچ حسابی؛ کشور را خودتان انتخاب کنید" else "An IP abroad with no account at all; you pick the country"
    val warpWhy = if (fa) "یک کانفیگ رایگان از کلادفلر می‌سازد" else "Makes a free config from Cloudflare"
    val own = if (fa) "سرور خودتان" else "Your own server"
    val subWhy = if (fa) "یک لینک که همهٔ سرورها را می‌آورد و به‌روز نگه می‌دارد" else "One link that brings all the servers and keeps them fresh"
    val manual = if (fa) "پر کردن فرم" else "Fill in a form"
    val manualWhy = if (fa) "نشانی، پورت و شناسه را خودتان بنویسید" else "Type the address, port and ID yourself"
    val json = if (fa) "کانفیگ JSON" else "JSON config"
    val jsonWhy = if (fa) "برای کانفیگ کامل Xray یا sing-box" else "For a full Xray or sing-box config"
    val more = if (fa) "روش‌های بیشتر" else "More ways"
    val moreWhy = if (fa) "تونل SSH و DNS، وی‌پی‌ان سازمانی، زنجیره" else "SSH and DNS tunnels, company VPNs, chains"
    val ssh = if (fa) "از راه یک سرور لینوکسی که به آن دسترسی دارید" else "Through a Linux server you can log in to"
    val dns = if (fa) "وقتی فقط DNS باز است؛ کند ولی سمج" else "When only DNS gets out: slow but stubborn"
    val masterDns = if (fa) "تونل DNS با چند مسیر هم‌زمان" else "A DNS tunnel over several paths at once"
    val openConnect = if (fa) "سرورهای Cisco AnyConnect و ocserv" else "Cisco AnyConnect and ocserv servers"
    val ikev2 = if (fa) "وی‌پی‌ان سازمانی با نام و رمز" else "A company VPN with a name and password"
    val spoof = if (fa) "فقط گوشی روت‌شده" else "Rooted phones only"
    val chain = if (fa) "دو سرور پشت سر هم" else "Two servers, one after the other"
    val cross = if (fa) "یک موتور از داخل موتور دیگر" else "One engine inside another"

    val listTitle = if (fa) "فهرست سرورها" else "Server list"
    val update = if (fa) "به‌روزرسانی" else "Update"
    val select = if (fa) "انتخاب" else "Select"
    val sort = if (fa) "سریع‌ترین بالا" else "Fastest first"
    val noSubs = if (fa) "سابسکریپشن ندارید" else "No subscription"
    val place = if (fa) "نمایش کشور سرورها" else "Show server countries"
    val placeWhy = if (fa) "موقع تست پیدا می‌شود" else "Found while testing"
    val export = if (fa) "خروجی گرفتن از همه" else "Export all servers"
    val exportWhy = if (fa) "همهٔ لینک‌ها را یک‌جا می‌فرستد" else "Shares every link at once"
    val clean = if (fa) "پاک‌سازی" else "Clean up"
    val duplicates = if (fa) "تکراری‌ها" else "Duplicates"
    val dead = if (fa) "ازکارافتاده‌ها" else "Servers that failed"
    val none = if (fa) "چیزی نیست" else "None"
    val counting = if (fa) "در حال شمردن…" else "Counting…"
    fun found(n: Int) = if (fa) "${n.toString().map { '۰' + (it - '0') }.joinToString("")} سرور" else if (n == 1) "1 server" else "$n servers"
}

@Composable
private fun sheetText() = SheetText(Locale.current.language == "fa")

/** Adding a server: pasting first, then what is free, then your own; the rare ways stay folded. */
@Composable
internal fun AddServerSheet(
    onDismiss: () -> Unit,
    onPasteLink: () -> Unit,
    onImportFile: () -> Unit,
    onScanQr: () -> Unit,
    onScanQrImage: () -> Unit,
    onManual: () -> Unit,
    onCustom: () -> Unit,
    onPsiphon: () -> Unit,
    onDnsTunnel: () -> Unit,
    onMasterDns: () -> Unit,
    onOpenConnect: () -> Unit,
    onIkev2: () -> Unit,
    onSsh: () -> Unit,
    onWarp: () -> Unit,
    onSniSpoof: () -> Unit,
    onProxyChain: () -> Unit,
    onCrossChain: () -> Unit,
    onSubscription: () -> Unit,
) {
    val t = sheetText()
    val look = AiLook.current()
    val platform = LocalPlatform.current
    val mozilla by CarbonGlobal.state.collectAsState()
    var more by rememberSaveable { mutableStateOf(false) }
    AiSheet(stringResource(Res.string.servers_add), onDismiss) {
        Column(Modifier.fillMaxWidth().appVerticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(look.card).background(look.accent)
                    .clickable(role = Role.Button, onClick = onPasteLink).padding(horizontal = 18.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(GlassIcons.Clipboard, null, tint = look.onAccent, modifier = Modifier.size(28.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(t.paste, style = look.body.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), color = look.onAccent)
                    Text(t.pasteWhy, style = look.body.copy(fontSize = 13.5.sp, lineHeight = 20.sp), color = look.onAccent.copy(alpha = 0.72f))
                }
            }
            Tiles(look) {
                if (platform.supportsQrScan) Tile(look, GlassIcons.QrFill, t.scan, onClick = onScanQr)
                Tile(look, GlassIcons.Qr, t.image, onClick = onScanQrImage)
                Tile(look, GlassIcons.Folder, t.file, onClick = onImportFile)
            }

            Heading(look, t.free)
            Group(look) {
                if (mozilla.known && !mozilla.signedIn) {
                    Entry(look, GlassIcons.Globe, t.mozilla, t.mozillaWhy) { onDismiss(); CarbonGlobal.openPage() }
                }
                Entry(look, GlassIcons.Bolt, t.psiphon, t.psiphonWhy, onClick = onPsiphon)
                Entry(look, GlassIcons.Cloud, stringResource(Res.string.warp_add_title), t.warpWhy, onClick = onWarp)
            }

            Heading(look, t.own)
            Group(look) {
                Entry(look, GlassIcons.Subscriptions, stringResource(Res.string.add_group_subscription), t.subWhy, onClick = onSubscription)
                Entry(look, GlassIcons.Pencil, t.manual, t.manualWhy, onClick = onManual)
                Entry(look, GlassIcons.Code, t.json, t.jsonWhy, onClick = onCustom)
            }

            val turn by animateFloatAsState(if (more) 180f else 0f, label = "more-ways")
            Group(look, Modifier.padding(top = 20.dp)) {
                Entry(look, GlassIcons.Layers, t.more, t.moreWhy, end = {
                    Icon(GlassIcons.ChevronRight, null, tint = look.soft, modifier = Modifier.size(14.dp).rotate(90f + turn))
                }) { more = !more }
                AnimatedVisibility(more) {
                    Column {
                        Entry(look, GlassIcons.Server, "SSH", t.ssh, onClick = onSsh)
                        Entry(look, GlassIcons.Antenna, stringResource(Res.string.add_group_dns), t.dns, onClick = onDnsTunnel)
                        Entry(look, GlassIcons.Routing, "MasterDNS", t.masterDns, onClick = onMasterDns)
                        Entry(look, GlassIcons.LockShield, "OpenConnect", t.openConnect, onClick = onOpenConnect)
                        Entry(look, GlassIcons.Lock, "IKEv2/IPsec", t.ikev2, onClick = onIkev2)
                        Entry(look, GlassIcons.Link, stringResource(Res.string.proxychain_add_title), t.chain, onClick = onProxyChain)
                        Entry(look, GlassIcons.Merge, stringResource(Res.string.crosschain_add_title), t.cross, onClick = onCrossChain)
                        if (platform.supportsSniSpoof) Entry(look, GlassIcons.Wand, "SNI spoof", t.spoof, onClick = onSniSpoof)
                    }
                }
            }
        }
    }
}

/** What can be done to the whole list: the daily things on top, cleaning with its counts, erasing last. */
@Composable
internal fun ServerListSheet(
    onDismiss: () -> Unit,
    canUpdate: Boolean,
    canSelect: Boolean,
    canDelete: Boolean,
    showPlace: Boolean?,
    countDuplicates: () -> Int,
    countDead: () -> Int,
    onUpdate: () -> Unit,
    onSelect: () -> Unit,
    onSort: () -> Unit,
    onShowPlace: (Boolean) -> Unit,
    onExport: () -> Unit,
    onDuplicates: () -> Unit,
    onDead: () -> Unit,
    onDeleteAll: () -> Unit,
) {
    val t = sheetText()
    val look = AiLook.current()
    // -1 while counting: a long list takes a moment.
    val duplicates by produceState(-1) { value = withContext(Dispatchers.Default) { countDuplicates() } }
    val dead by produceState(-1) { value = withContext(Dispatchers.Default) { countDead() } }
    fun said(n: Int) = when { n < 0 -> t.counting; n == 0 -> t.none; else -> t.found(n) }
    AiSheet(t.listTitle, onDismiss) {
        Column(Modifier.fillMaxWidth().appVerticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            Tiles(look, first = true) {
                Tile(look, GlassIcons.Sync, t.update, if (canUpdate) null else t.noSubs, canUpdate, onUpdate)
                Tile(look, GlassIcons.CheckCircle, t.select, enabled = canSelect, onClick = onSelect)
                Tile(look, GlassIcons.Sort, t.sort, enabled = canSelect, onClick = onSort)
            }
            Group(look, Modifier.padding(top = 12.dp)) {
                if (showPlace != null) {
                    Row(
                        Modifier.fillMaxWidth().toggleable(showPlace, role = Role.Switch, onValueChange = onShowPlace)
                            .heightIn(min = 62.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Icon(GlassIcons.Pin, null, tint = look.text, modifier = Modifier.size(20.dp))
                        Words(look, t.place, t.placeWhy, look.text, Modifier.weight(1f))
                        com.carbonvpn.app.ui.settings.SheetSwitch(showPlace)
                    }
                }
                Entry(look, GlassIcons.Share, t.export, t.exportWhy, onClick = onExport)
            }
            Heading(look, t.clean)
            Group(look) {
                Entry(look, GlassIcons.Copy, t.duplicates, said(duplicates), enabled = duplicates > 0, onClick = onDuplicates)
                Entry(look, GlassIcons.Warning, t.dead, said(dead), enabled = dead > 0, onClick = onDead)
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp).clip(look.card)
                    .border(look.hair, look.bad.copy(alpha = 0.4f), look.card)
                    .clickable(enabled = canDelete, role = Role.Button, onClick = onDeleteAll)
                    .alpha(if (canDelete) 1f else 0.4f).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(GlassIcons.Trash, null, tint = look.bad, modifier = Modifier.size(18.dp))
                Text(stringResource(Res.string.del_all), style = look.body.copy(fontWeight = FontWeight.SemiBold), color = look.bad)
            }
        }
    }
}

private val AiLook.hair get() = if (com.carbonvpn.app.ui.theme.PixelMode.on) 2.dp else 1.dp
private val AiLook.card: Shape get() = RoundedCornerShape(22.dp)

@Composable
private fun Heading(look: AiLook, text: String) = Text(
    text,
    style = look.body.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    color = look.soft,
    modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 8.dp),
)

@Composable
private fun Group(look: AiLook, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(look.card).background(look.fill).border(look.hair, look.line, look.card).padding(vertical = 4.dp),
    content = content,
)

@Composable
private fun Tiles(look: AiLook, first: Boolean = false, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = if (first) 0.dp else 10.dp).height(IntrinsicSize.Min),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    content = content,
)

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tile(
    look: AiLook,
    icon: ImageVector,
    text: String,
    note: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) = Column(
    Modifier.weight(1f).fillMaxHeight().clip(look.card).background(look.fill).border(look.hair, look.line, look.card)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .alpha(if (enabled) 1f else 0.45f).padding(horizontal = 8.dp, vertical = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(9.dp),
) {
    Icon(icon, null, tint = look.text, modifier = Modifier.size(24.dp))
    Text(text, style = look.body.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium), color = look.text, textAlign = TextAlign.Center, maxLines = 2)
    if (note != null) Text(note, style = look.body.copy(fontSize = 11.5.sp, lineHeight = 16.sp), color = look.soft, textAlign = TextAlign.Center, maxLines = 2)
}

@Composable
private fun Words(look: AiLook, title: String, why: String, color: Color, modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(title, style = look.body.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium), color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Text(why, style = look.body.copy(fontSize = 13.sp, lineHeight = 19.sp), color = look.soft)
}

@Composable
private fun Entry(
    look: AiLook,
    icon: ImageVector,
    title: String,
    why: String,
    enabled: Boolean = true,
    end: @Composable () -> Unit = { Icon(GlassIcons.ChevronRight, null, tint = look.soft.copy(alpha = 0.6f), modifier = Modifier.size(13.dp)) },
    onClick: () -> Unit,
) = Row(
    Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .alpha(if (enabled) 1f else 0.5f).heightIn(min = 62.dp).padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    Icon(icon, null, tint = look.text, modifier = Modifier.size(20.dp))
    Words(look, title, why, look.text, Modifier.weight(1f))
    end()
}
