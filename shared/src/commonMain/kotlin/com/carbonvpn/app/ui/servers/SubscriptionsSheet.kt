@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.carbonvpn.app.ui.servers

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.domain.config.CarbonBuiltIns
import com.carbonvpn.app.domain.config.Subscription
import com.carbonvpn.app.ui.glass.GlassIcons
import com.carbonvpn.app.ui.settings.AiLook
import com.carbonvpn.app.ui.settings.AiSheet
import com.carbonvpn.app.ui.settings.SettingsBusyIndicator
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.*
import com.carbonvpn.app.data.config.ConfigRepository
import com.carbonvpn.app.ui.platform.LocalPlatform
import org.jetbrains.compose.resources.getString
import com.carbonvpn.app.ui.format.formatBytes
import com.carbonvpn.app.ui.format.ltrIsolate
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.launch
import com.carbonvpn.app.ui.platform.appVerticalScroll
import org.jetbrains.compose.resources.StringResource

@Composable
fun SubscriptionsSheet(
    repository: ConfigRepository,
    onDismiss: () -> Unit,
) {
    AiSheet(stringResource(Res.string.subs_title), onDismiss) {
        SubscriptionsPanel(
            repository = repository,
            onImported = onDismiss,
            modifier = Modifier.fillMaxWidth().appVerticalScroll(rememberScrollState()).imePadding().padding(horizontal = 16.dp),
        )
    }
}

