package com.carbonvpn.app.ui.settings

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carbonvpn.app.domain.ai.AiChat
import com.carbonvpn.app.domain.ai.AiProblem
import com.carbonvpn.app.domain.ai.AiRole
import com.carbonvpn.app.domain.ai.AiSystemPrompt
import com.carbonvpn.app.domain.ai.AiTurn
import com.carbonvpn.app.shared.resources.Res
import com.carbonvpn.app.shared.resources.action_cancel
import com.carbonvpn.app.shared.resources.action_delete
import com.carbonvpn.app.shared.resources.action_disconnect
import com.carbonvpn.app.shared.resources.ai_chat_hint
import com.carbonvpn.app.shared.resources.ai_confirm_delete_text
import com.carbonvpn.app.shared.resources.ai_confirm_delete_title
import com.carbonvpn.app.shared.resources.ai_confirm_disconnect_text
import com.carbonvpn.app.shared.resources.ai_confirm_disconnect_title
import com.carbonvpn.app.shared.resources.ai_example_fastest
import com.carbonvpn.app.shared.resources.ai_example_hot
import com.carbonvpn.app.shared.resources.ai_example_mtu
import com.carbonvpn.app.shared.resources.ai_example_nodata
import com.carbonvpn.app.shared.resources.ai_intro_changes
import com.carbonvpn.app.shared.resources.ai_intro_readonly
import com.carbonvpn.app.ui.components.LocalPageBack
import com.carbonvpn.app.ui.glass.GlassIcons
import com.carbonvpn.app.ui.platform.LocalPlatform
import com.carbonvpn.app.ui.platform.mouseDragScrollVertical
import org.jetbrains.compose.resources.stringResource

@Composable
fun AiChatScreen(section: AiSection, onSetup: () -> Unit, vpnOn: () -> Boolean, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    val settings = section.settings
    val t = AiText.current()
    val look = AiLook.current()
    val platform = LocalPlatform.current
    val state by AiChat.state.collectAsState()
    var draft by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()

    fun prompt() = AiSystemPrompt.build(section.languageName, section.languageNative, section.platform, section.appVersion, settings.allowChanges, settings.extraPrompt)
    fun send(text: String) {
        if (!settings.isReady()) { onSetup(); return }
        if (text.isBlank() || state.busy) return
        draft = ""
        AiChat.send(text, settings, section.bridge, prompt())
    }

    state.question?.let { asked ->
        val deletes = asked.tool == "delete_server"
        AlertDialog(
            onDismissRequest = { asked.reply(false) },
            title = { Text(stringResource(if (deletes) Res.string.ai_confirm_delete_title else Res.string.ai_confirm_disconnect_title)) },
            text = { Text(if (deletes) stringResource(Res.string.ai_confirm_delete_text, asked.server.orEmpty()) else stringResource(Res.string.ai_confirm_disconnect_text)) },
            confirmButton = { TextButton(onClick = { asked.reply(true) }) { Text(stringResource(if (deletes) Res.string.action_delete else Res.string.action_disconnect)) } },
            dismissButton = { TextButton(onClick = { asked.reply(false) }) { Text(stringResource(Res.string.action_cancel)) } },
        )
    }

    // The end stays in view while the answer grows, unless the person has scrolled up to read.
    val atEnd by remember { derivedStateOf { !list.canScrollForward } }
    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(list.isScrollInProgress) { if (!list.isScrollInProgress) follow = atEnd }
    LaunchedEffect(state.turns.size) {
        if (state.turns.lastOrNull()?.role == AiRole.USER) follow = true
        if (follow && state.turns.isNotEmpty()) list.scrollToItem(list.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1, Int.MAX_VALUE / 2)
    }
    LaunchedEffect(state.writing, state.tool) {
        if (follow && state.busy) list.scrollToItem(list.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1, Int.MAX_VALUE / 2)
    }

    val density = LocalDensity.current
    val keyboard = with(density) { WindowInsets.ime.getBottom(this).toDp() }
    Column(modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding(), bottom = maxOf(keyboard, contentPadding.calculateBottomPadding()))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LocalPageBack.current?.let { back ->
                RoundButton(GlassIcons.ChevronLeft, "Back", look.text, look.fill, onClick = back)
            }
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClickLabel = t.setup, onClick = onSetup).padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(t.model(settings.model().substringAfterLast('/')), style = look.body.copy(fontWeight = FontWeight.SemiBold), color = look.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(t.name(settings.provider), style = look.body.copy(fontSize = 13.sp, lineHeight = 17.sp), color = look.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (state.turns.isNotEmpty()) RoundButton(GlassIcons.Plus, t.newChat, look.text, look.fill) { AiChat.clear() }
            RoundButton(GlassIcons.Gear, t.setup, look.text, look.fill, onClick = onSetup)
        }

        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth().mouseDragScrollVertical(list),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (state.turns.isEmpty()) item { Welcome(t, look, settings.allowChanges, ::send) }
            itemsIndexed(state.turns) { i, turn ->
                when {
                    turn.role == AiRole.USER -> UserBubble(turn.text, look)
                    turn.role == AiRole.TOOL -> Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        turn.results.forEach { StepLine(t.tool(it.name), if (it.failed) GlassIcons.Close else GlassIcons.Check, if (it.failed) look.bad else look.soft, look) }
                    }
                    turn.error != null -> Failure(t, look, turn, last = i == state.turns.lastIndex, vpnOn(), onSetup) { AiChat.retry(settings, section.bridge, prompt()) }
                    turn.text.isNotBlank() -> Column {
                        SelectionContainer { MarkdownText(turn.text, look.body, look.text, look.accent, look.fill, platform::openUri) }
                        if (turn.calls.isEmpty()) Row(
                            Modifier.padding(top = 4.dp).clip(CircleShape).clickable(role = Role.Button) { platform.copyToClipboard(turn.text); platform.toast(t.copied) }.padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(GlassIcons.Copy, null, tint = look.soft, modifier = Modifier.size(16.dp))
                            Text(t.copy, style = look.body.copy(fontSize = 13.sp, lineHeight = 17.sp), color = look.soft)
                        }
                    }
                }
            }
            if (state.busy) item {
                if (state.writing.isNotBlank()) MarkdownText(state.writing, look.body, look.text, look.accent, look.fill, platform::openUri)
                else Waiting(state.tool?.let(t::tool) ?: t.thinking, look)
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(26.dp)).background(look.fill).border(1.dp, look.line, RoundedCornerShape(26.dp))
                .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Input(draft, { draft = it }, look)
            if (state.busy) RoundButton(GlassIcons.Stop, t.stop, look.onAccent, look.accent) { AiChat.stop() }
            else RoundButton(GlassIcons.Up, t.send, look.onAccent, look.accent, enabled = draft.isNotBlank()) { send(draft) }
        }
    }
}

