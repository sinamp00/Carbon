package com.carbonvpn.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.carbonvpn.app.domain.ai.AiFailure
import com.carbonvpn.app.domain.ai.AiModel
import com.carbonvpn.app.domain.ai.AiProblem
import com.carbonvpn.app.domain.ai.AiProvider
import com.carbonvpn.app.domain.ai.AiReply
import com.carbonvpn.app.domain.ai.AiRole
import com.carbonvpn.app.domain.ai.AiSettings
import com.carbonvpn.app.domain.ai.AiTurn
import com.carbonvpn.app.domain.ai.AiClient
import com.carbonvpn.app.domain.ai.cleanAddress
import com.carbonvpn.app.domain.ai.isLocalAddress
import com.carbonvpn.app.domain.ai.startModel
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.ai_allow_sub
import com.carbonvpn.app.shared.resources.ai_allow_title
import com.carbonvpn.app.shared.resources.ai_standing
import com.carbonvpn.app.shared.resources.ai_standing_hint
import com.carbonvpn.app.shared.resources.ai_title
import com.carbonvpn.app.ui.glass.GlassIcons
import com.carbonvpn.app.ui.noir.Noir
import com.carbonvpn.app.ui.noir.NoirSearchField
import com.carbonvpn.app.ui.platform.LocalPlatform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.time.TimeSource

private sealed interface Sheet {
    data object Service : Sheet
    data object Model : Sheet
    /** A key whose shape several services share. */
    data class Whose(val key: String) : Sheet
}

private class Outcome(val good: Boolean, val text: String, val detail: String = "")