@Composable
fun SubscriptionsPanel(
    repository: ConfigRepository,
    onImported: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val platform = LocalPlatform.current
    val scope = rememberCoroutineScope()
    val look = AiLook.current()
    val all by repository.subscriptions.collectAsStateWithLifecycle()
    // Carbon's own group is not a subscription: there is no link to update and nothing to edit.
    val subs = remember(all) { all.filter { it.id != CarbonBuiltIns.SUBSCRIPTION_ID } }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var userAgent by remember { mutableStateOf("") }
    var more by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<Set<String>>(emptySet()) }
    var open by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<Subscription?>(null) }
    var deleteTarget by remember { mutableStateOf<Subscription?>(null) }
    var qrTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var busyId by remember { mutableStateOf<String?>(null) }

    fun update(ids: List<String>) {
        problem = null
        busy = busy + ids
        scope.launch {
            var failed = 0
            ids.forEach { id ->
                if (repository.updateSubscription(id).isFailure) failed++
                busy = busy - id
            }
            if (failed > 0) problem = getString(Res.string.subs_failed)
        }
    }
    fun add(link: String) {
        val clean = link.trim()
        if (adding) return
        if (!repository.looksLikeSubscriptionUrl(clean)) {
            scope.launch { problem = getString(Res.string.subs_not_link) }
            return
        }
        problem = null
        adding = true
        scope.launch {
            val before = repository.subscriptions.value.any { it.url.equals(clean, ignoreCase = true) }
            val sub = repository.subscriptions.value.firstOrNull { it.url.equals(clean, ignoreCase = true) }
                ?: repository.addSubscription(name, clean, userAgent)
            repository.updateSubscription(sub.id)
                .onSuccess {
                    platform.toast(getString(Res.string.servers_imported, it))
                    name = ""; url = ""; userAgent = ""; more = false
                    onImported()
                }
                .onFailure {
                    // It stays in the list, to be updated once the network allows.
                    problem = getString(Res.string.subs_saved_unreachable, sub.name)
                    if (!before) url = ""
                }
            adding = false
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // One field: the link is all that is needed, everything else is under "More options".
        Row(
            Modifier.fillMaxWidth().clip(CARD).background(look.fill).border(1.dp, look.line, CARD).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Field(url, stringResource(Res.string.subs_paste_hint), look, Modifier.weight(1f), onDone = { add(url) }) { url = it; problem = null }
            when {
                adding -> Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { SettingsBusyIndicator() }
                url.isBlank() -> Pill(stringResource(Res.string.json_paste), look, strong = true) {
                    url = platform.readClipboard().orEmpty().trim().take(4_000)
                    if (url.isNotBlank()) add(url)
                }
                else -> Pill(stringResource(Res.string.action_add), look, strong = true) { add(url) }
            }
        }
        problem?.let { Text(it, style = look.body.copy(fontSize = 13.5.sp, lineHeight = 19.sp), color = look.bad, modifier = Modifier.padding(horizontal = 6.dp)) }
        Pill(stringResource(Res.string.subs_more), look, strong = false, open = more) { more = !more }
        if (more) Column(Modifier.fillMaxWidth().clip(CARD).background(look.fill).border(1.dp, look.line, CARD).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(name, stringResource(Res.string.subs_name), look, Modifier.fillMaxWidth()) { name = it }
            Box(Modifier.fillMaxWidth().height(1.dp).background(look.line))
            UserAgentPicker(userAgent) { userAgent = it }
        }

        val links = subs.filter { it.url.isNotBlank() }
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.subs_existing), style = look.body.copy(fontWeight = FontWeight.SemiBold), color = look.text, modifier = Modifier.weight(1f))
            if (links.size > 1) Pill(stringResource(Res.string.subs_update_all), look, strong = false, icon = GlassIcons.Refresh, enabled = busy.isEmpty()) { update(links.map { it.id }) }
        }
        if (subs.isEmpty()) Text(stringResource(Res.string.subs_empty), style = look.body, color = look.soft, modifier = Modifier.padding(horizontal = 6.dp))
        subs.forEachIndexed { index, sub ->
            SubscriptionCard(
                sub, look, busy = sub.id in busy || busyId == sub.id, open = open == sub.id,
                onOpen = { open = if (open == sub.id) null else sub.id },
                onUpdate = { update(listOf(sub.id)) },
                onAuto = { repository.setSubscriptionEnabled(sub.id, it) },
                onQr = { qrTarget = sub.name to sub.url },
                onEdit = { renameTarget = sub },
                onUp = if (index > 0) ({ repository.moveSubscription(sub.id, subs[index - 1].id) }) else null,
                onDelete = { deleteTarget = sub },
                onLink = platform::openUri,
            )
        }
        NewGroup(look) { repository.addGroup(it) }
    }

    qrTarget?.let { (qrTitle, qrText) ->
        com.carbonvpn.app.ui.components.QrDialog(
            title = qrTitle,
            text = qrText,
            copyLabel = stringResource(Res.string.action_copy),
            shareLabel = stringResource(Res.string.action_share),
            closeLabel = stringResource(Res.string.action_close),
            unsupportedLabel = stringResource(Res.string.qr_too_large),
            onCopy = { platform.copyToClipboard(qrText) },
            onShare = { platform.shareText(qrText) },
            onDismiss = { qrTarget = null },
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        var newUrl by remember(target.id) { mutableStateOf(target.url) }
        var newUa by remember(target.id) { mutableStateOf(target.userAgent.orEmpty()) }
        var preset by remember(target.id) { mutableStateOf(target.preset) }
        var presetOpen by remember(target.id) { mutableStateOf(!target.preset.isEmpty) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(Res.string.subs_edit)) },
            text = {
                Column(
                    Modifier.heightIn(max = 560.dp).appVerticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(stringResource(Res.string.subs_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = newUrl,
                        onValueChange = { newUrl = it },
                        label = { Text(stringResource(Res.string.subs_url)) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    UserAgentPicker(newUa) { newUa = it }
                    TextButton(onClick = { presetOpen = !presetOpen }) {
                        Text(stringResource(Res.string.subs_preset_title))
                    }
                    if (presetOpen) {
                        Text(
                            stringResource(Res.string.subs_preset_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PresetField(Res.string.subs_preset_address, preset.address) { preset = preset.copy(address = it) }
                        PresetField(Res.string.subs_preset_fingerprint, preset.fingerprint) { preset = preset.copy(fingerprint = it) }
                        PresetField(Res.string.subs_preset_alpn, preset.alpn) { preset = preset.copy(alpn = it) }
                        PresetField(Res.string.subs_preset_finalmask, preset.finalMask, singleLine = false) {
                            preset = preset.copy(finalMask = it)
                        }
                        PresetField(Res.string.subs_preset_ciphers, preset.cipherSuites) { preset = preset.copy(cipherSuites = it) }
                        PresetField(Res.string.subs_preset_ech, preset.echConfigList) { preset = preset.copy(echConfigList = it) }
                        com.carbonvpn.app.ui.components.PickerField(
                            label = stringResource(Res.string.subs_preset_core),
                            options = listOf(
                                "" to stringResource(Res.string.subs_preset_core_link),
                                com.carbonvpn.app.domain.config.SubscriptionPreset.CORE_XRAY to "Xray",
                                com.carbonvpn.app.domain.config.SubscriptionPreset.CORE_SINGBOX to stringResource(Res.string.subs_preset_core_singbox),
                            ),
                            selected = preset.core,
                            onSelect = { preset = preset.copy(core = it) },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val changed = preset != target.preset
                    repository.editSubscription(target.id, newName, newUa, newUrl, preset)
                    renameTarget = null
                    if (changed) {
                        busyId = target.id
                        scope.launch {
                            repository.updateSubscription(target.id)
                            busyId = null
                        }
                    }
                }) { Text(stringResource(Res.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            icon = { Icon(painterResource(Res.drawable.ic_delete), null) },
            title = { Text(stringResource(Res.string.subs_delete_confirm_title)) },
            text = { Text(stringResource(Res.string.subs_delete_confirm_body, target.name)) },
            confirmButton = {
                TextButton(onClick = {
                    repository.removeSubscription(target.id, alsoRemoveServers = true)
                    deleteTarget = null
                }) { Text(stringResource(Res.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            },
        )
    }
}

private val CARD = RoundedCornerShape(24.dp)

@Composable
private fun SubscriptionCard(
    sub: Subscription, look: AiLook, busy: Boolean, open: Boolean,
    onOpen: () -> Unit, onUpdate: () -> Unit, onAuto: (Boolean) -> Unit, onQr: () -> Unit, onEdit: () -> Unit,
    onUp: (() -> Unit)?, onDelete: () -> Unit, onLink: (String) -> Unit,
) {
    val link = sub.url.isNotBlank()
    Column(Modifier.fillMaxWidth().clip(CARD).background(look.fill).border(1.dp, look.line, CARD)) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(if (link) GlassIcons.Cloud else GlassIcons.Folder, null, tint = look.soft, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f)) {
                Text(sub.name, style = look.body.copy(fontWeight = FontWeight.SemiBold), color = look.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(stringResource(Res.string.servers_count, sub.serverCount), if (link) updatedAgo(sub.lastUpdated) else null).joinToString(" · "),
                    style = look.body.copy(fontSize = 13.sp, lineHeight = 18.sp), color = look.soft, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (busy) Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { SettingsBusyIndicator() }
            else if (link) Box(
                Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onUpdate), contentAlignment = Alignment.Center,
            ) { Icon(GlassIcons.Refresh, stringResource(Res.string.subs_update), tint = look.text, modifier = Modifier.size(20.dp)) }
            Chevron(open, look.soft, Modifier.padding(end = 8.dp))
        }
        SubscriptionUsage(sub, onOpen = onLink)
        if (open) Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            if (link) Row(
                Modifier.fillMaxWidth().clickable(role = Role.Switch) { onAuto(!sub.enabled) }.padding(start = 16.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(Res.string.subs_auto), style = look.body, color = look.text, modifier = Modifier.weight(1f))
                if (com.carbonvpn.app.ui.noir.Noir.active) com.carbonvpn.app.ui.noir.NoirSwitch(checked = sub.enabled, onCheckedChange = onAuto)
                else Switch(checked = sub.enabled, onCheckedChange = onAuto)
            }
            Line(GlassIcons.Pencil, stringResource(Res.string.subs_edit), look.text, look, onEdit)
            if (link) Line(GlassIcons.Qr, stringResource(Res.string.action_share_qr), look.text, look, onQr)
            if (onUp != null) Line(GlassIcons.Up, stringResource(Res.string.subs_move_up), look.text, look, onUp)
            Line(GlassIcons.Trash, stringResource(Res.string.action_delete), look.bad, look, onDelete)
        }
    }
}

@Composable
private fun Line(icon: ImageVector, text: String, color: Color, look: AiLook, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = if (color == look.text) look.soft else color, modifier = Modifier.size(19.dp))
        Text(text, style = look.body, color = color)
    }
}

/** When it was last fetched, in the words of a person. */
@Composable
private fun updatedAgo(at: Long): String {
    val minutes = (com.carbonvpn.app.platform.currentTimeMillis() - at) / 60_000L
    return when {
        at <= 0 -> stringResource(Res.string.subs_never)
        minutes < 1 -> stringResource(Res.string.subs_ago_now)
        minutes < 60 -> stringResource(Res.string.subs_ago_min, minutes.toInt())
        minutes < 48 * 60 -> stringResource(Res.string.subs_ago_hour, (minutes / 60).toInt())
        else -> stringResource(Res.string.subs_ago_day, (minutes / 1440).toInt())
    }
}

@Composable
private fun NewGroup(look: AiLook, onAdd: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    fun done() { if (name.isNotBlank()) { onAdd(name); name = ""; open = false } }
    if (!open) { Pill(stringResource(Res.string.groups_add), look, strong = false, icon = GlassIcons.Plus) { open = true }; return }
    Row(
        Modifier.fillMaxWidth().clip(CARD).background(look.fill).border(1.dp, look.line, CARD).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Field(name, stringResource(Res.string.groups_name), look, Modifier.weight(1f), onDone = ::done) { name = it }
        Pill(stringResource(Res.string.action_add), look, strong = true, enabled = name.isNotBlank(), onClick = ::done)
    }
}

@Composable
private fun Field(value: String, hint: String, look: AiLook, modifier: Modifier, onDone: () -> Unit = {}, onChange: (String) -> Unit) {
    BasicTextField(
        value, onChange, modifier.heightIn(min = 44.dp).padding(vertical = 10.dp),
        textStyle = look.body.copy(color = look.text), cursorBrush = SolidColor(look.accent), singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(hint, style = look.body, color = look.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                inner()
            }
        },
    )
}

@Composable
private fun Pill(text: String, look: AiLook, strong: Boolean, icon: ImageVector? = null, enabled: Boolean = true, open: Boolean? = null, onClick: () -> Unit) {
    val color = if (strong) look.onAccent else look.text
    Row(
        Modifier.alpha(if (enabled) 1f else 0.4f).heightIn(min = 40.dp).clip(CircleShape)
            .then(if (strong) Modifier.background(look.accent) else Modifier.background(look.fill).border(1.dp, look.line, CircleShape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = color, modifier = Modifier.size(15.dp))
        Text(text, style = look.body.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold), color = color, maxLines = 1)
        if (open != null) Chevron(open, color)
    }
}

/** Points down while closed and turns up when open; drawn, so a right-to-left page does not mirror it. */
@Composable
private fun Chevron(open: Boolean, color: Color, modifier: Modifier = Modifier) {
    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) -1f else 1f, label = "chevron")
    androidx.compose.foundation.Canvas(modifier.size(width = 13.dp, height = 8.dp)) {
        val pen = 2.dp.toPx()
        val mid = androidx.compose.ui.geometry.Offset(size.width / 2, size.height / 2 + turn * (size.height / 2 - pen))
        val side = size.height / 2 - turn * (size.height / 2 - pen)
        drawLine(color, androidx.compose.ui.geometry.Offset(pen, side), mid, pen, androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(color, mid, androidx.compose.ui.geometry.Offset(size.width - pen, side), pen, androidx.compose.ui.graphics.StrokeCap.Round)
    }
}

@Composable
private fun PresetField(label: StringResource, value: String, singleLine: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun UserAgentPicker(value: String, onChange: (String) -> Unit) {
    val default = ConfigRepository.DEFAULT_UA
    val alt = ConfigRepository.ALT_UA
    val singBox = ConfigRepository.SING_BOX_UA
    val isDefault = value.isBlank() || value == default
    val isAlt = value == alt
    val isSingBox = value == singBox || value == ConfigRepository.LEGACY_SING_BOX_UA
    var custom by remember { mutableStateOf(!isDefault && !isAlt && !isSingBox) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(Res.string.subs_ua_preset),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = isDefault && !custom,
                onClick = { custom = false; onChange("") },
                label = { Text(stringResource(Res.string.subs_ua_v2rayng), maxLines = 1) },
            )
            FilterChip(
                selected = isAlt && !custom,
                onClick = { custom = false; onChange(alt) },
                label = { Text(stringResource(Res.string.subs_ua_carbon), maxLines = 1) },
            )
            FilterChip(
                selected = isSingBox && !custom,
                onClick = { custom = false; onChange(singBox) },
                label = { Text("sing-box", maxLines = 1) },
            )
            FilterChip(
                selected = custom,
                onClick = { custom = true },
                label = { Text(stringResource(Res.string.subs_ua_custom), maxLines = 1) },
            )
        }
        if (custom) {
            OutlinedTextField(
                value = value,
                onValueChange = onChange,
                label = { Text(stringResource(Res.string.subs_user_agent)) },
                placeholder = { Text(default) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Text(
            stringResource(Res.string.subs_ua_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SubscriptionUsage(
    sub: com.carbonvpn.app.domain.config.Subscription,
    onOpen: (String) -> Unit,
) {
    val used = sub.used
    val total = sub.total
    val expireAt = sub.expireAt
    if (used == null && total == null && expireAt == null && sub.supportUrl == null && sub.webPageUrl == null) return

    val now = com.carbonvpn.app.platform.currentTimeMillis()
    val fraction = if (used != null && total != null && total > 0) (used.toDouble() / total).toFloat() else null
    val expired = expireAt != null && expireAt <= now
    val daysLeft = expireAt?.let { ((it - now) / 86_400_000L).toInt() }
    val exhausted = fraction != null && fraction >= 1f
    val warning = !expired && !exhausted && ((fraction != null && fraction >= 0.8f) || (daysLeft != null && daysLeft <= 3))
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val stateColor = when {
        expired || exhausted -> MaterialTheme.colorScheme.error
        warning -> if (dark) androidx.compose.ui.graphics.Color(0xFFFFB74D) else androidx.compose.ui.graphics.Color(0xFF9A5B00)
        else -> MaterialTheme.colorScheme.primary
    }

    Column(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val usageText = when {
                used != null && total != null ->
                    stringResource(Res.string.subs_usage, ltrIsolate(formatBytes(used)), ltrIsolate(formatBytes(total)))
                used != null -> stringResource(Res.string.subs_usage_unlimited, ltrIsolate(formatBytes(used)))
                else -> null
            }
            Text(
                usageText.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val expiryText = when {
                expired -> stringResource(Res.string.subs_expired)
                exhausted -> stringResource(Res.string.subs_quota_exhausted)
                daysLeft == null -> null
                daysLeft <= 0 -> stringResource(Res.string.subs_expires_today)
                daysLeft == 1 -> stringResource(Res.string.subs_one_day_left)
                else -> stringResource(Res.string.subs_days_left, daysLeft)
            }
            if (expiryText != null) {
                Text(
                    expiryText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (expired || exhausted || warning) stateColor else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (fraction != null) {
            androidx.compose.material3.LinearProgressIndicator(
                progress = { fraction.coerceIn(0f, 1f) },
                color = stateColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth().height(4.dp),
            )
        }
        if (sub.supportUrl != null || sub.webPageUrl != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sub.supportUrl?.let { url ->
                    androidx.compose.material3.AssistChip(
                        onClick = { onOpen(url) },
                        label = { Text(stringResource(Res.string.subs_support)) },
                        leadingIcon = { Icon(painterResource(Res.drawable.ic_info), null, Modifier.size(18.dp)) },
                    )
                }
                sub.webPageUrl?.let { url ->
                    androidx.compose.material3.AssistChip(
                        onClick = { onOpen(url) },
                        label = { Text(stringResource(Res.string.subs_website)) },
                        leadingIcon = { Icon(painterResource(Res.drawable.ic_public), null, Modifier.size(18.dp)) },
                    )
                }
            }
        }
    }
}