@Composable
private fun RowScope.Input(value: String, onChange: (String) -> Unit, look: AiLook) {
    val style = look.body.copy(textDirection = if (value.isEmpty()) TextDirection.Unspecified else directionOf(value))
    BasicTextField(
        value, onChange,
        Modifier.weight(1f).heightIn(min = 44.dp).padding(vertical = 10.dp),
        textStyle = style.copy(color = look.text), cursorBrush = SolidColor(look.accent), maxLines = 6,
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(stringResource(Res.string.ai_chat_hint), style = style, color = look.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                inner()
            }
        },
    )
}

@Composable
private fun Welcome(t: AiText, look: AiLook, mayChange: Boolean, onAsk: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp)) {
        Text(t.hello, style = look.body.copy(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold), color = look.text)
        Text(stringResource(if (mayChange) Res.string.ai_intro_changes else Res.string.ai_intro_readonly), style = look.body, color = look.soft, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Res.string.ai_example_nodata, Res.string.ai_example_fastest, Res.string.ai_example_hot, Res.string.ai_example_mtu).map { stringResource(it) }.forEach { q ->
                Text(
                    q, style = look.body, color = look.text,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(look.fill).clickable(role = Role.Button) { onAsk(q) }.padding(horizontal = 16.dp, vertical = 13.dp),
                )
            }
        }
    }
}

@Composable
private fun UserBubble(text: String, look: AiLook) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        SelectionContainer(Modifier.padding(start = 44.dp).widthIn(max = 520.dp).clip(RoundedCornerShape(20.dp)).background(look.fill).padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(text, style = look.body.copy(textDirection = directionOf(text)), color = look.text)
        }
    }
}

@Composable
private fun StepLine(text: String, icon: ImageVector, tint: Color, look: AiLook) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
        Text(text, style = look.body.copy(fontSize = 13.5.sp, lineHeight = 18.sp), color = look.soft)
    }
}

@Composable
private fun Waiting(text: String, look: AiLook) {
    val pulse by rememberInfiniteTransition().animateFloat(1f, 0.45f, infiniteRepeatable(tween(800), RepeatMode.Reverse))
    Text(text, style = look.body, color = look.soft, modifier = Modifier.graphicsLayer { alpha = pulse })
}

@Composable
private fun Failure(t: AiText, look: AiLook, turn: AiTurn, last: Boolean, vpnOn: Boolean, onSetup: () -> Unit, onRetry: () -> Unit) {
    val problem = turn.problem ?: AiProblem.Other
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, look.bad.copy(alpha = 0.5f), RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t.problem(problem, vpnOn), style = look.body, color = look.text)
        turn.error?.takeIf { it.isNotBlank() }?.let {
            SelectionContainer { Text(it.take(400), style = look.body.copy(fontSize = 12.5.sp, lineHeight = 17.sp, textDirection = TextDirection.Content), color = look.soft) }
        }
        if (last) Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AiButton(t.again, primary = true, enabled = true, modifier = Modifier.weight(1f), onClick = onRetry)
            if (problem in setOf(AiProblem.BadKey, AiProblem.NoCredit, AiProblem.NoModel, AiProblem.Busy)) AiButton(t.fixKey, primary = false, enabled = true, modifier = Modifier.weight(1f), onClick = onSetup)
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, tint: Color, fill: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).alpha(if (enabled) 1f else 0.4f).clip(CircleShape).background(fill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp)) }
}