/** Whose key it is, which model answers, and what the assistant may do. */
@Composable
fun AiAssistantPage(
    settings: AiSettings,
    onUpdate: (AiSettings) -> Unit,
    onOpenChat: () -> Unit,
    onOpenKeyPage: (String) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    vpnOn: () -> Boolean = { false },
) {
    val t = AiText.current()
    val look = AiLook.current()
    val platform = LocalPlatform.current
    val scope = rememberCoroutineScope()
    val now by rememberUpdatedState(settings)
    val provider = settings.provider

    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var models by remember { mutableStateOf<Map<AiProvider, List<AiModel>>>(emptyMap()) }
    var outcome by remember(provider) { mutableStateOf<Outcome?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    /** Loads the service's models, picks one if none is chosen, and asks it something. */
    fun check(from: AiSettings) {
        job?.cancel()
        outcome = null
        val p = from.provider
        job = scope.launch {
            val me = coroutineContext[Job]
            var s = from
            fun keep(change: (AiSettings) -> AiSettings) { s = change(s); onUpdate(s) }
            try {
                val list = try {
                    if (p == AiProvider.CUSTOM) {
                        val (address, api, found) = AiClient.discover(s.customAddress, s.key(p))
                        keep { it.copy(customAddress = address, customApi = api) }
                        found
                    } else s.client(p).models()
                } catch (e: AiFailure) {
                    // Some services have no list; a typed model name still works there.
                    if (e.failed.problem != AiProblem.NoModel) throw e
                    emptyList()
                }
                models = models + (p to list)
                if (s.model(p).isBlank()) {
                    val first = startModel(p, list)
                    if (first.isBlank()) { sheet = Sheet.Model; return@launch }
                    keep { it.withModel(p, first) }
                }
                val began = TimeSource.Monotonic.markNow()
                outcome = when (val r = s.client(p).chat(s.model(p), "", listOf(AiTurn(AiRole.USER, "Reply with just: OK")), emptyList())) {
                    is AiReply.Ok -> Outcome(true, t.works(began.elapsedNow().inWholeMilliseconds))
                    is AiReply.Failed -> Outcome(false, t.problem(r.problem, vpnOn()), r.message)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiFailure) {
                outcome = Outcome(false, t.problem(e.failed.problem, vpnOn()), e.failed.message)
            } catch (e: Exception) {
                outcome = Outcome(false, t.problem(AiProblem.Offline, vpnOn()), e.message.orEmpty())
            } finally {
                if (job === me) job = null
            }
        }
    }

    fun save(p: AiProvider, key: String) {
        val next = now.withKey(p, key).copy(provider = p)
        onUpdate(next)
        sheet = null
        if (p != AiProvider.CUSTOM || next.customAddress.isNotBlank()) check(next)
    }

    /** A key goes only to the service it is from; when its shape does not tell, the person does. */
    fun take(raw: String) {
        val key = AiProvider.cleanKey(raw)
        if (key.length < 12) { platform.toast(if (raw.isBlank()) t.emptyClipboard else t.notKey); return }
        val owner = AiProvider.ownerOf(key)
        if (provider == AiProvider.CUSTOM && settings.customAddress.isNotBlank()) save(provider, key)
        else if (owner != null) save(owner, key)
        else sheet = Sheet.Whose(key)
    }

    fun pick(p: AiProvider) {
        sheet = null
        if (p == provider) return
        job?.cancel()
        onUpdate(now.copy(provider = p))
    }

    SettingsPageScaffold(
        title = stringResource(Res.string.ai_title),
        art = SettingsArts.Ai,
        subtitle = if (settings.isReady()) "${t.name(provider)} · ${t.model(settings.model())}" else t.start,
        contentPadding = contentPadding,
        modifier = modifier,
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val ready = settings.isReady()
            if (ready) AiButton(t.open, primary = true, enabled = true, modifier = Modifier.weight(1f), onClick = onOpenChat)
            AiButton(if (settings.hasKey()) t.pasteAnother else t.paste, primary = !ready, enabled = true, modifier = Modifier.weight(1f)) {
                take(platform.readClipboard().orEmpty())
            }
        }
        SettingsGroup(t.service) {
            SettingsMenuRow(
                title = t.name(provider),
                subtitle = if (provider == AiProvider.CUSTOM) t.customWhy else if (settings.hasKey()) t.saved else t.noKey,
                trailing = { Icon(GlassIcons.UpDown, null, tint = look.soft, modifier = Modifier.size(18.dp)) },
            ) { sheet = Sheet.Service }
            if (provider == AiProvider.CUSTOM) SettingsEditRow(
                title = t.address,
                value = settings.customAddress,
                placeholder = t.addressHint,
                onValueChanged = {
                    val next = now.copy(customAddress = cleanAddress(it))
                    onUpdate(next)
                    if (next.customAddress.isNotBlank()) check(next)
                },
            )
            SettingsEditRow(
                title = t.typeKey,
                value = settings.key(),
                isPassword = true,
                placeholder = t.noKey,
                onValueChanged = { raw -> if (raw.isBlank()) onUpdate(now.withKey(provider, "")) else take(raw) },
            )
            if (provider.keyUrl.isNotEmpty() && !settings.hasKey()) SettingsMenuRow(title = t.getKey(provider), subtitle = provider.keyUrl.substringAfter("://")) { onOpenKeyPage(provider.keyUrl) }
            if (settings.hasKey()) SettingsMenuRow(title = t.removeKey) { job?.cancel(); outcome = null; onUpdate(now.withKey(provider, "")) }
        }
        if (provider == AiProvider.CUSTOM && settings.customAddress.startsWith("http://") && !isLocalAddress(settings.customAddress)) AboutFootnote(t.openHttp)

        if (settings.hasKey() || provider == AiProvider.CUSTOM && settings.customAddress.isNotBlank()) SettingsGroup(t.model) {
            SettingsMenuRow(
                title = settings.model().ifBlank { t.pick }.let { if (settings.model().isBlank()) it else t.model(it) },
                trailing = { Icon(GlassIcons.UpDown, null, tint = look.soft, modifier = Modifier.size(18.dp)) },
            ) {
                if (models[provider].isNullOrEmpty() && job == null) scope.launch {
                    runCatching { settings.client().models() }.onSuccess { models = models + (provider to it) }
                }
                sheet = Sheet.Model
            }
            val done = outcome
            SettingsMenuRow(
                title = if (job != null) t.testing else t.test,
                subtitle = when {
                    job != null || done == null -> t.testWhy
                    done.good -> done.text
                    else -> done.text + if (done.detail.isBlank()) "" else "\n" + t.model(done.detail.take(200))
                },
                trailing = {
                    if (job != null) SettingsBusyIndicator()
                    else if (done != null) Icon(if (done.good) GlassIcons.Check else GlassIcons.Close, null, tint = if (done.good) look.accent else look.bad, modifier = Modifier.size(20.dp))
                },
            ) { if (job == null) check(now) else job?.cancel() }
        }

        SettingsGroup(t.abilities) {
            SettingsSwitchRow(
                title = stringResource(Res.string.ai_allow_title),
                summary = stringResource(Res.string.ai_allow_sub),
                checked = settings.allowChanges,
                onCheckedChange = { onUpdate(now.copy(allowChanges = it)) },
            )
            SettingsEditRow(
                title = stringResource(Res.string.ai_standing),
                value = settings.extraPrompt,
                placeholder = stringResource(Res.string.ai_standing_hint),
                onValueChanged = { onUpdate(now.copy(extraPrompt = it.trim())) },
            )
        }
        SettingsGroup { SettingsInfoRow(title = t.privacy, body = t.privacyWhy(provider)) }
    }

    when (val open = sheet) {
        null -> Unit
        Sheet.Service -> ServiceSheet(t, t.service, null, AiProvider.entries, settings, provider, { sheet = null }, ::pick)
        is Sheet.Whose -> ServiceSheet(
            t, t.whose, t.whoseWhy,
            // Those whose keys look like this first; the rest stay reachable, for keys that changed shape.
            AiProvider.entries.sortedByDescending { it.mayOwn(open.key) }, settings, null, { sheet = null },
        ) { save(it, open.key) }
        Sheet.Model -> ModelSheet(t, look, models[provider].orEmpty(), settings.model(), { sheet = null }) {
            sheet = null
            val next = now.withModel(provider, it)
            onUpdate(next)
            check(next)
        }
    }
}

@Composable
private fun ServiceSheet(
    t: AiText, title: String, why: String?, order: List<AiProvider>, settings: AiSettings, current: AiProvider?,
    onDismiss: () -> Unit, onPick: (AiProvider) -> Unit,
) {
    val look = AiLook.current()
    AiSheet(title, onDismiss) {
        if (why != null) Text(why, style = look.body, color = look.soft, modifier = Modifier.padding(horizontal = 22.dp).padding(bottom = 10.dp))
        LazyColumn(Modifier.fillMaxWidth()) {
            items(order, key = { it.name }) { p ->
                SettingsMenuRow(
                    title = t.name(p),
                    subtitle = if (p == AiProvider.CUSTOM) t.customWhy else if (settings.hasKey(p)) t.hasKey else null,
                    trailing = { if (p == current) Icon(GlassIcons.Check, null, tint = look.accent, modifier = Modifier.size(20.dp)) },
                ) { onPick(p) }
            }
        }
    }
}

@Composable
private fun ModelSheet(t: AiText, look: AiLook, models: List<AiModel>, current: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var find by remember { mutableStateOf("") }
    val typed = find.trim()
    val shown = remember(models, typed) { models.filter { m -> typed.split(' ').all { m.id.contains(it, true) || m.label.contains(it, true) } } }
    AiSheet(t.pick, onDismiss) {
        val field = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp)
        if (Noir.active) NoirSearchField(find, { find = it }, t.find, field)
        else OutlinedTextField(find, { find = it }, field, placeholder = { Text(t.find) }, singleLine = true)
        LazyColumn(Modifier.fillMaxWidth().heightIn(min = 280.dp).imePadding()) {
            if (typed.isNotEmpty() && models.none { it.id == typed }) item { SettingsMenuRow(title = t.useTyped(typed)) { onPick(typed) } }
            items(shown, key = { it.id }) { m ->
                SettingsMenuRow(
                    title = t.model(m.label),
                    subtitle = m.id.takeIf { it != m.label }?.let(t::model),
                    trailing = { if (m.id == current) Icon(GlassIcons.Check, null, tint = look.accent, modifier = Modifier.size(20.dp)) },
                ) { onPick(m.id) }
            }
        }
    }
}
